# Wayfare

A mobile-first trip planner and budget. Create a trip, plan it day by day — flights,
stays, activities, transport, restaurant bookings — set what you're willing to spend,
and log each cost against it as it lands.

The day-by-day plan is being built in phases; see [Trip plan](#trip-plan) below.

Built with React + Vite + Tailwind v4, backed by Supabase auth and Postgres.

---

## Design

The interface is built around a single physical metaphor: a **boarding pass**.

| Token | Value | Use |
| --- | --- | --- |
| Paper | `#f7f2e9` | Page ground |
| Card | `#fffcf6` | Ticket face |
| Ink | `#1a1714` | Primary type (never pure black) |
| Clay | `#b5543c` | The only accent |
| Line | `#e3d9ca` | Hairlines, notch rims |

- **Type** — `Outfit` for display, `Geist` for UI, `Geist Mono` for every number.
  Money is always tabular so digits never jitter mid-animation.
- **Ticket** (`src/components/Ticket.tsx`) — the shared shell. Corners are rounded
  by hand rather than clipped so the punched notches can hang over the card edges.
  Includes a deterministic `Barcode` (same trip, same bars, forever) and a rotated
  `Postmark` carrying an airport-style three letter code derived from the destination.
- **BudgetMeter** — a 30-segment boarding strip. Segments reveal through a pure CSS
  delay cascade, so a long list of trips costs nothing at runtime.
- **Category colours** live in `src/lib/categories.ts` — seven desaturated hues that
  sit on paper without shouting over the clay accent.

Loading, empty and error states are all implemented (`src/components/States.tsx`);
skeletons match the real ticket silhouette so the list never jumps on load.

---

## Running it

```bash
npm install
cp .env.example .env.local   # fill in your project URL + publishable key
npm run dev
```

`.env.local` is already populated for the provisioned project and is gitignored
via `*.local`.

| Script | Does |
| --- | --- |
| `npm run dev` | Vite dev server |
| `npm run build` | Typecheck + production bundle |
| `npm run preview` | Serve the built bundle |

### UI regression tests

Run `npx playwright install chromium` once, then `npm run test:ui`.
To use an existing Google Chrome installation instead, run
`PLAYWRIGHT_CHROME=1 npm run test:ui`.
The suite starts Vite on port 5187 with a test-only Supabase URL and mocks
all account and trip requests. It does not send emails or modify real trips.
Screenshots are saved under `test-results/`.

### Everyday use

- Trips are grouped into active, upcoming, dates-open and past trips.
- Active trips prioritize remaining budget. Available per day divides the
  remaining budget by days left **including today**, with zero available when
  over budget. Average spent/day includes pre-trip bookings.
- Search the ledger by title or note, filter by category, or choose a
  category in the collapsible spending breakdown.
- The expense action stays within reach. The last successfully used payment
  currency is remembered per trip on this device; notes are optional.
- Trips are private to the account that made them; the web app has no sharing.
- Trip and expense forms confirm before discarding changes. Sheets trap and
  restore keyboard focus and keep their save actions outside the scrolling form.

---

## Currency

The ledger is denominated in **EUR** end to end — there is no trip-level currency
picker, because the only currency question that matters is what you actually paid
in. An expense can be entered in any of 30 currencies via the *Paid in* dropdown — the sheet shows the converted figure
and the rate live as you type, then stores:

| Column | Holds |
| --- | --- |
| `amount` | the figure in the trip's currency — every total reads only this |
| `original_amount` / `original_currency` | what was actually typed, when it differed |
| `fx_rate` | the rate applied, so an old entry stays auditable |

Rates come from [Frankfurter](https://frankfurter.dev) (European Central Bank
reference rates, no API key) and are cached in `localStorage` for twelve hours.
`src/lib/fx.ts` carries a bundled snapshot so the app still records costs offline
rather than refusing the entry — the sheet labels those as `offline rate`.

## Trip plan

Each trip gets a day-by-day itinerary beside its budget. It is being built in
phases, web first:

1. **Foundation** — done. The `plan_items` table, its rules and tests.
2. **Web Plan tab** — done. A Plan / Budget switch on the trip page, one
   section per day, and a form for each kind of item.
3. **Budget link** — done. Estimated costs, a projected total against the
   budget, and turning a plan item into an expense in two taps.
4. **Android** — the Plan tab is in (see below); costs and paying for items
   are web-only so far. Then **iOS**.

One table holds every kind of item (`flights`, `stays`, `activities`,
`transport`, `food`, `other` — the expense categories, minus shopping, so a paid
item keeps its glyph). Fields only one kind has, such as a flight number or a
seat, live in a `details` JSON object whose shape is in `PlanDetails` in
`src/lib/types.ts`.

On the web:

- The trip page has a **Plan / Budget** switch. It opens on Plan before and
  during a trip and on Budget afterwards; the choice is kept in the URL
  (`?view=plan` / `?view=budget`), so a reload stays put.
- The plan shows **every day of the trip**, numbered, plus *Before the trip* and
  *After the trip* for anything outside its dates, and *Not scheduled yet* for
  ideas without a date. A trip without dates lists only the days with
  something on them.
- A stay appears on check-in, on each night between ("Night 2 of 3") and on
  check-out; an overnight flight departs one day and arrives the next. Within a
  day: timed items in order, then untimed ones, then stays carrying on from the
  night before.
- During the trip the page opens scrolled to **Today**, and the next timed item
  is marked *Next*.
- Each day header has a **+** that adds an item on that day; the floating
  button adds on today (during the trip) or the first day (before it).
- The layout logic is `src/lib/plan.ts`, kept pure so `tests/unit/plan.mjs`
  can test it and the native apps can port it.

On Android, the same Plan / Budget switch sits under the trip header. The layout
is a line-for-line port in `android/app/src/main/java/com/wayfare/app/core/Plan.kt`,
with `PlanTest.kt` mirroring `tests/unit/plan.mjs`. The plan is cached in Room
(schema version 3) so the itinerary still opens offline; adding, editing and
removing items needs a connection.

### Plan and budget

- A plan item can carry an **estimated cost**, in the trip's currency. It shows
  once, where the item begins (check-in, not every night).
- **Paying for an item**: *Paid? Log as expense* in the item's sheet opens the
  expense form filled in from it (title, category, estimate as the amount). It
  is dated the day the item happens, or today if that is still to come — a
  hotel booked a month ahead is money spent now. Saving links the expense to
  the item through `plan_items.expense_id`. A new item can be added and paid in
  one go.
- A paid item shows what was **really paid**, with a tick, and its sheet says
  so instead of offering to pay again. The expense is marked *In plan* in the
  ledger. Deleting the expense makes the item unpaid again, back at its
  estimate (the database does this with `ON DELETE SET NULL`). Deleting the
  item leaves the expense alone.
- The top of the plan shows where the trip is heading: **spent so far plus
  every estimate not yet paid**, against the budget. Paid items are already in
  the spending, at their real cost, so nothing is counted twice.
- `trip_summaries.planned_unpaid` carries the unpaid estimates to the trip
  list, which shows "€512 more planned" on trips still to come or under way.
- Web only for now: the Android app neither shows costs nor offers to log an
  item as an expense, though it keeps `estimated_cost` and `expense_id` intact.

Dates and times are **local wall-clock values with no time zone**, read exactly
as a ticket prints them, so nothing moves when the phone changes zone mid-trip.

| `start_date` | `start_time` | `end_date` | Means |
| --- | --- | --- | --- |
| null | — | — | Not scheduled yet |
| set | null | — | Sometime that day |
| set | — | null | Ends the day it starts |
| set | — | later | A stay's check-out day, an overnight flight's arrival |

## Sharing

Trip sharing has been removed from the web app. The `trip_members` table,
`share_code` and `join_trip` are still in the database because the Android and
iOS apps use them; they go when those apps drop sharing too. Every trip has
exactly one member, its owner.

## Data model

Migrations live in `supabase/migrations/` and are already applied to the project.

```
profiles       id -> auth.users, display_name, home_currency
trips          user_id, name, destination, start_date, end_date, budget,
               currency, share_code
trip_members   trip_id, user_id, role (owner | member), joined_at
expenses       trip_id, user_id, title, amount, original_amount,
               original_currency, fx_rate, category, spent_on, note
plan_items     trip_id, created_by, kind, title, start_date, start_time,
               end_date, end_time, location, confirmation, details,
               estimated_cost, expense_id -> expenses, note
```

- Row level security is **on** for every table. `plan_items` is scoped to the
  trip's owner; the older tables are scoped to trip *membership*, which now
  always means the owner. The helpers that do the scoping live in a `private`
  schema that PostgREST does not expose, and are `SECURITY DEFINER` so a policy
  on `trips` can consult `trip_members` without recursing into itself.
- `category` is constrained to the seven keys in `src/lib/types.ts`.
- `amount` must be positive; `budget` must be non-negative; `end_date` cannot land
  before `start_date`. The UI validates the same rules before it ever hits the wire.
- A trigger on `auth.users` creates the matching `profiles` row on signup. Its
  `EXECUTE` grant is revoked from `anon` and `authenticated` so PostgREST does not
  expose it as an RPC endpoint.

To apply the schema to a different project:

```bash
supabase link --project-ref <your-ref>
supabase db push
```

---

## Auth

Email + password via Supabase. New projects require email confirmation by default,
so the first sign-up lands on a "check your inbox" state. To skip that while
developing, turn off **Confirm email** under Authentication → Sign In / Providers →
Email in the Supabase dashboard.

Sign-in includes password visibility and password reset. Recovery emails return
to `/auth?mode=recovery`, where the user can set a new password. Ensure this URL
is permitted in Supabase's redirect allowlist for each deployed origin; the
domain-wide redirect entries below also cover it. Confirmation and reset resends
have a 60-second UI cooldown in addition to Supabase's server-side rate limits.

---

## Deployment

Live at **https://getwayfare.netlify.app** (Netlify project `getwayfare`, team
`bm611`). `wayfare.netlify.app` was already claimed by another account.

`netlify.toml` carries the whole build contract:

- **SPA rewrite** — `/*` to `/index.html` at status 200. Without it every deep
  link 404s on first load, which would break links to a trip outright.
- **`SECRETS_SCAN_OMIT_KEYS`** — Vite compiles `VITE_*` values into the client
  bundle by design, and Netlify's secrets scanner fails the build when it finds
  env var values in the output. The Supabase publishable key is meant to be
  public; RLS is what protects the data.
- Fingerprinted assets are cached immutably, `index.html` never is.

Build env vars are set on the Netlify project (`VITE_SUPABASE_URL`,
`VITE_SUPABASE_PUBLISHABLE_KEY`), scoped to builds.

### Two manual steps

Both need an OAuth grant or dashboard access, so they cannot be scripted:

1. **Connect the repo** for automatic deploys — in
   [project configuration](https://app.netlify.com/projects/getwayfare/configuration/deploys),
   *Build & deploy -> Continuous deployment -> Link repository*, pick
   `bm611/wayfare`, branch `main`. Build settings come from `netlify.toml`, so
   leave them blank.
2. **Point Supabase auth at the live domain** — in
   [URL configuration](https://supabase.com/dashboard/project/upactqlphkfuuxcqdxow/auth/url-configuration),
   set Site URL to `https://getwayfare.netlify.app` and add both
   `https://getwayfare.netlify.app/**` and `http://localhost:5180/**` as redirect
   URLs. Until this is done, confirmation and recovery emails point at localhost.

---

## Android

A Kotlin/Jetpack Compose client in `android/`, sharing the same Supabase project
as the website: the same trips and expenses appear in both. Its screens follow the
native design system in `design.md`, which is deliberately *not* the website's
boarding-pass styling. The release path is in [`RELEASING.md`](RELEASING.md).

| Script | Does |
| --- | --- |
| `npm run android:run` | Build, install and launch on a device or emulator |
| `npm run android:keystore` | Create the Play upload key (once) |
| `npm run android:release` | Signed `.aab` for the Play Console |
| `npm run android:assetlinks` | Regenerate `public/.well-known/assetlinks.json` |
| `npm run store:render` | Rasterise the store icon and feature graphic |
| `npm run store:screenshots` | Capture and frame Play screenshots |

Account deletion lives in three places, and they have to agree: the
`delete_account` migration, the app's Account menu, and the public
`/delete-account` page that Play requires.
