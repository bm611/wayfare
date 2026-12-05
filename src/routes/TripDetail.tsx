import { useMemo, useState } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { AnimatePresence, motion } from "motion/react";
import {
  ArrowLeft,
  CalendarBlank,
  DotsThree,
  FunnelSimple,
  MagnifyingGlass,
  MapPin,
  MapTrifold,
  PencilSimple,
  Plus,
  Trash,
  Wallet,
} from "@phosphor-icons/react";
import { BudgetMeter } from "../components/BudgetMeter";
import { CategorySplit } from "../components/CategorySplit";
import { ExpenseRow } from "../components/ExpenseRow";
import { ExpenseSheet } from "../components/ExpenseSheet";
import type { ExpensePrefill } from "../components/ExpenseSheet";
import { Sheet } from "../components/Sheet";
import { Button } from "../components/Button";
import { IconButton } from "../components/Brand";
import { Menu } from "../components/Menu";
import { TripSheet } from "../components/TripSheet";
import { PlanView } from "../components/PlanView";
import { PlanItemSheet } from "../components/PlanItemSheet";
import { CATEGORY_LIST } from "../lib/categories";
import { expenseDateFor } from "../lib/plan";
import { EmptyState, ErrorNote, ExpenseRowSkeleton } from "../components/States";
import { useExpenses } from "../hooks/useExpenses";
import { usePlanItems } from "../hooks/usePlanItems";
import { useTrip } from "../hooks/useTrips";
import { dateRange, money, phaseLabel, shortDate, symbolFor, todayISO, tripPhase } from "../lib/format";
import { cx } from "../lib/cx";
import type { Expense, PlanItem, Trip } from "../lib/types";

type View = "plan" | "budget";

/** Where a new plan item starts: today during the trip, else its first day, else undated. */
function defaultPlanDate(trip: Trip) {
  const phase = tripPhase(trip);
  if (phase.kind === "active") return todayISO();
  if (phase.kind === "upcoming") return trip.start_date;
  return null;
}


export function TripDetail() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const { trip, loading: tripLoading, error: tripError, updateTrip, removeTrip } = useTrip(id);
  const {
    expenses,
    loading: expensesLoading,
    error: expensesError,
    reload,
    addExpense,
    updateExpense,
    deleteExpense,
  } = useExpenses(id);

  const [sheetOpen, setSheetOpen] = useState(false);
  const [editing, setEditing] = useState<Expense | null>(null);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [tripSheetOpen, setTripSheetOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [search, setSearch] = useState("");
  const [categoryFilter, setCategoryFilter] = useState("");
  const [searchOpen, setSearchOpen] = useState(false);
  const [filtersOpen, setFiltersOpen] = useState(false);

  const {
    items: planItems,
    loading: planLoading,
    error: planError,
    reload: reloadPlan,
    addItem: addPlanItem,
    updateItem: updatePlanItem,
    deleteItem: deletePlanItem,
    forgetExpense,
  } = usePlanItems(id);
  // Expenses that paid for something on the plan, to mark them in the ledger.
  const planExpenseIds = useMemo(
    () => new Set(planItems.flatMap((item) => (item.expense_id ? [item.expense_id] : []))),
    [planItems],
  );
  // A new expense started from a plan item: what to fill in, and which item it pays for.
  const [expensePrefill, setExpensePrefill] = useState<ExpensePrefill | null>(null);
  const [payingFor, setPayingFor] = useState<string | null>(null);
  const [planSheetOpen, setPlanSheetOpen] = useState(false);
  const [editingPlan, setEditingPlan] = useState<PlanItem | null>(null);
  const [planDate, setPlanDate] = useState("");

  // The view lives in the URL so a reload, or the back button from elsewhere,
  // returns to the same one.
  const [params, setParams] = useSearchParams();
  const requestedView = params.get("view");
  const setView = (next: View) => setParams((current) => {
    const updated = new URLSearchParams(current);
    updated.set("view", next);
    return updated;
  }, { replace: true });

  function openNewPlan(date: string | null) {
    setEditingPlan(null);
    setPlanDate(date ?? "");
    setPlanSheetOpen(true);
  }

  function openEditPlan(item: PlanItem) {
    setEditingPlan(item);
    setPlanSheetOpen(true);
  }

  const spent = useMemo(() => expenses.reduce((sum, e) => sum + e.amount, 0), [expenses]);
  const filteredExpenses = useMemo(() => expenses.filter((expense) =>
    (!categoryFilter || expense.category === categoryFilter) &&
    `${expense.title} ${expense.note ?? ""}`.toLowerCase().includes(search.trim().toLowerCase()),
  ), [expenses, categoryFilter, search]);
  const days = useMemo(() => groupByDay(filteredExpenses), [filteredExpenses]);
  const hasFilters = !!(search || categoryFilter);
  // A control stays on screen while it is narrowing the ledger, and hiding it
  // clears it, so a search or filter can never keep working out of sight.
  const showSearch = searchOpen || !!search;
  const showFilters = filtersOpen || !!categoryFilter;

  if (tripError) {
    return (
      <main className="mx-auto max-w-[700px] px-6 pt-4">
        <TopBar onBack={() => navigate("/")} />
        <div className="mt-8">
          <ErrorNote message={tripError} />
          <Link to="/" className="press mt-4 inline-block type-label text-ink underline underline-offset-4">
            Back to all trips
          </Link>
        </div>
      </main>
    );
  }

  if (tripLoading || expensesLoading || !trip) {
    return (
      <main className="mx-auto max-w-[700px] px-6 pt-4">
        <TopBar onBack={() => navigate("/")} />
        <div className="mt-6 h-[180px] rounded-card bg-cloud" />
        <div className="mt-8 flex flex-col gap-2">
          <ExpenseRowSkeleton />
          <ExpenseRowSkeleton />
          <ExpenseRowSkeleton />
        </div>
      </main>
    );
  }

  const symbol = symbolFor(trip.currency);
  const phase = tripPhase(trip);
  // Before and during a trip the plan is what you need; afterwards, what it cost.
  const view: View = requestedView === "plan" || requestedView === "budget"
    ? requestedView
    : phase.kind === "past" ? "budget" : "plan";
  const remaining = trip.budget - spent;
  const hasBudget = trip.budget > 0;
  const finished = phase.kind === "past";
  const over = hasBudget && remaining < 0;
  // A finished trip has nothing left to spend, so it shows what it cost.
  const showBalance = hasBudget && !finished;
  const daysLeft = phase.kind === "active" && trip.end_date ? phase.total - phase.day + 1 : null;
  const availablePerDay = hasBudget && daysLeft ? Math.max(0, remaining) / daysLeft : null;
  const destination = trip.destination?.trim() ?? "";
  const cash = (value: number) => `${symbol}${money(value)}`;

  function openNew() {
    setEditing(null);
    setExpensePrefill(null);
    setPayingFor(null);
    setSheetOpen(true);
  }

  function openEdit(expense: Expense) {
    setEditing(expense);
    setExpensePrefill(null);
    setPayingFor(null);
    setSheetOpen(true);
  }

  /** The plan sheet hands over a saved item; the expense sheet takes it from there. */
  function logPlanExpense(item: PlanItem) {
    setPlanSheetOpen(false);
    setEditing(null);
    setExpensePrefill({
      title: item.title,
      amount: item.estimated_cost,
      category: item.kind,
      spentOn: expenseDateFor(item, todayISO()),
    });
    setPayingFor(item.id);
    setSheetOpen(true);
  }

  async function createExpense(input: Parameters<typeof addExpense>[0]) {
    const created = await addExpense(input);
    if (payingFor) {
      const itemId = payingFor;
      setPayingFor(null);
      try {
        await updatePlanItem(itemId, { expense_id: created.id });
      } catch {
        // The expense is saved either way; a fresh read shows the plan as it really is.
        void reloadPlan();
      }
    }
    return created;
  }

  async function removeExpense(expenseId: string) {
    await deleteExpense(expenseId);
    forgetExpense(expenseId);
  }

  async function confirmDelete() {
    setDeleting(true);
    try {
      await removeTrip();
      navigate("/", { replace: true });
    } catch {
      setDeleting(false);
    }
  }

  return (
    <main className="mx-auto max-w-[700px] px-6 pb-32 pt-4">
      <TopBar
        onBack={() => navigate("/")}
        onEdit={() => setTripSheetOpen(true)}
        onDelete={() => setConfirmOpen(true)}
      />

      <motion.div
        initial={{ opacity: 0, y: 14 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ type: "spring", stiffness: 130, damping: 20 }}
        className="mt-4 flex flex-col gap-6"
      >
        {/* Destination leads; a distinct trip name adds context without repeating it. */}
        <header className="flex flex-col gap-2">
          <h1 className="flex items-baseline gap-2 type-headline text-ink">
            {destination && <MapPin size={18} className="shrink-0 translate-y-0.5 text-ash" aria-hidden />}
            {destination || trip.name}
          </h1>
          {destination && destination.toLowerCase() !== trip.name.trim().toLowerCase() && (
            <p className="type-body text-ash">{trip.name}</p>
          )}
          <p className="flex flex-wrap items-center gap-x-3 gap-y-1.5 type-body text-ash">
            <span className="inline-flex items-center gap-1.5">
              <CalendarBlank size={16} aria-hidden />
              {dateRange(trip.start_date, trip.end_date)}
            </span>
            {phase.kind !== "undated" && <span className="type-label">{phaseLabel(phase)}</span>}
          </p>
        </header>

        <ViewSwitch view={view} onChange={setView} />

        {view === "plan" ? (
          <div id="trip-plan" role="tabpanel" aria-labelledby="tab-plan">
            <PlanView
              trip={trip}
              items={planItems}
              expenses={expenses}
              loading={planLoading}
              error={planError}
              onRetry={() => void reloadPlan()}
              onAdd={openNewPlan}
              onSelect={openEditPlan}
            />
          </div>
        ) : (
        <div id="trip-budget" role="tabpanel" aria-labelledby="tab-budget" className="flex flex-col gap-6">
        {/* The booking panel: the one number that matters, then how it got there. */}
        <section className="flex flex-col gap-3 rounded-card bg-cloud p-5">
          <p className="type-body text-ash">
            {showBalance ? (over ? "Over budget" : "Left to spend") : "Total spent"}
          </p>
          <p className={cx("tabular type-display", over ? "text-error" : "text-ink")}>
            {cash(showBalance ? Math.abs(remaining) : spent)}
          </p>
          {hasBudget ? (
            <>
              <p className="tabular type-body text-ash">
                {finished
                  ? `${cash(Math.abs(remaining))} ${over ? "over" : "under"} budget`
                  : `${cash(spent)} spent of ${cash(trip.budget)}`}
              </p>
              <BudgetMeter spent={spent} budget={trip.budget} track="hairline" />
            </>
          ) : (
            <button onClick={() => setTripSheetOpen(true)} className="press min-h-11 self-start type-label text-ink">
              Set a budget
            </button>
          )}
          {!over && availablePerDay !== null && daysLeft !== null && (
            <p className="tabular type-body text-ash">
              {cash(availablePerDay)} available per day · {daysLeft} {daysLeft === 1 ? "day" : "days"} left, including today
            </p>
          )}
        </section>

        {expenses.length > 0 && (
          <section className="flex flex-col gap-3">
            <h2 className="type-headline text-ink">Spending by category</h2>
            <CategorySplit
              expenses={expenses}
              currency={trip.currency}
              onSelect={(category) => {
                setCategoryFilter(category);
                setFiltersOpen(true);
                document.getElementById("ledger")?.scrollIntoView({ block: "start" });
              }}
            />
          </section>
        )}

        <section id="ledger" className="flex scroll-mt-6 flex-col gap-3">
          <div className="flex items-center gap-1">
            <h2 className="flex-1 type-headline text-ink">Expenses</h2>
            <IconButton
              label={showSearch ? "Hide search" : "Show search"}
              aria-controls="ledger-search"
              aria-expanded={showSearch}
              active={showSearch}
              onClick={() => {
                if (showSearch) {
                  setSearchOpen(false);
                  setSearch("");
                } else setSearchOpen(true);
              }}
            >
              <MagnifyingGlass size={18} />
            </IconButton>
            <IconButton
              label={showFilters ? "Hide filters" : "Show filters"}
              aria-controls="ledger-filters"
              aria-expanded={showFilters}
              active={showFilters}
              onClick={() => {
                if (showFilters) {
                  setFiltersOpen(false);
                  setCategoryFilter("");
                } else setFiltersOpen(true);
              }}
            >
              <FunnelSimple size={18} />
            </IconButton>
          </div>

          <AnimatePresence initial={false}>
            {showSearch && (
              <Reveal key="search">
                {/* The search pill: full radius, hairline border, one soft shadow. */}
                <label
                  id="ledger-search"
                  className="flex min-h-12 items-center gap-2.5 rounded-pill border border-hairline bg-canvas px-4 shadow-[0_2px_3px_rgb(0_0_0/0.04)] focus-within:border-ink"
                >
                  <MagnifyingGlass size={16} className="shrink-0 text-ink" aria-hidden />
                  <input
                    type="search"
                    aria-label="Search expenses"
                    placeholder="Search titles and notes"
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    className="min-w-0 flex-1 bg-transparent type-body text-ink placeholder:text-ash focus:outline-none"
                  />
                </label>
              </Reveal>
            )}
            {showFilters && (
              <Reveal key="filters">
                <div id="ledger-filters" className="grid gap-2">
                  <PillSelect label="Category" value={categoryFilter} onChange={setCategoryFilter}>
                    <option value="">All categories</option>
                    {CATEGORY_LIST.map((category) => (
                      <option key={category.key} value={category.key}>{category.label}</option>
                    ))}
                  </PillSelect>
                </div>
              </Reveal>
            )}
          </AnimatePresence>

          {hasFilters && (
            <div className="flex items-center justify-between type-body text-ash">
              <p role="status">
                {filteredExpenses.length} matching {filteredExpenses.length === 1 ? "expense" : "expenses"}
              </p>
              <button
                className="press min-h-11 type-label text-ink underline underline-offset-4"
                onClick={() => {
                  setSearch("");
                  setCategoryFilter("");
                }}
              >
                Clear filters
              </button>
            </div>
          )}

          {expensesError && <ErrorNote message={expensesError} onRetry={() => void reload()} />}

          {filteredExpenses.length === 0 && !expensesError ? (
            <EmptyState
              plain
              icon={<Wallet size={24} />}
              body={expenses.length === 0 ? "No expenses yet. Add the first one when it lands." : "No entries match these filters."}
            />
          ) : (
            <div className="flex flex-col gap-3">
              {days.map(({ date, items }) => (
                <div key={date} className="flex flex-col gap-1">
                  <p className="pt-1 type-label text-ash">{shortDate(date)}</p>
                  <ul className="flex flex-col">
                    <AnimatePresence initial={false}>
                      {items.map((expense) => (
                        <ExpenseRow
                          key={expense.id}
                          expense={expense}
                          currency={trip.currency}
                          canDelete
                          inPlan={planExpenseIds.has(expense.id)}
                          onDelete={removeExpense}
                          onSelect={openEdit}
                        />
                      ))}
                    </AnimatePresence>
                  </ul>
                </div>
              ))}
            </div>
          )}
        </section>
        </div>
        )}
      </motion.div>

      <PlanItemSheet
        open={planSheetOpen}
        onClose={() => setPlanSheetOpen(false)}
        editing={editingPlan}
        defaultDate={planDate}
        currency={trip.currency}
        paidAmount={editingPlan?.expense_id ? expenses.find((e) => e.id === editingPlan.expense_id)?.amount : undefined}
        onCreate={addPlanItem}
        onUpdate={updatePlanItem}
        onDelete={deletePlanItem}
        onLogExpense={logPlanExpense}
      />

      <ExpenseSheet
        open={sheetOpen}
        onClose={() => setSheetOpen(false)}
        currency={trip.currency}
        tripId={trip.id}
        editing={editing}
        prefill={expensePrefill}
        onCreate={createExpense}
        onUpdate={updateExpense}
        onDelete={removeExpense}
      />

      <TripSheet
        open={tripSheetOpen}
        onClose={() => setTripSheetOpen(false)}
        onSave={updateTrip}
        trip={trip}
      />

      <Sheet
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        busy={deleting}
        title={`Delete ${trip.name}?`}
      >
        <p className="type-body text-ash">
          This removes the trip, its plan, and all{" "}
          <span className="tabular text-ink">{expenses.length}</span> expenses on it.
          It cannot be undone.
        </p>
        <div className="mt-6 flex gap-3">
          <Button variant="quiet" full disabled={deleting} onClick={() => setConfirmOpen(false)}>
            Keep it
          </Button>
          <Button variant="danger" full loading={deleting} onClick={() => void confirmDelete()}>
            Delete trip
          </Button>
        </div>
      </Sheet>

      {/* Floats bottom-right, as on the phones; the page pads its foot so the
          last row is never hidden under it. It adds to whichever view is showing. */}
      <div className="pointer-events-none fixed inset-x-0 bottom-0 z-20 mx-auto flex max-w-[700px] justify-end px-6 safe-b">
        <Button
          variant="accent"
          onClick={view === "plan" ? () => openNewPlan(defaultPlanDate(trip)) : openNew}
          className="pointer-events-auto min-w-[170px] shadow-float"
        >
          <Plus size={18} weight="bold" />
          {view === "plan" ? "Add to plan" : "Add expense"}
        </Button>
      </div>
    </main>
  );
}

/**
 * Plan or Budget: a two-segment control on a cloud track, the chosen segment
 * lifted onto white. Arrow keys move between the tabs, as a tablist should.
 */
function ViewSwitch({ view, onChange }: { view: View; onChange: (view: View) => void }) {
  const tabs: { key: View; label: string; icon: React.ReactNode }[] = [
    { key: "plan", label: "Plan", icon: <MapTrifold size={16} weight="bold" aria-hidden /> },
    { key: "budget", label: "Budget", icon: <Wallet size={16} weight="bold" aria-hidden /> },
  ];
  function onKeyDown(e: React.KeyboardEvent) {
    if (e.key !== "ArrowLeft" && e.key !== "ArrowRight") return;
    e.preventDefault();
    const next = view === "plan" ? "budget" : "plan";
    onChange(next);
    document.getElementById(`tab-${next}`)?.focus();
  }
  return (
    <div role="tablist" aria-label="Trip view" onKeyDown={onKeyDown} className="grid grid-cols-2 gap-1 rounded-pill bg-cloud p-1">
      {tabs.map((tab) => {
        const selected = view === tab.key;
        return (
          <button
            key={tab.key}
            id={`tab-${tab.key}`}
            type="button"
            role="tab"
            aria-selected={selected}
            aria-controls={`trip-${tab.key}`}
            tabIndex={selected ? 0 : -1}
            onClick={() => onChange(tab.key)}
            className={cx(
              "press inline-flex min-h-11 items-center justify-center gap-2 rounded-pill type-label transition-colors",
              selected ? "bg-canvas text-ink shadow-[0_1px_3px_rgb(0_0_0/0.08)]" : "text-ash hover:text-ink",
            )}
          >
            {tab.icon}
            {tab.label}
          </button>
        );
      })}
    </div>
  );
}

/** A tap-revealed panel: fades and slides in on an ease-out, leaves quicker. */
function Reveal({ children }: { children: React.ReactNode }) {
  return (
    <motion.div
      initial={{ opacity: 0, y: -8 }}
      animate={{ opacity: 1, y: 0, transition: { duration: 0.18, ease: [0.23, 1, 0.32, 1] } }}
      exit={{ opacity: 0, transition: { duration: 0.14 } }}
    >
      {children}
    </motion.div>
  );
}

/** Outlined pill: the system's secondary control, never a filled one. */
function PillSelect({
  label,
  value,
  onChange,
  children,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  children: React.ReactNode;
}) {
  return (
    <select
      aria-label={label}
      value={value}
      onChange={(e) => onChange(e.target.value)}
      className="min-h-12 w-full appearance-none rounded-panel border border-hairline bg-canvas bg-[length:12px] bg-[right_1rem_center] bg-no-repeat px-4 pr-9 text-center type-body-lg text-ink focus:border-ink focus:outline-none"
      style={{
        backgroundImage:
          "url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 12 12' fill='none' stroke='%236a6a6a' stroke-width='1.5' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M2.5 4.5 6 8l3.5-3.5'/%3E%3C/svg%3E\")",
      }}
    >
      {children}
    </select>
  );
}

function TopBar({
  onBack,
  onEdit,
  onDelete,
}: {
  onBack: () => void;
  onEdit?: () => void;
  onDelete?: () => void;
}) {
  const items = [
    onEdit && { label: "Edit trip", icon: <PencilSimple size={18} />, onSelect: onEdit },
    onDelete && { label: "Delete trip", icon: <Trash size={18} />, onSelect: onDelete, destructive: true },
  ].filter((item) => !!item);
  return (
    <header className="flex items-center gap-2">
      <IconButton label="Back to all trips" onClick={onBack}>
        <ArrowLeft size={18} />
      </IconButton>
      <div className="flex-1" />
      {items.length > 0 && <Menu label="Trip options" icon={<DotsThree size={22} weight="bold" />} items={items} />}
    </header>
  );
}

function groupByDay(expenses: Expense[]) {
  const map = new Map<string, Expense[]>();
  for (const expense of expenses) {
    const list = map.get(expense.spent_on) ?? [];
    list.push(expense);
    map.set(expense.spent_on, list);
  }
  return [...map.entries()]
    .sort((a, b) => b[0].localeCompare(a[0]))
    .map(([date, items]) => ({ date, items }));
}
