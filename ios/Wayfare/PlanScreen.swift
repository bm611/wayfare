import SwiftUI
import WayfareCore

/// Which half of the trip page is showing.
enum TripView: Hashable {
  case plan, budget

  /// Before and during a trip the plan is what you need; afterwards, what it cost.
  static func initial(for trip: Trip) -> TripView { tripPhase(trip) == .past ? .budget : .plan }
}

/// Plan or Budget: two segments on a soft-cloud track, the chosen one lifted
/// onto the canvas. The web's switch, drawn in the app's own furniture.
struct TripViewSwitch: View {
  @Binding var selection: TripView
  @Environment(\.accessibilityReduceMotion) private var reduceMotion

  var body: some View {
    HStack(spacing: 4) {
      segment(.plan, title: "Plan", symbol: "map")
      segment(.budget, title: "Budget", symbol: "wallet.pass")
    }
    .padding(4)
    .background(Palette.softCloud, in: Capsule())
    .accessibilityElement(children: .contain)
    .accessibilityLabel("Trip view")
  }

  private func segment(_ view: TripView, title: String, symbol: String) -> some View {
    let selected = selection == view
    return Button {
      withAnimation(reduceMotion ? nil : .easeOutStrong(0.2)) { selection = view }
    } label: {
      Label(title, systemImage: symbol).typeStyle(.labelLarge)
        .foregroundStyle(selected ? Palette.ink : Palette.ash)
        .frame(maxWidth: .infinity, minHeight: 44)
        .background {
          if selected {
            Capsule().fill(Palette.canvas).shadow(color: .black.opacity(0.08), radius: 1.5, y: 1)
          }
        }
        .contentShape(Capsule())
    }
    .buttonStyle(.plain)
    .accessibilityAddTraits(selected ? [.isSelected] : [])
  }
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

  var body: some View {
    let layout = layoutPlan(items, startDate: trip.startDate, endDate: trip.endDate)
    let today = Day.today
    let todayInTrip = layout.days.first { $0.date == today && $0.dayNumber != nil }
    let next = todayInTrip.flatMap { nextEntryId($0, now: Self.nowHHMM()) }

    VStack(alignment: .leading, spacing: 28) {
      if let error {
        VStack(alignment: .leading, spacing: 8) {
          Notice(text: "Could not load the plan: \(error)", isError: true)
          Button("Try again", action: onRetry).typeStyle(.labelMedium).tint(Palette.ink)
            .frame(minHeight: 44)
        }
      }

      if items.isEmpty && error == nil { emptyState }

      if !layout.before.isEmpty {
        group("Before the trip") { days(layout.before, today: today, next: next) }
      }
      if !layout.days.isEmpty {
        VStack(alignment: .leading, spacing: 24) { days(layout.days, today: today, next: next) }
      }
      if !layout.after.isEmpty {
        group("After the trip") { days(layout.after, today: today, next: next) }
      }

      if !layout.unscheduled.isEmpty || !items.isEmpty {
        group("Not scheduled yet", addLabel: "Add an idea for later", onAdd: { onAdd(nil) }) {
          if layout.unscheduled.isEmpty {
            Text("Ideas without a date wait here.").typeStyle(.bodyMedium)
              .foregroundStyle(Palette.mute)
          } else {
            VStack(spacing: 0) {
              ForEach(layout.unscheduled) { item in
                EntryRow(entry: PlanEntry(item: item, role: .single, index: 1, span: 1)) {
                  onSelect(item)
                }
              }
            }
          }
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
      Image(systemName: "map").font(.system(size: 24))
        .foregroundStyle(Palette.ash).frame(width: 56, height: 56)
        .background(Palette.softCloud, in: Circle())
      Text("Nothing planned yet").typeStyle(.titleMedium)
      Text("Add flights, stays and things to do, and they fall into place day by day.")
        .typeStyle(.bodyMedium).foregroundStyle(Palette.ash).multilineTextAlignment(.center)
    }.frame(maxWidth: .infinity).padding(.vertical, 24)
  }

  @ViewBuilder
  private func days(_ days: [PlanDay], today: String, next: String?) -> some View {
    ForEach(days) { day in
      DaySection(
        day: day, isToday: day.date == today, next: day.date == today ? next : nil,
        onAdd: { onAdd(day.date) }, onSelect: onSelect
      ).id(Self.anchor(day.date))
    }
  }

  private func group<Content: View>(
    _ title: String, addLabel: String? = nil, onAdd: (() -> Void)? = nil,
    @ViewBuilder content: () -> Content
  ) -> some View {
    VStack(alignment: .leading, spacing: 12) {
      HStack(spacing: 8) {
        Text(title).typeStyle(.headlineSmall).accessibilityAddTraits(.isHeader)
        Spacer(minLength: 8)
        if let addLabel, let onAdd {
          CircleIconButton(symbol: "plus", label: addLabel, action: onAdd)
        }
      }.frame(minHeight: 44)
      VStack(alignment: .leading, spacing: 24) { content() }
    }
  }
}

private struct DaySection: View {
  let day: PlanDay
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

  var body: some View {
    VStack(alignment: .leading, spacing: 4) {
      HStack(alignment: .center, spacing: 8) {
        ViewThatFits(in: .horizontal) {
          HStack(alignment: .firstTextBaseline, spacing: 8) { heading }
          VStack(alignment: .leading, spacing: 2) { heading }
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
        Spacer(minLength: 8)
        CircleIconButton(symbol: "plus", label: "Add to \(label)", action: onAdd)
      }
      if day.entries.isEmpty {
        Text("Nothing planned").typeStyle(.bodyMedium).foregroundStyle(Palette.mute)
          .padding(.bottom, 4)
      } else {
        VStack(spacing: 0) {
          ForEach(day.entries) { entry in
            EntryRow(entry: entry, isNext: entry.id == next) { onSelect(entry.item) }
          }
        }
      }
    }
  }

  @ViewBuilder private var heading: some View {
    if let number = day.dayNumber {
      Text("Day \(number)").typeStyle(.titleLarge)
      Text(label).typeStyle(.bodyMedium).foregroundStyle(Palette.ash)
    } else {
      Text(label).typeStyle(.titleLarge)
    }
    if isToday {
      Text("Today").typeStyle(.labelSmall).foregroundStyle(Palette.accentInk)
        .padding(.horizontal, 6).padding(.vertical, 2)
        .background(Palette.accent.opacity(0.45), in: RoundedRectangle(cornerRadius: Radius.chip))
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
        Image(systemName: item.kind.category.symbol).font(.system(size: 16))
          .foregroundStyle(isNext ? Palette.onAccent : Palette.ink)
          .frame(width: 40, height: 40)
          .background(isNext ? Palette.accent : Palette.softCloud, in: Circle())
          .accessibilityHidden(true)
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
          Text("Next").typeStyle(.labelSmall).foregroundStyle(Palette.accentInk)
        }
      }
      .padding(.vertical, 6).contentShape(Rectangle())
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
