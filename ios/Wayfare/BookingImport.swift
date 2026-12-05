import SwiftUI
import WayfareCore

/// One draft on the review list.
private struct FoundBooking: Identifiable {
  let id = UUID()
  var draft: PlanDraft
  var chosen: Bool
  var duplicate: Bool
}

/// Paste a confirmation email, an itinerary or plain notes; get back the
/// flights, stays and plans in it to look over before they join the plan.
/// A port of the web's `BookingImportSheet.tsx`. Nothing is saved until the
/// traveller says so, and each item can be corrected first in the usual form.
struct BookingImportForm: View {
  @Environment(AppStore.self) private var store
  @Environment(\.dismiss) private var dismiss
  let trip: Trip
  /// The plan as it stands, to spot bookings that are already in it.
  let items: [PlanItem]
  @State private var text = ""
  @State private var found: [FoundBooking]?
  @State private var remark = ""
  @State private var busy = false
  @State private var error: String?
  @State private var editing: PlanEditing?

  private var chosen: [FoundBooking] { found?.filter(\.chosen) ?? [] }
  private var pasted: String { text.trimmingCharacters(in: .whitespacesAndNewlines) }
  private var dirty: Bool { found == nil ? !pasted.isEmpty : !chosen.isEmpty }

  var body: some View {
    NavigationStack {
      ScrollView {
        VStack(alignment: .leading, spacing: 20) {
          if let found {
            review(found)
          } else {
            paste
          }
        }.padding(24).frame(maxWidth: 700).frame(maxWidth: .infinity)
      }.scrollDismissesKeyboard(.interactively).canvasScreen().disabled(busy)
        .safeAreaBar(edge: .bottom, spacing: 0) {
          ActionBar(error: error) { action }
        }
        .navigationTitle(found == nil ? "Paste a booking" : "From your booking")
        .navigationBarTitleDisplayMode(.inline)
        .modifier(FormDismissal(dirty: dirty, busy: busy))
        // The usual item form, on top of the review: "Done" there only corrects the draft.
        .sheet(item: $editing) { PlanItemForm(trip: trip, editing: $0) }
    }
  }

  private var paste: some View {
    VStack(alignment: .leading, spacing: 12) {
      WayfareTextField(
        label: "Confirmation email, itinerary or notes", text: $text,
        prompt: "A flight or hotel confirmation, a ticket, or notes like “Dinner at Ramiro, Sep 4, 20:30”",
        lines: 8...16
      )
      .onChange(of: text) { _, value in
        if value.count > maxBookingText { text = String(value.prefix(maxBookingText)) }
      }
      // Pastes without the system's "allow paste" prompt.
      PasteButton(payloadType: String.self) { strings in
        guard let first = strings.first else { return }
        Task { @MainActor in text = String(first.prefix(maxBookingText)) }
      }
      .buttonBorderShape(.capsule).labelStyle(.titleAndIcon)
      Text(
        "The text goes to Wayfare's AI provider to pick out the details, and isn't kept. You'll check everything before it's added."
      )
      .typeStyle(.bodySmall).foregroundStyle(Palette.ash)
      .fixedSize(horizontal: false, vertical: true)
    }
  }

  @ViewBuilder
  private func review(_ list: [FoundBooking]) -> some View {
    Text(list.isEmpty ? "Nothing to add" : "Found \(bookingSummary(list.map(\.draft.kind)))")
      .typeStyle(.headlineSmall).accessibilityAddTraits(.isHeader)
    if !remark.isEmpty { Notice(text: remark) }
    if list.isEmpty {
      Text(
        remark.isEmpty
          ? "There were no flights, stays or plans in that text that could be read."
          : "There was nothing else to add."
      )
      .typeStyle(.bodyMedium).foregroundStyle(Palette.ash)
      .fixedSize(horizontal: false, vertical: true)
    } else {
      VStack(spacing: 10) {
        ForEach(list) { entry in row(entry) }
      }
      Button("Paste different text", systemImage: "arrow.counterclockwise") { found = nil }
        .typeStyle(.labelMedium).foregroundStyle(Palette.ink)
        .buttonStyle(.glass).buttonBorderShape(.capsule)
    }
  }

  private func row(_ entry: FoundBooking) -> some View {
    let draft = entry.draft
    let place = draftWhere(draft)
    // The form's own rules; the server mends most things, but say so if not.
    let incomplete = !validatePlanDraft(draft).isEmpty
    return HStack(spacing: 12) {
      Button {
        toggle(entry.id)
      } label: {
        HStack(spacing: 12) {
          Image(systemName: entry.chosen ? "checkmark.circle.fill" : "circle")
            .font(.system(size: 22))
            .foregroundStyle(entry.chosen ? Palette.glassTint : Palette.mute)
            .accessibilityHidden(true)
          GlyphBadge(symbol: draft.kind.category.symbol, fill: trip.tint.wash, ink: trip.tint.ink)
          VStack(alignment: .leading, spacing: 2) {
            Text(draft.title).typeStyle(.titleMedium)
              .foregroundStyle(entry.chosen ? Palette.ink : Palette.ash).lineLimit(2)
            Text(draftWhen(draft)).typeStyle(.bodyMedium).foregroundStyle(Palette.ash)
              .monospacedDigit()
            if !place.isEmpty {
              Text(place).typeStyle(.bodyMedium).foregroundStyle(Palette.ash).lineLimit(1)
            }
            if entry.duplicate {
              Text("Already in your plan").typeStyle(.labelSmall).foregroundStyle(Palette.accentInk)
            }
            if incomplete {
              Text("Needs a fix before it can be added").typeStyle(.labelSmall)
                .foregroundStyle(Palette.errorRed)
            }
          }
          Spacer(minLength: 0)
        }.contentShape(Rectangle())
      }
      .buttonStyle(.plain).disabled(incomplete)
      .accessibilityAddTraits(entry.chosen ? [.isSelected] : [])
      .accessibilityHint(entry.chosen ? "Will be added to the plan" : "Won't be added")

      Button {
        editing = PlanEditing(
          item: nil, draft: draft,
          onDone: { corrected in update(entry.id) { $0.draft = corrected; $0.chosen = true } })
      } label: {
        Image(systemName: "pencil").font(.system(size: 15, weight: .semibold))
          .frame(width: 32, height: 32)
      }
      .buttonStyle(.glass).buttonBorderShape(.circle)
      .accessibilityLabel("Edit \(draft.title)")
    }
    .padding(12)
    .surface(radius: Radius.group)
    .overlay(
      RoundedRectangle(cornerRadius: Radius.group, style: .continuous)
        .strokeBorder(entry.chosen ? Palette.glassTint : Palette.hairline, lineWidth: entry.chosen ? 1.5 : 1)
    )
  }

  @ViewBuilder
  private var action: some View {
    if let found {
      if found.isEmpty {
        SecondaryButton(title: "Try different text", icon: "arrow.counterclockwise") {
          self.found = nil
        }
      } else {
        PrimaryButton(
          title: chosen.isEmpty ? "Choose what to add" : "Add \(chosen.count) to plan", busy: busy,
          action: add
        )
        .disabled(chosen.isEmpty)
      }
    } else {
      PrimaryButton(title: "Read booking", busy: busy, action: read)
        .disabled(pasted.isEmpty)
    }
  }

  private func update(_ id: UUID, _ change: (inout FoundBooking) -> Void) {
    guard let index = found?.firstIndex(where: { $0.id == id }) else { return }
    change(&found![index])
  }

  private func toggle(_ id: UUID) {
    update(id) { $0.chosen.toggle() }
  }

  private func read() {
    let request = text
    guard !busy, !pasted.isEmpty else { return }
    busy = true
    error = nil
    Task {
      defer { busy = false }
      do {
        let result = try await store.readBooking(request, tripId: trip.id)
        found = result.drafts.map { draft in
          let duplicate = alreadyPlanned(draft, in: items)
          return FoundBooking(draft: draft, chosen: !duplicate, duplicate: duplicate)
        }
        remark = result.remark
      } catch {
        self.error = error.localizedDescription
      }
    }
  }

  private func add() {
    guard !busy, let list = found else { return }
    let picked = list.filter(\.chosen)
    guard !picked.isEmpty else { return }
    busy = true
    error = nil
    Task {
      defer { busy = false }
      // One at a time, so a failure part-way leaves a list of exactly what's left.
      var remaining = list
      do {
        for entry in picked {
          try await store.savePlanItem(planInput(entry.draft), tripId: trip.id)
          remaining.removeAll { $0.id == entry.id }
        }
        dismiss()
      } catch {
        found = remaining
        self.error = error.localizedDescription
      }
    }
  }
}
