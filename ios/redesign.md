# iOS redesign: Liquid Glass

The iOS counterpart of the Android Material 3 Expressive redesign (PR #9).
Wayfare moves onto iOS 26's Liquid Glass: system chrome, controls and
floating toolbars become glass; trip content stays solid and carries the
colour, so the glass has something to refract.

Behaviour (validation, sync, offline queue, sharing, scroll-to-today, FX) does not change. This is a visual and structural pass over
`ios/Wayfare/*.swift` only; `WayfareCore`, `WayfareData` and the tests are
untouched.

## Principles

1. **Glass is the control layer, never the content.** Navigation bars,
   toolbars, buttons, the Plan/Budget switch, search and filter controls are
   glass. Trip cards, the budget hero, plan days and expense rows are solid
   surfaces. Apple's guidance is explicit that glass on glass, or glass as a
   content background, muddies both.
2. **Content carries colour.** Each trip already has a stamp tint (peach,
   sky, sage, lilac). Cards, the trip page hero, meters and category bars
   take that tint, as Android's trip-tinted cards do. The glass picks the
   colour up as it scrolls over it.
3. **Use the system, then style it.** Prefer real `NavigationStack` titles,
   `.toolbar`, `ToolbarSpacer`, `.buttonStyle(.glass/.glassProminent)` and
   `Button(role: .close/.confirm)` over hand-drawn chrome. They get scroll-edge
   effects, morphing, accessibility (Reduce Transparency, Increase Contrast)
   and iPad behaviour for free.
4. **One prominent action per surface.** The old rule survives: the accent
   glass (`.glassProminent`) is reserved for the one primary action.
5. **Keep the brand.** Manrope stays, including in navigation titles. Stamps
   are unchanged; they are the app's personality.

## Platform decision

Raise the deployment target from **iOS 17 to iOS 26** and require **Xcode 26**.
The app has not shipped (0.1.0, no App Store build), so there are no iOS 17–25
users to keep, and gating every glass call behind `#available` would double
the view code. `Package.swift` (WayfareCore/WayfareData) keeps its iOS 17
floor: it uses no UI APIs and its tests run on macOS.

If iOS 17–25 support is wanted later, the glass helpers in `Theme.swift` are
the single place to add `#available` fallbacks (material backgrounds).

## Foundations (`Theme.swift`)

| Token | Before | After |
| --- | --- | --- |
| Canvas | White / `#181A1B` | Grouped background: `#F2F2F7`-ish warm grey / near-black, so solid cards and glass both read against it |
| Surface (new) | – | White / `#1F2224`: card and row background |
| Accent | Pastel blue fill + dark label | `glassTint`: a mid blue that holds white text in light and dark, used as the `.glassProminent` tint and app `tint` |
| Radii | 4/8/14/20/32 | Continuous corners. Cards 26, grouped rows 18, fields 14, controls are capsules (system glass shape) |
| Elevation | Three-layer shadow | Removed. Solid cards sit flat on the canvas; glass supplies its own depth |
| Motion | `easeOutStrong` | Kept for reveals; springs (`.smooth`, `.bouncy`) for glass morphs, all off under Reduce Motion |

Components:

- `PrimaryButton` → capsule, `.glassProminent`, large control size.
- `SecondaryButton` → capsule, `.glass`.
- `CircleIconButton` → `.glass` with `.buttonBorderShape(.circle)`; the
  `active` state tints the glass.
- `GlassPill` (new) → small capsule badge for countdowns, "Today", "Next".
- Fields → filled, rounded, no hairline; focus draws an accent ring.
- `ActionBar` → no hairline or opaque band; the button floats in a
  `safeAreaInset` and the scroll edge effect keeps it legible.
- `Notice` → solid tinted surface (info) or red-tinted surface (error).
- `BudgetMeter` → thicker rounded meter that takes the trip's tint.
- Stamp tints move out of `Stamp.swift` as `StampTint.wash` / `.ink` so cards,
  heroes and meters can share them.
- Navigation bars use Manrope for large and inline titles via
  `UINavigationBar.appearance()` title attributes only. Backgrounds are left
  alone so the bar stays glass.

## Screens

### Trips (`TripsScreen.swift`)

- Real large title "Your trips" instead of the hidden bar and custom top nav.
- Top trailing: one glass group with **Join a trip** (ticket) and an
  **Account** menu (Refresh, Sign out).
- Bottom toolbar: a floating `.glassProminent` **New trip** button, trailing,
  after a flexible `ToolbarSpacer`. The dashed "start your next stamp" slot
  moves into the empty state, where it explains itself.
- Unsynced-expenses banner becomes a tinted warning card with a glass button.
- Trip cards: solid surface with a wash of the stamp's tint behind the stamp,
  a countdown `GlassPill`, name, dates and travellers, spend line, tinted meter.
- An active trip gets a larger hero card (stamp, "Day 3 of 8", today's
  allowance) above the other sections, as on Android.
- Past trips stay a passport page of bare stamps.

### Trip page (`TripDetailScreen.swift`)

- Large navigation title = destination (or trip name) with
  `.navigationSubtitle` = dates and phase. The distinct trip name, if any,
  moves into the hero.
- A tinted hero band behind the top of the scroll view (stamp tint fading to
  canvas) so the glass navigation bar refracts trip colour.
- Top trailing glass group: **Travellers & sharing** and the **Options** menu.
- **Floating bottom toolbar** (Android's floating toolbar): the Plan / Budget
  segmented picker on glass, a spacer, and the prominent **+** that adds to
  whichever view is showing. Replaces `TripViewSwitch` and the floating
  "Add expense" button.
- Budget: a solid hero card in the trip tint with the big figure, meter and
  per-day allowance; category breakdown bars in the trip ink; expenses
  grouped by day in inset rounded groups (segmented lists) with category
  glyphs in tinted circles.
- Search and filters: glass circle buttons in a `GlassEffectContainer`; the
  search button morphs into the glass search field (`glassEffectID`).
- Sharing sheet: invite code in a large tinted ticket card, glass **Share
  invite** button, travellers as an inset group.

### Plan (`PlanScreen.swift`)

- Each day is an inset rounded group. The header carries a day badge (number
  in a tinted rounded square), date, a "Today" `GlassPill`, and a glass **+**.
- Today's group gets an accent ring; the next entry's glyph is filled with
  the accent and labelled "Next".
- "Before the trip", "After the trip" and "Not scheduled yet" stay as
  section headings above their groups.

### Forms (`Forms.swift`, `PlanForm.swift`)

- Sheets keep a solid canvas at full height (forms are content), but toolbar
  actions use iOS 26 roles: `Button(role: .close)` / `.cancel` with
  discard confirmation, and the primary action floats as `.glassProminent`.
- Date and time pickers open as medium-detent sheets with no painted
  background, so they get the system glass sheet.
- The plan kind picker becomes a wrapping grid of glass chips; the chosen
  one is tinted.
- "More details" becomes a glass disclosure button.

### Sign in (`AuthScreen.swift`)

- The login photograph fills the screen untouched (the gradient wash goes).
- The form sits on one large glass panel (`.glassEffect(in: .rect(cornerRadius: 32))`).
  This is the one place glass is a container, because the photo is the
  content and the form is the control.
- Sign in / Create account becomes a segmented picker; Google is a glass
  button; secondary links stay plain.

## Phases

1. **Foundations**: deployment target, tokens, buttons, fields, pills,
   meters, nav title fonts. Every screen picks these up immediately.
2. **Trips + trip page**: large titles, toolbars, floating bottom toolbar,
   tinted cards and hero, grouped expenses, search morph.
3. **Plan, forms, sharing, sign in.**
4. **Device pass** (needs a Mac with Xcode 26): build, screenshot every
   screen in light/dark, large text, Reduce Transparency, Increase Contrast,
   Reduce Motion, small iPhone and iPad; tune tint strengths and spacing.

Phases 1–3 can be written without Xcode; phase 4 cannot, and nothing in this
redesign counts as verified until it has been done.

## Not in scope

- New features, data or behaviour changes.
- Tab bar: the app has one root screen, so there is nothing to tab between.
- App icon (iOS 26 layered Icon Composer icon): worth doing before release,
  tracked separately.

## Status

- [x] Phase 1: foundations.
- [x] Phase 2: trips and the trip page.
- [x] Phase 3: plan, forms, sharing, sign in.
- [ ] Phase 4: device pass. Phases 1–3 were written in a Linux environment
  with no Swift toolchain or iOS SDK. The SwiftUI code has not been compiled,
  type-checked, launched or screenshotted. Expect a round of compile fixes
  in Xcode 26 before the visual tuning starts.
