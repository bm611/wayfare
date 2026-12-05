import type { StampArt } from "./stamp";

export const CATEGORY_KEYS = [
  "flights",
  "stays",
  "food",
  "activities",
  "transport",
  "shopping",
  "other",
] as const;

export type CategoryKey = (typeof CATEGORY_KEYS)[number];

export type Trip = {
  id: string;
  user_id: string;
  name: string;
  destination: string | null;
  start_date: string | null;
  end_date: string | null;
  budget: number;
  currency: string;
  accent: string;
  /** The passport-stamp drawing, once there is one (see lib/stamp.ts). */
  cover_art: StampArt | null;
  /** The string the cover was drawn from, so we can tell when it went stale. */
  cover_subject: string | null;
  cover_status: CoverStatus;
  cover_claimed_at: string | null;
  created_at: string;
};

/** Where a trip's cover is in its lifecycle. Written only by the server. */
export type CoverStatus = "idle" | "pending" | "ready" | "failed";

export type Expense = {
  id: string;
  trip_id: string;
  user_id: string;
  title: string;
  /** Always denominated in the trip's currency — every total reads this. */
  amount: number;
  /** What was actually typed in, when it differed from the trip currency. */
  original_amount: number | null;
  original_currency: string | null;
  fx_rate: number | null;
  category: CategoryKey;
  spent_on: string;
  note: string | null;
  created_at: string;
};

/**
 * What a plan item can be. A subset of the expense categories, so an item that
 * gets paid for becomes an expense with the same glyph and colour.
 */
export const PLAN_KINDS = ["flights", "stays", "activities", "transport", "food", "other"] as const;

export type PlanKind = (typeof PLAN_KINDS)[number];

/** The fields only some kinds have. All optional; the database only checks it is an object. */
export type PlanDetails = {
  /** flights */
  airline?: string;
  flight_number?: string;
  terminal?: string;
  seat?: string;
  /** flights and transport: where it leaves from and arrives at. */
  from?: string;
  to?: string;
  /** transport */
  mode?: "train" | "bus" | "car" | "ferry" | "taxi" | "other";
  /** stays, food, activities */
  phone?: string;
  url?: string;
};

/**
 * One entry on a trip's day-by-day plan.
 *
 * Dates and times are local wall-clock values with no zone ("2026-09-03",
 * "07:40:00"), read exactly as a ticket prints them.
 *  - `start_date` null: not scheduled yet.
 *  - `start_time` null: sometime that day.
 *  - `end_date` null: ends the day it starts; `end_time`, if any, is that day.
 *  - `end_date` later: a stay's check-out day, an overnight flight's arrival.
 */
export type PlanItem = {
  id: string;
  trip_id: string;
  created_by: string;
  kind: PlanKind;
  title: string;
  start_date: string | null;
  start_time: string | null;
  end_date: string | null;
  end_time: string | null;
  location: string | null;
  confirmation: string | null;
  details: PlanDetails;
  /** In the trip's currency, like every amount in the app. */
  estimated_cost: number | null;
  /** The expense that paid for this, once one has. Always on the same trip. */
  expense_id: string | null;
  note: string | null;
  created_at: string;
  updated_at: string;
};

export type TripInput = Omit<Trip, "id" | "user_id" | "created_at" | `cover_${string}`>;
export type ExpenseInput = Omit<Expense, "id" | "user_id" | "created_at">;
export type PlanItemInput = Omit<PlanItem, "id" | "created_by" | "created_at" | "updated_at">;

/** Minimal hand-written shape so the client is typed without codegen. */
export type Database = {
  public: {
    Tables: {
      trips: {
        Row: Trip;
        Insert: Partial<Trip> & { user_id: string; name: string };
        Update: Partial<Trip>;
        Relationships: [];
      };
      expenses: {
        Row: Expense;
        Insert: Partial<Expense> & { trip_id: string; user_id: string; title: string; amount: number };
        Update: Partial<Expense>;
        Relationships: [];
      };
      plan_items: {
        Row: PlanItem;
        Insert: Partial<PlanItem> & { trip_id: string; kind: PlanKind; title: string };
        Update: Partial<PlanItemInput>;
        Relationships: [];
      };
      profiles: {
        Row: { id: string; display_name: string | null; home_currency: string; created_at: string };
        Insert: { id: string; display_name?: string | null; home_currency?: string };
        Update: { display_name?: string | null; home_currency?: string };
        Relationships: [];
      };
    };
    Views: { trip_summaries: { Row: Trip & { spent: number; entries: number; planned_unpaid: number }; Relationships: [] } };
    Functions: {
      claim_trip_cover: {
        Args: { p_trip: string };
        Returns: boolean;
      };
      set_trip_cover: {
        Args: { p_trip: string; p_path: string | null; p_subject: string | null };
        Returns: undefined;
      };
      delete_account: {
        Args: Record<never, never>;
        Returns: undefined;
      };
    };
    Enums: Record<never, never>;
    CompositeTypes: Record<never, never>;
  };
};
