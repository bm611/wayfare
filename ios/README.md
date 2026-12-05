# Wayfare for iOS

Native SwiftUI implementation of the Kotlin Android app, targeting iOS 26+ on iPhone and iPad and designed in Liquid Glass (see `redesign.md`). No WebView, React Native, or embedded web app. Uses the same Supabase tables, membership policies, Auth, and Netlify stamp endpoint as Android/web; no database migration is needed.

## Open and run

1. Install full **Xcode 26 or later**, including an iOS simulator runtime. Command Line Tools alone cannot build or run iOS apps.
2. Copy `Config/Local.xcconfig.example` to `Config/Local.xcconfig`. Set `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` to the same public values used by Android/web. Keep the `https:/$()/` syntax: ordinary `//` begins an xcconfig comment. Never use a service-role key.
3. Open `ios/Wayfare.xcodeproj`, choose the **Wayfare** scheme and an iPhone simulator, and Run. For a physical device, select your team under Signing & Capabilities. The provisional bundle ID is `com.wayfare.app.ios`.
4. In Supabase's redirect allowlist, allow `wayfare-ios://auth` before testing confirmation, recovery, and Google sign-in. Google uses the existing Supabase provider through Apple's `ASWebAuthenticationSession` with PKCE. No Google client secret belongs in the app.

To build, install, and launch on a trusted physical iPhone or iPad over USB,
sign into Xcode, select your Personal Team for the Wayfare target under Signing
& Capabilities, enable Developer Mode on the device, then run:

```sh
npm run ios:devices
npm run ios:device
```

Pass a device name or identifier when more than one is paired:

```sh
npm run ios:device -- "My iPhone"
```

The generated Xcode project is checked in. If adding source files, regenerate it from the repository root with:

```sh
xcodegen generate --spec ios/project.yml
```

## Implemented

- Email/password sign-in, signup, confirmation resend, recovery, Google OAuth, Keychain session restoration, and sign-out.
- Active/upcoming/undated/past trips, creation/editing/deletion, optional dates and budgets, passport-stamp display, pull-to-refresh.
- A **Plan / Budget** switch on the trip page, opening on Plan before and during a trip and on Budget afterwards. The plan shows every day of the trip, plus *Before the trip*, *After the trip* and *Not scheduled yet*; stays appear on check-in, each night and check-out, and overnight flights on both days. During the trip it opens on today and marks the next item. The add/edit sheet's fields follow the kind (flight number and route, check-in and check-out, transport mode) and check the database's rules. The layout and form rules in `Sources/WayfareCore/Plan.swift` are a port of the web's `src/lib/plan.ts` and share its test fixtures. Plan edits need connectivity; the plan is cached for offline reading. **Paste a booking** (toolbar on the Plan view, and on an empty plan) sends a confirmation email or notes to the web's `/api/read-booking` endpoint (`BOOKING_ENDPOINT` in `Config/App.xcconfig`) and lists the flights, stays and plans it found to tick, correct in the usual form and add; `Sources/WayfareCore/Booking.swift` ports the review half of `src/lib/booking.ts`.
- Expense creation/editing/deletion, seven categories, notes, date groups, title/note search, category and traveller filters.
- Decimal ledger arithmetic, daily averages and remaining allowance, 30 payment currencies, 12-hour FX cache, explicitly labelled offline estimates, and preserved historical FX rates.
- Invite-code redemption, native share sheet, travellers, owner removal and member leave. Other travellers' expenses are read-only in the UI.
- Account-scoped cached data and atomically persisted expense queue; UUID reconciliation prevents duplicate inserts after ambiguous responses. Failed entries remain accessible from the trips screen even if membership is removed.
- Liquid Glass throughout: large navigation titles, glass toolbars, a floating Plan / Budget toolbar on the trip page, glass buttons and chips, and trip cards and pages tinted with each trip's stamp colour. Native forms, date pickers, destructive-action confirmations, unsaved-change protection and Dynamic Type.

## Boundaries and outstanding device verification

This is an initial native port, not an App Store-ready or visually verified release. Development was performed on a Mac with Command Line Tools but **without full Xcode or an iOS simulator**. Core/data code compiles on macOS; the SwiftUI source has been syntax-checked but has not been iOS SDK typechecked, launched, or screenshot-reviewed. Live Supabase/Google flows have not been exercised and no shared backend configuration was changed.

- Offline **new expense creation** is supported. Editing/deleting saved expenses and trip/membership mutations require connectivity. The queue retries on refresh, network reconnect while running, and every 30 seconds while foregrounded. It does **not** promise background execution after iOS suspends/terminates the app. Reopen Wayfare to sync. Sign-out explicitly clears local data, including pending entries, after confirmation.
- HTTPS invite links retain the web fallback. Users can enter the share code in iOS. `wayfare-ios://join/ABCDEFGH` opens the native join form and preserves the invite through login. Verified HTTPS Universal Links still require your Apple Team ID, an Associated Domains entitlement, and a hosted `apple-app-site-association` file; these were not guessed or deployed.
- Each trip card carries a passport stamp drawn by the backend as SVG path data and rendered natively (`Stamp.swift`); it shows blank until the drawing lands, and foreground refresh picks up completed stamps. Layout follows Android's screen structure but uses native iOS controls/system typography, not pixel-identical Compose rendering.
- Store distribution still needs an app icon, signing, privacy/App Store declarations, account-deletion review, and review of Apple's sign-in requirements. No release, deployment, or production write was performed.

Before beta distribution, run on a small iPhone and iPad with large text, inspect screenshots of auth/trips/detail/forms/failed sync, and exercise:

1. Signup → email confirmation → login → app restart → password recovery; Google login and cancellation.
2. Create/join a trip with two staging accounts; compare expenses and totals against Android/web; verify backend permission denial for non-members.
3. Record a non-EUR expense offline, terminate/reopen, reconnect, and verify exactly one server row. Revoke membership with an entry queued, then confirm a failed entry is retained.
4. Edit only a historical expense's note and confirm amount/FX stay unchanged. Test dates around local midnight and DST, over-budget trips, invalid input, and failed saves.

## Local checks

From the repository root:

```sh
TZ=Europe/Amsterdam swift test --package-path ios
swiftc -frontend -parse ios/Wayfare/*.swift ios/Wayfare/Data/*.swift
plutil -lint ios/Config/Info.plist ios/Wayfare.xcodeproj/project.pbxproj
```

Tests use isolated temporary directories, in-memory session storage, and a mocked URLSession; they neither contact Supabase nor touch the real Keychain. The explicit Swift Testing package supports this Command Line Tools installation, which lacks the bundled Testing module; newer toolchains may emit its deprecation warning.

With full Xcode selected:

```sh
xcodebuild -project ios/Wayfare.xcodeproj -scheme Wayfare \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath ios/DerivedData CODE_SIGNING_ALLOWED=NO build
```
