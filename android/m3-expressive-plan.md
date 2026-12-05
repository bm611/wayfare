# Android Material 3 Expressive UI/UX Improvement Plan

Audit and actionable improvement plan for the Wayfare Android app's Material 3 Expressive implementation (`android/app/src/main/java/com/wayfare/app/ui/` and `res/`).

The current foundation is already strong (`MaterialExpressiveTheme`, `MotionScheme.expressive()`, `SchemeTonalSpot` per-trip palettes, variable `Manrope` with `*Emphasized` roles, `SegmentedListItem`, `LargeFlexibleTopAppBar`, `LinearWavyProgressIndicator`, `ContainedLoadingIndicator`, and `fontScale > 1.3f` fallbacks). The items below target concrete visual, ergonomic, and M3 Expressive polish gaps.

---

## 1. High-Impact Visual & Interaction Fixes

### 1.1 Floating Toolbar Backdrop & Single Primary Emphasis
- **File:** `android/app/src/main/java/com/wayfare/app/ui/TripDetailScreen.kt` (`TripToolbar`, lines 345–405)
- **Issue:** `HorizontalFloatingToolbar` uses `toolbarContainerColor = Color.Transparent` and `expandedShadowElevation = 0.dp`, while both the selected `Plan`/`Budget` toggle button and the detached `+` FAB use solid `primary`. Scrolling list cards pass visibly behind the gap between buttons, and the active tab competes with the `+` FAB for primary emphasis.
- **Plan:**
  - Give `HorizontalFloatingToolbar` a tonal container (`surfaceContainerHigh` or `secondaryContainer`) with standard floating elevation so it floats cleanly above scrolling content.
  - Style the active `Plan`/`Budget` segment with a secondary/container emphasis (`primaryContainer` / `onPrimaryContainer` or `secondaryContainer` / `onSecondaryContainer`) so the detached `+` FAB remains the single solid `primary` focal point.

### 1.2 Independent Scroll State & Transitions for `Plan` vs `Budget`
- **File:** `android/app/src/main/java/com/wayfare/app/ui/TripDetailScreen.kt` (`TripDetailContent`, lines 432, 459–480)
- **Issue:** Both `Plan` and `Budget` render inside the same `LazyColumn` and share a single `LazyListState`. Switching tabs preserves the wrong offset (e.g., scrolling to Day 5 in `Plan` and switching to `Budget` drops the user into the middle of the ledger, past `TripHero` and `BudgetPanel`), and the switch is an instant snap. Additionally, `toolbarScroll` (`exitAlwaysScrollBehavior`) can stay hidden if filtering reduces the list to 0–1 items after scrolling down.
- **Plan:**
  - Maintain separate `LazyListState` instances for `Plan` and `Budget` (or wrap the view body in `AnimatedContent` with expressive fade/spatial motion specs).
  - Reset/expand `toolbarScroll` when switching views or when the list can no longer scroll.

### 1.3 `Stamp` Separation on `ActiveTripCard`
- **Files:** `android/app/src/main/java/com/wayfare/app/ui/TripsScreen.kt` (`ActiveTripCard`, lines 306–358), `android/app/src/main/java/com/wayfare/app/ui/Stamp.kt` (lines 59–64)
- **Issue:** `ActiveTripCard` uses `primaryContainer` (e.g., Peach `#FFDBCB`, Sky `#C5E7FF`, Lilac `#E8DDFF`), which is nearly identical to `Stamp`'s `tintColor` (Peach `#FCD5B9`, Sky `#C7E7F9`, Lilac `#E1D8F9`), causing the passport stamp silhouette to blend into the hero card.
- **Plan:**
  - Add a subtle `surfaceContainerLowest` border/mat (`1.5.dp–2.dp`) or light elevation on `Stamp` when rendered on `primaryContainer` so the stamp reads crisply against the hero card.

### 1.4 Remove Redundant Header Metadata on `TripDetailScreen`
- **File:** `android/app/src/main/java/com/wayfare/app/ui/TripDetailScreen.kt` (lines 167–174, 611–651)
- **Issue:** `LargeFlexibleTopAppBar` subtitle displays `dateRange · phaseLabel`, and `TripHero` immediately below repeats `phaseLabel` and `dateRange` (or uses `dateRange` as the headline when `destination` is blank).
- **Plan:**
  - Keep the top bar subtitle focused on `destination` (falling back to `dateRange`) and avoid duplicating it in `TripHero`.
  - Make the `"Just you"` / `"N travellers"` indicator in `TripHero` a tappable tonal pill/chip that opens `ShareTripSheet`.

### 1.5 Match Cold-Start Window Chrome to M3 Surface Tokens
- **Files:** `android/app/src/main/res/values/styles.xml` (lines 10–12), `android/app/src/main/res/values-night/styles.xml` (lines 9–11)
- **Issue:** Window and system bar colors are still `#FFFFFF` (light) and `#181A1B` (dark) from an older theme, whereas `BrandLight.surface` is `#F7F9FF` and `BrandDark.surface` is `#101418`, causing a launch color flash.
- **Plan:**
  - Update `windowBackground`, `statusBarColor`, and `navigationBarColor` to `#F7F9FF` (light) and `#101418` (dark).

---

## 2. Typography, Motion & M3 Expressive Polish

### 2.1 Sharpen Body vs. Title Weight Hierarchy & Add Tabular Numerals
- **File:** `android/app/src/main/java/com/wayfare/app/ui/Theme.kt` (lines 36–88)
- **Issue:** `Manrope` loads weight `400`, but `bodyLarge`, `bodyMedium`, and `bodySmall` are all set to `500`, leaving `400` unused and reducing contrast against `title*` (`600`) and `body*Emphasized` (`600`). Monetary figures also omit tabular numerals (`tnum`).
- **Plan:**
  - Set `bodyLarge`, `bodyMedium`, and `bodySmall` to weight `400` so titles (`600`) and emphasized roles (`700–800`) create clear hierarchy.
  - Apply `fontFeatureSettings = "tnum"` on monetary readouts (`BudgetPanel`, `StatTile`, `ExpenseDay`, `CategoryBreakdown`, `ActiveTripCard`).

### 2.2 Motion Restraint & Complete `reducedMotion()` Coverage
- **Files:** `android/app/src/main/java/com/wayfare/app/ui/PlanScreen.kt` (lines 239–240, 279), `android/app/src/main/java/com/wayfare/app/ui/Stamp.kt` (lines 112–120)
- **Issue:**
  - On Today in `PlanScreen`, both `DayBadge` (20s/rev) and the `"Next"` `PlanEntryItem` (12s/rev) spin continuously at different speeds in the same viewport.
  - In `Stamp.kt`, the `breathing` infinite transition ignores `reducedMotion()`, and `press` / `inked` use raw `tween()` instead of `MaterialTheme.motionScheme`.
- **Plan:**
  - Keep continuous rotation on a single focal anchor per viewport (either `"Next"` or `DayBadge`, not both).
  - Respect `reducedMotion()` for `Stamp`'s `breathing` animation, and migrate `press` / `inked` to `MaterialTheme.motionScheme.defaultSpatialSpec()` / `defaultEffectsSpec()`.

### 2.3 Top Bar Action Consistency & Discoverability on `TripsScreen`
- **File:** `android/app/src/main/java/com/wayfare/app/ui/TripsScreen.kt` (lines 116–138)
- **Issue:** `navigationIcon` places a non-clickable solid `primary` `BrandMark` in the top-left (competing with `ActiveTripCard` and the FAB), while `actions` mixes a `Cookie7Sided` `secondaryContainer` button with a circular `surfaceContainerHighest` button. The `ConfirmationNumber` ticket icon for "Join a trip" has no label or tooltip.
- **Plan:**
  - Align the shape and tonal styling of top bar action buttons.
  - Add a `TooltipBox` (and consider `Icons.Outlined.GroupAdd` or a labeled tonal button) so "Join a trip" is immediately discoverable.

### 2.4 Equalize Paired `StampTile` Heights on Large Fonts
- **File:** `android/app/src/main/java/com/wayfare/app/ui/TripsScreen.kt` (lines 216–222)
- **Issue:** Side-by-side past-trip tiles can become uneven in height when `"No expenses"` wraps under large font scales.
- **Plan:**
  - Apply `Modifier.height(IntrinsicSize.Max)` on the pair `Row` and `Modifier.fillMaxHeight()` on each `StampTile`.

---

## 3. Ledger, Forms & Mobile Ergonomics

### 3.1 Daily Subtotals, Interactive Category Breakdown & Filter Recovery
- **File:** `android/app/src/main/java/com/wayfare/app/ui/TripDetailScreen.kt` (lines 575–581, 741–847)
- **Plan:**
  - Show a right-aligned daily subtotal across from `dayLabel(date)` in `ExpenseDay`.
  - In `CategoryBreakdown`, highlight the currently filtered category, support tapping again to clear, and animate bar widths (`share`) with `animateFloatAsState` using `MaterialTheme.motionScheme.defaultSpatialSpec()`.
  - Add a `"Clear filters"` `SecondaryButton` inside the `"Nothing matches"` `EmptyState`.

### 3.2 Auth & Form Keyboard / Picker Ergonomics
- **Files:** `android/app/src/main/java/com/wayfare/app/ui/AuthScreen.kt` (lines 159–241), `android/app/src/main/java/com/wayfare/app/ui/Forms.kt` (lines 384–430, 479–513, 601–628), `android/app/src/main/java/com/wayfare/app/ui/TripDetailScreen.kt` (lines 895–899)
- **Plan:**
  - **Password visibility toggle:** Add show/hide eye icon buttons (`Visibility` / `VisibilityOff`) on password fields in `AuthScreen` and `RecoveryScreen`.
  - **Keyboard actions:** Extend `WayfareInput` with `keyboardActions` so IME `Done` submits in `AuthScreen` / `RecoveryScreen`, and wire `ImeAction.Next` across form sheet fields.
  - **`TimeField` dialog:** Replace the bare `AlertDialog` wrapper around `TimePicker` with a scrollable/compact-safe M3 time picker dialog that also supports switching to `TimeInput` (keyboard entry for exact flight/train times).
  - **`FormSheet` max width:** Use M3's `640.dp` max sheet width instead of `Dp.Unspecified` so sheets don't stretch full-width on tablets and landscape screens.
  - **`ModeSwitch` truncation:** Add `overflow = TextOverflow.Ellipsis` (or `TextAutoSize`) to `ModeSwitch` labels so `"Create account"` never clips at large font scales.
  - **Tap-to-copy invite code:** Make the invite code block in `ShareTripSheet` tappable to copy to clipboard with brief visual feedback.

### 3.3 Restrained Haptic Feedback
- **Files:** `TripDetailScreen.kt`, `PlanScreen.kt`, `Forms.kt`
- **Plan:**
  - Add subtle `LocalHapticFeedback` cues on `Plan`/`Budget` segment switches, filter chip toggles, and destructive confirmations to pair with M3 Expressive's spring motion.

---

## Suggested Implementation Order

1. **Phase 1 (Quick wins & visual fixes):** Cold-start `styles.xml` colors, `Stamp` border/separation on `ActiveTripCard`, `Theme.kt` body weights (`400`) + `tnum`, `StampTile` equal row heights, `reducedMotion()` in `Stamp.kt`, single-spin anchor on `PlanScreen`.
2. **Phase 2 (Navigation & toolbar architecture):** `TripToolbar` tonal container + single primary FAB, separate `LazyListState` + `AnimatedContent` for `Plan`/`Budget`, deduplicated `TripHero` + tappable travellers chip, `TripsScreen` top bar polish.
3. **Phase 3 (Ledger & form ergonomics):** Daily subtotals, interactive `CategoryBreakdown`, `"Clear filters"` empty state, password visibility toggle, `keyboardActions`, `TimeInput` toggle, `FormSheet` max width, tap-to-copy invite code, and haptics.
