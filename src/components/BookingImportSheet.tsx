import { useEffect, useId, useState } from "react";
import { ArrowCounterClockwise, Check, PencilSimple } from "@phosphor-icons/react";
import { Sheet } from "./Sheet";
import { TextArea } from "./Field";
import { Button } from "./Button";
import { ErrorNote } from "./States";
import { CATEGORIES } from "../lib/categories";
import { cx } from "../lib/cx";
import { errorMessage } from "../lib/errors";
import { todayISO } from "../lib/format";
import { supabase } from "../lib/supabase";
import { MAX_BOOKING_TEXT, alreadyPlanned, bookingSummary, draftWhen, draftWhere } from "../lib/booking";
import type { ReadBooking } from "../lib/booking";
import { draftToRow, validatePlanDraft } from "../lib/plan";
import type { PlanDraft } from "../lib/plan";
import type { PlanItem, PlanItemInput } from "../lib/types";

const ENDPOINT = "/api/read-booking";

type Row = Omit<PlanItemInput, "trip_id" | "estimated_cost" | "expense_id">;

type Found = { draft: PlanDraft; chosen: boolean; duplicate: boolean };

async function read(tripId: string, text: string): Promise<ReadBooking> {
  const { data } = await supabase.auth.getSession();
  const token = data.session?.access_token;
  if (!token) throw new Error("Sign in again to read bookings.");
  let res: Response;
  try {
    res = await fetch(ENDPOINT, {
      method: "POST",
      headers: { "content-type": "application/json", authorization: `Bearer ${token}` },
      body: JSON.stringify({ tripId, text, today: todayISO() }),
      signal: AbortSignal.timeout(60_000),
    });
  } catch {
    throw new Error("Couldn't reach Wayfare. Check your connection and try again.");
  }
  const body = await res.json().catch(() => null) as (ReadBooking & { error?: string }) | null;
  if (res.status === 429) throw new Error("That's a lot of bookings at once. Wait a minute, then try again.");
  if (!res.ok || !body || !Array.isArray(body.drafts)) {
    throw new Error(body?.error ?? "Couldn't read that booking just now. Try again in a moment.");
  }
  return body;
}

/**
 * Paste a confirmation email, an itinerary or plain notes; get back the
 * flights, stays and plans in it to look over before they join the plan.
 * Nothing is saved until the person says so, and each item can be corrected
 * first in the usual item form (`onEdit`).
 */
export function BookingImportSheet({
  open,
  onClose,
  tripId,
  items,
  onCreate,
  onEdit,
}: {
  open: boolean;
  onClose: () => void;
  tripId: string;
  /** The plan as it stands, to spot bookings that are already in it. */
  items: PlanItem[];
  onCreate: (row: Row) => Promise<unknown>;
  /** Open the item form on a found draft; `save` puts the corrected one back. */
  onEdit: (draft: PlanDraft, save: (draft: PlanDraft) => void) => void;
}) {
  const textId = useId();
  const [text, setText] = useState("");
  const [found, setFound] = useState<Found[] | null>(null);
  const [remark, setRemark] = useState("");
  const [busy, setBusy] = useState<"reading" | "adding" | null>(null);
  const [failure, setFailure] = useState<string | null>(null);

  // Every opening starts from a blank page.
  useEffect(() => {
    if (!open) return;
    // oxlint-disable-next-line react/set-state-in-effect -- the sheet resets once per opening, like PlanItemSheet.
    setText("");
    setFound(null);
    setRemark("");
    setBusy(null);
    setFailure(null);
  }, [open]);

  async function submitText(e: React.FormEvent) {
    e.preventDefault();
    if (busy || !text.trim()) return;
    setBusy("reading");
    setFailure(null);
    try {
      const result = await read(tripId, text);
      setFound(result.drafts.map((draft) => {
        const duplicate = alreadyPlanned(draft, items);
        return { draft, duplicate, chosen: !duplicate };
      }));
      setRemark(result.remark);
    } catch (err) {
      setFailure(errorMessage(err, "Couldn't read that booking."));
    } finally {
      setBusy(null);
    }
  }

  const chosen = found?.filter((entry) => entry.chosen) ?? [];

  async function addChosen() {
    if (busy || !found || chosen.length === 0) return;
    setBusy("adding");
    setFailure(null);
    // One at a time, so a failure part-way leaves a list of exactly what's left.
    const remaining = [...found];
    try {
      for (const entry of chosen) {
        await onCreate(draftToRow(entry.draft));
        remaining.splice(remaining.indexOf(entry), 1);
      }
      onClose();
    } catch (err) {
      setFound(remaining);
      setFailure(errorMessage(err, "Couldn't add everything to the plan."));
    } finally {
      setBusy(null);
    }
  }

  const update = (index: number, patch: Partial<Found>) =>
    setFound((previous) => previous?.map((entry, i) => (i === index ? { ...entry, ...patch } : entry)) ?? null);

  const reviewing = found !== null;
  const summary = found?.length
    ? `Found ${bookingSummary(found.map((entry) => entry.draft))}`
    : "Nothing to add";

  return (
    <Sheet
      open={open}
      onClose={onClose}
      dirty={reviewing ? chosen.length > 0 : text.trim() !== ""}
      busy={busy !== null}
      eyebrow={reviewing ? "From your booking" : "Add to plan"}
      title={reviewing ? summary : "Paste a booking"}
      footer={
        reviewing ? (
          found.length > 0 ? (
            <Button key="add" type="button" variant="accent" full loading={busy === "adding"} disabled={chosen.length === 0} onClick={() => void addChosen()}>
              {chosen.length === 0 ? "Choose what to add" : `Add ${chosen.length} to plan`}
            </Button>
          ) : (
            <Button key="again" type="button" variant="quiet" full onClick={() => setFound(null)}>
              <ArrowCounterClockwise size={16} weight="bold" />
              Try different text
            </Button>
          )
        ) : (
          // Keyed apart from the review buttons: a reused element would turn into this
          // submit button mid-click and send the text off again.
          <Button key="read" type="submit" form={textId} variant="accent" full loading={busy === "reading"} disabled={!text.trim()}>
            {busy === "reading" ? "Reading…" : "Read booking"}
          </Button>
        )
      }
    >
      {failure && <div className="mb-5"><ErrorNote message={failure} /></div>}

      {!reviewing ? (
        <form id={textId} onSubmit={submitText} className="flex flex-col gap-4" noValidate>
          <TextArea
            label="Confirmation email, itinerary or notes"
            placeholder={"Paste it here: a flight or hotel confirmation, a ticket, or your own notes like\n“Dinner at Ramiro, Sep 4, 20:30”"}
            value={text}
            onChange={(e) => setText(e.target.value)}
            maxLength={MAX_BOOKING_TEXT}
            rows={10}
            data-autofocus
            disabled={busy === "reading"}
            hint="The text goes to Wayfare's AI provider to pick out the details, and isn't kept. You'll check everything before it's added."
          />
        </form>
      ) : (
        <div className="flex flex-col gap-4">
          {remark && <p className="rounded-card bg-cloud p-4 type-body text-ink">{remark}</p>}

          {found.length === 0 ? (
            <p className="type-body text-ash">
              {remark ? "There was nothing else to add." : "There were no flights, stays or plans in that text that could be read."}
            </p>
          ) : (
            <ul className="flex flex-col gap-2">
              {found.map((entry, index) => (
                <FoundRow
                  key={index}
                  entry={entry}
                  disabled={busy !== null}
                  onToggle={() => update(index, { chosen: !entry.chosen })}
                  onEdit={() => onEdit(entry.draft, (draft) => update(index, { draft, chosen: true }))}
                />
              ))}
            </ul>
          )}

          {found.length > 0 && (
            <button
              type="button"
              onClick={() => setFound(null)}
              disabled={busy !== null}
              className="press min-h-11 self-start type-label text-accent-ink underline underline-offset-4 disabled:opacity-40"
            >
              Paste different text
            </button>
          )}
        </div>
      )}
    </Sheet>
  );
}

function FoundRow({
  entry,
  disabled,
  onToggle,
  onEdit,
}: {
  entry: Found;
  disabled: boolean;
  onToggle: () => void;
  onEdit: () => void;
}) {
  const { draft, chosen, duplicate } = entry;
  const meta = CATEGORIES[draft.kind] ?? CATEGORIES.other;
  const Icon = meta.icon;
  const where = draftWhere(draft);
  // The form's own rules; the reader mends most things, but say so if not.
  const incomplete = Object.keys(validatePlanDraft(draft)).length > 0;

  return (
    <li
      className={cx(
        "flex items-center gap-3 rounded-card border p-3 transition-colors",
        chosen ? "border-ink" : "border-hairline",
      )}
    >
      <button
        type="button"
        role="checkbox"
        aria-checked={chosen}
        onClick={onToggle}
        disabled={disabled || incomplete}
        className="press flex min-w-0 flex-1 items-center gap-3 text-left disabled:cursor-not-allowed"
      >
        <span
          className={cx(
            "grid size-6 shrink-0 place-items-center rounded-full border",
            chosen ? "border-accent bg-accent text-on-accent" : "border-hairline bg-canvas",
          )}
          aria-hidden
        >
          {chosen && <Check size={14} weight="bold" />}
        </span>
        <span className="grid size-10 shrink-0 place-items-center rounded-full bg-cloud text-ink" aria-hidden>
          <Icon size={18} />
        </span>
        <span className="min-w-0 flex-1">
          <span className={cx("block truncate type-title", chosen ? "text-ink" : "text-ash")}>{draft.title}</span>
          <span className="tabular block type-body text-ash">{draftWhen(draft)}</span>
          {where && <span className="block truncate type-body text-ash">{where}</span>}
          {duplicate && <span className="mt-1 block type-label-sm text-accent-ink">Already in your plan</span>}
          {incomplete && <span className="mt-1 block type-label-sm text-error">Needs a fix before it can be added</span>}
        </span>
      </button>
      <button
        type="button"
        onClick={onEdit}
        disabled={disabled}
        aria-label={`Edit ${draft.title}`}
        className="press grid size-11 shrink-0 place-items-center rounded-full bg-cloud text-ink disabled:opacity-40"
      >
        <PencilSimple size={16} weight="bold" />
      </button>
    </li>
  );
}
