import { useEffect, useId, useState } from "react";
import { CheckCircle, Receipt, Trash } from "@phosphor-icons/react";
import { Sheet } from "./Sheet";
import { Field, Select, TextArea } from "./Field";
import { Button } from "./Button";
import { ErrorNote } from "./States";
import { CATEGORIES } from "../lib/categories";
import { errorMessage } from "../lib/errors";
import { money, symbolFor } from "../lib/format";
import { DETAIL_FIELDS, draftToRow, itemToDraft, validatePlanDraft } from "../lib/plan";
import type { PlanDraft, PlanErrors } from "../lib/plan";
import { PLAN_KINDS } from "../lib/types";
import type { PlanDetails, PlanItem, PlanItemInput, PlanKind } from "../lib/types";

type Row = Omit<PlanItemInput, "trip_id" | "expense_id">;

/** How each kind words its form. */
const FORM: Record<PlanKind, {
  title: string;
  placeholder: string;
  start: string;
  /** null: the kind has no end (a dinner reservation is a moment). */
  end: string | null;
  endDateHint?: string;
  /** null: where it is lives in from/to instead. */
  location: string | null;
}> = {
  flights: { title: "Flight", placeholder: "Lisbon → Porto", start: "Departs", end: "Arrives", endDateHint: "Only if it lands on a later day.", location: null },
  stays: { title: "Where you're staying", placeholder: "Hotel Avenida", start: "Check-in", end: "Check-out", location: "Address" },
  activities: { title: "What", placeholder: "Food tour in Alfama", start: "Starts", end: "Ends", endDateHint: "Only if it runs over several days.", location: "Where" },
  transport: { title: "What", placeholder: "Train to Sintra", start: "Departs", end: "Arrives", endDateHint: "Only if it arrives on a later day.", location: null },
  food: { title: "Where", placeholder: "Taberna da Rua das Flores", start: "Reservation", end: null, location: "Address" },
  other: { title: "What", placeholder: "Pick up museum passes", start: "Starts", end: "Ends", endDateHint: "Only if it runs over several days.", location: "Where" },
};

/** Detail fields that sit up front; the rest wait behind "More details". */
const MAIN_DETAILS: (keyof PlanDetails)[] = ["airline", "flight_number", "mode", "from", "to"];

const DETAIL_LABELS: Record<keyof PlanDetails, { label: string; placeholder?: string }> = {
  airline: { label: "Airline", placeholder: "TAP" },
  flight_number: { label: "Flight number", placeholder: "TP 1944" },
  from: { label: "From", placeholder: "Lisbon" },
  to: { label: "To", placeholder: "Porto" },
  terminal: { label: "Terminal", placeholder: "1" },
  seat: { label: "Seat", placeholder: "14A" },
  mode: { label: "By" },
  phone: { label: "Phone", placeholder: "+351 21 000 0000" },
  url: { label: "Website", placeholder: "https://" },
};

const MODES = [["train", "Train"], ["bus", "Bus"], ["car", "Car"], ["ferry", "Ferry"], ["taxi", "Taxi"], ["other", "Other"]] as const;

function blankDraft(kind: PlanKind, date: string): PlanDraft {
  return {
    kind, title: "", startDate: date, startTime: "", endDate: "", endTime: "",
    location: "", confirmation: "", note: "", estimatedCost: "", details: {},
  };
}

export function PlanItemSheet({
  open,
  onClose,
  editing,
  defaultDate,
  currency,
  paidAmount,
  onCreate,
  onUpdate,
  onDelete,
  onLogExpense,
}: {
  open: boolean;
  onClose: () => void;
  editing: PlanItem | null;
  /** The day a new item starts on, if it was added from a day's header. */
  defaultDate: string;
  /** The trip's currency: estimates are in it, like every amount. */
  currency: string;
  /** What the linked expense came to, when the item is paid and it is loaded. */
  paidAmount?: number;
  onCreate: (row: Row) => Promise<PlanItem>;
  onUpdate: (id: string, patch: Partial<Row>) => Promise<PlanItem>;
  onDelete: (id: string) => Promise<unknown>;
  /** Saves first, then hands the saved item over to be logged in the budget. */
  onLogExpense: (item: PlanItem) => void;
}) {
  const formId = useId();
  const [draft, setDraft] = useState<PlanDraft>(() => blankDraft("activities", ""));
  const [initial, setInitial] = useState("");
  const [errors, setErrors] = useState<PlanErrors>({});
  const [failure, setFailure] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [more, setMore] = useState(false);

  // Reload the draft whenever the sheet opens on a different item or day.
  useEffect(() => {
    if (!open) return;
    const next = editing ? itemToDraft(editing) : blankDraft("activities", defaultDate);
    // oxlint-disable-next-line react/set-state-in-effect -- the sheet resets once per opening, like ExpenseSheet.
    setDraft(next);
    setInitial(JSON.stringify(next));
    setErrors({});
    setFailure(null);
    setSaving(false);
    setConfirmDelete(false);
    setMore(!!editing && !!(
      editing.confirmation || editing.note ||
      Object.keys(editing.details ?? {}).some((key) => !MAIN_DETAILS.includes(key as keyof PlanDetails))
    ));
  }, [open, editing, defaultDate]);

  const set = <K extends keyof PlanDraft>(key: K, value: PlanDraft[K]) =>
    setDraft((previous) => ({ ...previous, [key]: value }));
  const setDetail = (key: keyof PlanDetails, value: string) =>
    setDraft((previous) => ({ ...previous, details: { ...previous.details, [key]: value } }));

  const form = FORM[draft.kind];
  const detailFields = DETAIL_FIELDS[draft.kind];
  const mainDetails = detailFields.filter((key) => MAIN_DETAILS.includes(key));
  const moreDetails = detailFields.filter((key) => !MAIN_DETAILS.includes(key));

  const paid = !!editing?.expense_id;
  const dirty = initial !== "" && JSON.stringify(draft) !== initial;

  /** Saves the draft, then either closes or goes on to log it as an expense. */
  async function save(then: "close" | "log") {
    if (saving) return;
    // A kind without an end never keeps one left over from another kind.
    const checked = form.end ? draft : { ...draft, endDate: "", endTime: "" };
    const found = validatePlanDraft(checked);
    setErrors(found);
    if (Object.keys(found).length) return;
    setSaving(true);
    setFailure(null);
    try {
      const row = draftToRow(checked);
      // Nothing changed on an existing item: no need to write it again first.
      const saved = editing
        ? (dirty ? await onUpdate(editing.id, row) : editing)
        : await onCreate(row);
      setSaving(false);
      if (then === "log") onLogExpense(saved);
      else onClose();
    } catch (err) {
      setFailure(errorMessage(err, "Could not save that to the plan."));
      setSaving(false);
    }
  }

  function submit(e: React.FormEvent) {
    e.preventDefault();
    void save("close");
  }

  async function remove() {
    if (!editing || saving) return;
    setSaving(true);
    try {
      await onDelete(editing.id);
      onClose();
    } catch (err) {
      setFailure(errorMessage(err, "Could not remove that from the plan."));
      setSaving(false);
    }
  }

  const detailField = (key: keyof PlanDetails) => {
    const meta = DETAIL_LABELS[key];
    if (key === "mode") {
      return (
        <Select key={key} label={meta.label} value={draft.details.mode ?? ""} onChange={(e) => setDetail("mode", e.target.value)}>
          <option value="">Choose…</option>
          {MODES.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </Select>
      );
    }
    return (
      <Field
        key={key}
        label={meta.label}
        placeholder={meta.placeholder}
        value={draft.details[key] ?? ""}
        onChange={(e) => setDetail(key, e.target.value)}
        type={key === "url" ? "url" : key === "phone" ? "tel" : "text"}
        maxLength={key === "url" ? 300 : 80}
      />
    );
  };

  return (
    <Sheet
      open={open}
      onClose={onClose}
      dirty={dirty}
      busy={saving}
      eyebrow={editing ? "Edit plan" : "Add to plan"}
      title={editing ? "Change the details" : "What's the plan?"}
      footer={<Button type="submit" form={formId} variant="accent" full loading={saving}>
        {editing ? "Save changes" : "Add to plan"}
      </Button>}
    >
      <form id={formId} onSubmit={submit} className="flex flex-col gap-5" noValidate>
        {failure && <ErrorNote message={failure} />}

        <fieldset className="flex flex-col gap-2.5">
          <legend className="mb-0.5 type-body text-ash">Kind</legend>
          <div className="flex flex-wrap gap-2">
            {PLAN_KINDS.map((kind) => {
              const meta = CATEGORIES[kind];
              const Icon = meta.icon;
              const active = draft.kind === kind;
              return (
                <button
                  key={kind}
                  type="button"
                  onClick={() => set("kind", kind)}
                  aria-pressed={active}
                  className={`press inline-flex min-h-11 items-center gap-1.5 rounded-full border bg-canvas px-3.5 py-2 type-body ${
                    active ? "border-ink text-ink ring-[0.5px] ring-ink" : "border-hairline text-ash"
                  }`}
                >
                  <Icon size={15} weight="bold" />
                  {meta.label}
                </button>
              );
            })}
          </div>
        </fieldset>

        <Field
          label={form.title}
          placeholder={form.placeholder}
          value={draft.title}
          onChange={(e) => set("title", e.target.value)}
          error={errors.title}
          maxLength={120}
          autoFocus={!editing}
        />

        {mainDetails.length > 0 && (
          <div className="grid grid-cols-2 gap-3">{mainDetails.map(detailField)}</div>
        )}

        <div className="grid grid-cols-2 gap-3">
          <Field
            label={`${form.start} date`}
            type="date"
            value={draft.startDate}
            onChange={(e) => set("startDate", e.target.value)}
            hint={draft.startDate ? undefined : "Leave blank to keep it as an idea for later."}
          />
          <Field
            label={`${form.start} time`}
            type="time"
            value={draft.startTime}
            onChange={(e) => set("startTime", e.target.value)}
            error={errors.startTime}
          />
        </div>

        {form.end && (
          <div className="grid grid-cols-2 gap-3">
            <Field
              label={`${form.end} date`}
              type="date"
              value={draft.endDate}
              min={draft.startDate || undefined}
              onChange={(e) => set("endDate", e.target.value)}
              error={errors.endDate}
              hint={form.endDateHint}
            />
            <Field
              label={`${form.end} time`}
              type="time"
              value={draft.endTime}
              onChange={(e) => set("endTime", e.target.value)}
              error={errors.endTime}
            />
          </div>
        )}

        {form.location && (
          <Field
            label={form.location}
            placeholder="Street, area or place name"
            value={draft.location}
            onChange={(e) => set("location", e.target.value)}
            maxLength={200}
          />
        )}

        {paid ? (
          <div className="flex items-center gap-3 rounded-control bg-cloud p-3.5">
            <CheckCircle size={20} weight="fill" className="shrink-0 text-accent-ink" aria-hidden />
            <p className="flex-1 type-body text-ink">
              Paid{paidAmount !== undefined && <> · <span className="tabular">{symbolFor(currency)}{money(paidAmount)}</span></>}
              <span className="block type-body-sm text-ash">
                Logged in the budget. Delete that expense to mark this unpaid again.
              </span>
            </p>
          </div>
        ) : (
          <div className="flex flex-col gap-3">
            <Field
              label="Estimated cost"
              type="number"
              inputMode="decimal"
              min="0"
              step="0.01"
              prefix={symbolFor(currency).trim()}
              placeholder="0.00"
              value={draft.estimatedCost}
              onChange={(e) => set("estimatedCost", e.target.value)}
              error={errors.estimatedCost}
              hint="Counts toward the budget as still to pay, until you log what it really cost."
              className="tabular"
            />
            <Button type="button" variant="quiet" size="sm" onClick={() => void save("log")} disabled={saving} className="self-start">
              <Receipt size={16} weight="bold" />
              {editing ? "Paid? Log as expense" : "Paid already? Add and log as expense"}
            </Button>
          </div>
        )}

        <button
          type="button"
          aria-expanded={more}
          onClick={() => setMore(!more)}
          className="press min-h-11 self-start type-label text-accent-ink underline underline-offset-4"
        >
          {more ? "Hide more details" : "More details · booking reference, notes"}
        </button>
        {more && (
          <>
            <Field
              label="Booking reference"
              placeholder="ABC123"
              value={draft.confirmation}
              onChange={(e) => set("confirmation", e.target.value)}
              maxLength={60}
              className="tabular"
            />
            {moreDetails.length > 0 && (
              <div className="grid grid-cols-2 gap-3">{moreDetails.map(detailField)}</div>
            )}
            <TextArea
              label="Note"
              placeholder="Anything you want to remember"
              value={draft.note}
              onChange={(e) => set("note", e.target.value)}
              maxLength={500}
            />
          </>
        )}

        {editing &&
          (confirmDelete ? (
            <div className="flex items-center gap-2.5 rounded-control border border-error p-2.5">
              <p className="flex-1 pl-1.5 type-body text-error">Remove this from the plan?</p>
              <Button type="button" variant="quiet" onClick={() => setConfirmDelete(false)} className="h-10 px-3.5">
                Keep
              </Button>
              <Button type="button" variant="accent" onClick={remove} loading={saving} className="h-10 px-3.5">
                Remove
              </Button>
            </div>
          ) : (
            <Button type="button" variant="danger" full onClick={() => setConfirmDelete(true)}>
              <Trash size={16} weight="bold" />
              Remove from plan
            </Button>
          ))}
      </form>
    </Sheet>
  );
}
