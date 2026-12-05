import SwiftUI
import WayfareCore

struct TripsScreen: View {
  @Environment(AppStore.self) private var store
  @State private var path: [String] = []
  @State private var newTrip = false
  @State private var joining = false
  @State private var signout = false
  @State private var recovery = false

  private var sections: [(String, [Trip])] {
    ["Under way", "Upcoming trips", "Dates open", "Past trips"].map { title in
      (
        title,
        store.trips.filter { trip in
          switch tripPhase(trip) {
          case .active: title == "Under way"
          case .upcoming: title == "Upcoming trips"
          case .undated: title == "Dates open"
          case .past: title == "Past trips"
          }
        }
      )
    }
  }

  private var unsyncedCount: Int { store.expenses.filter { $0.syncState != .synced }.count }

  var body: some View {
    NavigationStack(path: $path) {
      ScrollView {
        LazyVStack(alignment: .leading, spacing: 16) {
          if let notice = store.notice { Notice(text: notice) }
          if unsyncedCount > 0 { unsyncedBanner }
          if store.loading && store.trips.isEmpty {
            TripLoadingSkeleton()
          } else if store.trips.isEmpty {
            emptyState
          }
          ForEach(sections, id: \.0) { title, trips in
            if !trips.isEmpty {
              SectionHeading(title: title, count: trips.count).padding(.top, 12)
              switch title {
              // A trip under way leads with what today allows.
              case "Under way":
                ForEach(trips) { trip in
                  NavigationLink(value: trip.id) { heroCard(trip) }.buttonStyle(.plain)
                }
              // Finished trips are collected, stamps on a passport page.
              case "Past trips":
                stampPage(trips)
              default:
                ForEach(trips) { trip in
                  NavigationLink(value: trip.id) { tripCard(trip) }.buttonStyle(.plain)
                }
              }
            }
          }
        }
        .padding(.horizontal, 20).padding(.bottom, 24)
        .frame(maxWidth: 700).frame(maxWidth: .infinity)
      }
      .ambientScreen().refreshable { await store.refresh() }
      .navigationTitle("Your trips")
      .navigationBarTitleDisplayMode(.large)
      .toolbar { toolbar }
      .navigationDestination(for: String.self) { TripDetailScreen(tripId: $0) }
      .sheet(isPresented: $newTrip) { TripForm(trip: Trip(), isNew: true) { path.append($0) } }
      .sheet(isPresented: $joining) { JoinForm { path.append($0) } }
      .sheet(isPresented: $recovery) { UnsyncedScreen() }
      .onChange(of: store.pendingInvite, initial: true) { _, code in
        if !code.isEmpty { joining = true }
      }
      .confirmationDialog("Sign out?", isPresented: $signout, titleVisibility: .visible) {
        Button("Sign out and clear this device", role: .destructive) {
          Task { try? await store.signOut() }
        }
      } message: {
        Text(
          "Cached trips and any unsynced expenses will be removed from this device. Sync pending entries first to keep them."
        )
      }
    }
  }

  /// The wordmark on the leading edge, join and account sharing one glass
  /// group on the trailing edge, and the one prominent action, New trip,
  /// floating at the bottom.
  @ToolbarContentBuilder private var toolbar: some ToolbarContent {
    ToolbarItem(placement: .topBarLeading) {
      HStack(spacing: 6) {
        Image(systemName: "airplane.departure").font(.system(size: 15, weight: .semibold))
        Text("wayfare").typeStyle(.titleMedium)
      }
      // The toolbar proposes no width to a bare item, which truncated the
      // wordmark to a sliver; it takes its ideal size instead.
      .fixedSize()
      .foregroundStyle(Palette.accentInk)
      .accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
    }
    .sharedBackgroundVisibility(.hidden)
    ToolbarItemGroup(placement: .topBarTrailing) {
      Button("Join a trip", systemImage: "ticket") { joining = true }
      Menu {
        Button("Refresh", systemImage: "arrow.clockwise") { Task { await store.refresh() } }
        Button("Sign out", systemImage: "rectangle.portrait.and.arrow.right", role: .destructive) {
          signout = true
        }
      } label: {
        Label("Account", systemImage: "person.crop.circle")
      }
    }
    ToolbarSpacer(.flexible, placement: .bottomBar)
    ToolbarItem(placement: .bottomBar) {
      Button { newTrip = true } label: {
        // Not a `Label`: the bottom bar forces labels to icon-only, which hid
        // the words. An explicit stack keeps "New trip" readable.
        HStack(spacing: 6) {
          Image(systemName: "plus").font(.system(size: 15, weight: .semibold))
          Text("New trip").typeStyle(.labelLarge)
        }
        .padding(.horizontal, 6)
      }
      .accessibilityLabel("New trip")
      .buttonStyle(.glassProminent).tint(Palette.glassTint)
    }
  }

  /// Entries that have not reached the server, kept in view until resolved.
  private var unsyncedBanner: some View {
    Button { recovery = true } label: {
      HStack(spacing: 14) {
        GlyphBadge(symbol: "icloud.slash", fill: Palette.surface, ink: Palette.errorRed, size: 40)
        VStack(alignment: .leading, spacing: 2) {
          Text(unsyncedCount == 1 ? "1 expense not synced" : "\(unsyncedCount) expenses not synced")
            .typeStyle(.titleMedium)
          Text("Review them before signing out.").typeStyle(.bodyMedium).foregroundStyle(Palette.ash)
        }
        Spacer(minLength: 8)
        Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold))
          .foregroundStyle(Palette.ash)
      }
      .padding(16).frame(maxWidth: .infinity, alignment: .leading)
      .surface(Palette.errorWash, radius: Radius.group)
      .contentShape(Rectangle())
    }
    .buttonStyle(.plain)
    .accessibilityHint("Opens unsynced expenses")
  }

  /// The empty slot the first stamp will fill: a dashed, tilted stamp outline.
  private var emptyState: some View {
    VStack(spacing: 0) {
      Image(systemName: "plus").font(.system(size: 22, weight: .semibold))
        .foregroundStyle(Palette.accentInk).frame(width: 72, height: 88)
        .background(Palette.accent.opacity(0.5), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(
          RoundedRectangle(cornerRadius: 16, style: .continuous)
            .stroke(Palette.accentInk.opacity(0.5), style: StrokeStyle(lineWidth: 1.5, dash: [4.5, 3])))
        .rotationEffect(.degrees(-4))
        .accessibilityHidden(true)
      Text("Good trips start here").typeStyle(.titleLarge).padding(.top, 22)
      Text("Add a trip, set a budget, and log each cost as it lands. Each one earns a stamp.")
        .typeStyle(.bodyMedium).foregroundStyle(Palette.ash).multilineTextAlignment(.center)
        .padding(.top, 6)
      Button("I have an invite code", systemImage: "ticket") { joining = true }
        .typeStyle(.labelLarge).foregroundStyle(Palette.ink)
        .buttonStyle(.glass).buttonBorderShape(.capsule).controlSize(.large)
        .padding(.top, 18)
    }
    .frame(maxWidth: .infinity).padding(28)
    .surface()
  }

  private func meta(_ trip: Trip) -> String {
    let travellers = store.members.filter { $0.tripId == trip.id }.count
    // An undated trip's section and stamp already say so; don't say it a third time.
    let dated = trip.startDate != nil || trip.endDate != nil
    return [
      dated ? dateRange(trip.startDate, trip.endDate) : nil,
      travellers > 1 ? "\(travellers) travellers" : nil,
    ].compactMap { $0 }.joined(separator: " · ")
  }

  /// A trip card led by its passport stamp, on a wash of the stamp's own tint.
  /// The stamp names the place, so the card names the trip, when it runs,
  /// and what it has cost so far.
  private func tripCard(_ trip: Trip) -> some View {
    let spent = budgetSummary(trip, expenses: store.expensesByTrip[trip.id] ?? []).spent
    let meta = meta(trip)
    let tint = trip.tint
    return HStack(spacing: 20) {
      Stamp(trip: trip)
      VStack(alignment: .leading, spacing: 0) {
        // Past and undated trips sit under a section title that already says
        // so; only a countdown earns the pill.
        if case .upcoming = tripPhase(trip) {
          GlassPill(text: phaseLabel(trip), symbol: "clock", tint: tint.glass).padding(.bottom, 12)
        }
        Text(trip.name).typeStyle(.titleLarge).lineLimit(1)
        if !meta.isEmpty {
          Text(meta).typeStyle(.bodyMedium).foregroundStyle(Palette.ash).lineLimit(1)
            .padding(.top, 4)
        }
        spendLine(trip, spent: spent).padding(.top, 14)
      }
      .frame(maxWidth: .infinity, alignment: .leading)
    }
    .padding(.leading, 16).padding(.trailing, 20).padding(.vertical, 20)
    .background {
      LinearGradient(
        stops: [
          .init(color: tint.wash.opacity(0.85), location: 0),
          .init(color: tint.wash.opacity(0), location: 0.62),
        ], startPoint: .leading, endPoint: .trailing)
    }
    .surface()
    .clipShape(RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
    .contentShape(RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
    .foregroundStyle(Palette.ink)
    .accessibilityElement(children: .ignore)
    .accessibilityLabel("\(trip.name), \(stampLabel(trip)), \(phaseLabel(trip)), \(meta.isEmpty ? "" : "\(meta), ")\(spendText(trip, spent: spent))")
    .accessibilityHint("Opens trip details")
  }

  /// A trip under way, wholly in its tint: the day it is on, what today allows,
  /// and the budget so far.
  private func heroCard(_ trip: Trip) -> some View {
    let summary = budgetSummary(trip, expenses: store.expensesByTrip[trip.id] ?? [])
    let meta = meta(trip)
    let tint = trip.tint
    let over = trip.budget > 0 && summary.remaining < 0
    return VStack(alignment: .leading, spacing: 18) {
      HStack(spacing: 20) {
        Stamp(trip: trip)
        VStack(alignment: .leading, spacing: 6) {
          GlassPill(text: phaseLabel(trip), symbol: "location.fill", tint: tint.glass)
            .padding(.bottom, 6)
          Text(trip.name).typeStyle(.headlineSmall).lineLimit(2)
          if !meta.isEmpty {
            Text(meta).typeStyle(.bodyMedium).foregroundStyle(Palette.charcoal).lineLimit(1)
          }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
      }
      VStack(alignment: .leading, spacing: 10) {
        if !over, let available = summary.availablePerDay {
          // Concatenated Text takes a font, not a type style; tracking is the default's.
          (Text(moneyShort(available, trip.currency)).font(TypeStyle.headlineMedium.font)
            + Text("  left for today").font(TypeStyle.bodyMedium.font))
            .monospacedDigit().lineLimit(1).minimumScaleFactor(0.7)
        } else {
          Text(spendText(trip, spent: summary.spent)).typeStyle(.titleMedium).monospacedDigit()
            .foregroundStyle(over ? Palette.errorRed : Palette.ink)
        }
        if trip.budget > 0 {
          BudgetMeter(
            spent: summary.spent, budget: trip.budget, fill: tint.ink,
            track: Palette.surface.opacity(0.6), height: 8)
          Text(spendText(trip, spent: summary.spent)).typeStyle(.bodySmall)
            .foregroundStyle(Palette.charcoal).monospacedDigit()
        }
      }
      .padding(16).frame(maxWidth: .infinity, alignment: .leading)
      .surface(Palette.surface.opacity(0.7), radius: Radius.group)
    }
    .padding(18)
    .surface(tint.wash)
    .contentShape(RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
    .foregroundStyle(Palette.ink)
    .accessibilityElement(children: .ignore)
    .accessibilityLabel("\(trip.name), \(stampLabel(trip)), \(phaseLabel(trip)), \(meta.isEmpty ? "" : "\(meta), ")\(spendText(trip, spent: summary.spent))")
    .accessibilityHint("Opens trip details")
  }

  /// Spend against budget with a rail when there is both, otherwise whichever
  /// one number there is.
  @ViewBuilder private func spendLine(_ trip: Trip, spent: Decimal) -> some View {
    if trip.budget > 0 && spent > 0 {
      VStack(alignment: .leading, spacing: 8) {
        (Text(moneyShort(spent, trip.currency)).foregroundColor(Palette.ink)
          + Text(" of \(moneyShort(trip.budget, trip.currency))").foregroundColor(Palette.ash))
          .typeStyle(.labelMedium).monospacedDigit().lineLimit(1)
        BudgetMeter(spent: spent, budget: trip.budget, fill: trip.tint.ink)
      }
    } else {
      Text(spendText(trip, spent: spent)).typeStyle(.labelMedium).monospacedDigit()
        .foregroundStyle(spent > 0 ? Palette.ink : Palette.ash).lineLimit(1)
    }
  }

  private func spendText(_ trip: Trip, spent: Decimal) -> String {
    if spent > 0 {
      trip.budget > 0
        ? "\(moneyShort(spent, trip.currency)) of \(moneyShort(trip.budget, trip.currency))"
        : "\(moneyShort(spent, trip.currency)) spent"
    } else if trip.budget > 0 {
      "\(moneyShort(trip.budget, trip.currency)) budget"
    } else {
      "No expenses yet"
    }
  }

  /// Finished trips as a passport page: bare stamps, two across, each with the
  /// trip and its total underneath.
  private func stampPage(_ trips: [Trip]) -> some View {
    LazyVGrid(
      columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)],
      spacing: 8
    ) {
      ForEach(trips) { trip in
        let spent = budgetSummary(trip, expenses: store.expensesByTrip[trip.id] ?? []).spent
        NavigationLink(value: trip.id) {
          VStack(spacing: 12) {
            Stamp(trip: trip)
            VStack(spacing: 2) {
              Text(trip.name).typeStyle(.titleMedium).lineLimit(1)
              Text(spent > 0 ? moneyShort(spent, trip.currency) : "No expenses")
                .typeStyle(.bodySmall).monospacedDigit().foregroundStyle(Palette.ash)
            }
          }
          .frame(maxWidth: .infinity).padding(.vertical, 16)
          .contentShape(Rectangle())
          .foregroundStyle(Palette.ink)
          .accessibilityElement(children: .ignore)
          .accessibilityLabel("\(trip.name), \(stampLabel(trip)), \(spendText(trip, spent: spent))")
          .accessibilityHint("Opens trip details")
        }.buttonStyle(.plain)
      }
    }
    .padding(8)
    .surface()
  }
}

struct JoinForm: View {
  @Environment(AppStore.self) private var store
  @Environment(\.dismiss) private var dismiss
  @State private var code = ""
  @State private var busy = false
  @State private var error: String?
  let onJoin: (String) -> Void
  var body: some View {
    NavigationStack {
      ScrollView {
        VStack(alignment: .leading, spacing: 16) {
          Text("Enter the eight-character code your travel companion sent you.")
            .typeStyle(.bodyMedium).foregroundStyle(Palette.ash)
          WayfareTextField(label: "Invite code", text: $code, error: error)
            .textInputAutocapitalization(.characters).autocorrectionDisabled()
        }.padding(24).frame(maxWidth: 700).frame(maxWidth: .infinity)
      }.glassSheet()
        .safeAreaBar(edge: .bottom, spacing: 0) {
          ActionBar { PrimaryButton(title: "Join trip", busy: busy, action: join) }
        }
        .navigationTitle("Join a trip").navigationBarTitleDisplayMode(.inline)
        .toolbar {
          ToolbarItem(placement: .cancellationAction) {
            Button(role: .cancel) {
              store.pendingInvite = ""
              dismiss()
            }.disabled(busy)
          }
        }
    }.onAppear { code = store.pendingInvite }.interactiveDismissDisabled(busy)
      // One field and one button: a half-height glass sheet, not a full page.
      .presentationDetents([.medium])
  }

  private func join() {
    let clean = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
    guard clean.count == 8, clean.allSatisfy({ $0.isASCII && ($0.isLetter || $0.isNumber) })
    else {
      error = "Enter all eight letters and numbers."
      return
    }
    busy = true
    Task {
      defer { busy = false }
      do {
        let id = try await store.joinTrip(code: clean)
        store.pendingInvite = ""
        dismiss()
        onJoin(id)
      } catch { self.error = error.localizedDescription }
    }
  }
}

// Kept outside trip navigation: removed membership must not hide a failed entry.
struct UnsyncedScreen: View {
  @Environment(AppStore.self) private var store
  @Environment(\.dismiss) private var dismiss
  @State private var deleting: Expense?
  @State private var busy = false
  @State private var error: String?
  var body: some View {
    NavigationStack {
      ScrollView {
        VStack(alignment: .leading, spacing: 12) {
          if let error { Notice(text: error, isError: true) }
          ForEach(store.expenses.filter { $0.syncState != .synced }) { expense in
            let failed = expense.syncState == .failed
            VStack(alignment: .leading, spacing: 10) {
              HStack(spacing: 12) {
                GlyphBadge(
                  symbol: failed ? "exclamationmark.icloud" : "icloud.and.arrow.up",
                  fill: failed ? Palette.errorWash : Palette.softCloud,
                  ink: failed ? Palette.errorRed : Palette.ink)
                VStack(alignment: .leading, spacing: 2) {
                  Text(expense.title).typeStyle(.titleMedium)
                  Text("\(money(expense.amount)) · \(expense.spentOn)")
                    .typeStyle(.bodyMedium).foregroundStyle(Palette.ash).monospacedDigit()
                }
              }
              Text(failed ? "Not saved. Excluded from totals." : "Saved on this device. Waiting to sync.")
                .typeStyle(.bodyMedium)
              if let reason = expense.syncError {
                Text(reason).typeStyle(.bodySmall).foregroundStyle(Palette.ash)
              }
              HStack(spacing: 10) {
                Button("Try again", systemImage: "arrow.clockwise") {
                  run { try await store.retryExpense(expense) }
                }
                .buttonStyle(.glass).buttonBorderShape(.capsule).foregroundStyle(Palette.ink)
                if failed {
                  Button("Discard", systemImage: "trash", role: .destructive) { deleting = expense }
                    .buttonStyle(.glass).buttonBorderShape(.capsule).foregroundStyle(Palette.errorRed)
                }
              }
              .typeStyle(.labelMedium).padding(.top, 2)
            }
            .padding(16).frame(maxWidth: .infinity, alignment: .leading)
            .surface(radius: Radius.group)
          }
        }
        .padding(20).frame(maxWidth: 700).frame(maxWidth: .infinity)
      }.canvasScreen().disabled(busy).navigationTitle("Unsynced expenses")
        .toolbar {
          ToolbarItem(placement: .confirmationAction) {
            Button(role: .close) { dismiss() }.disabled(busy)
          }
        }
        .confirmationDialog(
          "Discard this unsaved expense?",
          isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }),
          titleVisibility: .visible
        ) {
          if let expense = deleting {
            Button("Discard expense", role: .destructive) {
              run { try await store.discardExpense(expense) }
            }
          }
        }
    }.interactiveDismissDisabled(busy)
  }
  private func run(_ action: @escaping () async throws -> Void) {
    busy = true
    Task {
      defer { busy = false }
      do { try await action() } catch { self.error = error.localizedDescription }
    }
  }
}
