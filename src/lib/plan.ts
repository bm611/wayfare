import type { PlanDetails, PlanItem, PlanKind } from "./types";

/*
 * Lays a trip's plan out day by day. Pure and dependency-free so the unit tests
 * can run it directly, and so the native clients can port it line for line.
 *
 * Every date here is a "YYYY-MM-DD" string and every time an "HH:MM[:SS]"
 * string: local wall-clock values, never converted through a Date in the
 * device's zone, so nothing shifts when the phone changes time zone.
 */

/** How an item appears on one particular day. */
export type PlanRole =
  /** Starts and ends on this day. */
  | "single"
  /** The first day of something longer: a check-in, a departure. */
  | "start"
  /** A day in between: a night of a stay, a day of a multi-day tour. */
  | "middle"
  /** The last day: a check-out, an arrival. */
  | "end";

export type PlanEntry = {
  item: PlanItem;
  role: PlanRole;
  /** Which day of the item this is, from 1, and how many days it covers. */
  index: number;
  span: number;
};

export type PlanDay = {
  date: string;
  /** "Day 3" within the trip's dates; null outside them or on an undated trip. */
  dayNumber: number | null;
  entries: PlanEntry[];
};

export type PlanLayout = {
  /** Days before the trip starts that have something on them, oldest first. */
  before: PlanDay[];
  /** Every day of the trip, empty or not; or, for a trip without both dates, each day with something on it. */
  days: PlanDay[];
  /** Days after the trip ends that have something on them. */
  after: PlanDay[];
  /** Items without a date yet, oldest first. */
  unscheduled: PlanItem[];
};

/** A long item can't make a runaway loop: past this, its middle days are not drawn. */
const MAX_SPAN_DAYS = 120;
/** Nor can a trip with mistyped dates draw thousands of empty days. */
const MAX_TRIP_DAYS = 366;

export function layoutPlan(
  items: PlanItem[],
  trip: { start_date: string | null; end_date: string | null },
): PlanLayout {
  const byDate = new Map<string, PlanEntry[]>();
  const unscheduled: PlanItem[] = [];

  for (const item of items) {
    if (!item.start_date) {
      unscheduled.push(item);
      continue;
    }
    const last = item.end_date && item.end_date > item.start_date ? item.end_date : item.start_date;
    const span = daysBetween(item.start_date, last) + 1;
    const place = (date: string, role: PlanRole, index: number) => {
      const list = byDate.get(date) ?? [];
      list.push({ item, role, index, span });
      byDate.set(date, list);
    };
    if (span === 1) {
      place(item.start_date, "single", 1);
      continue;
    }
    place(item.start_date, "start", 1);
    if (span <= MAX_SPAN_DAYS) {
      for (let i = 2; i < span; i++) place(addDays(item.start_date, i - 1), "middle", i);
    }
    place(last, "end", span);
  }

  for (const list of byDate.values()) list.sort(compareEntries);
  unscheduled.sort((a, b) => a.created_at.localeCompare(b.created_at));

  const dated = [...byDate.keys()].sort();
  const day = (date: string, dayNumber: number | null): PlanDay => ({
    date,
    dayNumber,
    entries: byDate.get(date) ?? [],
  });

  const { start_date: start, end_date: end } = trip;
  if (start && end && end >= start && daysBetween(start, end) < MAX_TRIP_DAYS) {
    const total = daysBetween(start, end) + 1;
    return {
      before: dated.filter((date) => date < start).map((date) => day(date, null)),
      days: Array.from({ length: total }, (_, i) => day(addDays(start, i), i + 1)),
      after: dated.filter((date) => date > end).map((date) => day(date, null)),
      unscheduled,
    };
  }

  // Only a start date: number the days from it, and show it even when empty so
  // there is somewhere to add the first item.
  if (start && !end) {
    const dates = [...new Set([start, ...dated.filter((date) => date >= start)])].sort();
    return {
      before: dated.filter((date) => date < start).map((date) => day(date, null)),
      days: dates.map((date) => day(date, daysBetween(start, date) + 1)),
      after: [],
      unscheduled,
    };
  }

  return { before: [], days: dated.map((date) => day(date, null)), after: [], unscheduled };
}

/**
 * Within a day: things at a set time in time order, then things with no time,
 * then the stays and tours carrying on from yesterday, which are the backdrop
 * to the day rather than events in it.
 */
function compareEntries(a: PlanEntry, b: PlanEntry) {
  const rank = (entry: PlanEntry) => (entry.role === "middle" ? 2 : entryTime(entry) ? 0 : 1);
  return (
    rank(a) - rank(b) ||
    (entryTime(a) ?? "").localeCompare(entryTime(b) ?? "") ||
    a.item.created_at.localeCompare(b.item.created_at) ||
    a.item.id.localeCompare(b.item.id)
  );
}

/** The clock time this entry happens at on its day, if it has one. */
export function entryTime(entry: PlanEntry): string | null {
  const { item, role } = entry;
  if (role === "end") return item.end_time ? hhmm(item.end_time) : null;
  if (role === "middle") return null;
  return item.start_time ? hhmm(item.start_time) : null;
}

/** "07:40:00" -> "07:40". */
export function hhmm(time: string) {
  return time.slice(0, 5);
}

const WORDS: Record<PlanKind, { start: string; end: string; middle: (i: number, span: number) => string }> = {
  stays: { start: "Check-in", end: "Check-out", middle: (i, span) => `Night ${i} of ${span - 1}` },
  flights: { start: "Departs", end: "Arrives", middle: () => "In transit" },
  transport: { start: "Departs", end: "Arrives", middle: () => "In transit" },
  activities: { start: "Starts", end: "Ends", middle: (i, span) => `Day ${i} of ${span}` },
  food: { start: "Starts", end: "Ends", middle: (i, span) => `Day ${i} of ${span}` },
  other: { start: "Starts", end: "Ends", middle: (i, span) => `Day ${i} of ${span}` },
};

/**
 * The short line that says where in the item this day falls:
 * "07:40 – 08:35", "Check-in · 15:00", "Night 2 of 3", "Arrives 06:05".
 */
export function entryWhen(entry: PlanEntry): string {
  const { item, role, index, span } = entry;
  const words = WORDS[item.kind] ?? WORDS.other;
  const start = item.start_time ? hhmm(item.start_time) : null;
  const end = item.end_time ? hhmm(item.end_time) : null;
  switch (role) {
    case "single":
      if (item.kind === "stays") return start ? `Check-in · ${start}` : "";
      if (start && end && end !== start) return `${start} – ${end}`;
      return start ?? (end ? `Until ${end}` : "");
    case "start":
      if (item.kind === "stays") {
        const nights = span - 1;
        return [words.start, start, `${nights} ${nights === 1 ? "night" : "nights"}`].filter(Boolean).join(" · ");
      }
      return start ? `${words.start} ${start}` : words.start;
    case "end":
      if (item.kind === "stays") return end ? `${words.end} · ${end}` : words.end;
      return end ? `${words.end} ${end}` : words.end;
    case "middle":
      return words.middle(index, span);
  }
}

/**
 * On today's page during the trip: the first thing still to come. Untimed
 * entries never count as "next"; there is no telling when they happen.
 */
export function nextEntryId(day: PlanDay, now: string): string | null {
  const current = hhmm(now);
  for (const entry of day.entries) {
    const time = entryTime(entry);
    if (time && time >= current) return `${entry.item.id}:${entry.role}`;
  }
  return null;
}

/* ------------------------------------------------------------------ costs */

export type PlanCosts = {
  /** What the items already logged as expenses cost, at their expenses' amounts. */
  paid: number;
  /** The estimates of the items not paid yet: what is still to come. */
  unpaid: number;
  /** Items with any cost to show: paid, or estimated. */
  costed: number;
};

/**
 * What the plan costs. A paid item counts at what was actually paid, not its
 * estimate. An item whose expense is not in the list (deleted elsewhere, not
 * loaded yet) counts as unpaid, so nothing is ever counted twice or lost.
 */
export function planCosts(items: PlanItem[], expenseAmounts: ReadonlyMap<string, number>): PlanCosts {
  let paid = 0;
  let unpaid = 0;
  let costed = 0;
  for (const item of items) {
    const amount = item.expense_id ? expenseAmounts.get(item.expense_id) : undefined;
    if (amount !== undefined) {
      paid += amount;
      costed++;
    } else if (item.estimated_cost !== null) {
      unpaid += item.estimated_cost;
      costed++;
    }
  }
  return { paid: round(paid), unpaid: round(unpaid), costed };
}

/**
 * The date to log a plan item's expense on: the day it happens, unless that is
 * still to come, in which case today, the day it is being paid for. A hotel
 * booked a month ahead is money spent now.
 */
export function expenseDateFor(item: Pick<PlanItem, "start_date">, today: string) {
  return item.start_date && item.start_date < today ? item.start_date : today;
}

function round(value: number) {
  return Math.round(value * 100) / 100;
}

/* ------------------------------------------------------------------ form */

/** What the item form edits: every field as the string an input holds. */
export type PlanDraft = {
  kind: PlanKind;
  title: string;
  startDate: string;
  startTime: string;
  endDate: string;
  endTime: string;
  location: string;
  confirmation: string;
  note: string;
  /** In the trip's currency. Blank for "no idea yet". */
  estimatedCost: string;
  details: Record<string, string>;
};

/** Which `details` fields each kind's form offers. Anything else is dropped on save. */
export const DETAIL_FIELDS: Record<PlanKind, (keyof PlanDetails)[]> = {
  flights: ["airline", "flight_number", "from", "to", "terminal", "seat"],
  stays: ["phone", "url"],
  activities: ["url"],
  transport: ["mode", "from", "to"],
  food: ["phone", "url"],
  other: ["url"],
};

export type PlanErrors = Partial<Record<"title" | "startTime" | "endDate" | "endTime" | "estimatedCost", string>>;

/** The same rules the database enforces, worded for a person. */
export function validatePlanDraft(draft: PlanDraft): PlanErrors {
  const errors: PlanErrors = {};
  const title = draft.title.trim();
  if (!title) errors.title = draft.kind === "stays" ? "Where are you staying?" : "Give it a name.";
  else if (title.length > 120) errors.title = "Keep it under 120 characters.";
  const cost = draft.estimatedCost.trim();
  if (cost && (!Number.isFinite(Number(cost)) || Number(cost) < 0)) errors.estimatedCost = "Enter an amount, or leave it blank.";
  else if (cost && Number(cost) >= 10_000_000_000) errors.estimatedCost = "That's more than a trip can cost.";
  if (!draft.startDate) {
    if (draft.startTime) errors.startTime = "Pick a date for this time.";
    if (draft.endDate) errors.endDate = "Pick a start date first.";
    else if (draft.endTime) errors.endTime = "Pick a date for this time.";
    return errors;
  }
  if (draft.endDate && draft.endDate < draft.startDate) {
    errors.endDate = draft.kind === "stays" ? "Check-out can't be before check-in." : "This can't be before the start.";
  } else if (
    draft.startTime && draft.endTime && (!draft.endDate || draft.endDate === draft.startDate) &&
    draft.endTime < draft.startTime
  ) {
    errors.endTime = draft.kind === "flights" || draft.kind === "transport"
      ? "Arriving the next day? Set the arrival date."
      : "This can't be before the start time.";
  }
  return errors;
}

/** The draft as the row to save. Blank strings become nulls; foreign detail fields go. */
export function draftToRow(draft: PlanDraft) {
  const details: PlanDetails = {};
  for (const key of DETAIL_FIELDS[draft.kind]) {
    const value = draft.details[key]?.trim();
    if (value) (details as Record<string, string>)[key] = value;
  }
  const startDate = draft.startDate || null;
  // An end on the start day is stored as no end date: the item ends the day it starts.
  const endDate = startDate && draft.endDate && draft.endDate !== startDate ? draft.endDate : null;
  const cost = draft.estimatedCost.trim();
  return {
    kind: draft.kind,
    estimated_cost: cost ? round(Number(cost)) : null,
    title: draft.title.trim(),
    start_date: startDate,
    start_time: startDate && draft.startTime ? draft.startTime : null,
    end_date: endDate,
    end_time: startDate && draft.endTime ? draft.endTime : null,
    location: draft.location.trim() || null,
    confirmation: draft.confirmation.trim() || null,
    details,
    note: draft.note.trim() || null,
  };
}

export function itemToDraft(item: PlanItem): PlanDraft {
  const details: Record<string, string> = {};
  for (const [key, value] of Object.entries(item.details ?? {})) {
    if (typeof value === "string") details[key] = value;
  }
  return {
    kind: item.kind,
    title: item.title,
    startDate: item.start_date ?? "",
    startTime: item.start_time ? hhmm(item.start_time) : "",
    endDate: item.end_date ?? "",
    endTime: item.end_time ? hhmm(item.end_time) : "",
    location: item.location ?? "",
    confirmation: item.confirmation ?? "",
    note: item.note ?? "",
    estimatedCost: item.estimated_cost === null ? "" : String(item.estimated_cost),
    details,
  };
}

/* ------------------------------------------------------------------ dates */

function toUTC(iso: string) {
  const [y, m, d] = iso.split("-").map(Number);
  return Date.UTC(y, (m ?? 1) - 1, d ?? 1);
}

export function addDays(iso: string, days: number) {
  return new Date(toUTC(iso) + days * 86_400_000).toISOString().slice(0, 10);
}

export function daysBetween(from: string, to: string) {
  return Math.round((toUTC(to) - toUTC(from)) / 86_400_000);
}
