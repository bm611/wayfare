import { useEffect, useMemo, useRef } from "react";
import { motion } from "motion/react";
import { CheckCircle, MapTrifold, Plus } from "@phosphor-icons/react";
import { IconButton } from "./Brand";
import { BudgetMeter } from "./BudgetMeter";
import { EmptyState, ErrorNote, ExpenseRowSkeleton } from "./States";
import { CATEGORIES } from "../lib/categories";
import { cx } from "../lib/cx";
import { money, parseDay, symbolFor, todayISO } from "../lib/format";
import { entryWhen, layoutPlan, nextEntryId, planCosts } from "../lib/plan";
import type { PlanDay, PlanEntry } from "../lib/plan";
import type { Expense, PlanItem, Trip } from "../lib/types";

/** "Sat, Sep 5" */
function longDay(iso: string) {
  return parseDay(iso).toLocaleDateString("en-US", { weekday: "short", month: "short", day: "numeric" });
}

function nowHHMM() {
  const now = new Date();
  return `${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`;
}

export function PlanView({
  trip,
  items,
  expenses,
  loading,
  error,
  onRetry,
  onAdd,
  onSelect,
}: {
  trip: Trip;
  items: PlanItem[];
  /** The trip's ledger: what paid items really cost, and what is spent so far. */
  expenses: Expense[];
  loading: boolean;
  error: string | null;
  onRetry: () => void;
  /** Add an item starting on this day, or undated when null. */
  onAdd: (date: string | null) => void;
  onSelect: (item: PlanItem) => void;
}) {
  const layout = useMemo(() => layoutPlan(items, trip), [items, trip]);
  const amounts = useMemo(() => new Map(expenses.map((e) => [e.id, e.amount])), [expenses]);
  const costs = useMemo(() => planCosts(items, amounts), [items, amounts]);
  const spent = useMemo(() => expenses.reduce((sum, e) => sum + e.amount, 0), [expenses]);
  const cash = (value: number) => `${symbolFor(trip.currency)}${money(value)}`;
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

  const renderDays = (days: PlanDay[]) => days.map((day) => (
    <DaySection key={day.date} day={day} isToday={day.date === today} next={day.date === today ? next : null}
      amounts={amounts} cash={cash} onAdd={onAdd} onSelect={onSelect} />
  ));

  return (
    <div className="flex flex-col gap-7">
      {error && <ErrorNote message={error} onRetry={onRetry} />}

      {costs.costed > 0 && <CostPanel spent={spent} unpaid={costs.unpaid} budget={trip.budget} cash={cash} />}

      {items.length === 0 && !error && (
        <EmptyState
          icon={<MapTrifold size={28} weight="light" />}
          title="Nothing planned yet"
          body="Add flights, stays and things to do, and they fall into place day by day."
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
                <EntryRow key={item.id} entry={{ item, role: "single", index: 1, span: 1 }} amounts={amounts} cash={cash} onSelect={onSelect} />
              ))}
            </ul>
          )}
        </Group>
      )}
    </div>
  );
}

/**
 * Where the trip is heading: what has been spent, plus every estimate in the
 * plan not paid yet. Paid plan items are already in the spending, at what they
 * really cost, so nothing is counted twice.
 */
function CostPanel({ spent, unpaid, budget, cash }: {
  spent: number;
  unpaid: number;
  budget: number;
  cash: (value: number) => string;
}) {
  const projected = Math.round((spent + unpaid) * 100) / 100;
  const hasBudget = budget > 0;
  const over = hasBudget && projected > budget;
  return (
    <section aria-label="Plan costs" className="flex flex-col gap-3 rounded-card bg-cloud p-5">
      <p className="type-body text-ash">{over ? "On course to go over budget" : "On course to cost"}</p>
      <p className={cx("tabular type-display", over ? "text-error" : "text-ink")}>{cash(projected)}</p>
      <p className="tabular type-body text-ash">
        {cash(spent)} spent · {cash(unpaid)} still to pay
      </p>
      {hasBudget && (
        <>
          <BudgetMeter spent={projected} budget={budget} track="hairline" label="Budget projected" />
          <p className="tabular type-body text-ash">
            {over
              ? `${cash(projected - budget)} over the ${cash(budget)} budget`
              : `${cash(budget - projected)} left in the ${cash(budget)} budget`}
          </p>
        </>
      )}
    </section>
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
  amounts,
  cash,
  onAdd,
  onSelect,
}: {
  day: PlanDay;
  isToday: boolean;
  next: string | null;
  amounts: ReadonlyMap<string, number>;
  cash: (value: number) => string;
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
            return <EntryRow key={key} entry={entry} isNext={key === next} amounts={amounts} cash={cash} onSelect={onSelect} />;
          })}
        </ul>
      )}
    </section>
  );
}

function EntryRow({ entry, isNext = false, amounts, cash, onSelect }: {
  entry: PlanEntry;
  isNext?: boolean;
  amounts: ReadonlyMap<string, number>;
  cash: (value: number) => string;
  onSelect: (item: PlanItem) => void;
}) {
  const { item, role } = entry;
  // The cost shows once, where the item begins, not on every night of a stay.
  const paid = item.expense_id ? amounts.get(item.expense_id) : undefined;
  const showCost = role === "single" || role === "start";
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
        {(isNext || (showCost && (paid !== undefined || item.estimated_cost !== null))) && (
          <span className="flex shrink-0 flex-col items-end gap-0.5">
            {showCost && paid !== undefined ? (
              <span className="tabular inline-flex items-center gap-1 type-label text-ink">
                <CheckCircle size={14} weight="fill" className="text-accent-ink" aria-hidden />
                <span className="sr-only">Paid </span>
                {cash(paid)}
              </span>
            ) : showCost && item.estimated_cost !== null ? (
              <span className="tabular type-body text-ash">
                <span className="sr-only">Estimated </span>
                <span aria-hidden>est. </span>
                {cash(item.estimated_cost)}
              </span>
            ) : null}
            {isNext && <span className="type-label-sm text-accent-ink">Next</span>}
          </span>
        )}
      </button>
    </motion.li>
  );
}
