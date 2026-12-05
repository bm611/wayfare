import Foundation
import Testing

@testable import WayfareCore

/// The fixtures of the web's `tests/unit/plan.mjs`, so a plan lays out the same
/// way on every client.
private final class Counter: @unchecked Sendable {
  private let lock = NSLock()
  private var value = 0
  func next() -> Int {
    lock.lock()
    defer { lock.unlock() }
    value += 1
    return value
  }
}
private let counter = Counter()

private func item(
  id: String? = nil, kind: PlanKind = .activities, title: String = "Thing",
  startDate: String? = nil, startTime: String? = nil, endDate: String? = nil,
  endTime: String? = nil, details: PlanDetails = PlanDetails()
) -> PlanItem {
  let n = counter.next()
  let padded = String(repeating: "0", count: max(0, 4 - String(n).count)) + String(n)
  return PlanItem(
    id: id ?? "item-\(n)", tripId: "trip", createdBy: "me", kind: kind, title: title,
    startDate: startDate, startTime: startTime, endDate: endDate, endTime: endTime,
    details: details, createdAt: "2026-09-01T00:00:\(padded)Z",
    updatedAt: "2026-09-01T00:00:00Z")
}

private func layout(_ items: [PlanItem], _ start: String? = "2026-09-03", _ end: String? = "2026-09-07")
  -> PlanLayout
{
  layoutPlan(items, startDate: start, endDate: end)
}

private func summary(_ day: PlanDay) -> [String] {
  day.entries.map { "\($0.item.title):\($0.role.rawValue)" }
}

@Test func everyTripDayIsPresentNumberedAndEmptyDaysStay() {
  let plan = layout([])
  #expect(plan.days.map(\.date) == ["2026-09-03", "2026-09-04", "2026-09-05", "2026-09-06", "2026-09-07"])
  #expect(plan.days.map(\.dayNumber) == [1, 2, 3, 4, 5])
  #expect(plan.days.allSatisfy { $0.entries.isEmpty })
  #expect(plan.before.isEmpty && plan.after.isEmpty && plan.unscheduled.isEmpty)
}

@Test func aStayShowsOnCheckInEachNightAndCheckOut() {
  let stay = item(
    kind: .stays, title: "Hotel", startDate: "2026-09-03", startTime: "15:00:00",
    endDate: "2026-09-06", endTime: "11:00:00")
  let days = layout([stay]).days
  let lines = days.flatMap { day in day.entries.map { "\(day.date) \(entryWhen($0))" } }
  #expect(lines == [
    "2026-09-03 Check-in · 15:00 · 3 nights, until Sep 6",
    "2026-09-04 Night 2 of 3",
    "2026-09-05 Night 3 of 3",
    "2026-09-06 Check-out · 11:00 · after 3 nights",
  ])
  #expect(days[4].entries.isEmpty)
}

@Test func anOvernightFlightDepartsOneDayAndArrivesTheNext() {
  let flight = item(
    kind: .flights, title: "LIS → GRU", startDate: "2026-09-07", startTime: "23:10",
    endDate: "2026-09-08", endTime: "06:05")
  let plan = layout([flight])
  #expect(entryWhen(plan.days[4].entries[0]) == "Departs 23:10")
  #expect(plan.after.map(\.date) == ["2026-09-08"])
  #expect(plan.after[0].dayNumber == nil)
  #expect(entryWhen(plan.after[0].entries[0]) == "Arrives 06:05")
}

@Test func sameDayItemsReadAsARangeAStartTimeOrNothing() {
  let day = "2026-09-04"
  let entries = layout([
    item(title: "Tour", startDate: day, startTime: "10:00", endTime: "13:30"),
    item(kind: .food, title: "Lunch", startDate: day, startTime: "13:45"),
    item(title: "Wander", startDate: day),
  ]).days[1].entries
  #expect(entries.map(entryWhen) == ["10:00 – 13:30", "13:45", ""])
}

@Test func withinADayTimedThenUntimedThenWhatCarriesOn() {
  let day = "2026-09-05"
  let plan = layout([
    item(title: "Untimed", startDate: day),
    item(kind: .stays, title: "Stay", startDate: "2026-09-04", endDate: "2026-09-07"),
    item(title: "Late", startDate: day, startTime: "20:00"),
    item(title: "Early", startDate: day, startTime: "08:00"),
    item(kind: .stays, title: "Checkout", startDate: "2026-09-03", endDate: day, endTime: "11:00"),
  ])
  #expect(summary(plan.days[2]) == [
    "Early:single", "Checkout:end", "Late:single", "Untimed:single", "Stay:middle",
  ])
}

@Test func itemsOutsideTheTripLandBeforeOrAfterAndUndatedAreUnscheduled() {
  let plan = layout([
    item(kind: .flights, title: "Outbound", startDate: "2026-09-02", startTime: "18:00"),
    item(title: "Idea B"),
    item(title: "Idea A"),
  ])
  #expect(plan.before.map(\.date) == ["2026-09-02"])
  #expect(summary(plan.before[0]) == ["Outbound:single"])
  #expect(plan.unscheduled.map(\.title) == ["Idea B", "Idea A"])
}

@Test func aTripWithoutDatesListsOnlyDaysWithSomethingOnThem() {
  let plan = layout(
    [item(title: "B", startDate: "2026-10-02"), item(title: "A", startDate: "2026-10-01")], nil, nil)
  #expect(plan.days.map(\.date) == ["2026-10-01", "2026-10-02"])
  #expect(plan.days.map(\.dayNumber) == [nil, nil])
}

@Test func aTripWithOnlyAStartDateNumbersFromItAndShowsThatDay() {
  let plan = layout([item(title: "Later", startDate: "2026-09-05")], "2026-09-03", nil)
  #expect(plan.days.map(\.date) == ["2026-09-03", "2026-09-05"])
  #expect(plan.days.map(\.dayNumber) == [1, 3])
}

@Test func runawayDatesCannotDrawThousandsOfDays() {
  let long = item(kind: .stays, title: "Year", startDate: "2026-01-01", endDate: "2027-06-01")
  let plan = layout([long], "2026-01-01", "2030-01-01")
  #expect(plan.before.count + plan.days.count + plan.after.count <= 3)
}

private func shape(_ runs: [PlanRun]) -> [String] {
  runs.map { run in
    switch run {
    case .day(let day): "\(day.dayNumber ?? 0)"
    case .quiet(let days, let carrying):
      "\(days.first?.dayNumber ?? 0)-\(days.last?.dayNumber ?? 0):\(quietSummary(carrying))"
    }
  }
}

@Test func quietDaysFoldIntoRunsAndBusyDaysStayWhole() {
  let stay = item(kind: .stays, title: "Hotel", startDate: "2026-09-02", endDate: "2026-09-09")
  let tour = item(title: "Tour", startDate: "2026-09-05")
  let days = layout([stay, tour], "2026-09-01", "2026-09-20").days
  #expect(shape(foldPlanDays(days, today: "2026-01-01")) == [
    "1", "2", "3", "4", "5", "6-8:Staying at Hotel", "9", "10-20:Nothing planned",
  ])
}

@Test func aShortTripWithATwoNightStayShowsEveryDayWhole() {
  let stay = item(kind: .stays, title: "Holiday Inn", startDate: "2026-12-12", endDate: "2026-12-14")
  let days = layout([stay], "2026-12-12", "2026-12-16").days
  #expect(shape(foldPlanDays(days, today: "2026-12-01")) == ["1", "2", "3", "4", "5"])
  #expect(days.prefix(3).map { entryWhen($0.entries[0]) } == [
    "Check-in · 2 nights, until Dec 14", "Night 2 of 2", "Check-out · after 2 nights",
  ])
}

@Test func todayIsNeverFoldedAndFoldingNeedsConsecutiveDates() {
  let days = layout([], "2026-09-01", "2026-09-10").days
  #expect(shape(foldPlanDays(days, today: "2026-09-04")) == ["1-3:Nothing planned", "4", "5-10:Nothing planned"])

  let apart = ["2026-08-01", "2026-08-02", "2026-08-03", "2026-08-05", "2026-08-06", "2026-08-07"]
    .map { PlanDay(date: $0, dayNumber: nil, entries: []) }
  #expect(shape(foldPlanDays(apart, today: "2026-01-01")) == ["0-0:Nothing planned", "0-0:Nothing planned"])
}

@Test func nextUpIsTheFirstTimedEntryStillToComeToday() {
  let day = "2026-09-05"
  let days = layout([
    item(id: "breakfast", title: "Breakfast", startDate: day, startTime: "08:00"),
    item(id: "museum", title: "Museum", startDate: day, startTime: "14:00"),
    item(id: "whenever", title: "Whenever", startDate: day),
  ]).days
  #expect(nextEntryId(days[2], now: "12:30") == "museum:single")
  #expect(nextEntryId(days[2], now: "14:00:30") == "museum:single")
  #expect(nextEntryId(days[2], now: "21:00") == nil)
}

private func draft(
  kind: PlanKind = .activities, title: String = "Tour", startDate: String = "",
  startTime: String = "", endDate: String = "", endTime: String = ""
) -> PlanDraft {
  var value = PlanDraft(kind: kind, startDate: startDate)
  value.title = title
  value.startTime = startTime
  value.endDate = endDate
  value.endTime = endTime
  return value
}

@Test func validationMirrorsTheDatabaseRules() {
  #expect(validatePlanDraft(draft()).isEmpty)
  #expect(validatePlanDraft(draft(title: "  ")).title == "Give it a name.")
  #expect(validatePlanDraft(draft(kind: .stays, title: "")).title == "Where are you staying?")
  #expect(validatePlanDraft(draft(startTime: "10:00")).startTime != nil)
  #expect(validatePlanDraft(draft(endDate: "2026-09-04")).endDate != nil)
  #expect(validatePlanDraft(draft(startDate: "2026-09-05", endDate: "2026-09-04")).endDate != nil)
  #expect(
    validatePlanDraft(
      draft(kind: .flights, startDate: "2026-09-05", startTime: "23:00", endTime: "06:00")
    ).endTime?.contains("next day") == true)
  #expect(
    validatePlanDraft(
      draft(
        kind: .flights, startDate: "2026-09-05", startTime: "23:00", endDate: "2026-09-06",
        endTime: "06:00")
    ).isEmpty)
}

@Test func savingTrimsNullsBlanksKeepsItsKindsDetailsAndFoldsASameDayEnd() {
  var value = draft(
    kind: .flights, title: " LIS → OPO ", startDate: "2026-09-06", startTime: "07:40",
    endDate: "2026-09-06", endTime: "08:35")
  value.confirmation = " ABC123 "
  value.details = [.flightNumber: "TP 1944", .seat: " ", .phone: "+351"]
  let row = planInput(value)
  var details = PlanDetails()
  details.flightNumber = "TP 1944"
  #expect(row == PlanItemInput(
    kind: .flights, title: "LIS → OPO", startDate: "2026-09-06", startTime: "07:40", endDate: nil,
    endTime: "08:35", location: nil, confirmation: "ABC123", details: details, note: nil))
}

@Test func aSavedItemReadsBackIntoTheSameDraft() {
  var details = PlanDetails()
  details.phone = "+351"
  let saved = item(
    kind: .stays, title: "Hotel", startDate: "2026-09-03", startTime: "15:00:00",
    endDate: "2026-09-06", endTime: "11:00:00", details: details)
  let back = PlanDraft(saved)
  #expect(back.startTime == "15:00")
  #expect(back.endTime == "11:00")
  #expect(back.details == [.phone: "+351"])
  #expect(planInput(back).details == details)
}

@Test func dateArithmeticIgnoresTheDeviceTimeZone() {
  #expect(PlanDate.addDays("2026-03-28", 2) == "2026-03-30")
  #expect(PlanDate.addDays("2026-12-31", 1) == "2027-01-01")
  #expect(PlanDate.addDays("2028-02-28", 1) == "2028-02-29")
  #expect(PlanDate.daysBetween("2026-10-24", "2026-10-27") == 3)
  #expect(PlanDate.daysBetween("1969-12-31", "1970-01-01") == 1)
}

@Test func aRowFromTheServerDecodesWithItsDetails() throws {
  let json = #"""
    {"id":"p1","trip_id":"t","created_by":"me","kind":"flights","title":"LIS → OPO",
     "start_date":"2026-09-06","start_time":"07:40:00","end_date":null,"end_time":"08:35:00",
     "location":null,"confirmation":"ABC123","details":{"flight_number":"TP 1944","seat":7},
     "estimated_cost":"89.50","expense_id":null,"note":null,
     "created_at":"2026-09-01T00:00:00Z","updated_at":"2026-09-01T00:00:00Z"}
    """#
  let decoder = JSONDecoder()
  decoder.keyDecodingStrategy = .convertFromSnakeCase
  let item = try decoder.decode(PlanItem.self, from: Data(json.utf8))
  #expect(item.kind == .flights)
  #expect(item.details.flightNumber == "TP 1944")
  #expect(item.details.seat == nil)
  #expect(item.estimatedCost == Decimal(string: "89.50"))
}
