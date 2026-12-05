import { useEffect, useMemo, useRef } from "react";
import { motion } from "motion/react";
import { ClipboardText, MapTrifold, Plus } from "@phosphor-icons/react";
import { Button } from "./Button";
import { IconButton } from "./Brand";
import { EmptyState, ErrorNote, ExpenseRowSkeleton } from "./States";
import { CATEGORIES } from "../lib/categories";
import { cx } from "../lib/cx";
import { parseDay, todayISO } from "../lib/format";
import { entryWhen, foldPlanDays, layoutPlan, nextEntryId, quietSummary } from "../lib/plan";
import type { PlanDay, PlanEntry } from "../lib/plan";
import type { PlanItem, Trip } from "../lib/types";

/** "Sat, Sep 5" */
function longDay(iso: string) {
  return parseDay(iso).toLocaleDateString("en-US", { weekday: "short", month: "short", day: "numeric" });
}

/** "Sep 7 – 12", or "Sep 28 – Oct 3" across a month. */
function dayRange(from: string, to: string) {
  const a = parseDay(from);
  const b = parseDay(to);
  const month = (d: Date) => d.toLocaleDateString("en-US", { month: "short" });
  return `${month(a)} ${a.getDate()} – ${month(a) === month(b) && a.getFullYear() === b.getFullYear() ? "" : `${month(b)} `}${b.getDate()}`;
}

function nowHHMM() {
  const now = new Date();
  return `${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`;
}

export function PlanView({
  trip,
  items,
  loading,
  error,
  onRetry,
  onAdd,
  onImport,
  onSelect,
}: {
  trip: Trip;
  items: PlanItem[];
  loading: boolean;
  error: string | null;
  onRetry: () => void;
  /** Add an item starting on this day, or undated when null. */
  onAdd: (date: string | null) => void;
  /** Read flights, stays and plans out of a pasted booking. */
  onImport: () => void;
  onSelect: (item: PlanItem) => void;
}) {
  const layout = useMemo(() => layoutPlan(items, trip), [items, trip]);
  const today = todayISO();
  const todayInTrip = layout.days.find((day) => day.date === today && day.dayNumber !== null);
  const next = todayInTrip ? nextEntryId(todayInTrip, nowHHMM()) : null;

  // During the trip, open on today rather than day 1. Once per trip, after the
  // plan has loaded, so a later edit never yanks the page back.
  const scrolled = useRef<string | null>(null);
  useEffect(() => {
    if (loading || scrolled.current === trip.id) return;
    scrolled.current = trip.id;
    if (todayInTrip && todayInTrip.dayNumber !== 1) {
      document.getElementById(`plan-${today}`)?.scrollIntoView({ block: "start" });
    }
  }, [loading, trip.id, today, todayInTrip]);

  if (loading) {
    return (
      <div className="flex flex-col gap-2" role="status" aria-label="Loading plan">
        <ExpenseRowSkeleton />
        <ExpenseRowSkeleton />
        <ExpenseRowSkeleton />
      </div>
    );
  }

  // Quiet stretches of a long trip fold into one line each, so only the days
  // with something happening take up room.
  const renderDays = (days: PlanDay[]) => foldPlanDays(days, today).map((run) =>
    run.kind === "day" ? (
      <DaySection key={run.day.date} day={run.day} isToday={run.day.date === today}
        next={run.day.date === today ? next : null} onAdd={onAdd} onSelect={onSelect} />
    ) : (
      <QuietRun key={`quiet-${run.days[0].date}`} days={run.days} summary={quietSummary(run.carrying)} onAdd={onAdd} />
    ));

  return (
    <div className="flex flex-col gap-7">
      {error && <ErrorNote message={error} onRetry={onRetry} />}

      {items.length === 0 && !error && (
        <EmptyState
          icon={<MapTrifold size={28} weight="light" />}
          title="Nothing planned yet"
          body="Add flights, stays and things to do, and they fall into place day by day. Or paste a confirmation email and Wayfare picks out the details."
          action={
            <Button variant="quiet" size="sm" onClick={onImport}>
              <ClipboardText size={16} weight="bold" />
              Paste a booking
            </Button>
          }
        />
      )}

      {layout.before.length > 0 && (
        <Group title="Before the trip">{renderDays(layout.before)}</Group>
      )}

      {layout.days.length > 0 && <div className="flex flex-col gap-6">{renderDays(layout.days)}</div>}

      {layout.after.length > 0 && (
        <Group title="After the trip">{renderDays(layout.after)}</Group>
      )}

      {(layout.unscheduled.length > 0 || items.length > 0) && (
        <Group
          title="Not scheduled yet"
          action={
            <IconButton label="Add an idea for later" onClick={() => onAdd(null)}>
              <Plus size={18} />
            </IconButton>
          }
        >
          {layout.unscheduled.length === 0 ? (
            <p className="type-body text-mute">Ideas without a date wait here.</p>
          ) : (
            <ul className="flex flex-col">
              {layout.unscheduled.map((item) => (
                <EntryRow key={item.id} entry={{ item, role: "single", index: 1, span: 1 }} onSelect={onSelect} />
              ))}
            </ul>
          )}
        </Group>
      )}
    </div>
  );
}

function Group({ title, action, children }: { title: string; action?: React.ReactNode; children: React.ReactNode }) {
  return (
    <section className="flex flex-col gap-3">
      <div className="flex min-h-11 items-center gap-2">
        <h2 className="flex-1 type-headline text-ink">{title}</h2>
        {action}
      </div>
      <div className="flex flex-col gap-6">{children}</div>
    </section>
  );
}

function DaySection({
  day,
  isToday,
  next,
  onAdd,
  onSelect,
}: {
  day: PlanDay;
  isToday: boolean;
  next: string | null;
  onAdd: (date: string) => void;
  onSelect: (item: PlanItem) => void;
}) {
  const label = longDay(day.date);
  return (
    <section id={`plan-${day.date}`} aria-label={day.dayNumber ? `Day ${day.dayNumber}, ${label}` : label} className="flex scroll-mt-6 flex-col gap-1">
      <div className="flex items-center gap-2">
        <h3 className="flex flex-1 flex-wrap items-baseline gap-x-2 type-title text-ink">
          {day.dayNumber !== null && <span>Day {day.dayNumber}</span>}
          <span className={cx(day.dayNumber !== null && "type-body text-ash")}>{label}</span>
          {isToday && (
            <span className="rounded-chip bg-accent-wash px-1.5 py-0.5 type-label-sm text-accent-ink">Today</span>
          )}
        </h3>
        <IconButton label={`Add to ${label}`} onClick={() => onAdd(day.date)}>
          <Plus size={18} />
        </IconButton>
      </div>
      {day.entries.length === 0 ? (
        <p className="pb-1 type-body text-mute">Nothing planned</p>
      ) : (
        <ul className="flex flex-col">
          {day.entries.map((entry) => {
            const key = `${entry.item.id}:${entry.role}`;
            return <EntryRow key={key} entry={entry} isNext={key === next} onSelect={onSelect} />;
          })}
        </ul>
      )}
    </section>
  );
}

/**
 * A stretch of days with nothing new on them, as one quiet line: "Days 4–9 ·
 * Sep 7 – 12" over "Staying at Hotel Avenida". Tapping it adds to its first day.
 */
function QuietRun({ days, summary, onAdd }: { days: PlanDay[]; summary: string; onAdd: (date: string) => void }) {
  const first = days[0];
  const last = days[days.length - 1];
  const single = days.length === 1;
  const numbers = first.dayNumber === null || last.dayNumber === null
    ? null
    : single ? `Day ${first.dayNumber}` : `Days ${first.dayNumber}–${last.dayNumber}`;
  const dates = single ? longDay(first.date) : dayRange(first.date, last.date);
  return (
    <button
      type="button"
      onClick={() => onAdd(first.date)}
      aria-label={`${[numbers, dates, summary].filter(Boolean).join(", ")}. Add to ${longDay(first.date)}`}
      className="press flex w-full items-center gap-3 rounded-card border border-dashed border-hairline px-4 py-3 text-left"
    >
      <span className="min-w-0 flex-1">
        <span className="block truncate type-body-lg text-ink">
          {numbers && <span className="type-title">{numbers}</span>}
          {numbers && <span className="text-ash"> · </span>}
          <span className={cx(numbers && "text-ash")}>{dates}</span>
        </span>
        <span className="block truncate type-body text-mute">{summary}</span>
      </span>
      <Plus size={18} className="shrink-0 text-ash" aria-hidden />
    </button>
  );
}

function EntryRow({ entry, isNext = false, onSelect }: { entry: PlanEntry; isNext?: boolean; onSelect: (item: PlanItem) => void }) {
  const { item, role } = entry;
  const meta = CATEGORIES[item.kind] ?? CATEGORIES.other;
  const Icon = meta.icon;
  const route = item.details.from && item.details.to ? `${item.details.from} → ${item.details.to}` : null;
  // A night in the middle of a stay is the backdrop to the day: quieter, and
  // without the address it already showed at check-in.
  const backdrop = role === "middle";
  const detail = [entryWhen(entry), backdrop ? null : route ?? item.location?.trim()]
    .filter(Boolean)
    .join(" · ");

  return (
    <motion.li layout initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }}
      transition={{ type: "spring", stiffness: 220, damping: 26 }}>
      <button
        type="button"
        onClick={() => onSelect(item)}
        className="press flex w-full items-center gap-3 py-1.5 text-left"
      >
        <span
          className={cx(
            "grid size-10 shrink-0 place-items-center rounded-full",
            isNext ? "bg-accent text-on-accent" : "bg-cloud text-ink",
          )}
          aria-hidden
        >
          <Icon size={18} />
        </span>
        <span className="min-w-0 flex-1">
          <span className={cx("block truncate", backdrop ? "type-body-lg text-ash" : "type-title text-ink")}>
            {item.title}
          </span>
          {detail && <span className="tabular block truncate type-body text-ash">{detail}</span>}
        </span>
        {isNext && <span className="shrink-0 type-label-sm text-accent-ink">Next</span>}
      </button>
    </motion.li>
  );
}
