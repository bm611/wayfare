import { DETAIL_FIELDS, addDays, daysBetween, hhmm, monthDay, validatePlanDraft } from "./plan.ts";
import type { PlanDraft } from "./plan.ts";
import { PLAN_KINDS } from "./types.ts";
import type { PlanDetails, PlanItem, PlanKind } from "./types.ts";

/*
 * Reading a pasted booking: a confirmation email, an itinerary, someone's own
 * notes. A text model pulls the facts out (netlify/functions/read-booking.mts);
 * everything here is the deterministic half, shared by that function and the
 * review sheet, and pure so the unit tests can run it directly.
 *
 * The model's answer is never trusted as it comes. It is reduced to the same
 * PlanDraft the item form edits, with the same rules the form and the database
 * enforce, so a confused answer becomes blank fields rather than a bad row.
 */

/** The most text one request reads. A long confirmation email is a few thousand characters. */
export const MAX_BOOKING_TEXT = 20_000;
/** The most items one paste can produce. */
export const MAX_BOOKING_ITEMS = 20;

export const TRANSPORT_MODES = ["train", "bus", "car", "ferry", "taxi", "other"] as const;

/** One item as the model writes it: every field a string, "" when the text doesn't say. */
export type ExtractedItem = {
  kind: PlanKind;
  title: string;
  start_date: string;
  start_time: string;
  end_date: string;
  end_time: string;
  location: string;
  confirmation: string;
  airline: string;
  flight_number: string;
  terminal: string;
  seat: string;
  from: string;
  to: string;
  mode: string;
  phone: string;
  url: string;
  price: string;
  note: string;
};

export type ReadBooking = {
  drafts: PlanDraft[];
  /** A sentence for the person when something in the text was left out on purpose, or "". */
  remark: string;
};

function text(value: unknown, max: number) {
  if (typeof value !== "string") return "";
  return value.replace(/\s+/g, " ").trim().slice(0, max).trim();
}

/** "2026-09-03", and only a date that exists. */
function isoDate(value: unknown) {
  const raw = text(value, 10);
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(raw);
  if (!match) return "";
  const [, y, m, d] = match.map(Number);
  const date = new Date(Date.UTC(y, m - 1, d));
  return date.getUTCFullYear() === y && date.getUTCMonth() === m - 1 && date.getUTCDate() === d ? raw : "";
}

/** "7:40", "07:40" or "07:40:00" -> "07:40". */
function clockTime(value: unknown) {
  const match = /^(\d{1,2}):(\d{2})(?::\d{2})?$/.exec(text(value, 8));
  if (!match) return "";
  const [h, m] = [Number(match[1]), Number(match[2])];
  return h < 24 && m < 60 ? `${String(h).padStart(2, "0")}:${match[2]}` : "";
}

function detailValue(key: keyof PlanDetails, value: unknown) {
  if (key === "url") {
    const url = text(value, 300);
    return /^https?:\/\/\S+$/i.test(url) ? url : "";
  }
  if (key === "mode") {
    const mode = text(value, 10).toLowerCase();
    return (TRANSPORT_MODES as readonly string[]).includes(mode) ? mode : "";
  }
  return text(value, 80);
}

/**
 * One model item as a draft the form can hold, or null when there is nothing
 * worth keeping. Dates and times that contradict each other are mended the way
 * a person would read them, or dropped.
 */
export function itemToBookingDraft(raw: unknown): PlanDraft | null {
  if (!raw || typeof raw !== "object") return null;
  const item = raw as Record<string, unknown>;
  const kind: PlanKind = (PLAN_KINDS as readonly string[]).includes(item.kind as string) ? item.kind as PlanKind : "other";

  const details: Record<string, string> = {};
  for (const key of DETAIL_FIELDS[kind]) {
    const value = detailValue(key, item[key]);
    if (value) details[key] = value;
  }

  let title = text(item.title, 120);
  if (!title && kind === "flights") {
    title = details.from && details.to ? `${details.from} → ${details.to}` : [details.airline, details.flight_number].filter(Boolean).join(" ");
  }
  if (!title) return null;

  const price = text(item.price, 40);
  const note = [price ? `Price: ${price}` : "", text(item.note, 400)].filter(Boolean).join(". ").slice(0, 500);

  const draft: PlanDraft = {
    kind,
    title,
    startDate: isoDate(item.start_date),
    startTime: clockTime(item.start_time),
    endDate: isoDate(item.end_date),
    endTime: clockTime(item.end_time),
    location: kind === "flights" || kind === "transport" ? "" : text(item.location, 200),
    confirmation: text(item.confirmation, 60),
    note,
    details,
  };

  // A reservation is a moment; nothing else needs mending without a date.
  if (kind === "food") draft.endDate = draft.endTime = "";
  if (!draft.startDate) {
    draft.startTime = draft.endDate = draft.endTime = "";
    return draft;
  }
  if (draft.endDate === draft.startDate) draft.endDate = "";

  const errors = validatePlanDraft(draft);
  if (errors.endDate) {
    draft.endDate = "";
    draft.endTime = "";
  } else if (errors.endTime) {
    // Landing "before" take-off with no arrival date is an overnight journey.
    if (kind === "flights" || kind === "transport") draft.endDate = addDays(draft.startDate, 1);
    else draft.endTime = "";
  }
  return draft;
}

/** The model's whole answer, reduced to drafts. Anything malformed is left out, never thrown. */
export function normaliseBooking(raw: unknown): ReadBooking {
  const answer = raw && typeof raw === "object" ? raw as Record<string, unknown> : {};
  const items = Array.isArray(answer.items) ? answer.items : [];
  const seen = new Set<string>();
  const drafts: PlanDraft[] = [];
  for (const item of items) {
    const draft = itemToBookingDraft(item);
    if (!draft) continue;
    const key = JSON.stringify(draft);
    if (seen.has(key)) continue;
    seen.add(key);
    drafts.push(draft);
    if (drafts.length === MAX_BOOKING_ITEMS) break;
  }
  return { drafts, remark: text(answer.remark, 300) };
}

/* ------------------------------------------------------------------ review */

const same = (a: string | null | undefined, b: string | null | undefined) =>
  (a ?? "").trim().toLowerCase() === (b ?? "").trim().toLowerCase();

/**
 * Whether the plan already holds this booking, so pasting the same email twice
 * doesn't double it. A booking reference alone isn't enough: both legs of a
 * return flight share one, so the kind and the day have to match too.
 */
export function alreadyPlanned(draft: PlanDraft, items: PlanItem[]) {
  return items.some((item) => {
    if (item.kind !== draft.kind || (item.start_date ?? "") !== draft.startDate) return false;
    if (draft.confirmation && item.confirmation) {
      if (!same(draft.confirmation, item.confirmation)) return false;
      const flight = draft.details.flight_number;
      return !flight || !item.details.flight_number || same(flight.replace(/\s/g, ""), item.details.flight_number.replace(/\s/g, ""));
    }
    return same(draft.title, item.title) && (item.start_time ? hhmm(item.start_time) : "") === draft.startTime;
  });
}

const NOUNS: Record<PlanKind, [string, string]> = {
  flights: ["flight", "flights"],
  stays: ["stay", "stays"],
  activities: ["activity", "activities"],
  transport: ["journey", "journeys"],
  food: ["reservation", "reservations"],
  other: ["booking", "bookings"],
};

/** "2 flights and 1 stay". */
export function bookingSummary(drafts: Pick<PlanDraft, "kind">[]) {
  const parts = PLAN_KINDS.flatMap((kind) => {
    const count = drafts.filter((draft) => draft.kind === kind).length;
    return count ? [`${count} ${NOUNS[kind][count === 1 ? 0 : 1]}`] : [];
  });
  if (parts.length <= 1) return parts[0] ?? "nothing";
  return `${parts.slice(0, -1).join(", ")} and ${parts.at(-1)}`;
}

/**
 * When a draft happens, in one line: "Sep 3 · 07:40 → 10:15",
 * "Sep 3 · 22:10 → Sep 4 · 06:05", "Sep 3 – Sep 6 · 3 nights".
 */
export function draftWhen(draft: PlanDraft) {
  if (!draft.startDate) return "No date yet";
  const start = [monthDay(draft.startDate), draft.startTime].filter(Boolean).join(" · ");
  if (draft.kind === "stays" && draft.endDate) {
    const nights = daysBetween(draft.startDate, draft.endDate);
    return `${monthDay(draft.startDate)} – ${monthDay(draft.endDate)} · ${nights} ${nights === 1 ? "night" : "nights"}`;
  }
  if (draft.endDate) {
    return `${start} → ${[monthDay(draft.endDate), draft.endTime].filter(Boolean).join(" · ")}`;
  }
  return draft.endTime ? `${start} → ${draft.endTime}` : start;
}

/** What else identifies it at a glance: the route, or where it is. */
export function draftWhere(draft: PlanDraft) {
  const { from, to, flight_number: flight } = draft.details;
  const route = from && to ? `${from} → ${to}` : "";
  return [route && route !== draft.title ? route : "", flight, draft.location].filter(Boolean).join(" · ");
}
