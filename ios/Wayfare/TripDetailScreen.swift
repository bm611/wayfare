import SwiftUI
import WayfareCore

struct TripDetailScreen: View {
  @Environment(AppStore.self) private var store
  @Environment(\.dismiss) private var dismiss
  let tripId: String
  @State private var query = ""
  @State private var category = ""
  @State private var payer = ""
  @State private var searchOpen = false
  @State private var filtersOpen = false
  @State private var budgetInfo = false
  @Environment(\.dynamicTypeSize) private var textSize
  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  @State private var editing: Expense?
  @State private var editTrip = false
  @State private var sharing = false
  @State private var deleting = false
  @State private var busy = false
  /// Plan or Budget; nil until chosen, which opens on the one the trip's phase suits.
  @State private var tripView: TripView?
  @State private var planEditing: PlanEditing?
  /// During the trip the plan opens on today, once, so a later edit never yanks it back.
  @State private var openedPlan = false
  private var trip: Trip? { store.trips.first { $0.id == tripId } }
  private var entries: [Expense] { store.expensesByTrip[tripId] ?? [] }
  private var planItems: [PlanItem] { store.planItemsByTrip[tripId] ?? [] }
  private var filtered: [Expense] {
    entries.filter {
      (category.isEmpty || $0.category.rawValue == category)
        && (payer.isEmpty || $0.userId == payer)
        && (query.isEmpty
          || ($0.title + " " + ($0.note ?? "")).localizedCaseInsensitiveContains(query))
    }.sorted { $0.spentOn == $1.spentOn ? $0.createdAt > $1.createdAt : $0.spentOn > $1.spentOn }
  }

  private let ledgerAnchor = "ledger"

  // A control stays on screen while it is narrowing the ledger, and hiding it
  // clears it, so a search or filter can never keep working out of sight.
  private var showSearch: Bool { searchOpen || !query.isEmpty }
  private var showFilters: Bool { filtersOpen || !category.isEmpty || !payer.isEmpty }

  /// A tap-revealed panel fades and slides in on an ease-out; the exit is
  /// quicker, matching the asymmetric feel of a released control.
  private var revealTransition: AnyTransition {
    reduceMotion
      ? .identity
      : .asymmetric(
        insertion: .opacity.combined(with: .move(edge: .top)).animation(.easeOutStrong(0.18)),
        removal: .opacity.animation(.easeOutStrong(0.14)))
  }

  var body: some View {
    Group {
      if let trip {
        let filtered = filtered
        let days = Dictionary(grouping: filtered, by: \.spentOn)
        let current = tripView ?? TripView.initial(for: trip)
        ScrollViewReader { proxy in
          ScrollView {
            // Deliberately not lazy: with the ledger scrolled into view, growing it
            // (clearing a filter while search is open) sent LazyVStack into an
            // endless placement loop that froze the app. A trip's rows are few.
            VStack(alignment: .leading, spacing: 24) {
              if let notice = store.notice { Notice(text: notice).padding(.horizontal, 24) }
              tripHeader(trip)
              TripViewSwitch(selection: Binding(get: { current }, set: { tripView = $0 }))
                .padding(.horizontal, 24)
              if current == .plan {
                PlanSection(
                  trip: trip, items: planItems, error: store.planError,
                  onRetry: { Task { await store.refresh() } },
                  onAdd: { planEditing = PlanEditing(item: nil, date: $0 ?? "") },
                  onSelect: { planEditing = PlanEditing(item: $0) }
                ).padding(.horizontal, 24)
              } else {
                bookingPanel(trip).padding(.horizontal, 24)
                if entries.contains(where: { $0.syncState != .failed }) {
                  VStack(alignment: .leading, spacing: 12) {
                    Text("Spending by category").typeStyle(.headlineSmall)
                      .accessibilityAddTraits(.isHeader)
                    breakdown(trip) { picked in
                      category = picked.rawValue
                      filtersOpen = true
                      withAnimation(reduceMotion ? nil : .default) { proxy.scrollTo(ledgerAnchor, anchor: .top) }
                    }
                  }.padding(.horizontal, 24)
                }
                VStack(alignment: .leading, spacing: 12) {
                  HStack(spacing: 4) {
                    Text("Expenses").typeStyle(.headlineSmall)
                    Spacer()
                    CircleIconButton(
                      symbol: "magnifyingglass", label: showSearch ? "Hide search" : "Show search",
                      active: showSearch
                    ) {
                      if showSearch {
                        searchOpen = false
                        query = ""
                      } else {
                        searchOpen = true
                      }
                    }
                    CircleIconButton(
                      symbol: "line.3.horizontal.decrease",
                      label: showFilters ? "Hide filters" : "Show filters", active: showFilters
                    ) {
                      if showFilters {
                        filtersOpen = false
                        category = ""
                        payer = ""
                      } else {
                        filtersOpen = true
                      }
                    }
                  }
                  if showSearch { searchField.transition(revealTransition) }
                  if showFilters { filters.transition(revealTransition) }
                }.padding(.horizontal, 24).id(ledgerAnchor)
                if filtered.isEmpty {
                  ledgerEmptyState
                }
                ForEach(
                  Array(days.keys.sorted().reversed()),
                  id: \.self
                ) { day in
                  Text(shortDate(day) ?? day).typeStyle(.labelMedium).foregroundStyle(Palette.ash)
                    .padding(.horizontal, 24).padding(.top, 4)
                  ForEach(days[day] ?? []) { entry in
                    Button {
                      editing = entry
                    } label: {
                      expenseRow(entry, currency: trip.currency)
                    }.buttonStyle(.plain).padding(.horizontal, 24)
                  }
                }
              }
              Spacer(minLength: 8)
            }.frame(maxWidth: 700).frame(maxWidth: .infinity)
          }.refreshable { await store.refresh() }
            .task(id: current) {
              guard current == .plan, !openedPlan else { return }
              openedPlan = true
              guard let day = PlanSection.openingDay(for: trip, items: planItems) else { return }
              // Let the plan lay out before scrolling to a row inside it.
              try? await Task.sleep(for: .milliseconds(60))
              proxy.scrollTo(PlanSection.anchor(day), anchor: .top)
            }
        }
          // An inset rather than an overlay: the ledger scrolls up clear of the
          // button, so the last right-aligned amount is never hidden under it.
          .safeAreaInset(edge: .bottom, alignment: .trailing) {
            // It adds to whichever view is showing.
            PrimaryButton(title: current == .plan ? "Add to plan" : "Add expense", icon: "plus") {
              if current == .plan {
                planEditing = PlanEditing(item: nil, date: defaultPlanDate(trip))
              } else {
                editing = Expense(
                  tripId: tripId, userId: store.userId ?? "", category: .food)
              }
            }
            .frame(minWidth: 170, maxWidth: 300)
            .shadow(color: .black.opacity(0.14), radius: 8, y: 4)
            .padding(.trailing, 24).padding(.bottom, 16)
          }
          .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
              Menu {
                Button("Travellers & sharing", systemImage: "person.2") { sharing = true }
                if trip.userId == store.userId {
                  Button("Edit trip", systemImage: "pencil") { editTrip = true }
                  Button("Delete trip", systemImage: "trash", role: .destructive) {
                    deleting = true
                  }
                }
              } label: {
                Image(systemName: "ellipsis.circle").accessibilityLabel("Trip options")
              }.disabled(busy)
            }
          }
          .sheet(item: $editing) { expense in
            ExpenseForm(
              trip: trip, expense: expense, isNew: !entries.contains { $0.id == expense.id })
          }
          .sheet(item: $planEditing) { PlanItemForm(trip: trip, editing: $0) }
          .sheet(isPresented: $editTrip) { TripForm(trip: trip, isNew: false) { _ in } }
          .sheet(isPresented: $sharing) { SharingScreen(trip: trip) }
          .confirmationDialog(
            "Delete \(trip.name)?", isPresented: $deleting, titleVisibility: .visible
          ) {
            Button("Delete trip, plan and expenses", role: .destructive) {
              perform {
                try await store.deleteTrip(trip)
                dismiss()
              }
            }
          } message: {
            Text("This removes the trip, its plan and its expenses for every traveller, and cannot be undone.")
          }
      } else {
        ContentUnavailableView(
          "Trip unavailable", systemImage: "ticket",
          description: Text("It may have been deleted, or you may no longer be a member."))
      }
    }.canvasScreen().navigationTitle("").navigationBarTitleDisplayMode(.inline)
      .toolbarBackground(Palette.canvas, for: .navigationBar)
      .toolbarBackground(.visible, for: .navigationBar)
  }

  /// Where a new plan item starts: today during the trip, else its first day, else undated.
  private func defaultPlanDate(_ trip: Trip) -> String {
    switch tripPhase(trip) {
    case .active: Day.today
    case .upcoming: trip.startDate ?? ""
    case .past, .undated: ""
    }
  }

  private func tripHeader(_ trip: Trip) -> some View {
    TripIdentity(trip: trip, showPhase: true).padding(.horizontal, 24)
  }

  /// The search pill: full 32pt radius, hairline border, one soft shadow.
  private var searchField: some View {
    HStack(spacing: 10) {
      Image(systemName: "magnifyingglass").font(.system(size: 15, weight: .medium))
        .foregroundStyle(Palette.ink)
      TextField("Search titles and notes", text: $query).typeStyle(.bodyMedium)
        .accessibilityLabel("Search expenses")
    }
    .padding(.horizontal, 16).frame(minHeight: 48)
    .background(Palette.canvas, in: RoundedRectangle(cornerRadius: Radius.pill))
    .overlay(RoundedRectangle(cornerRadius: Radius.pill).stroke(Palette.hairline, lineWidth: 1))
    .shadow(color: .black.opacity(0.04), radius: 3, x: 0, y: 2)
  }

  /// Outlined pills: the system's secondary control, never a filled one.
  private var filters: some View {
    let layout = textSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: 8)) : AnyLayout(HStackLayout(spacing: 8))
    return layout {
      filterMenu(
        label: WayfareCore.Category(rawValue: category)?.label ?? "All categories",
        selection: $category,
        options: [("All categories", "")]
          + WayfareCore.Category.allCases.map { ($0.label, $0.rawValue) })
      let members = store.members.filter { $0.tripId == tripId }
      if members.count > 1 {
        filterMenu(
          label: payer.isEmpty ? "All travellers" : store.name(for: payer),
          selection: $payer,
          options: [("All travellers", "")] + members.map { (store.name(for: $0.userId), $0.userId) }
        )
      }
    }
  }

  private func filterMenu(label: String, selection: Binding<String>, options: [(String, String)])
    -> some View
  {
    Menu {
      Picker("", selection: selection) {
        ForEach(options, id: \.1) { Text($0.0).tag($0.1) }
      }
    } label: {
      HStack(spacing: 6) {
        Text(label).typeStyle(.labelLarge).fixedSize(horizontal: false, vertical: true)
        Image(systemName: "chevron.down").font(.system(size: 12, weight: .medium))
      }
      .foregroundStyle(Palette.ink).frame(maxWidth: .infinity).frame(minHeight: 48)
      .background(Palette.canvas, in: RoundedRectangle(cornerRadius: Radius.panel))
      .overlay(RoundedRectangle(cornerRadius: Radius.panel).stroke(Palette.hairline, lineWidth: 1))
    }
  }

  private func bookingPanel(_ trip: Trip) -> some View {
    let summary = budgetSummary(trip, expenses: entries)
    let hasBudget = trip.budget > 0
    let finished = tripPhase(trip) == .past
    let over = hasBudget && summary.remaining < 0
    let showBalance = hasBudget && !finished
    let title = showBalance ? (over ? "Over budget" : "Left to spend") : "Total spent"
    return VStack(alignment: .leading, spacing: 12) {
      HStack {
        Text(title).typeStyle(.bodyMedium).foregroundStyle(Palette.ash)
        Spacer()
        if store.members.filter({ $0.tripId == tripId }).count > 1 {
          Button { budgetInfo = true } label: {
            Image(systemName: "info.circle").frame(width: 44, height: 44)
          }.accessibilityLabel("About the group budget").tint(Palette.ash)
            .alert("Group budget", isPresented: $budgetInfo) {
              Button("Done", role: .cancel) {}
            } message: { Text("Includes everyone's expenses. This tracks spending, not who owes whom.") }
        }
      }
      Text(money(showBalance ? abs(summary.remaining) : summary.spent, trip.currency))
        .typeStyle(.displaySmall).monospacedDigit().foregroundStyle(over ? Palette.errorRed : Palette.ink)
        .fixedSize(horizontal: false, vertical: true)
      if hasBudget {
        Text(finished
          ? "\(money(abs(summary.remaining), trip.currency)) \(over ? "over" : "under") budget"
          : "\(money(summary.spent, trip.currency)) spent of \(money(trip.budget, trip.currency))")
          .typeStyle(.bodyMedium).foregroundStyle(Palette.ash)
        BudgetMeter(spent: summary.spent, budget: trip.budget, track: Palette.hairline)
      } else if trip.userId == store.userId {
        Button("Set a budget") { editTrip = true }.typeStyle(.labelMedium).tint(Palette.ink)
          .frame(minHeight: 44)
      }
      if !over, let available = summary.availablePerDay, let days = summary.daysLeft {
        Text("\(money(available, trip.currency)) available per day · \(days) \(days == 1 ? "day" : "days") left, including today")
          .typeStyle(.bodyMedium).foregroundStyle(Palette.ash)
      }
      if entries.contains(where: { $0.syncState == .pending }) {
        Text("Includes entries waiting to sync.").typeStyle(.bodySmall).foregroundStyle(Palette.ash)
      }
    }
    .frame(maxWidth: .infinity, alignment: .leading).padding(20)
    .background(Palette.softCloud, in: RoundedRectangle(cornerRadius: Radius.card))
  }

  /// A horizontal bar chart: each category's glyph, label, share and amount
  /// above a bar sized to its share of the total. Bars use the one accent.
  private func breakdown(
    _ trip: Trip, onSelect: @escaping (WayfareCore.Category) -> Void
  ) -> some View {
    let totals = entries.reduce(into: [WayfareCore.Category: Decimal]()) { totals, entry in
      if entry.syncState != .failed { totals[entry.category, default: 0] += entry.amount }
    }
    let groups = WayfareCore.Category.allCases.map { ($0, totals[$0, default: 0]) }
      .filter { $0.1 > 0 }.sorted { $0.1 > $1.1 }
    let total = groups.reduce(Decimal.zero) { $0 + $1.1 }
    return VStack(alignment: .leading, spacing: 4) {
      ForEach(groups, id: \.0) { entry in
        Button {
          onSelect(entry.0)
        } label: {
          // A plain button only hit-tests what it draws; the content shape
          // makes the gap between label and amount tappable too.
          VStack(alignment: .leading, spacing: 8) {
            let layout = textSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: 8)) : AnyLayout(HStackLayout(spacing: 12))
            layout {
              Image(systemName: entry.0.symbol).font(.system(size: 18))
                .foregroundStyle(Palette.ink).frame(width: 24)
              Text(entry.0.label).typeStyle(.bodyLarge)
              Spacer(minLength: 8)
              Text(percentText(entry.1, of: total)).typeStyle(.bodyMedium)
                .foregroundStyle(Palette.ash)
              Text(money(entry.1, trip.currency)).typeStyle(.labelMedium).monospacedDigit()
            }
            Capsule().fill(Palette.softCloud).frame(height: 8)
              .overlay(alignment: .leading) {
                GeometryReader { bar in
                  Capsule().fill(Palette.accentInk)
                    .frame(width: max(8, bar.size.width * share(entry.1, of: total)))
                }
              }
              .accessibilityHidden(true)
          }.padding(.vertical, 8).contentShape(Rectangle())
        }.buttonStyle(.plain).foregroundStyle(Palette.ink)
      }
    }
  }

  private func share(_ amount: Decimal, of total: Decimal) -> CGFloat {
    guard total > 0 else { return 0 }
    return CGFloat((amount as NSDecimalNumber).doubleValue / (total as NSDecimalNumber).doubleValue)
  }

  private func percentText(_ amount: Decimal, of total: Decimal) -> String {
    guard total > 0 else { return "0%" }
    let ratio = (amount as NSDecimalNumber).doubleValue / (total as NSDecimalNumber).doubleValue
    return "\(Int((ratio * 100).rounded()))%"
  }

  private var ledgerEmptyState: some View {
    VStack(spacing: 14) {
      Image(systemName: "wallet.pass").font(.system(size: 24))
        .foregroundStyle(Palette.ash).frame(width: 56, height: 56)
        .background(Palette.softCloud, in: Circle())
      Text(
        entries.isEmpty
          ? "No expenses yet. Add the first one when it lands."
          : "No entries match these filters."
      ).typeStyle(.bodyMedium).foregroundStyle(Palette.ash).multilineTextAlignment(.center)
    }.frame(maxWidth: .infinity).padding(.vertical, 36).padding(.horizontal, 24)
  }

  /// The review-card row: a circular glyph where an avatar would sit, the title
  /// in 16/600, and no border of its own.
  private func expenseRow(_ expense: Expense, currency: String) -> some View {
    let layout = textSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: 8)) : AnyLayout(HStackLayout(spacing: 12))
    return layout {
      Image(systemName: expense.category.symbol).font(.system(size: 16))
        .foregroundStyle(Palette.ink).frame(width: 40, height: 40)
        .background(Palette.softCloud, in: Circle())
      VStack(alignment: .leading, spacing: 2) {
        Text(expense.title).typeStyle(.titleMedium).fixedSize(horizontal: false, vertical: true)
        if expense.syncState != .synced {
          Text(expense.syncState == .failed ? "Not saved · tap to resolve" : "Waiting to sync")
            .typeStyle(.bodySmall)
            .foregroundStyle(expense.syncState == .failed ? Palette.errorRed : Palette.ash)
        }
      }
      if !textSize.isAccessibilitySize { Spacer(minLength: 8) }
      Text(money(expense.amount, currency)).typeStyle(.titleMedium).monospacedDigit()
    }.padding(.vertical, 6).contentShape(Rectangle())
  }

  private func perform(_ action: @escaping () async throws -> Void) {
    busy = true
    Task {
      defer { busy = false }
      do { try await action() } catch { store.notice = error.localizedDescription }
    }
  }
}

struct SharingScreen: View {
  @Environment(AppStore.self) private var store
  @Environment(\.dismiss) private var dismiss
  let trip: Trip
  @State private var removing: Member?
  @State private var busy = false
  @State private var error: String?
  var body: some View {
    NavigationStack {
      List {
        if let code = trip.shareCode {
          Section("Invite code") {
            Text(code).typeStyle(.displaySmall).tracking(4).textSelection(.enabled)
            ShareLink(
              item: "Join \(trip.name) on Wayfare: \(webURL)/join/\(code)\nInvite code: \(code)"
            ) {
              Label("Share invite", systemImage: "square.and.arrow.up").typeStyle(.labelMedium)
            }
          }
        }
        Section("On this trip") {
          ForEach(store.members.filter { $0.tripId == trip.id }) { member in
            HStack(spacing: 12) {
              Text(store.name(for: member.userId).prefix(1).uppercased())
                .typeStyle(.titleMedium).frame(width: 40, height: 40)
                .background(Palette.softCloud, in: Circle())
              VStack(alignment: .leading, spacing: 2) {
                Text(store.name(for: member.userId)).typeStyle(.titleMedium)
                Text(member.role == "owner" ? "Organiser" : "Member").typeStyle(.bodyMedium)
                  .foregroundStyle(Palette.ash)
              }
              Spacer()
              if member.role != "owner",
                trip.userId == store.userId || member.userId == store.userId
              {
                Button(member.userId == store.userId ? "Leave" : "Remove", role: .destructive) {
                  removing = member
                }.typeStyle(.labelMedium).foregroundStyle(Palette.errorRed)
              }
            }
          }
        }
        if let error { Notice(text: error, isError: true) }
      }.canvasScreen().disabled(busy).navigationTitle("Travel companions")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        .confirmationDialog(
          "Remove this traveller?",
          isPresented: Binding(get: { removing != nil }, set: { if !$0 { removing = nil } }),
          titleVisibility: .visible
        ) {
          if let member = removing {
            Button(
              member.userId == store.userId ? "Leave trip" : "Remove traveller", role: .destructive
            ) {
              busy = true
              Task {
                defer { busy = false }
                do {
                  try await store.removeMember(tripId: trip.id, userId: member.userId)
                  await store.refresh()
                  if member.userId == store.userId { dismiss() }
                } catch { self.error = error.localizedDescription }
              }
            }
          }
        } message: {
          Text("They will lose access to this shared ledger.")
        }
    }
  }
  private var webURL: String {
    Bundle.main.object(forInfoDictionaryKey: "WEB_URL") as? String
      ?? "https://getwayfare.netlify.app"
  }
}
