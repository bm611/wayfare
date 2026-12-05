-- Trip summaries learn what is planned but not yet paid.
--
-- `planned_unpaid` is the sum of the estimated costs of plan items that are not
-- yet linked to an expense. Paid items are already in `spent` (through their
-- expense), so `spent + planned_unpaid` is what the trip is on course to cost,
-- and the trip list can show it without downloading every plan.
--
-- Same columns in the same order, with the new one at the end, so this is a
-- compatible replace. Still security_invoker: each caller's RLS applies to the
-- trips, expenses and plan items it sums.

create or replace view public.trip_summaries with (security_invoker = true) as
select
  t.*,
  coalesce(s.spent, 0) as spent,
  coalesce(s.entries, 0) as entries,
  coalesce(p.planned_unpaid, 0) as planned_unpaid
from public.trips t
left join (
  select trip_id, sum(amount) as spent, count(*) as entries
  from public.expenses
  group by trip_id
) s on s.trip_id = t.id
left join (
  select trip_id, sum(estimated_cost) as planned_unpaid
  from public.plan_items
  where expense_id is null and estimated_cost is not null
  group by trip_id
) p on p.trip_id = t.id;

revoke all on public.trip_summaries from anon;
grant select on public.trip_summaries to authenticated;
