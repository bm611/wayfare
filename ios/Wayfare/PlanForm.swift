import SwiftUI
import WayfareCore

/// What the plan sheet opens on: an item to edit, or a new one starting on a day
/// ("" for an idea without a date).
struct PlanEditing: Identifiable {
  let id = UUID()
  var item: PlanItem?
  var date = ""
  /// A new item filled in already, such as one read from a pasted booking.
  var draft: PlanDraft?
  /// Set when the form only corrects a draft: "Done" hands it back here and
  /// nothing is saved.
  var onDone: ((PlanDraft) -> Void)?
}

/// How each kind words its form. Mirrors `FORM` in the web's PlanItemSheet.
private struct PlanFormWords {
  let title: String
  let placeholder: String
  let start: String
  /// nil: the kind has no end (a dinner reservation is a moment).
  let end: String?
  var endDateHint: String?
  /// nil: where it is lives in from/to instead.
  let location: String?

  init(_ kind: PlanKind) {
    switch kind {
    case .flights:
      self.init(
        title: "Flight", placeholder: "Lisbon → Porto", start: "Departs", end: "Arrives",
        endDateHint: "Only if it lands on a later day.", location: nil)
    case .stays:
      self.init(
        title: "Where you're staying", placeholder: "Hotel Avenida", start: "Check-in",
        end: "Check-out", location: "Address")
    case .activities:
      self.init(
        title: "What", placeholder: "Food tour in Alfama", start: "Starts", end: "Ends",
        endDateHint: "Only if it runs over several days.", location: "Where")
    case .transport:
      self.init(
        title: "What", placeholder: "Train to Sintra", start: "Departs", end: "Arrives",
        endDateHint: "Only if it arrives on a later day.", location: nil)
    case .food:
      self.init(
        title: "Where", placeholder: "Taberna da Rua das Flores", start: "Reservation", end: nil,
        location: "Address")
    case .other:
      self.init(
        title: "What", placeholder: "Pick up museum passes", start: "Starts", end: "Ends",
        endDateHint: "Only if it runs over several days.", location: "Where")
    }
  }

  private init(
    title: String, placeholder: String, start: String, end: String?, endDateHint: String? = nil,
    location: String?
  ) {
    self.title = title
    self.placeholder = placeholder
    self.start = start
    self.end = end
    self.endDateHint = endDateHint
    self.location = location
  }
}

/// Detail fields that sit up front; the rest wait behind "More details".
private let mainDetails: [PlanDetailField] = [.airline, .flightNumber, .mode, .from, .to]

private struct DetailMeta {
  let label: String
  let prompt: String
  var limit = 80
}

private func detailLabel(_ field: PlanDetailField) -> DetailMeta {
  switch field {
  case .airline: DetailMeta(label: "Airline", prompt: "TAP")
  case .flightNumber: DetailMeta(label: "Flight number", prompt: "TP 1944")
  case .from: DetailMeta(label: "From", prompt: "Lisbon")
  case .to: DetailMeta(label: "To", prompt: "Porto")
  case .terminal: DetailMeta(label: "Terminal", prompt: "1")
  case .seat: DetailMeta(label: "Seat", prompt: "14A")
  case .mode: DetailMeta(label: "By", prompt: "")
  case .phone: DetailMeta(label: "Phone", prompt: "+351 21 000 0000")
  case .url: DetailMeta(label: "Website", prompt: "https://", limit: 300)
  }
}

private let modes: [(value: String, label: String)] = [
  ("train", "Train"), ("bus", "Bus"), ("car", "Car"), ("ferry", "Ferry"), ("taxi", "Taxi"),
  ("other", "Other"),
]

/// Adds an item to the plan or edits one. The fields follow the kind: a flight
/// number and route for flights, check-in and check-out for stays, a mode for
/// transport. Checks the same rules the database does before it saves.
struct PlanItemForm: View {
  @Environment(AppStore.self) private var store
  @Environment(\.dismiss) private var dismiss
  @Environment(\.dynamicTypeSize) private var textSize
  let trip: Trip
  let item: PlanItem?
  private let onDone: ((PlanDraft) -> Void)?
  private let initial: PlanDraft
  @State private var draft: PlanDraft
  @State private var errors = PlanErrors()
  @State private var lengthErrors: [String: String] = [:]
  @State private var more: Bool
  @State private var busy = false
  @State private var error: String?
  @State private var deleting = false

  init(trip: Trip, editing: PlanEditing) {
    self.trip = trip
    item = editing.item
    onDone = editing.onDone
    let start =
      editing.item.map { PlanDraft($0) } ?? editing.draft
      ?? PlanDraft(kind: .activities, startDate: editing.date)
    initial = start
    _draft = State(initialValue: start)
    // Open "More details" when something is already in it.
    _more = State(
      initialValue: !start.confirmation.isEmpty || !start.note.isEmpty
        || start.details.contains { !mainDetails.contains($0.key) && !$0.value.isEmpty })
  }

  private var words: PlanFormWords { PlanFormWords(draft.kind) }
  private var submitTitle: String {
    onDone != nil ? "Done" : item == nil ? "Add to plan" : "Save changes"
  }
  private var fields: [PlanDetailField] { planDetailFields(draft.kind) }

  var body: some View {
    NavigationStack {
      ScrollView {
        VStack(alignment: .leading, spacing: 20) {
          kindPicker
          WayfareTextField(
            label: words.title, text: $draft.title, prompt: words.placeholder, error: errors.title)
          let upFront = fields.filter { mainDetails.contains($0) }
          if !upFront.isEmpty { pairs(upFront) }
          pair {
            VStack(alignment: .leading, spacing: 6) {
              OptionalDatePicker(title: "\(words.start) date", value: optional(\.startDate))
              if draft.startDate.isEmpty {
                hint("Leave blank to keep it as an idea for later.")
              }
            }
          } and: {
            OptionalTimePicker(
              title: "\(words.start) time", value: $draft.startTime, error: errors.startTime)
          }
          if let end = words.end {
            pair {
              VStack(alignment: .leading, spacing: 6) {
                OptionalDatePicker(
                  title: "\(end) date", value: optional(\.endDate), error: errors.endDate)
                if let note = words.endDateHint { hint(note) }
              }
            } and: {
              OptionalTimePicker(title: "\(end) time", value: $draft.endTime, error: errors.endTime)
            }
          }
          if let location = words.location {
            WayfareTextField(
              label: location, text: $draft.location, prompt: "Street, area or place name",
              error: lengthErrors["location"])
          }
          Button {
            withAnimation(.easeOutStrong(0.2)) { more.toggle() }
          } label: {
            Label(
              more ? "Hide more details" : "More details · booking reference, notes",
              systemImage: more ? "chevron.up" : "chevron.down"
            )
            .typeStyle(.labelMedium).foregroundStyle(Palette.ink)
          }
          .buttonStyle(.glass).buttonBorderShape(.capsule)
          .accessibilityValue(more ? "Expanded" : "Collapsed")
          if more {
            WayfareTextField(
              label: "Booking reference", text: $draft.confirmation, prompt: "ABC123",
              error: lengthErrors["confirmation"]
            ).textInputAutocapitalization(.characters).autocorrectionDisabled()
            let later = fields.filter { !mainDetails.contains($0) }
            if !later.isEmpty { pairs(later) }
            WayfareTextField(
              label: "Note", text: $draft.note, prompt: "Anything you want to remember",
              error: lengthErrors["note"], lines: 3...6)
          }
          if item != nil {
            Button(role: .destructive) {
              deleting = true
            } label: {
              Label("Remove from plan", systemImage: "trash").typeStyle(.labelLarge)
                .foregroundStyle(Palette.errorRed).frame(maxWidth: .infinity).padding(.vertical, 4)
            }
            .buttonStyle(.glass).buttonBorderShape(.capsule).controlSize(.large)
          }
        }.padding(24).frame(maxWidth: 700).frame(maxWidth: .infinity)
      }.scrollDismissesKeyboard(.interactively).canvasScreen().disabled(busy)
        .safeAreaBar(edge: .bottom, spacing: 0) {
          ActionBar(error: error) {
            PrimaryButton(title: submitTitle, busy: busy, action: save)
          }
        }
        .navigationTitle(
          onDone != nil ? "Check the details" : item == nil ? "What's the plan?" : "Change the details")
        .navigationBarTitleDisplayMode(.inline)
        .modifier(FormDismissal(dirty: draft != initial, busy: busy))
        .confirmationDialog(
          "Remove this from the plan?", isPresented: $deleting, titleVisibility: .visible
        ) {
          Button("Remove", role: .destructive, action: remove)
        }
    }
  }

  /// The six kinds as glass chips in one container; the chosen one takes the
  /// accent tint, and the glass flows between them as the choice moves.
  private var kindPicker: some View {
    VStack(alignment: .leading, spacing: 10) {
      Text("Kind").typeStyle(.labelMedium).foregroundStyle(Palette.ash).accessibilityHidden(true)
        .padding(.leading, 4)
      GlassEffectContainer(spacing: 8) {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 112), spacing: 8)], alignment: .leading, spacing: 8) {
          ForEach(PlanKind.allCases, id: \.self) { kind in
            let active = draft.kind == kind
            Button {
              withAnimation(.smooth(duration: 0.25)) { draft.kind = kind }
            } label: {
              Label(kind.category.label, systemImage: kind.category.symbol)
                .typeStyle(.labelMedium).lineLimit(1).minimumScaleFactor(0.8)
                .foregroundStyle(active ? Color.white : Palette.ink)
                .frame(maxWidth: .infinity, minHeight: 44)
                .contentShape(Capsule())
            }
            .buttonStyle(.plain)
            .glassEffect(
              active ? .regular.tint(Palette.glassTint).interactive() : .regular.interactive(),
              in: .capsule)
            .accessibilityLabel("Kind: \(kind.category.label)")
            .accessibilityAddTraits(active ? [.isSelected] : [])
          }
        }
      }
    }
  }

  /// Two fields side by side, or stacked at accessibility text sizes.
  @ViewBuilder
  private func pair<A: View, B: View>(@ViewBuilder _ first: () -> A, @ViewBuilder and second: () -> B)
    -> some View
  {
    if textSize.isAccessibilitySize {
      VStack(alignment: .leading, spacing: 20) { first(); second() }
    } else {
      HStack(alignment: .top, spacing: 12) {
        first().frame(maxWidth: .infinity, alignment: .leading)
        second().frame(maxWidth: .infinity, alignment: .leading)
      }
    }
  }

  /// Detail fields two to a row.
  private func pairs(_ list: [PlanDetailField]) -> some View {
    let columns = textSize.isAccessibilitySize ? 1 : 2
    return LazyVGrid(
      columns: Array(repeating: GridItem(.flexible(), spacing: 12, alignment: .top), count: columns),
      alignment: .leading, spacing: 20
    ) {
      ForEach(list, id: \.self) { detailField($0) }
    }
  }

  @ViewBuilder
  private func detailField(_ field: PlanDetailField) -> some View {
    let meta = detailLabel(field)
    let text = Binding(
      get: { draft.details[field] ?? "" }, set: { draft.details[field] = $0 })
    if field == .mode {
      MenuField(label: meta.label, value: modes.first { $0.value == text.wrappedValue }?.label ?? "Choose…") {
        Picker(meta.label, selection: text) {
          Text("Choose…").tag("")
          ForEach(modes, id: \.value) { Text($0.label).tag($0.value) }
        }
      }
    } else {
      WayfareTextField(
        label: meta.label, text: text, prompt: meta.prompt, error: lengthErrors[field.rawValue]
      )
      .keyboardType(field == .url ? .URL : field == .phone ? .phonePad : .default)
      .textInputAutocapitalization(field == .url ? .never : field == .flightNumber ? .characters : .words)
      .autocorrectionDisabled(field != .from && field != .to)
    }
  }

  private func hint(_ text: String) -> some View {
    Text(text).typeStyle(.bodySmall).foregroundStyle(Palette.ash)
      .fixedSize(horizontal: false, vertical: true)
  }

  /// The date pickers speak `String?`; the draft keeps "" for no date.
  private func optional(_ key: WritableKeyPath<PlanDraft, String>) -> Binding<String?> {
    Binding(
      get: { draft[keyPath: key].isEmpty ? nil : draft[keyPath: key] },
      set: { draft[keyPath: key] = $0 ?? "" })
  }

  /// The database's length limits, which the web form enforces with maxLength.
  private func checkLengths(_ value: PlanDraft) -> [String: String] {
    var found: [String: String] = [:]
    func limit(_ key: String, _ text: String, _ max: Int) {
      if text.trimmingCharacters(in: .whitespacesAndNewlines).count > max {
        found[key] = "Keep it under \(max) characters."
      }
    }
    limit("location", value.location, 200)
    limit("confirmation", value.confirmation, 60)
    limit("note", value.note, 500)
    for field in planDetailFields(value.kind) {
      limit(field.rawValue, value.details[field] ?? "", detailLabel(field).limit)
    }
    return found
  }

  private func save() {
    guard !busy else { return }
    error = nil
    // A kind without an end never keeps one left over from another kind.
    var checked = draft
    if words.end == nil {
      checked.endDate = ""
      checked.endTime = ""
    }
    errors = validatePlanDraft(checked)
    lengthErrors = checkLengths(checked)
    guard errors.isEmpty else { return }
    guard lengthErrors.isEmpty else {
      // An over-long field may sit behind "More details".
      more = true
      return
    }
    if let onDone {
      onDone(checked)
      dismiss()
      return
    }
    perform {
      try await store.savePlanItem(planInput(checked), tripId: trip.id, editing: item?.id)
      dismiss()
    }
  }

  private func remove() {
    guard let item else { return }
    perform {
      try await store.deletePlanItem(item)
      dismiss()
    }
  }

  private func perform(_ action: @escaping () async throws -> Void) {
    guard !busy else { return }
    busy = true
    error = nil
    Task {
      defer { busy = false }
      do { try await action() } catch { self.error = error.localizedDescription }
    }
  }
}

/// A time of day that may be left blank, kept as the "HH:MM" the plan stores.
struct OptionalTimePicker: View {
  let title: String
  @Binding var value: String
  var error: String?
  @State private var open = false
  @State private var selected = Date()

  var body: some View {
    LabeledField(label: title, error: error) {
      Button {
        selected = Self.date(value) ?? Self.date("12:00") ?? Date()
        open = true
      } label: {
        HStack {
          Text(value.isEmpty ? "Add a time" : value).typeStyle(.bodyLarge).monospacedDigit()
          Spacer(minLength: 8)
          Image(systemName: "clock").font(.system(size: 16))
        }.foregroundStyle(value.isEmpty ? Palette.ash : Palette.ink)
          .frame(minHeight: 48).contentShape(Rectangle())
      }.buttonStyle(.plain).accessibilityLabel(title)
        .accessibilityValue(value.isEmpty ? "No time selected" : value)
    }
    .sheet(isPresented: $open) {
      NavigationStack {
        // No painted background: at a partial height the sheet is the system's glass.
        VStack {
          DatePicker(title, selection: $selected, displayedComponents: .hourAndMinute)
            .datePickerStyle(.wheel).labelsHidden()
          Spacer(minLength: 0)
        }.padding(16).frame(maxWidth: .infinity)
          .navigationTitle(title).navigationBarTitleDisplayMode(.inline)
          .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button(role: .cancel) { open = false } }
            ToolbarItem(placement: .confirmationAction) {
              Button(role: .confirm) { value = Self.string(selected); open = false }
                .accessibilityLabel("Use time")
            }
            ToolbarItem(placement: .bottomBar) {
              if !value.isEmpty {
                Button("Clear time", role: .destructive) { value = ""; open = false }
              }
            }
          }
      }.presentationDetents([.medium, .large])
    }
  }

  /// Today at that wall-clock time. Only the hour and minute are ever read back.
  static func date(_ time: String) -> Date? {
    let parts = time.split(separator: ":").compactMap { Int($0) }
    guard parts.count >= 2 else { return nil }
    return Calendar.current.date(bySettingHour: parts[0], minute: parts[1], second: 0, of: Date())
  }

  static func string(_ date: Date) -> String {
    let parts = Calendar.current.dateComponents([.hour, .minute], from: date)
    return String(format: "%02d:%02d", parts.hour ?? 0, parts.minute ?? 0)
  }
}
