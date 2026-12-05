// Run against an isolated in-memory PostgreSQL instance, never a live project.
// PGLITE_MODULE=/path/to/@electric-sql/pglite/dist/index.js node tests/sql/trip-summaries.mjs
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';
const { PGlite } = await import(pathToFileURL(process.env.PGLITE_MODULE).href);
const db = new PGlite();
try {
  await db.exec(`
    CREATE ROLE authenticated; CREATE ROLE anon;
    CREATE TABLE trips (id text PRIMARY KEY, user_id text);
    CREATE TABLE expenses (id int PRIMARY KEY, trip_id text, amount numeric);
    CREATE TABLE trip_members (trip_id text, user_id text);
    ALTER TABLE trips ENABLE ROW LEVEL SECURITY;
    ALTER TABLE expenses ENABLE ROW LEVEL SECURITY;
    CREATE POLICY trip_read ON trips TO authenticated USING (
      user_id = current_setting('test.account') OR id IN
        (SELECT trip_id FROM trip_members WHERE user_id = current_setting('test.account')));
    CREATE POLICY expense_read ON expenses TO authenticated USING (
      trip_id IN (SELECT trip_id FROM trip_members WHERE user_id = current_setting('test.account')));
    GRANT SELECT ON trips, expenses, trip_members TO authenticated;
    INSERT INTO trips VALUES ('shared', 'alice'), ('empty', 'alice'), ('private', 'bob');
    INSERT INTO trip_members VALUES ('shared', 'alice'), ('shared', 'bob'), ('private', 'bob');
    INSERT INTO expenses SELECT n, 'shared', 0.10 FROM generate_series(1, 1501) n;
    INSERT INTO expenses VALUES (1502, 'private', 999);
    -- Plan items, owner-only like the real table.
    CREATE TABLE plan_items (id int PRIMARY KEY, trip_id text, estimated_cost numeric, expense_id int);
    ALTER TABLE plan_items ENABLE ROW LEVEL SECURITY;
    CREATE POLICY plan_read ON plan_items TO authenticated USING (
      trip_id IN (SELECT id FROM trips WHERE user_id = current_setting('test.account')));
    GRANT SELECT ON plan_items TO authenticated;
    INSERT INTO plan_items VALUES
      (1, 'shared', 420, NULL),   -- planned, not paid: counts
      (2, 'shared', 80.50, NULL), -- counts
      (3, 'shared', 200, 1),      -- paid: already in spent, so not counted again
      (4, 'shared', NULL, NULL),  -- no estimate: nothing to add
      (5, 'private', 75, NULL);   -- bob's
  `);

  const checkSpending = async () => {
    await db.exec("RESET ROLE; SET ROLE authenticated; SET test.account = 'alice'");
    let result = await db.query('SELECT id, spent::text, entries::text FROM trip_summaries ORDER BY id');
    assert.deepEqual(result.rows, [
      { id: 'empty', spent: '0', entries: '0' }, { id: 'shared', spent: '150.10', entries: '1501' },
    ]);
    await db.exec("SET test.account = 'bob'");
    result = await db.query('SELECT id, spent::text FROM trip_summaries ORDER BY id');
    assert.deepEqual(result.rows, [{ id: 'private', spent: '999' }, { id: 'shared', spent: '150.10' }]);
    await db.exec("SET test.account = 'outsider'");
    assert.equal((await db.query('SELECT * FROM trip_summaries')).rows.length, 0);
    await db.exec('RESET ROLE; SET ROLE anon');
    await assert.rejects(db.query('SELECT * FROM trip_summaries'), /permission denied/);
    await db.exec('RESET ROLE');
  };

  const migration = (name) => readFileSync(new URL(`../../supabase/migrations/${name}`, import.meta.url), 'utf8');
  await db.exec(migration('20260915120000_trip_summaries.sql'));
  await checkSpending();

  // The replacement keeps every existing column and adds planned_unpaid.
  await db.exec(migration('20261205130000_trip_summaries_planned.sql'));
  await checkSpending();
  await db.exec("SET ROLE authenticated; SET test.account = 'alice'");
  let result = await db.query('SELECT id, planned_unpaid::text FROM trip_summaries ORDER BY id');
  assert.deepEqual(result.rows, [{ id: 'empty', planned_unpaid: '0' }, { id: 'shared', planned_unpaid: '500.50' }]);
  // Bob is a member of the shared trip but not its owner, so its plan is not his to sum.
  await db.exec("SET test.account = 'bob'");
  result = await db.query('SELECT id, planned_unpaid::text FROM trip_summaries ORDER BY id');
  assert.deepEqual(result.rows, [{ id: 'private', planned_unpaid: '75' }, { id: 'shared', planned_unpaid: '0' }]);
  console.log('Trip summaries: exact totals beyond a page, empty trips, member isolation, anonymous denial and unpaid planned costs passed.');
} finally { await db.close(); }
