-- Trip plan: the day-by-day itinerary that sits beside the budget.
--
-- One table for every kind of item rather than one per kind, the same shape as
-- `expenses`: one fetch per trip, one set of policies, one sync path for the
-- native clients. Fields that only one kind has (a flight number, a seat, a
-- check-in time) live in `details`; the clients validate its shape.
--
-- Times are wall-clock local times with no zone. An itinerary should read the
-- way the ticket does ("departs 07:40, arrives 10:15"), and must not shift when
-- the phone changes time zone mid-trip. A flight's two ends are each in their
-- own local time.
--
--   start_date  null  -> not scheduled yet (an idea, a maybe)
--   start_time  null  -> sometime that day
--   end_date    null  -> ends the day it starts (end_time, if any, is that day)
--   end_date    later -> a stay's check-out day, an overnight flight's arrival
--
-- Wayfare no longer shares trips, so a plan is visible to its trip's owner and
-- nobody else.

-- The link from a plan item to its expense is a composite key (below), so that
-- an item can only point at an expense on its own trip. That needs a matching
-- unique constraint. `id` is already the primary key, so this never rejects a
-- row; it only makes the pair a valid target.
alter table public.expenses
  add constraint expenses_id_trip_id_key unique (id, trip_id);

create table public.plan_items (
  id uuid primary key default gen_random_uuid(),
  trip_id uuid not null references public.trips(id) on delete cascade,
  created_by uuid not null default auth.uid() references auth.users(id) on delete cascade,
  kind text not null
    check (kind in ('flights','stays','activities','transport','food','other')),
  title text not null check (char_length(btrim(title)) between 1 and 120),
  start_date date,
  start_time time,
  end_date date,
  end_time time,
  location text check (char_length(location) <= 200),
  confirmation text check (char_length(confirmation) <= 60),
  details jsonb not null default '{}'::jsonb check (jsonb_typeof(details) = 'object'),
  estimated_cost numeric(12,2) check (estimated_cost >= 0),
  -- The expense this item was paid with, once it has been. Must be on the same
  -- trip; deleting the expense leaves the plan item standing.
  expense_id uuid,
  note text check (char_length(note) <= 500),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),

  constraint plan_items_time_needs_date check (
    (start_time is null or start_date is not null) and
    (end_time is null or start_date is not null)
  ),
  constraint plan_items_end_needs_start check (end_date is null or start_date is not null),
  constraint plan_items_date_order check (end_date is null or end_date >= start_date),
  constraint plan_items_time_order check (
    start_time is null or end_time is null or
    coalesce(end_date, start_date) > start_date or end_time >= start_time
  ),
  constraint plan_items_expense_same_trip foreign key (expense_id, trip_id)
    references public.expenses (id, trip_id) on delete set null (expense_id)
);

-- An expense pays for at most one plan item.
create unique index plan_items_expense_id_key on public.plan_items (expense_id)
  where expense_id is not null;
create index plan_items_trip_id_start_idx on public.plan_items (trip_id, start_date, start_time);
create index plan_items_created_by_idx on public.plan_items (created_by);

create or replace function private.touch_updated_at()
returns trigger language plpgsql set search_path = '' as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

create trigger plan_items_touch_updated_at
  before update on public.plan_items
  for each row execute function private.touch_updated_at();

alter table public.plan_items enable row level security;

create policy "plan: read own trip" on public.plan_items
  for select to authenticated using (private.owns_trip(trip_id));
create policy "plan: insert on own trip" on public.plan_items
  for insert to authenticated
  with check ((select auth.uid()) = created_by and private.owns_trip(trip_id));
create policy "plan: update on own trip" on public.plan_items
  for update to authenticated
  using (private.owns_trip(trip_id))
  with check (private.owns_trip(trip_id));
create policy "plan: delete on own trip" on public.plan_items
  for delete to authenticated using (private.owns_trip(trip_id));

revoke all on public.plan_items from anon;
grant select, insert, update, delete on public.plan_items to authenticated;
