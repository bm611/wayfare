import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  addDays, daysBetween, draftToRow, entryWhen, foldPlanDays, itemToDraft, layoutPlan, nextEntryId, quietSummary,
  validatePlanDraft,
} from '../../src/lib/plan.ts';

let seq = 0;
const item = (fields) => ({
  id: `item-${++seq}`, trip_id: 'trip', created_by: 'me', kind: 'activities', title: 'Thing',
  start_date: null, start_time: null, end_date: null, end_time: null, location: null, confirmation: null,
  details: {}, estimated_cost: null, expense_id: null, note: null,
  created_at: `2026-09-01T00:00:${String(seq).padStart(2, '0')}Z`, updated_at: '2026-09-01T00:00:00Z',
  ...fields,
});
const trip = { start_date: '2026-09-03', end_date: '2026-09-07' };
const summary = (day) => day.entries.map((entry) => `${entry.item.title}:${entry.role}`);

test('every trip day is present, numbered, and empty days stay in the list', () => {
  const layout = layoutPlan([], trip);
  assert.deepEqual(layout.days.map((d) => [d.date, d.dayNumber]), [
    ['2026-09-03', 1], ['2026-09-04', 2], ['2026-09-05', 3], ['2026-09-06', 4], ['2026-09-07', 5],
  ]);
  assert.ok(layout.days.every((d) => d.entries.length === 0));
  assert.deepEqual([layout.before, layout.after, layout.unscheduled], [[], [], []]);
});

test('a stay shows on check-in, each night between, and check-out', () => {
  const stay = item({ kind: 'stays', title: 'Hotel', start_date: '2026-09-03', start_time: '15:00:00', end_date: '2026-09-06', end_time: '11:00:00' });
  const { days } = layoutPlan([stay], trip);
  const lines = days.flatMap((d) => d.entries.map((e) => `${d.date} ${entryWhen(e)}`));
  assert.deepEqual(lines, [
    '2026-09-03 Check-in · 15:00 · 3 nights, until Sep 6',
    '2026-09-04 Night 2 of 3',
    '2026-09-05 Night 3 of 3',
    '2026-09-06 Check-out · 11:00 · after 3 nights',
  ]);
  assert.equal(days[4].entries.length, 0);
});

test('an overnight flight departs one day and arrives the next', () => {
  const flight = item({ kind: 'flights', title: 'LIS → GRU', start_date: '2026-09-07', start_time: '23:10', end_date: '2026-09-08', end_time: '06:05' });
  const layout = layoutPlan([flight], trip);
  assert.equal(entryWhen(layout.days[4].entries[0]), 'Departs 23:10');
  assert.deepEqual(layout.after.map((d) => [d.date, d.dayNumber, entryWhen(d.entries[0])]), [['2026-09-08', null, 'Arrives 06:05']]);
});

test('same-day items read as a time range, a start time, or nothing', () => {
  const day = '2026-09-04';
  const entries = layoutPlan([
    item({ title: 'Tour', start_date: day, start_time: '10:00', end_time: '13:30' }),
    item({ title: 'Lunch', kind: 'food', start_date: day, start_time: '13:45' }),
    item({ title: 'Wander', start_date: day }),
  ], trip).days[1].entries;
  assert.deepEqual(entries.map(entryWhen), ['10:00 – 13:30', '13:45', '']);
});

test('within a day: timed in order, then untimed, then what carries on from yesterday', () => {
  const day = '2026-09-05';
  const layout = layoutPlan([
    item({ title: 'Untimed', start_date: day }),
    item({ title: 'Stay', kind: 'stays', start_date: '2026-09-04', end_date: '2026-09-07' }),
    item({ title: 'Late', start_date: day, start_time: '20:00' }),
    item({ title: 'Early', start_date: day, start_time: '08:00' }),
    item({ title: 'Checkout', kind: 'stays', start_date: '2026-09-03', end_date: day, end_time: '11:00' }),
  ], trip);
  assert.deepEqual(summary(layout.days[2]), ['Early:single', 'Checkout:end', 'Late:single', 'Untimed:single', 'Stay:middle']);
});

test('items outside the trip land before or after it; undated ones are unscheduled', () => {
  const layout = layoutPlan([
    item({ title: 'Outbound', kind: 'flights', start_date: '2026-09-02', start_time: '18:00' }),
    item({ title: 'Idea B' }),
    item({ title: 'Idea A' }),
  ], trip);
  assert.deepEqual(layout.before.map((d) => [d.date, summary(d)]), [['2026-09-02', ['Outbound:single']]]);
  assert.deepEqual(layout.unscheduled.map((i) => i.title), ['Idea B', 'Idea A']);
});

test('a trip without dates lists only the days that have something on them', () => {
  const layout = layoutPlan([
    item({ title: 'B', start_date: '2026-10-02' }),
    item({ title: 'A', start_date: '2026-10-01' }),
  ], { start_date: null, end_date: null });
  assert.deepEqual(layout.days.map((d) => [d.date, d.dayNumber]), [['2026-10-01', null], ['2026-10-02', null]]);
});

test('a trip with only a start date numbers from it and always shows that day', () => {
  const layout = layoutPlan([item({ title: 'Later', start_date: '2026-09-05' })], { start_date: '2026-09-03', end_date: null });
  assert.deepEqual(layout.days.map((d) => [d.date, d.dayNumber]), [['2026-09-03', 1], ['2026-09-05', 3]]);
});

test('runaway dates cannot draw thousands of days', () => {
  const long = item({ kind: 'stays', title: 'Year', start_date: '2026-01-01', end_date: '2027-06-01' });
  const layout = layoutPlan([long], { start_date: '2026-01-01', end_date: '2030-01-01' });
  const count = [...layout.before, ...layout.days, ...layout.after].length;
  assert.ok(count <= 3, `drew ${count} days`);
});

test('next up is the first timed entry still to come today', () => {
  const day = '2026-09-05';
  const { days } = layoutPlan([
    item({ id: 'breakfast', title: 'Breakfast', start_date: day, start_time: '08:00' }),
    item({ id: 'museum', title: 'Museum', start_date: day, start_time: '14:00' }),
    item({ id: 'whenever', title: 'Whenever', start_date: day }),
  ], trip);
  assert.equal(nextEntryId(days[2], '12:30'), 'museum:single');
  assert.equal(nextEntryId(days[2], '14:00:30'), 'museum:single');
  assert.equal(nextEntryId(days[2], '21:00'), null);
});

const draft = (fields) => ({
  kind: 'activities', title: 'Tour', startDate: '', startTime: '', endDate: '', endTime: '',
  location: '', confirmation: '', note: '', details: {}, ...fields,
});

test('validation mirrors the database rules', () => {
  assert.deepEqual(validatePlanDraft(draft({})), {});
  assert.equal(validatePlanDraft(draft({ title: '  ' })).title, 'Give it a name.');
  assert.equal(validatePlanDraft(draft({ kind: 'stays', title: '' })).title, 'Where are you staying?');
  assert.ok(validatePlanDraft(draft({ startTime: '10:00' })).startTime);
  assert.ok(validatePlanDraft(draft({ endDate: '2026-09-04' })).endDate);
  assert.ok(validatePlanDraft(draft({ startDate: '2026-09-05', endDate: '2026-09-04' })).endDate);
  assert.match(validatePlanDraft(draft({ kind: 'flights', startDate: '2026-09-05', startTime: '23:00', endTime: '06:00' })).endTime, /next day/);
  assert.deepEqual(validatePlanDraft(draft({ kind: 'flights', startDate: '2026-09-05', startTime: '23:00', endDate: '2026-09-06', endTime: '06:00' })), {});
});

test('saving trims, nulls blanks, keeps only the details its kind has, and folds a same-day end', () => {
  const row = draftToRow(draft({
    kind: 'flights', title: ' LIS → OPO ', startDate: '2026-09-06', startTime: '07:40', endDate: '2026-09-06', endTime: '08:35',
    confirmation: ' ABC123 ', details: { flight_number: 'TP 1944', seat: ' ', phone: '+351' },
  }));
  assert.deepEqual(row, {
    kind: 'flights', title: 'LIS → OPO', start_date: '2026-09-06', start_time: '07:40', end_date: null, end_time: '08:35',
    location: null, confirmation: 'ABC123', details: { flight_number: 'TP 1944' }, note: null,
  });
});

test('a saved item reads back into the same draft', () => {
  const saved = item({ kind: 'stays', title: 'Hotel', start_date: '2026-09-03', start_time: '15:00:00', end_date: '2026-09-06', end_time: '11:00:00', details: { phone: '+351' } });
  const back = itemToDraft(saved);
  assert.deepEqual([back.startTime, back.endTime, back.details], ['15:00', '11:00', { phone: '+351' }]);
  assert.deepEqual(draftToRow(back).details, { phone: '+351' });
});

test('date arithmetic ignores the device time zone', () => {
  assert.equal(addDays('2026-03-28', 2), '2026-03-30');
  assert.equal(addDays('2026-12-31', 1), '2027-01-01');
  assert.equal(daysBetween('2026-10-24', '2026-10-27'), 3);
});

test('quiet days fold into runs; days with something starting or ending stay whole', () => {
  const long = { start_date: '2026-09-01', end_date: '2026-09-20' };
  const stay = item({ kind: 'stays', title: 'Hotel', start_date: '2026-09-02', end_date: '2026-09-09' });
  const tour = item({ title: 'Tour', start_date: '2026-09-05' });
  const runs = foldPlanDays(layoutPlan([stay, tour], long).days, '2026-01-01');
  const shape = runs.map((run) => run.kind === 'day'
    ? run.day.dayNumber
    : `${run.days[0].dayNumber}-${run.days.at(-1).dayNumber}:${quietSummary(run.carrying)}`);
  assert.deepEqual(shape, [
    1, 2, 3, 4, 5, '6-8:Staying at Hotel', 9, '10-20:Nothing planned',
  ]);
});

test('a short trip with a two-night stay shows every day whole', () => {
  const stay = item({ kind: 'stays', title: 'Holiday Inn', start_date: '2026-12-12', end_date: '2026-12-14' });
  const { days } = layoutPlan([stay], { start_date: '2026-12-12', end_date: '2026-12-16' });
  const runs = foldPlanDays(days, '2026-12-01');
  assert.deepEqual(runs.map((run) => run.kind === 'day' ? run.day.dayNumber : 'quiet'), [1, 2, 3, 4, 5]);
  assert.deepEqual(days.slice(0, 3).map((d) => entryWhen(d.entries[0])), [
    'Check-in · 2 nights, until Dec 14', 'Night 2 of 2', 'Check-out · after 2 nights',
  ]);
});

test('today is never folded away, and folding needs consecutive dates', () => {
  const long = { start_date: '2026-09-01', end_date: '2026-09-10' };
  const runs = foldPlanDays(layoutPlan([], long).days, '2026-09-04');
  assert.deepEqual(runs.map((run) => run.kind === 'day' ? run.day.date : run.days.length), [3, '2026-09-04', 6]);

  const apart = ['2026-08-01', '2026-08-02', '2026-08-03', '2026-08-05', '2026-08-06', '2026-08-07']
    .map((date) => ({ date, dayNumber: null, entries: [] }));
  assert.deepEqual(foldPlanDays(apart, '2026-01-01').map((run) => run.days.length), [3, 3]);
});
