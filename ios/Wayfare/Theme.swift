import SwiftUI
import UIKit
import WayfareCore

/// Shared token-for-token with the native Android theme. One soft pastel accent,
/// one type family, disciplined grayscale for everything else — the passport
/// stamps are meant to carry the colour.
enum Palette {
  /// The one accent, as a glass tint: the fill of `.glassProminent` buttons and
  /// the app's `tint`. A mid blue rather than the old pastel, so white labels
  /// hold their contrast on it in light and dark.
  static let glassTint = Color(light: 0x3E6A93, dark: 0x4A79A6)
  /// Pastel blue wash for selected and "today" states on solid surfaces. Too
  /// light for white text, so anything on it uses ``onAccent``.
  static let accent = Color(light: 0xD7E5F3, dark: 0x2A3D52)
  /// Labels and glyphs sitting on ``accent``.
  static let onAccent = Color(light: 0x1E2B3A, dark: 0xDCE9F6)
  /// The accent as text, icons and meter fills, dark enough to read on a surface.
  static let accentInk = Color(light: 0x3E6A93, dark: 0xA9C8E8)

  /// The grouped background everything sits on. A step off white so solid
  /// cards read against it and glass has something to lift from.
  static let canvas = Color(light: 0xF2F2F5, dark: 0x0E1011)
  /// Solid content: cards, grouped rows, fields.
  static let surface = Color(light: 0xFFFFFF, dark: 0x1C1F21)
  /// A fill inside a surface: glyph circles, meter tracks, skeletons.
  static let softCloud = Color(light: 0xEEEFF2, dark: 0x2A2E31)
  /// Row-to-row dividers inside a grouped surface.
  static let hairline = Color(light: 0xE3E3E8, dark: 0x34383B)

  /// The system's near-black. Roughly 90% of all text, and never pure black.
  static let ink = Color(light: 0x222222, dark: 0xF3F3F2)
  /// Focused input text and one-step-down emphasis.
  static let charcoal = Color(light: 0x3F3F3F, dark: 0xE2E3E3)
  /// Secondary labels and subtitle copy.
  static let ash = Color(light: 0x6A6A6A, dark: 0xB6B9BB)
  /// Disabled controls and low-priority metadata.
  static let mute = Color(light: 0x929292, dark: 0x94999D)
  /// Tertiary strokes and placeholder glyphs.
  static let stone = Color(light: 0xC1C1C1, dark: 0x70777C)

  static let errorRed = Color(light: 0xC13515, dark: 0xFF927D)
  /// Wash behind an error or warning on a solid surface.
  static let errorWash = Color(light: 0xFCEDE9, dark: 0x3A211B)
  static let deepError = Color(hex: 0xB32505)
  /// Legal and informational links — the one non-monochrome link colour.
  static let infoBlue = Color(hex: 0x428BFF)
}

extension Color {
  init(light: UInt32, dark: UInt32) {
    self.init(uiColor: UIColor { traits in
      let hex = traits.userInterfaceStyle == .dark ? dark : light
      return UIColor(red: Double((hex >> 16) & 255) / 255,
                     green: Double((hex >> 8) & 255) / 255,
                     blue: Double(hex & 255) / 255, alpha: 1)
    })
  }

  init(hex: UInt32) {
    self.init(
      red: Double((hex >> 16) & 0xFF) / 255, green: Double((hex >> 8) & 0xFF) / 255,
      blue: Double(hex & 0xFF) / 255)
  }
}

// MARK: - Typography

/// Airbnb Cereal VF is proprietary; Manrope is the closest face already bundled
/// with both clients. Only 500/600/700 are used — the system has no 400-regular,
/// so body copy sits a notch heavier than the platform default.
enum Cereal {
  static let medium = "Manrope-Medium"
  static let semibold = "Manrope-SemiBold"
  static let bold = "Manrope-Bold"
}

/// Mirrors `WayfareTypography` in the Android theme. Sizes are the Compose `sp`
/// values verbatim and `tracking` is its `letterSpacing`; `relativeTo` keeps
/// Dynamic Type working, which `sp` gets for free on Android.
struct TypeStyle {
  let face: String
  let size: CGFloat
  let tracking: CGFloat
  let relativeTo: Font.TextStyle
  var font: Font { .custom(face, size: size, relativeTo: relativeTo) }

  /// Page display, e.g. "Your trips".
  static let displaySmall = TypeStyle(
    face: Cereal.bold, size: 32, tracking: -0.6, relativeTo: .largeTitle)
  /// Section heading.
  static let headlineMedium = TypeStyle(
    face: Cereal.bold, size: 28, tracking: -0.5, relativeTo: .title)
  /// Subsection heading / content divider.
  static let headlineSmall = TypeStyle(
    face: Cereal.semibold, size: 22, tracking: -0.44, relativeTo: .title2)
  /// Listing title.
  static let titleLarge = TypeStyle(
    face: Cereal.semibold, size: 20, tracking: -0.18, relativeTo: .title3)
  /// Subtitle bold: host name, city name.
  static let titleMedium = TypeStyle(
    face: Cereal.semibold, size: 16, tracking: 0, relativeTo: .headline)
  /// Body medium — the system's "regular".
  static let bodyLarge = TypeStyle(
    face: Cereal.medium, size: 16, tracking: 0, relativeTo: .body)
  /// Caption medium: metadata and subtitle lines.
  static let bodyMedium = TypeStyle(
    face: Cereal.medium, size: 14, tracking: 0, relativeTo: .subheadline)
  /// Caption small: dates, micro-metadata.
  static let bodySmall = TypeStyle(
    face: Cereal.medium, size: 13, tracking: 0, relativeTo: .footnote)
  /// Button large.
  static let labelLarge = TypeStyle(
    face: Cereal.medium, size: 16, tracking: 0, relativeTo: .callout)
  /// Caption bold: numeric stats, small-text emphasis.
  static let labelMedium = TypeStyle(
    face: Cereal.semibold, size: 14, tracking: 0, relativeTo: .subheadline)
  /// Compact badge. Sentence case: the system allows no uppercase above 8pt.
  static let labelSmall = TypeStyle(
    face: Cereal.semibold, size: 11, tracking: 0, relativeTo: .caption2)
  /// The one uppercase role in the system: price footnotes and decimal tails.
  static let superscript = TypeStyle(
    face: Cereal.bold, size: 8, tracking: 0.32, relativeTo: .caption2)
}

extension View {
  /// Applies a Compose text style: face, size and tracking together, since
  /// setting the font without its letterSpacing loses half the character.
  func typeStyle(_ style: TypeStyle) -> some View {
    font(style.font).tracking(style.tracking)
  }
}

// MARK: - Radius and surfaces

/// Continuous corners throughout. Controls are capsules or circles, the shapes
/// the system's glass takes, so they are not on this scale.
enum Radius {
  /// Inline tags and day badges.
  static let chip: CGFloat = 8
  /// Inputs and notices.
  static let control: CGFloat = 14
  /// Grouped rows: a day of the plan, a day of expenses.
  static let group: CGFloat = 22
  /// Trip cards and the budget hero.
  static let card: CGFloat = 26
  /// The sign-in glass panel and other extra-large containers.
  static let panel: CGFloat = 32
}

extension View {
  /// The screen's grouped background. Solid cards sit on it; glass floats over it.
  func canvasScreen() -> some View {
    scrollContentBackground(.hidden).background(Palette.canvas).foregroundStyle(Palette.ink)
  }

  /// A root screen: the stamp-tint wash behind everything, so the glass bars
  /// and buttons above it have colour to refract.
  func ambientScreen() -> some View {
    scrollContentBackground(.hidden).background { AmbientBackground() }
      .foregroundStyle(Palette.ink)
  }

  /// A sheet shown at partial height. Nothing is painted behind it, so the
  /// sheet itself is the system's glass; solid fields and cards sit on it.
  func glassSheet() -> some View {
    scrollContentBackground(.hidden).foregroundStyle(Palette.ink)
  }

  /// A solid content surface: no shadow, since depth belongs to the glass.
  func surface(
    _ fill: Color = Palette.surface, radius: CGFloat = Radius.card
  ) -> some View {
    background(fill, in: RoundedRectangle(cornerRadius: radius, style: .continuous))
  }
}

/// The four stamp tints pooled softly at the top and bottom of the canvas,
/// where the glass sits. Static: it never scrolls or drifts, so nothing moves
/// behind text. Under Increase Contrast it gives way to the plain canvas.
struct AmbientBackground: View {
  @Environment(\.colorSchemeContrast) private var contrast
  @Environment(\.colorScheme) private var scheme
  var body: some View {
    ZStack {
      Palette.canvas
      if contrast == .standard {
        pool(.sky, at: UnitPoint(x: 0.95, y: 0), reach: 0.55)
        pool(.lilac, at: UnitPoint(x: 0, y: 0.05), reach: 0.45)
        pool(.peach, at: UnitPoint(x: 1, y: 1), reach: 0.5)
        pool(.sage, at: UnitPoint(x: 0.05, y: 0.95), reach: 0.45)
      }
    }
    .ignoresSafeArea()
    .accessibilityHidden(true)
  }

  /// One tint fading out from a point; `reach` is a share of the screen's height.
  private func pool(_ tint: StampTint, at center: UnitPoint, reach: CGFloat) -> some View {
    GeometryReader { geometry in
      RadialGradient(
        colors: [tint.wash.opacity(scheme == .dark ? 0.55 : 0.75), tint.wash.opacity(0)],
        center: center, startRadius: 0,
        endRadius: max(geometry.size.width, geometry.size.height) * reach)
    }
  }
}

// MARK: - Motion

extension Animation {
  /// A stronger ease-out than the system default. Reserved for content a tap
  /// reveals directly (search, filters) so it reads as an instant response,
  /// not a decorative entrance — mirrors Android's `EaseOutStrong`.
  static func easeOutStrong(_ duration: Double) -> Animation {
    .timingCurve(0.23, 1, 0.32, 1, duration: duration)
  }
}

/// A 1pt hairline. Every card-to-card and row-to-row separation in the system.
struct HairlineDivider: View {
  var body: some View {
    Rectangle().fill(Palette.hairline).frame(height: 1)
  }
}

func money(_ amount: Decimal, _ currency: String = "EUR") -> String {
  let formatter = NumberFormatter()
  formatter.numberStyle = .currency
  formatter.currencyCode = currency
  return formatter.string(from: amount as NSDecimalNumber) ?? "\(amount) \(currency)"
}

/// Whole units for glanceable totals ("€1,600"); cents belong on the trip itself.
func moneyShort(_ amount: Decimal, _ currency: String = "EUR") -> String {
  let formatter = NumberFormatter()
  formatter.numberStyle = .currency
  formatter.currencyCode = currency
  formatter.maximumFractionDigits = 0
  return formatter.string(from: amount as NSDecimalNumber) ?? "\(amount) \(currency)"
}

func phaseLabel(_ trip: Trip) -> String {
  switch tripPhase(trip) {
  case .active(let day, let total): "Day \(day) of \(total)"
  case .upcoming(let days): "In \(days) \(days == 1 ? "day" : "days")"
  case .past: "Past trip"
  case .undated: "Dates open"
  }
}

extension WayfareCore.Category {
  var label: String { rawValue.capitalized }
  var symbol: String {
    switch self {
    case .flights: "airplane"
    case .stays: "bed.double"
    case .food: "fork.knife"
    case .activities: "sun.max"
    case .transport: "tram"
    case .shopping: "bag"
    case .other: "ellipsis.circle"
    }
  }
}

// MARK: - Buttons

/// The accent CTA on prominent glass. One per surface.
struct PrimaryButton: View {
  let title: String
  var busy = false
  var icon: String?
  /// Fill the available width; off for a button that sizes to its label.
  var expand = true
  let action: () -> Void
  var body: some View {
    Button(action: action) {
      HStack(spacing: 8) {
        if busy {
          ProgressView().tint(.white)
        } else {
          if let icon { Image(systemName: icon).font(.system(size: 16, weight: .semibold)) }
          Text(title).typeStyle(.labelLarge)
        }
      }
      .frame(maxWidth: expand ? .infinity : nil).padding(.vertical, 4)
    }
    .buttonStyle(.glassProminent).buttonBorderShape(.capsule).controlSize(.large)
    .tint(Palette.glassTint)
    .accessibilityLabel(title).accessibilityValue(busy ? "Saving" : "")
    .disabled(busy)
  }
}

/// Clear glass with an ink label. Every action that is not the one CTA.
struct SecondaryButton: View {
  let title: String
  var icon: String?
  let action: () -> Void
  var body: some View {
    Button(action: action) {
      HStack(spacing: 8) {
        if let icon { Image(systemName: icon).font(.system(size: 16, weight: .medium)) }
        Text(title).typeStyle(.labelLarge)
      }
      .foregroundStyle(Palette.ink)
      .frame(maxWidth: .infinity).padding(.vertical, 4)
    }
    .buttonStyle(.glass).buttonBorderShape(.capsule).controlSize(.large)
  }
}

/// The circular glass control that recurs throughout: add, search, filters.
/// Drawn with `glassEffect` on a fixed 44pt frame, so the hit target is exact.
struct CircleIconButton: View {
  let symbol: String
  let label: String
  /// A toggle that is on: the glass takes the accent tint and the glyph turns white.
  var active = false
  let action: () -> Void
  var body: some View {
    Button(action: action) {
      Image(systemName: symbol).font(.system(size: 16, weight: .semibold))
        .foregroundStyle(active ? Color.white : Palette.ink)
        .frame(width: 44, height: 44).contentShape(Circle())
    }
    .buttonStyle(.plain)
    .glassEffect(active ? .regular.tint(Palette.glassTint).interactive() : .regular.interactive(), in: .circle)
    .accessibilityLabel(label)
    .accessibilityAddTraits(active ? [.isSelected] : [])
  }
}

/// A small glass capsule: countdowns, "Today", "Next". Tinted glass takes a
/// white label; clear glass keeps ink.
struct GlassPill: View {
  let text: String
  var symbol: String?
  var tint: Color?
  var body: some View {
    HStack(spacing: 4) {
      if let symbol { Image(systemName: symbol).font(.system(size: 10, weight: .bold)) }
      Text(text).typeStyle(.labelSmall)
    }
    .foregroundStyle(tint == nil ? Palette.ink : Color.white)
    .padding(.horizontal, 10).padding(.vertical, 5)
    .glassEffect(tint.map { Glass.regular.tint($0) } ?? .regular, in: .capsule)
  }
}

// MARK: - Feedback

/// Information on a solid wash; errors on a red wash. Content, not chrome, so
/// never glass.
struct Notice: View {
  let text: String
  var isError = false
  var body: some View {
    HStack(alignment: .firstTextBaseline, spacing: 10) {
      Image(systemName: isError ? "exclamationmark.triangle.fill" : "info.circle.fill")
        .font(.system(size: 14, weight: .semibold))
        .foregroundStyle(isError ? Palette.errorRed : Palette.accentInk)
        .accessibilityHidden(true)
      Text(text).typeStyle(.bodyMedium)
        .foregroundStyle(isError ? Palette.errorRed : Palette.charcoal)
        .fixedSize(horizontal: false, vertical: true)
    }
    .frame(maxWidth: .infinity, alignment: .leading).padding(14)
    .surface(isError ? Palette.errorWash : Palette.surface, radius: Radius.control)
    .accessibilityElement(children: .combine)
    .accessibilityAddTraits(.updatesFrequently)
  }
}

// MARK: - Inputs

extension View {
  /// A text input: a solid, filled field with continuous corners. Focus draws
  /// an accent ring; an error draws a red one.
  func fieldChrome(focused: Bool = false, invalid: Bool = false) -> some View {
    padding(.horizontal, 16).frame(maxWidth: .infinity, minHeight: 50, alignment: .leading)
      .surface(radius: Radius.control)
      .overlay(
        RoundedRectangle(cornerRadius: Radius.control, style: .continuous)
          .strokeBorder(
            invalid ? Palette.errorRed : focused ? Palette.glassTint : Color.clear, lineWidth: 1.5))
      .animation(.easeOutStrong(0.15), value: focused)
  }
}

/// A label set above its input, the way the sign-in fields read. The visible
/// label is hidden from VoiceOver because the control inside carries it.
struct LabeledField<Content: View>: View {
  let label: String
  var focused = false
  var error: String?
  @ViewBuilder let content: Content
  var body: some View {
    VStack(alignment: .leading, spacing: 8) {
      Text(label).typeStyle(.labelMedium).foregroundStyle(Palette.ash).accessibilityHidden(true)
        .padding(.leading, 4)
      content.fieldChrome(focused: focused, invalid: error != nil)
      if let error { FieldError(text: error).padding(.leading, 4) }
    }
  }
}

struct WayfareTextField: View {
  let label: String
  @Binding var text: String
  var prompt = ""
  var error: String?
  /// A range makes the field grow vertically. Applied to the field alone, since
  /// a line limit set from outside would also stretch the label above it.
  var lines: ClosedRange<Int>?
  @FocusState private var focused: Bool
  var body: some View {
    LabeledField(label: label, focused: focused, error: error) {
      TextField(
        label, text: $text, prompt: Text(prompt).foregroundStyle(Palette.mute),
        axis: lines == nil ? .horizontal : .vertical
      )
      .lineLimit(lines ?? 1...1)
      .typeStyle(.bodyLarge).foregroundStyle(focused ? Palette.charcoal : Palette.ink)
      .focused($focused)
      .onChange(of: error) { _, message in if message != nil { focused = true } }
      .padding(.vertical, lines == nil ? 0 : 12)
    }
  }
}

/// A choice from a menu, drawn as a field rather than as a tinted control.
struct MenuField<Options: View>: View {
  let label: String
  let value: String
  @ViewBuilder let options: Options
  var body: some View {
    LabeledField(label: label) {
      Menu {
        options
      } label: {
        HStack(spacing: 8) {
          Text(value).typeStyle(.bodyLarge).foregroundStyle(Palette.ink).fixedSize(horizontal: false, vertical: true)
          Spacer(minLength: 8)
          Image(systemName: "chevron.up.chevron.down").font(.system(size: 12, weight: .semibold))
            .foregroundStyle(Palette.ash)
        }
        .frame(minHeight: 50).contentShape(Rectangle())
      }
      .accessibilityLabel(label).accessibilityValue(value)
    }
  }
}

/// A sheet's one primary action, floating at the bottom on glass. A
/// `safeAreaBar`, not an opaque band: content scrolls under it and the scroll
/// edge effect keeps the button legible. An error shows directly above the
/// button that caused it.
struct ActionBar<Content: View>: View {
  var error: String?
  @ViewBuilder let content: Content
  var body: some View {
    VStack(spacing: 12) {
      if let error { Notice(text: error, isError: true) }
      content
    }
    .padding(.horizontal, 24).padding(.top, 8).padding(.bottom, 8)
    .frame(maxWidth: 700)
    .frame(maxWidth: .infinity)
  }
}

// MARK: - Dates

private let months = [
  "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
]

/// "Sep 12", matching `shortDate` in the Android Format.kt. Dates arrive as
/// plain `yyyy-MM-dd` strings, so this parses rather than reformats a Date and
/// cannot drift across time zones.
func shortDate(_ value: String) -> String? {
  let parts = value.split(separator: "-").compactMap { Int($0) }
  guard parts.count == 3, (1...12).contains(parts[1]) else { return nil }
  return "\(months[parts[1] - 1]) \(parts[2])"
}

func dateRange(_ start: String?, _ end: String?) -> String {
  switch (start.flatMap(shortDate), end.flatMap(shortDate)) {
  case (nil, nil): "Dates open"
  case (let start?, nil): "From \(start)"
  case (nil, let end?): "Until \(end)"
  case (let start?, let end?): "\(start) — \(end)"
  }
}

// MARK: - Card furniture

/// A budget meter: a rounded rail that takes the trip's ink, red once over.
struct BudgetMeter: View {
  let spent: Decimal
  let budget: Decimal
  var showLabel = false
  var fill: Color = Palette.accentInk
  var track: Color = Palette.softCloud
  var height: CGFloat = 6
  private var rawRatio: Double {
    guard budget > 0 else { return 0 }
    return max(
      (spent as NSDecimalNumber).doubleValue / (budget as NSDecimalNumber).doubleValue, 0)
  }
  private var ratio: Double {
    min(rawRatio, 1)
  }
  var body: some View {
    VStack(spacing: 8) {
      if showLabel {
        HStack {
          Text("Budget used").typeStyle(.bodySmall).foregroundStyle(Palette.ash)
          Spacer()
          Text("\(Int((rawRatio * 100).rounded()))%")
            .typeStyle(.labelMedium).foregroundStyle(Palette.ash).monospacedDigit()
        }
      }
      GeometryReader { geometry in
        ZStack(alignment: .leading) {
          Capsule().fill(track)
          Capsule().fill(rawRatio > 1 ? Palette.errorRed : fill)
            // A sliver of spend still shows as a dot, not nothing.
            .frame(width: ratio > 0 ? max(height, geometry.size.width * ratio) : 0)
        }
      }
      .frame(height: height)
    }
    .accessibilityElement()
    .accessibilityLabel("Budget progress")
    .accessibilityValue("\(Int((rawRatio * 100).rounded())) percent of budget spent")
  }
}

struct FieldError: View {
  let text: String
  var body: some View {
    Text(text).typeStyle(.bodySmall).foregroundStyle(Palette.errorRed)
      .fixedSize(horizontal: false, vertical: true)
      .accessibilityAddTraits(.updatesFrequently)
  }
}

/// A category or plan-kind glyph in a filled circle. `highlighted` fills it
/// with the accent (the plan's next entry).
struct GlyphBadge: View {
  let symbol: String
  var fill: Color = Palette.softCloud
  var ink: Color = Palette.ink
  var size: CGFloat = 40
  var body: some View {
    Image(systemName: symbol).font(.system(size: size * 0.4, weight: .medium))
      .foregroundStyle(ink)
      .frame(width: size, height: size)
      .background(fill, in: Circle())
      .accessibilityHidden(true)
  }
}

/// A section heading over a grouped surface, with an optional trailing control.
struct SectionHeading<Trailing: View>: View {
  let title: String
  var count: Int?
  @ViewBuilder var trailing: Trailing
  var body: some View {
    HStack(alignment: .center, spacing: 8) {
      Text(title).typeStyle(.headlineSmall).accessibilityAddTraits(.isHeader)
      if let count {
        Text("\(count)").typeStyle(.bodyLarge).foregroundStyle(Palette.ash).monospacedDigit()
      }
      Spacer(minLength: 8)
      trailing
    }
    .frame(minHeight: 44)
  }
}

extension SectionHeading where Trailing == EmptyView {
  init(title: String, count: Int? = nil) {
    self.init(title: title, count: count) { EmptyView() }
  }
}

struct TripLoadingSkeleton: View {
  var body: some View {
    // The shape of a stamp card: the stamp, then the trip's name and dates.
    HStack(spacing: 20) {
      RoundedRectangle(cornerRadius: 18, style: .continuous).fill(Palette.softCloud)
        .frame(width: 104, height: 128)
      VStack(alignment: .leading, spacing: 12) {
        Capsule().fill(Palette.softCloud).frame(width: 80, height: 22)
        RoundedRectangle(cornerRadius: 6).fill(Palette.softCloud).frame(maxWidth: 180).frame(height: 22)
        RoundedRectangle(cornerRadius: 6).fill(Palette.softCloud).frame(width: 110, height: 16)
      }
    }
    .padding(18).frame(maxWidth: .infinity, alignment: .leading)
    .surface()
    .accessibilityElement(children: .ignore).accessibilityLabel("Loading trips")
  }
}
