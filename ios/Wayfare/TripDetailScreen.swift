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
  @State private var importing = false
  /// During the trip the plan opens on today, once, so a later edit never yanks it back.
  @State private var openedPlan = false
  @Namespace private var glass
  private var trip: Trip? { store.trips.first { $0.id == tripId } }
  private var entries: [Expense] { store.expensesByTrip[tripId] ?? [] }
  private var planItems: [PlanItem] { store.planItemsByTrip[tripId] ?? [] }
  private var travellers: Int { store.members.filter { $0.tripId == tripId }.count }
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

  /// Glass morphs on a spring; nothing moves under Reduce Motion.
  private var morph: Animation? { reduceMotion ? nil : .smooth(duration: 0.32) }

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
            VStack(alignment: .leading, spacing: 20) {
              if let notice = store.notice { Notice(text: notice) }
              tripHero(trip)
              if current == .plan {
                PlanSection(
                  trip: trip, items: planItems, error: store.planError,
                  onRetry: { Task { await store.refresh() } },
                  onAdd: { planEditing = PlanEditing(item: nil, date: $0 ?? "") },
                  onSelect: { planEditing = PlanEditing(item: $0) },
                  onImport: { importing = true }
                )
              } else {
                budgetHero(trip)
                if entries.contains(where: { $0.syncState != .failed }) {
                  VStack(alignment: .leading, spacing: 8) {
                    SectionHeading(title: "Spending by category")
                    breakdown(trip) { picked in
                      category = picked.rawValue
                      filtersOpen = true
                      withAnimation(reduceMotion ? nil : .default) { proxy.scrollTo(ledgerAnchor, anchor: .top) }
                    }
                  }
                }
                ledgerControls.id(ledgerAnchor)
                if filtered.isEmpty {
                  ledgerEmptyState
                }
                ForEach(Array(days.keys.sorted().reversed()), id: \.self) { day in
                  ledgerDay(day, entries: days[day] ?? [], currency: trip.currency)
                }
              }
            }
            .padding(.horizontal, 20).padding(.bottom, 24)
            .frame(maxWidth: 700).frame(maxWidth: .infinity)
          }
          .refreshable { await store.refresh() }
          .background(alignment: .top) { heroWash(trip) }
          .task(id: current) {
            guard current == .plan, !openedPlan else { return }
            openedPlan = true
            guard let day = PlanSection.openingDay(for: trip, items: planItems) else { return }
            // Let the plan lay out before scrolling to a row inside it.
            try? await Task.sleep(for: .milliseconds(60))
            proxy.scrollTo(PlanSection.anchor(day), anchor: .top)
          }
        }
        .navigationTitle(title(trip))
        .navigationSubtitle("\(dateRange(trip.startDate, trip.endDate))")
        .navigationBarTitleDisplayMode(.large)
        .toolbar { toolbar(trip, current: current) }
        .sheet(item: $editing) { expense in
          ExpenseForm(
            trip: trip, expense: expense, isNew: !entries.contains { $0.id == expense.id })
        }
        .sheet(item: $planEditing) { PlanItemForm(trip: trip, editing: $0) }
        .sheet(isPresented: $importing) { BookingImportForm(trip: trip, items: planItems) }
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
    }.canvasScreen()
  }

  /// The place leads; the trip's own name follows in the hero when it differs.
  private func title(_ trip: Trip) -> String {
    trip.destination?.nilIfBlank ?? trip.name
  }

  /// Sharing and the trip's options share one glass group at the top. At the
  /// bottom floats the trip's toolbar: the Plan / Budget switch on glass, and
  /// the prominent add that adds to whichever view is showing.
  @ToolbarContentBuilder
  private func toolbar(_ trip: Trip, current: TripView) -> some ToolbarContent {
    ToolbarItemGroup(placement: .topBarTrailing) {
      Button("Travellers & sharing", systemImage: travellers > 1 ? "person.2" : "person.badge.plus") {
        sharing = true
      }
      if trip.userId == store.userId {
        Menu {
          Button("Edit trip", systemImage: "pencil") { editTrip = true }
          Button("Delete trip", systemImage: "trash", role: .destructive) { deleting = true }
        } label: {
          Label("Trip options", systemImage: "ellipsis")
        }
        .disabled(busy)
      }
    }
    ToolbarItem(placement: .bottomBar) {
      Picker("Trip view", selection: Binding(get: { current }, set: { tripView = $0 })) {
        Text("Plan").tag(TripView.plan)
        Text("Budget").tag(TripView.budget)
      }
      .pickerStyle(.segmented)
      .frame(minWidth: 180, maxWidth: 240)
    }
    ToolbarSpacer(.flexible, placement: .bottomBar)
    // Reading a pasted booking belongs to the plan, so it steps aside on Budget.
    // It reads the booking with AI, so it wears the sparkle in the trip's colours.
    if current == .plan {
      ToolbarItem(placement: .bottomBar) {
        Button { importing = true } label: {
          Label {
            Text("Paste a booking")
          } icon: {
            Image(systemName: "sparkles").foregroundStyle(trip.tint.sparkGradient)
          }
        }
      }
    }
    ToolbarItem(placement: .bottomBar) {
      Button {
        if current == .plan {
          planEditing = PlanEditing(item: nil, date: defaultPlanDate(trip))
        } else {
          editing = Expense(tripId: tripId, userId: store.userId ?? "", category: .food)
        }
      } label: {
        Image(systemName: "plus").font(.system(size: 17, weight: .semibold))
      }
      .buttonStyle(.glassProminent).tint(trip.tint.glass)
      .accessibilityLabel(current == .plan ? "Add to plan" : "Add expense")
    }
  }

  /// Where a new plan item starts: today during the trip, else its first day, else undated.
  private func defaultPlanDate(_ trip: Trip) -> String {
    switch tripPhase(trip) {
    case .active: Day.today
    case .upcoming: trip.startDate ?? ""
    case .past, .undated: ""
    }
  }

  /// The trip's tint washing down from behind the navigation bar, so the glass
  /// above it carries the trip's colour.
  private func heroWash(_ trip: Trip) -> some View {
    LinearGradient(
      colors: [trip.tint.wash, trip.tint.wash.opacity(0.5), Palette.canvas.opacity(0)],
      startPoint: .top, endPoint: .bottom
    )
    .frame(height: 420)
    .ignoresSafeArea(edges: .top)
    .accessibilityHidden(true)
  }

  /// The stamp, the trip's own name when the title is its destination, where
  /// it is in time and who is on it.
  private func tripHero(_ trip: Trip) -> some View {
    let named = trip.destination?.nilIfBlank.map {
      $0.caseInsensitiveCompare(trip.name.trimmingCharacters(in: .whitespacesAndNewlines)) != .orderedSame
    } ?? false
    return HStack(alignment: .center, spacing: 20) {
      Stamp(trip: trip)
      VStack(alignment: .leading, spacing: 10) {
        if named {
          Text(trip.name).typeStyle(.titleLarge).fixedSize(horizontal: false, vertical: true)
        }
        if tripPhase(trip) != .undated {
          GlassPill(
            text: phaseLabel(trip), symbol: tripPhase(trip) == .past ? "checkmark" : "clock",
            tint: trip.tint.glass)
        }
        Button { sharing = true } label: {
          Label(travellers > 1 ? "\(travellers) travellers" : "Just you",
                systemImage: travellers > 1 ? "person.2.fill" : "person.fill")
            .typeStyle(.bodyMedium).foregroundStyle(Palette.charcoal)
            .frame(minHeight: 32).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityHint("Opens travellers and sharing")
      }
      .frame(maxWidth: .infinity, alignment: .leading)
    }
    .padding(.vertical, 4)
  }

  /// The search pill and filter controls, revealed by glass buttons that the
  /// controls they open grow out of.
  private var ledgerControls: some View {
    GlassEffectContainer(spacing: 16) {
      VStack(alignment: .leading, spacing: 12) {
        SectionHeading(title: "Expenses") {
          HStack(spacing: 8) {
            CircleIconButton(
              symbol: showSearch ? "xmark" : "magnifyingglass",
              label: showSearch ? "Hide search" : "Show search", active: showSearch
            ) {
              withAnimation(morph) {
                if showSearch {
                  searchOpen = false
                  query = ""
                } else {
                  searchOpen = true
                }
              }
            }
            .glassEffectID("search", in: glass)
            CircleIconButton(
              symbol: "line.3.horizontal.decrease",
              label: showFilters ? "Hide filters" : "Show filters", active: showFilters
            ) {
              withAnimation(morph) {
                if showFilters {
                  filtersOpen = false
                  category = ""
                  payer = ""
                } else {
                  filtersOpen = true
                }
              }
            }
            .glassEffectID("filters", in: glass)
          }
        }
        if showSearch { searchField.glassEffectID("search-field", in: glass) }
        if showFilters { filters }
      }
    }
  }

  /// The search pill: a glass capsule, since it is a control over the ledger.
  private var searchField: some View {
    HStack(spacing: 10) {
      Image(systemName: "magnifyingglass").font(.system(size: 15, weight: .semibold))
        .foregroundStyle(Palette.ash).accessibilityHidden(true)
      TextField("Search titles and notes", text: $query).typeStyle(.bodyLarge)
        .accessibilityLabel("Search expenses")
        .submitLabel(.search)
    }
    .padding(.horizontal, 18).frame(minHeight: 48)
    .glassEffect(.regular.interactive(), in: .capsule)
  }

  /// Filter menus as glass capsules; one with a choice made takes the tint.
  private var filters: some View {
    let layout = textSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: 8)) : AnyLayout(HStackLayout(spacing: 8))
    return layout {
      filterMenu(
        label: WayfareCore.Category(rawValue: category)?.label ?? "All categories",
        selection: $category,
        options: [("All categories", "")]
          + WayfareCore.Category.allCases.map { ($0.label, $0.rawValue) })
      .glassEffectID("filter-category", in: glass)
      let members = store.members.filter { $0.tripId == tripId }
      if members.count > 1 {
        filterMenu(
          label: payer.isEmpty ? "All travellers" : store.name(for: payer),
          selection: $payer,
          options: [("All travellers", "")] + members.map { (store.name(for: $0.userId), $0.userId) }
        )
        .glassEffectID("filter-payer", in: glass)
      }
    }
  }

  private func filterMenu(label: String, selection: Binding<String>, options: [(String, String)])
    -> some View
  {
    let chosen = !selection.wrappedValue.isEmpty
    return Menu {
      Picker("", selection: selection) {
        ForEach(options, id: \.1) { Text($0.0).tag($0.1) }
      }
    } label: {
      HStack(spacing: 6) {
        Text(label).typeStyle(.labelLarge).fixedSize(horizontal: false, vertical: true)
        Image(systemName: "chevron.down").font(.system(size: 12, weight: .semibold))
      }
      .foregroundStyle(chosen ? Color.white : Palette.ink)
      .padding(.horizontal, 16).frame(maxWidth: .infinity).frame(minHeight: 44)
      .glassEffect(
        chosen ? .regular.tint(Palette.glassTint).interactive() : .regular.interactive(),
        in: .capsule)
    }
  }

  /// What is left (or spent), on a solid card in the trip's tint.
  private func budgetHero(_ trip: Trip) -> some View {
    let summary = budgetSummary(trip, expenses: entries)
    let hasBudget = trip.budget > 0
    let finished = tripPhase(trip) == .past
    let over = hasBudget && summary.remaining < 0
    let showBalance = hasBudget && !finished
    let title = showBalance ? (over ? "Over budget" : "Left to spend") : "Total spent"
    let tint = trip.tint
    return VStack(alignment: .leading, spacing: 12) {
      HStack {
        Text(title).typeStyle(.labelMedium).foregroundStyle(Palette.charcoal)
        Spacer()
        if travellers > 1 {
          Button { budgetInfo = true } label: {
            Image(systemName: "info.circle").font(.system(size: 16, weight: .medium))
              .frame(width: 32, height: 32)
          }
          .accessibilityLabel("About the group budget").tint(Palette.charcoal)
          .alert("Group budget", isPresented: $budgetInfo) {
            Button("Done", role: .cancel) {}
          } message: { Text("Includes everyone's expenses. This tracks spending, not who owes whom.") }
        }
      }
      Text(money(showBalance ? abs(summary.remaining) : summary.spent, trip.currency))
        .typeStyle(.displaySmall).monospacedDigit().foregroundStyle(over ? Palette.errorRed : Palette.ink)
        .lineLimit(1).minimumScaleFactor(0.6)
        .contentTransition(.numericText())
      if hasBudget {
        BudgetMeter(
          spent: summary.spent, budget: trip.budget, fill: tint.ink,
          track: Palette.surface.opacity(0.6), height: 10)
        Text(finished
          ? "\(money(abs(summary.remaining), trip.currency)) \(over ? "over" : "under") budget"
          : "\(money(summary.spent, trip.currency)) spent of \(money(trip.budget, trip.currency))")
          .typeStyle(.bodyMedium).foregroundStyle(Palette.charcoal).monospacedDigit()
      } else if trip.userId == store.userId {
        Button("Set a budget", systemImage: "plus") { editTrip = true }
          .typeStyle(.labelMedium).foregroundStyle(Palette.ink)
          .buttonStyle(.glass).buttonBorderShape(.capsule)
      }
      if !over, let available = summary.availablePerDay, let days = summary.daysLeft {
        HStack(spacing: 12) {
          GlyphBadge(symbol: "sun.max", fill: Palette.surface.opacity(0.7), ink: tint.ink, size: 36)
          VStack(alignment: .leading, spacing: 0) {
            Text("\(money(available, trip.currency)) a day").typeStyle(.titleMedium).monospacedDigit()
            Text("\(days) \(days == 1 ? "day" : "days") left, including today")
              .typeStyle(.bodySmall).foregroundStyle(Palette.charcoal)
          }
        }
        .padding(12).frame(maxWidth: .infinity, alignment: .leading)
        .surface(Palette.surface.opacity(0.6), radius: Radius.control)
        .accessibilityElement(children: .combine)
      }
      if entries.contains(where: { $0.syncState == .pending }) {
        Text("Includes entries waiting to sync.").typeStyle(.bodySmall).foregroundStyle(Palette.charcoal)
      }
    }
    .frame(maxWidth: .infinity, alignment: .leading).padding(20)
    .surface(tint.wash)
  }

  /// A horizontal bar chart: each category's glyph, label, share and amount
  /// above a bar sized to its share of the total, in the trip's ink.
  private func breakdown(
    _ trip: Trip, onSelect: @escaping (WayfareCore.Category) -> Void
  ) -> some View {
    let totals = entries.reduce(into: [WayfareCore.Category: Decimal]()) { totals, entry in
      if entry.syncState != .failed { totals[entry.category, default: 0] += entry.amount }
    }
    let groups = WayfareCore.Category.allCases.map { ($0, totals[$0, default: 0]) }
      .filter { $0.1 > 0 }.sorted { $0.1 > $1.1 }
    let total = groups.reduce(Decimal.zero) { $0 + $1.1 }
    let ink = trip.tint.ink
    return VStack(alignment: .leading, spacing: 0) {
      ForEach(Array(groups.enumerated()), id: \.element.0) { index, entry in
        if index > 0 { HairlineDivider().padding(.leading, 52) }
        Button {
          onSelect(entry.0)
        } label: {
          // A plain button only hit-tests what it draws; the content shape
          // makes the gap between label and amount tappable too.
          HStack(alignment: .center, spacing: 12) {
            GlyphBadge(symbol: entry.0.symbol, fill: trip.tint.wash, ink: ink, size: 36)
            VStack(alignment: .leading, spacing: 8) {
              let layout = textSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: 4)) : AnyLayout(HStackLayout(spacing: 8))
              layout {
                Text(entry.0.label).typeStyle(.bodyLarge)
                Spacer(minLength: 8)
                Text(percentText(entry.1, of: total)).typeStyle(.bodyMedium)
                  .foregroundStyle(Palette.ash).monospacedDigit()
                Text(money(entry.1, trip.currency)).typeStyle(.labelMedium).monospacedDigit()
              }
              Capsule().fill(Palette.softCloud).frame(height: 6)
                .overlay(alignment: .leading) {
                  GeometryReader { bar in
                    Capsule().fill(ink)
                      .frame(width: max(6, bar.size.width * share(entry.1, of: total)))
                  }
                }
                .accessibilityHidden(true)
            }
          }
          .padding(.vertical, 12).contentShape(Rectangle())
        }
        .buttonStyle(.plain).foregroundStyle(Palette.ink)
        .accessibilityHint("Filters expenses to this category")
      }
    }
    .padding(.horizontal, 16).padding(.vertical, 4)
    .surface(radius: Radius.group)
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
      GlyphBadge(symbol: "wallet.pass", fill: Palette.softCloud, ink: Palette.ash, size: 56)
      Text(
        entries.isEmpty
          ? "No expenses yet. Add the first one when it lands."
          : "No entries match these filters."
      ).typeStyle(.bodyMedium).foregroundStyle(Palette.ash).multilineTextAlignment(.center)
    }
    .frame(maxWidth: .infinity).padding(.vertical, 32).padding(.horizontal, 24)
    .surface(radius: Radius.group)
  }

  /// One day of the ledger: the date and its total, then its expenses as one
  /// grouped surface.
  private func ledgerDay(_ day: String, entries: [Expense], currency: String) -> some View {
    let total = entries.filter { $0.syncState != .failed }.reduce(Decimal.zero) { $0 + $1.amount }
    return VStack(alignment: .leading, spacing: 8) {
      HStack {
        Text(longDate(day)).typeStyle(.labelMedium).foregroundStyle(Palette.ash)
        Spacer()
        Text(money(total, currency)).typeStyle(.labelMedium).foregroundStyle(Palette.ash)
          .monospacedDigit()
      }
      .padding(.horizontal, 4)
      .accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
      VStack(spacing: 0) {
        ForEach(Array(entries.enumerated()), id: \.element.id) { index, entry in
          if index > 0 { HairlineDivider().padding(.leading, 68) }
          Button {
            editing = entry
          } label: {
            expenseRow(entry, currency: currency)
          }.buttonStyle(.plain)
        }
      }
      .surface(radius: Radius.group)
    }
  }

  /// "Sat, Sep 5"
  private func longDate(_ day: String) -> String {
    guard let date = Day.date(day) else { return shortDate(day) ?? day }
    let formatter = DateFormatter()
    formatter.locale = Locale(identifier: "en_US_POSIX")
    formatter.dateFormat = "EEE, MMM d"
    return formatter.string(from: date)
  }

  /// A grouped row: the category glyph in a circle, the title, and the amount.
  private func expenseRow(_ expense: Expense, currency: String) -> some View {
    let layout = textSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: 8)) : AnyLayout(HStackLayout(spacing: 12))
    let failed = expense.syncState == .failed
    return layout {
      GlyphBadge(
        symbol: expense.category.symbol, fill: failed ? Palette.errorWash : Palette.softCloud,
        ink: failed ? Palette.errorRed : Palette.ink)
      VStack(alignment: .leading, spacing: 2) {
        Text(expense.title).typeStyle(.titleMedium).fixedSize(horizontal: false, vertical: true)
        if expense.syncState != .synced {
          Label(failed ? "Not saved · tap to resolve" : "Waiting to sync",
                systemImage: failed ? "exclamationmark.icloud" : "icloud.and.arrow.up")
            .typeStyle(.bodySmall)
            .foregroundStyle(failed ? Palette.errorRed : Palette.ash)
        } else if travellers > 1 {
          Text(store.name(for: expense.userId)).typeStyle(.bodySmall).foregroundStyle(Palette.ash)
        }
      }
      if !textSize.isAccessibilitySize { Spacer(minLength: 8) }
      Text(money(expense.amount, currency)).typeStyle(.titleMedium).monospacedDigit()
        .foregroundStyle(failed ? Palette.ash : Palette.ink)
        .strikethrough(failed)
    }
    .padding(.horizontal, 16).padding(.vertical, 12).contentShape(Rectangle())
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
      ScrollView {
        VStack(alignment: .leading, spacing: 24) {
          if let code = trip.shareCode { inviteCard(code) }
          VStack(alignment: .leading, spacing: 8) {
            SectionHeading(title: "On this trip")
            let members = store.members.filter { $0.tripId == trip.id }
            VStack(spacing: 0) {
              ForEach(Array(members.enumerated()), id: \.element.id) { index, member in
                if index > 0 { HairlineDivider().padding(.leading, 68) }
                memberRow(member)
              }
            }
            .surface(radius: Radius.group)
          }
          if let error { Notice(text: error, isError: true) }
        }
        .padding(20).frame(maxWidth: 700).frame(maxWidth: .infinity)
      }.glassSheet().disabled(busy).navigationTitle("Travel companions")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .confirmationAction) { Button(role: .close) { dismiss() } } }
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
    // Opens at half height on glass; pull up for a long traveller list.
    .presentationDetents([.medium, .large])
  }
  /// The invite as a ticket in the trip's tint: the code to read out, and the
  /// glass button that shares the link.
  private func inviteCard(_ code: String) -> some View {
    VStack(alignment: .leading, spacing: 14) {
      Label("Invite code", systemImage: "ticket").typeStyle(.labelMedium)
        .foregroundStyle(Palette.charcoal)
      Text(code).font(.system(size: 34, weight: .semibold, design: .monospaced)).tracking(4)
        .foregroundStyle(trip.tint.ink).textSelection(.enabled)
        .lineLimit(1).minimumScaleFactor(0.6)
        .accessibilityLabel(code.map(String.init).joined(separator: " "))
      Text("Anyone with the code can join and add expenses.").typeStyle(.bodyMedium)
        .foregroundStyle(Palette.charcoal)
      ShareLink(
        item: "Join \(trip.name) on Wayfare: \(webURL)/join/\(code)\nInvite code: \(code)"
      ) {
        Label("Share invite", systemImage: "square.and.arrow.up").typeStyle(.labelLarge)
          .frame(maxWidth: .infinity).padding(.vertical, 4)
      }
      .buttonStyle(.glassProminent).buttonBorderShape(.capsule).controlSize(.large)
      .tint(trip.tint.glass)
    }
    .padding(20).frame(maxWidth: .infinity, alignment: .leading)
    .surface(trip.tint.wash)
  }

  private func memberRow(_ member: Member) -> some View {
    HStack(spacing: 12) {
      Text(store.name(for: member.userId).prefix(1).uppercased())
        .typeStyle(.titleMedium).foregroundStyle(trip.tint.ink).frame(width: 40, height: 40)
        .background(trip.tint.wash, in: Circle())
        .accessibilityHidden(true)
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
        }
        .typeStyle(.labelMedium).foregroundStyle(Palette.errorRed)
        .buttonStyle(.glass).buttonBorderShape(.capsule)
      }
    }
    .padding(.horizontal, 16).padding(.vertical, 12)
  }

  private var webURL: String {
    Bundle.main.object(forInfoDictionaryKey: "WEB_URL") as? String
      ?? "https://getwayfare.netlify.app"
  }
}
