import { useCallback } from "react";
import { supabase } from "../lib/supabase";
import type { PlanItem, PlanItemInput } from "../lib/types";
import { useAuth } from "./useAuth";
import { useRemote } from "./useRemote";
import { loadPages } from "../lib/pages";

/** Postgres numerics arrive as strings; everything else reads as stored. */
function normalise(row: PlanItem): PlanItem {
  return {
    ...row,
    estimated_cost: row.estimated_cost === null ? null : Number(row.estimated_cost),
    details: row.details ?? {},
  };
}

export function usePlanItems(tripId: string | undefined) {
  const { user } = useAuth();
  const fetch = useCallback(async (signal: AbortSignal) => {
    const rows = await loadPages((from, to) => supabase.from("plan_items").select("*").eq("trip_id", tripId!)
      .order("start_date", { ascending: true, nullsFirst: false })
      .order("start_time", { ascending: true, nullsFirst: false })
      .order("created_at").order("id")
      .range(from, to).abortSignal(signal), signal);
    return rows.map(normalise);
  }, [tripId]);
  const { data: items, setData: setItems, loading, error, reload } = useRemote<PlanItem[]>(
    user && tripId ? user.id + "/" + tripId : undefined, [], fetch);

  // Order within a day is the layout's job (lib/plan.ts), so these only keep the list current.
  const addItem = useCallback(async (
    input: Omit<PlanItemInput, "trip_id" | "estimated_cost" | "expense_id"> &
      Partial<Pick<PlanItemInput, "estimated_cost" | "expense_id">>,
  ) => {
    if (!user || !tripId) throw new Error("Not signed in");
    const { data, error: err } = await supabase
      .from("plan_items")
      .insert({ ...input, trip_id: tripId, created_by: user.id })
      .select()
      .single();
    if (err) throw err;
    const created = normalise(data);
    setItems((prev) => [...prev, created]);
    return created;
  }, [tripId, user, setItems]);

  const updateItem = useCallback(async (id: string, patch: Partial<PlanItemInput>) => {
    const { data, error: err } = await supabase
      .from("plan_items")
      .update(patch)
      .eq("id", id)
      .select()
      .single();
    if (err) throw err;
    const next = normalise(data);
    setItems((prev) => prev.map((item) => (item.id === id ? next : item)));
    return next;
  }, [setItems]);

  const deleteItem = useCallback(async (id: string) => {
    const { error: err } = await supabase.from("plan_items").delete().eq("id", id);
    if (err) throw err;
    setItems((prev) => prev.filter((item) => item.id !== id));
  }, [setItems]);

  // The database unlinks an item when its expense is deleted (ON DELETE SET
  // NULL); this mirrors that locally so the plan does not need a reload.
  const forgetExpense = useCallback((expenseId: string) => {
    setItems((prev) => prev.some((item) => item.expense_id === expenseId)
      ? prev.map((item) => (item.expense_id === expenseId ? { ...item, expense_id: null } : item))
      : prev);
  }, [setItems]);

  return { items, loading, error, reload, addItem, updateItem, deleteItem, forgetExpense };
}
