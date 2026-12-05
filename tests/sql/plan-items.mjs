// Run against an isolated in-memory PostgreSQL instance, never a live project.
// PGLITE_MODULE=/path/to/@electric-sql/pglite/dist/index.js node tests/sql/plan-items.mjs
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';
const { PGlite } = await import(pathToFileURL(process.env.PGLITE_MODULE).href);
const db = new PGlite();

const ALICE = '00000000-0000-0000-0000-00000000000a';
const BOB = '00000000-0000-0000-0000-00000000000b';
const TRIP_A = '10000000-0000-0000-0000-00000000000a';
const TRIP_A2 = '10000000-0000-0000-0000-0000000000a2';
const TRIP_B = '10000000-0000-0000-0000-00000000000b';
const EXP_A = '20000000-0000-0000-0000-00000000000a';
const EXP_A2 = '20000000-0000-0000-0000-0000000000a2';

const as = (user) => db.exec(`RESET ROLE; SET test.uid = '${user}'; SET ROLE authenticated`);
const asAdmin = () => db.exec('RESET ROLE');
const insert = (fields) => {
  const row = { trip_id: TRIP_A, kind: 'activities', title: 'Food tour', ...fields };
  const keys = Object.keys(row);
  return db.query(
    `INSERT INTO plan_items (${keys.join(', ')}) VALUES (${keys.map((_, i) => `$${i + 1}`).join(', ')}) RETURNING *`,
    keys.map((key) => row[key]),
  );
};

try {
  // Just enough of Supabase for the migration: auth.uid(), the private
  // helpers, and the tables it builds on.
  await db.exec(`
    CREATE ROLE authenticated; CREATE ROLE anon;
    CREATE SCHEMA auth; CREATE SCHEMA private;
    CREATE TABLE auth.users (id uuid PRIMARY KEY);
    CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS
      $$ SELECT nullif(current_setting('test.uid', true), '')::uuid $$;
    CREATE TABLE public.trips (id uuid PRIMARY KEY, user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE);
    CREATE TABLE public.expenses (id uuid PRIMARY KEY, trip_id uuid NOT NULL REFERENCES public.trips(id) ON DELETE CASCADE);
    CREATE FUNCTION private.owns_trip(p_trip uuid) RETURNS boolean
      LANGUAGE sql SECURITY DEFINER STABLE SET search_path = '' AS
      $$ SELECT exists (SELECT 1 FROM public.trips t WHERE t.id = p_trip AND t.user_id = (SELECT auth.uid())) $$;
    GRANT USAGE ON SCHEMA auth, private TO authenticated, anon;
    GRANT EXECUTE ON FUNCTION private.owns_trip(uuid) TO authenticated;
    GRANT SELECT ON public.expenses TO authenticated;
    INSERT INTO auth.users VALUES ('${ALICE}'), ('${BOB}');
    INSERT INTO public.trips VALUES ('${TRIP_A}', '${ALICE}'), ('${TRIP_A2}', '${ALICE}'), ('${TRIP_B}', '${BOB}');
    INSERT INTO public.expenses VALUES ('${EXP_A}', '${TRIP_A}'), ('${EXP_A2}', '${TRIP_A2}');
  `);
  await db.exec(readFileSync(new URL('../../supabase/migrations/20261205120000_plan_items.sql', import.meta.url), 'utf8'));

  // The owner plans their own trip; created_by fills itself in.
  await as(ALICE);
  const stay = (await insert({
    kind: 'stays', title: 'Hotel Avenida', start_date: '2026-09-03', start_time: '15:00',
    end_date: '2026-09-06', end_time: '11:00', estimated_cost: 420, details: { phone: '+351 21 000 0000' },
  })).rows[0];
  assert.equal(stay.created_by, ALICE);
  assert.equal(stay.details.phone, '+351 21 000 0000');
  await insert({ title: 'Ideas for a rainy day' }); // unscheduled
  await insert({ kind: 'flights', title: 'LIS → OPO', start_date: '2026-09-06', start_time: '07:40', end_time: '08:35' });
  await insert({ kind: 'flights', title: 'LIS → GRU', start_date: '2026-09-09', start_time: '23:10', end_date: '2026-09-10', end_time: '06:05' });
  assert.equal((await db.query('SELECT * FROM plan_items')).rows.length, 4);

  // Nobody else can see, add to, change or remove it.
  await as(BOB);
  assert.equal((await db.query('SELECT * FROM plan_items')).rows.length, 0);
  await assert.rejects(insert({ title: 'Sneaky' }), /row-level security/);
  await assert.rejects(insert({ trip_id: TRIP_B, created_by: ALICE, title: 'Forged author' }), /row-level security/);
  assert.equal((await db.query(`UPDATE plan_items SET title = 'Mine now' WHERE id = $1`, [stay.id])).affectedRows, 0);
  assert.equal((await db.query(`DELETE FROM plan_items WHERE id = $1`, [stay.id])).affectedRows, 0);
  // Nor can an owner move an item onto a trip that is not theirs.
  await as(ALICE);
  await assert.rejects(db.query(`UPDATE plan_items SET trip_id = $1 WHERE id = $2`, [TRIP_B, stay.id]), /row-level security/);

  // Signed-out visitors get nothing at all.
  await db.exec('RESET ROLE; SET ROLE anon');
  await assert.rejects(db.query('SELECT * FROM plan_items'), /permission denied/);

  // Shape rules.
  await as(ALICE);
  const bad = [
    [{ kind: 'shopping' }, /check constraint/],
    [{ title: '   ' }, /check constraint/],
    [{ start_time: '10:00' }, /plan_items_time_needs_date/],
    [{ end_date: '2026-09-04' }, /plan_items_end_needs_start/],
    [{ start_date: '2026-09-05', end_date: '2026-09-04' }, /plan_items_date_order/],
    [{ start_date: '2026-09-05', start_time: '10:00', end_time: '09:00' }, /plan_items_time_order/],
    [{ estimated_cost: -1 }, /check constraint/],
    [{ details: [] }, /check constraint/],
  ];
  for (const [fields, error] of bad) await assert.rejects(insert(fields), error, JSON.stringify(fields));
  // An overnight stay may check out earlier in the day than it checked in.
  await insert({ kind: 'stays', title: 'One night', start_date: '2026-09-07', start_time: '15:00', end_date: '2026-09-08', end_time: '11:00' });

  // Linking to the expense that paid for it: same trip only, one item per expense.
  await db.query('UPDATE plan_items SET expense_id = $1 WHERE id = $2', [EXP_A, stay.id]);
  await assert.rejects(insert({ title: 'Also paid by it', expense_id: EXP_A }), /plan_items_expense_id_key/);
  await assert.rejects(insert({ title: 'Wrong trip', expense_id: EXP_A2 }), /plan_items_expense_same_trip/);

  // Editing stamps updated_at.
  await asAdmin();
  await db.exec(`UPDATE plan_items SET updated_at = '2000-01-01' WHERE id = '${stay.id}'`);
  await as(ALICE);
  await db.query(`UPDATE plan_items SET title = 'Hotel Avenida Palace' WHERE id = $1`, [stay.id]);
  const touched = (await db.query('SELECT updated_at > now() - interval \'1 minute\' AS fresh FROM plan_items WHERE id = $1', [stay.id])).rows[0];
  assert.equal(touched.fresh, true);

  // Deleting the expense unlinks the item but keeps it on the plan.
  await asAdmin();
  await db.exec(`DELETE FROM public.expenses WHERE id = '${EXP_A}'`);
  const kept = (await db.query('SELECT trip_id, expense_id FROM plan_items WHERE id = $1', [stay.id])).rows[0];
  assert.deepEqual(kept, { trip_id: TRIP_A, expense_id: null });

  // Deleting the trip, or the account, takes its plan with it.
  await db.exec(`DELETE FROM public.trips WHERE id = '${TRIP_A}'`);
  assert.equal((await db.query(`SELECT * FROM plan_items WHERE trip_id = '${TRIP_A}'`)).rows.length, 0);
  await db.exec(`DELETE FROM auth.users WHERE id = '${ALICE}'`);
  assert.equal((await db.query('SELECT * FROM plan_items')).rows.length, 0);

  console.log('Plan items: owner-only access, anonymous denial, shape rules, expense links, updated_at and cascades passed.');
} finally { await db.close(); }
