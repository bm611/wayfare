import SwiftUI
import WayfareCore

/// Which half of the trip page is showing. The switch itself is a segmented
/// picker in the trip page's floating glass toolbar.
enum TripView: Hashable {
  case plan, budget

  /// Before and during a trip the plan is what you need; afterwards, what it cost.
  static func initial(for trip: Trip) -> TripView { tripPhase(trip) == .past ? .budget : .plan }
}

/// The trip's day-by-day plan: every day of the trip, plus anything before or
/// after it, plus ideas without a date. Lays out with `layoutPlan`, the same
/// rules as the web and Android.
struct PlanSection: View {
  let trip: Trip
  let items: [PlanItem]
  let error: String?
  let onRetry: () -> Void
  /// Add an item starting on this day, or undated when nil.
  let onAdd: (String?) -> Void
  let onSelect: (PlanItem) -> Void
  /// Read flights, stays and plans out of a pasted booking.
  let onImport: () -> Void

  var body: some View {
    let layout = layoutPlan(items, startDate: trip.startDate, endDate: trip.endDate)
    let today = Day.today
    let todayInTrip = layout.days.first { $0.date == today && $0.dayNumber != nil }
    let next = todayInTrip.flatMap { nextEntryId($0, now: Self.nowHHMM()) }

    VStack(alignment: .leading, spacing: 24) {
      if let error {
        VStack(alignment: .leading, spacing: 10) {
          Notice(text: "Could not load the plan: \(error)", isError: true)
          Button("Try again", systemImage: "arrow.clockwise", action: onRetry)
            .typeStyle(.labelMedium).foregroundStyle(Palette.ink)
            .buttonStyle(.glass).buttonBorderShape(.capsule)
        }
      }

      if items.isEmpty && error == nil { emptyState }

      if !layout.before.isEmpty {
        group("Before the trip") { days(layout.before, today: today, next: next) }
      }
      if !layout.days.isEmpty {
        VStack(alignment: .leading, spacing: 16) { days(layout.days, today: today, next: next) }
      }
      if !layout.after.isEmpty {
        group("After the trip") { days(layout.after, today: today, next: next) }
      }

      if !layout.unscheduled.isEmpty || !items.isEmpty {
        group("Not scheduled yet", addLabel: "Add an idea for later", onAdd: { onAdd(nil) }) {
          Group {
            if layout.unscheduled.isEmpty {
              Text("Ideas without a date wait here.").typeStyle(.bodyMedium)
                .foregroundStyle(Palette.mute)
                .frame(maxWidth: .infinity, alignment: .leading).padding(16)
            } else {
              VStack(spacing: 0) {
                ForEach(Array(layout.unscheduled.enumerated()), id: \.element.id) { index, item in
                  if index > 0 { HairlineDivider().padding(.leading, 68) }
                  EntryRow(entry: PlanEntry(item: item, role: .single, index: 1, span: 1)) {
                    onSelect(item)
                  }
                }
              }
              .padding(.vertical, 4)
            }
          }
          .surface(radius: Radius.group)
        }
      }
    }
  }

  static func anchor(_ date: String) -> String { "plan-\(date)" }

  /// The day the plan should open on: today, during the trip, unless today is day 1.
  static func openingDay(for trip: Trip, items: [PlanItem]) -> String? {
    let today = Day.today
    let layout = layoutPlan(items, startDate: trip.startDate, endDate: trip.endDate)
    guard let day = layout.days.first(where: { $0.date == today }), let number = day.dayNumber,
      number != 1
    else { return nil }
    return day.date
  }

  private static func nowHHMM() -> String {
    let parts = Calendar.current.dateComponents([.hour, .minute], from: Date())
    return String(format: "%02d:%02d", parts.hour ?? 0, parts.minute ?? 0)
  }

  private var emptyState: some View {
    VStack(spacing: 10) {
      GlyphBadge(symbol: "map", fill: trip.tint.wash, ink: trip.tint.ink, size: 56)
      Text("Nothing planned yet").typeStyle(.titleMedium)
      Text(
        "Add flights, stays and things to do, and they fall into place day by day. Or paste a confirmation email and Wayfare picks out the details."
      )
      .typeStyle(.bodyMedium).foregroundStyle(Palette.ash).multilineTextAlignment(.center)
      Button("Paste a booking", systemImage: "doc.on.clipboard", action: onImport)
        .typeStyle(.labelMedium).foregroundStyle(Palette.ink)
        .buttonStyle(.glass).buttonBorderShape(.capsule).padding(.top, 6)
    }
    .frame(maxWidth: .infinity).padding(.vertical, 28).padding(.horizontal, 24)
    .surface(radius: Radius.group)
  }

  /// Quiet stretches of a long trip fold into one row each, so only the days
  /// with something happening take up room. Today is never folded, so its
  /// anchor is always there to scroll to.
  @ViewBuilder
  private func days(_ days: [PlanDay], today: String, next: String?) -> some View {
    ForEach(foldPlanDays(days, today: today)) { run in
      switch run {
      case .day(let day):
        DaySection(
          day: day, tint: trip.tint, isToday: day.date == today, next: day.date == today ? next : nil,
          onAdd: { onAdd(day.date) }, onSelect: onSelect
        ).id(Self.anchor(day.date))
      case .quiet(let days, let carrying):
        QuietRun(days: days, summary: quietSummary(carrying)) {
          if let first = days.first { onAdd(first.date) }
        }
      }
    }
  }

  private func group<Content: View>(
    _ title: String, addLabel: String? = nil, onAdd: (() -> Void)? = nil,
    @ViewBuilder content: () -> Content
  ) -> some View {
    VStack(alignment: .leading, spacing: 8) {
      SectionHeading(title: title) {
        if let addLabel, let onAdd {
          CircleIconButton(symbol: "plus", label: addLabel, action: onAdd)
        }
      }
      VStack(alignment: .leading, spacing: 16) { content() }
    }
  }
}

/// "Sat, Sep 5"
private func longDay(_ iso: String) -> String {
  guard let date = Day.date(iso) else { return iso }
  let formatter = DateFormatter()
  formatter.locale = Locale(identifier: "en_US_POSIX")
  formatter.dateFormat = "EEE, MMM d"
  return formatter.string(from: date)
}

/// "Sep 7 – 12", or "Sep 28 – Oct 3" across a month.
private func dayRange(_ from: String, _ to: String) -> String {
  guard let a = Day.date(from), let b = Day.date(to) else { return "\(from) – \(to)" }
  let formatter = DateFormatter()
  formatter.locale = Locale(identifier: "en_US_POSIX")
  formatter.dateFormat = "MMM d"
  let start = formatter.string(from: a)
  formatter.dateFormat = from.prefix(7) == to.prefix(7) ? "d" : "MMM d"
  return "\(start) – \(formatter.string(from: b))"
}

/// A stretch of days with nothing new on them, as one quiet row: "Days 4–9 ·
/// Sep 7 – 12" over "Staying at Hotel Avenida". Tapping it adds to its first day.
private struct QuietRun: View {
  let days: [PlanDay]
  let summary: String
  let onAdd: () -> Void
  @Environment(\.dynamicTypeSize) private var textSize

  var body: some View {
    let first = days.first
    let last = days.last
    let single = days.count == 1
    let numbers: String? = {
      guard let a = first?.dayNumber, let b = last?.dayNumber else { return nil }
      return single ? "Day \(a)" : "Days \(a)–\(b)"
    }()
    let dates: String = {
      guard let first, let last else { return "" }
      return single ? longDay(first.date) : dayRange(first.date, last.date)
    }()
    let shape = RoundedRectangle(cornerRadius: Radius.group, style: .continuous)

    return Button(action: onAdd) {
      HStack(spacing: 12) {
        VStack(alignment: .leading, spacing: 2) {
          HStack(alignment: .firstTextBaseline, spacing: 0) {
            if let numbers { Text("\(numbers) · ").foregroundStyle(Palette.ink) }
            Text(dates).foregroundStyle(Palette.ash)
          }
          Text(summary).typeStyle(.bodyMedium).foregroundStyle(Palette.mute)
            .lineLimit(textSize.isAccessibilitySize ? nil : 1)
        }
        .typeStyle(.bodyLarge)
        .lineLimit(textSize.isAccessibilitySize ? nil : 1)
        Spacer(minLength: 8)
        Image(systemName: "plus").font(.system(size: 15, weight: .semibold))
          .foregroundStyle(Palette.ash)
      }
      .padding(.horizontal, 16).padding(.vertical, 12)
      .frame(maxWidth: .infinity, alignment: .leading)
      .contentShape(shape)
      .overlay { shape.strokeBorder(Palette.hairline, style: StrokeStyle(lineWidth: 1, dash: [4, 4])) }
    }
    .buttonStyle(.plain)
    .accessibilityElement(children: .combine)
    .accessibilityHint(first.map { "Add to \(longDay($0.date))" } ?? "")
  }
}

/// One day as a grouped surface: a badge with the day's number, the date, and
/// the day's entries. Today wears an accent ring.
private struct DaySection: View {
  let day: PlanDay
  let tint: StampTint
  let isToday: Bool
  let next: String?
  let onAdd: () -> Void
  let onSelect: (PlanItem) -> Void

  /// "Sat, Sep 5"
  private var label: String {
    guard let date = Day.date(day.date) else { return day.date }
    let formatter = DateFormatter()
    formatter.locale = Locale(identifier: "en_US_POSIX")
    formatter.dateFormat = "EEE, MMM d"
    return formatter.string(from: date)
  }

  private var shape: RoundedRectangle {
    RoundedRectangle(cornerRadius: Radius.group, style: .continuous)
  }

  var body: some View {
    VStack(alignment: .leading, spacing: 4) {
      HStack(alignment: .center, spacing: 12) {
        badge
        ViewThatFits(in: .horizontal) {
          HStack(alignment: .firstTextBaseline, spacing: 8) { heading }
          VStack(alignment: .leading, spacing: 2) { heading }
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
        Spacer(minLength: 8)
        CircleIconButton(symbol: "plus", label: "Add to \(label)", action: onAdd)
      }
      .padding(.leading, 12).padding(.trailing, 8).padding(.vertical, 8)
      if day.entries.isEmpty {
        Text("Nothing planned").typeStyle(.bodyMedium).foregroundStyle(Palette.mute)
          .padding(.horizontal, 16).padding(.bottom, 12)
      } else {
        VStack(spacing: 0) {
          ForEach(Array(day.entries.enumerated()), id: \.element.id) { index, entry in
            if index > 0 { HairlineDivider().padding(.leading, 68) }
            EntryRow(entry: entry, isNext: entry.id == next) { onSelect(entry.item) }
          }
        }
        .padding(.bottom, 4)
      }
    }
    .background(Palette.surface, in: shape)
    .overlay { if isToday { shape.strokeBorder(Palette.glassTint, lineWidth: 2) } }
  }

  /// The day's number in the trip's tint, or a calendar glyph for a day
  /// outside the trip.
  private var badge: some View {
    Group {
      if let number = day.dayNumber {
        Text("\(number)").typeStyle(.titleMedium).monospacedDigit()
      } else {
        Image(systemName: "calendar").font(.system(size: 15, weight: .semibold))
      }
    }
    .foregroundStyle(isToday ? Color.white : tint.ink)
    .frame(width: 40, height: 40)
    .background(
      isToday ? Palette.glassTint : tint.wash,
      in: RoundedRectangle(cornerRadius: 12, style: .continuous))
    .accessibilityHidden(true)
  }

  @ViewBuilder private var heading: some View {
    if let number = day.dayNumber {
      Text("Day \(number)").typeStyle(.titleLarge)
      Text(label).typeStyle(.bodyMedium).foregroundStyle(Palette.ash)
    } else {
      Text(label).typeStyle(.titleLarge)
    }
    if isToday {
      GlassPill(text: "Today", tint: Palette.glassTint)
    }
  }
}

/// One item on one day: its glyph in a circle, the title, and when and where.
private struct EntryRow: View {
  let entry: PlanEntry
  var isNext = false
  let action: () -> Void
  @Environment(\.dynamicTypeSize) private var textSize

  var body: some View {
    let item = entry.item
    let route: String? = {
      guard let from = item.details.from?.nilIfBlank, let to = item.details.to?.nilIfBlank else {
        return nil
      }
      return "\(from) → \(to)"
    }()
    // A night in the middle of a stay is the backdrop to the day: quieter, and
    // without the address it already showed at check-in.
    let backdrop = entry.role == .middle
    let detail = [entryWhen(entry), backdrop ? nil : route ?? item.location?.nilIfBlank]
      .compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · ")

    return Button(action: action) {
      HStack(spacing: 12) {
        GlyphBadge(
          symbol: item.kind.category.symbol,
          fill: isNext ? Palette.glassTint : Palette.softCloud,
          ink: isNext ? Color.white : backdrop ? Palette.ash : Palette.ink)
        VStack(alignment: .leading, spacing: 2) {
          Text(item.title).typeStyle(backdrop ? .bodyLarge : .titleMedium)
            .foregroundStyle(backdrop ? Palette.ash : Palette.ink)
            .lineLimit(textSize.isAccessibilitySize ? nil : 1)
          if !detail.isEmpty {
            Text(detail).typeStyle(.bodyMedium).foregroundStyle(Palette.ash).monospacedDigit()
              .lineLimit(textSize.isAccessibilitySize ? nil : 1)
          }
        }
        Spacer(minLength: 8)
        if isNext {
          GlassPill(text: "Next", symbol: "arrow.right", tint: Palette.glassTint)
        }
      }
      .padding(.horizontal, 16).padding(.vertical, 10).contentShape(Rectangle())
    }
    .buttonStyle(.plain)
    .accessibilityElement(children: .combine)
    .accessibilityHint("Edit this plan item")
  }
}

extension String {
  /// The string trimmed, or nil when nothing is left.
  var nilIfBlank: String? {
    let trimmed = trimmingCharacters(in: .whitespacesAndNewlines)
    return trimmed.isEmpty ? nil : trimmed
  }
}
