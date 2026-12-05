import Foundation

/*
 * The trip's day-by-day plan: the model, the day layout and the form rules.
 * A line-for-line port of the web's `src/lib/plan.ts`, so the three clients lay
 * a trip out the same way and check the same rules the database does.
 *
 * Every date here is a "YYYY-MM-DD" string and every time an "HH:MM[:SS]"
 * string: local wall-clock values, never converted through a Date in the
 * device's zone, so nothing shifts when the phone changes time zone mid-trip.
 */

/// The expense categories, minus shopping, so a paid item keeps its glyph.
public enum PlanKind: String, Codable, CaseIterable, Sendable {
  case flights, stays, activities, transport, food, other

  /// The expense category with the same key, for its glyph and label.
  public var category: Category { Category(rawValue: rawValue) ?? .other }
}

/// The fields only some kinds have, keyed as they are stored in `details`.
public enum PlanDetailField: String, CaseIterable, Sendable {
  case airline, flightNumber = "flight_number", from, to, terminal, seat, mode, phone, url
}

/// `plan_items.details`. All optional; the database only checks it is an object.
public struct PlanDetails: Codable, Equatable, Sendable {
  /// flights
  public var airline: String?
  public var flightNumber: String?
  public var terminal: String?
  public var seat: String?
  /// flights and transport: where it leaves from and arrives at.
  public var from: String?
  public var to: String?
  /// transport: train, bus, car, ferry, taxi or other.
  public var mode: String?
  /// stays, food, activities
  public var phone: String?
  public var url: String?

  public init() {}

  public subscript(field: PlanDetailField) -> String? {
    get {
      switch field {
      case .airline: airline
      case .flightNumber: flightNumber
      case .from: from
      case .to: to
      case .terminal: terminal
      case .seat: seat
      case .mode: mode
      case .phone: phone
      case .url: url
      }
    }
    set {
      switch field {
      case .airline: airline = newValue
      case .flightNumber: flightNumber = newValue
      case .from: from = newValue
      case .to: to = newValue
      case .terminal: terminal = newValue
      case .seat: seat = newValue
      case .mode: mode = newValue
      case .phone: phone = newValue
      case .url: url = newValue
      }
    }
  }

  /// A field of the wrong type is dropped rather than losing the whole object.
  public init(from decoder: Decoder) throws {
    let c = try decoder.container(keyedBy: CodingKeys.self)
    func text(_ key: CodingKeys) -> String? { (try? c.decodeIfPresent(String.self, forKey: key)) ?? nil }
    airline = text(.airline)
    flightNumber = text(.flightNumber)
    terminal = text(.terminal)
    seat = text(.seat)
    from = text(.from)
    to = text(.to)
    mode = text(.mode)
    phone = text(.phone)
    url = text(.url)
  }
}

/// One entry on a trip's day-by-day plan (`plan_items`).
///
/// - `startDate` nil: not scheduled yet.
/// - `startTime` nil: sometime that day.
/// - `endDate` nil: ends the day it starts; `endTime`, if any, is that day.
/// - `endDate` later: a stay's check-out day, an overnight flight's arrival.
public struct PlanItem: Codable, Equatable, Identifiable, Sendable {
  public var id: String
  public var tripId: String
  public var createdBy: String
  public var kind: PlanKind
  public var title: String
  public var startDate: String?
  public var startTime: String?
  public var endDate: String?
  public var endTime: String?
  public var location: String?
  public var confirmation: String?
  public var details: PlanDetails
  /// In the trip's currency, like every amount in the app.
  public var estimatedCost: Decimal?
  /// The expense that paid for this, once one has. Always on the same trip.
  public var expenseId: String?
  public var note: String?
  public var createdAt: String
  public var updatedAt: String

  public init(
    id: String = UUID().uuidString.lowercased(), tripId: String = "", createdBy: String = "",
    kind: PlanKind = .activities, title: String = "", startDate: String? = nil,
    startTime: String? = nil, endDate: String? = nil, endTime: String? = nil,
    location: String? = nil, confirmation: String? = nil, details: PlanDetails = PlanDetails(),
    estimatedCost: Decimal? = nil, expenseId: String? = nil, note: String? = nil,
    createdAt: String = "", updatedAt: String = ""
  ) {
    self.id = id
    self.tripId = tripId
    self.createdBy = createdBy
    self.kind = kind
    self.title = title
    self.startDate = startDate
    self.startTime = startTime
    self.endDate = endDate
    self.endTime = endTime
    self.location = location
    self.confirmation = confirmation
    self.details = details
    self.estimatedCost = estimatedCost
    self.expenseId = expenseId
    self.note = note
    self.createdAt = createdAt
    self.updatedAt = updatedAt
  }

  public init(from decoder: Decoder) throws {
    let c = try decoder.container(keyedBy: CodingKeys.self)
    id = try c.decode(String.self, forKey: .id)
    tripId = try c.decode(String.self, forKey: .tripId)
    createdBy = try c.decode(String.self, forKey: .createdBy)
    // A kind added by a newer client still shows, as "other".
    kind = PlanKind(rawValue: try c.decode(String.self, forKey: .kind)) ?? .other
    title = try c.decode(String.self, forKey: .title)
    startDate = try c.decodeIfPresent(String.self, forKey: .startDate)
    startTime = try c.decodeIfPresent(String.self, forKey: .startTime)
    endDate = try c.decodeIfPresent(String.self, forKey: .endDate)
    endTime = try c.decodeIfPresent(String.self, forKey: .endTime)
    location = try c.decodeIfPresent(String.self, forKey: .location)
    confirmation = try c.decodeIfPresent(String.self, forKey: .confirmation)
    details = (try? c.decodeIfPresent(PlanDetails.self, forKey: .details)) ?? PlanDetails()
    estimatedCost = try c.decodeDecimalIfPresent(forKey: .estimatedCost)
    expenseId = try c.decodeIfPresent(String.self, forKey: .expenseId)
    note = try c.decodeIfPresent(String.self, forKey: .note)
    createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt) ?? ""
    updatedAt = try c.decodeIfPresent(String.self, forKey: .updatedAt) ?? ""
  }
}

// MARK: - Layout

/// How an item appears on one particular day.
public enum PlanRole: String, Sendable {
  /// Starts and ends on this day.
  case single
  /// The first day of something longer: a check-in, a departure.
  case start
  /// A day in between: a night of a stay, a day of a multi-day tour.
  case middle
  /// The last day: a check-out, an arrival.
  case end
}

public struct PlanEntry: Equatable, Identifiable, Sendable {
  public var item: PlanItem
  public var role: PlanRole
  /// Which day of the item this is, from 1, and how many days it covers.
  public var index: Int
  public var span: Int
  /// An item shows once per day it covers, so its id alone is not unique on a page.
  public var id: String { "\(item.id):\(role.rawValue)" }

  public init(item: PlanItem, role: PlanRole, index: Int, span: Int) {
    self.item = item
    self.role = role
    self.index = index
    self.span = span
  }
}

public struct PlanDay: Equatable, Identifiable, Sendable {
  public var date: String
  /// "Day 3" within the trip's dates; nil outside them or on an undated trip.
  public var dayNumber: Int?
  public var entries: [PlanEntry]
  public var id: String { date }
}

public struct PlanLayout: Equatable, Sendable {
  /// Days before the trip starts that have something on them, oldest first.
  public var before: [PlanDay]
  /// Every day of the trip, empty or not; or, for a trip without both dates, each day with something on it.
  public var days: [PlanDay]
  /// Days after the trip ends that have something on them.
  public var after: [PlanDay]
  /// Items without a date yet, oldest first.
  public var unscheduled: [PlanItem]
}

/// A long item can't make a runaway loop: past this, its middle days are not drawn.
private let maxSpanDays = 120
/// Nor can a trip with mistyped dates draw thousands of empty days.
private let maxTripDays = 366

public func layoutPlan(_ items: [PlanItem], startDate start: String?, endDate end: String?)
  -> PlanLayout
{
  var byDate: [String: [PlanEntry]] = [:]
  var unscheduled: [PlanItem] = []

  for item in items {
    guard let first = item.startDate else {
      unscheduled.append(item)
      continue
    }
    let last = item.endDate.map { $0 > first ? $0 : first } ?? first
    let span = PlanDate.daysBetween(first, last) + 1
    func place(_ date: String, _ role: PlanRole, _ index: Int) {
      byDate[date, default: []].append(PlanEntry(item: item, role: role, index: index, span: span))
    }
    if span == 1 {
      place(first, .single, 1)
      continue
    }
    place(first, .start, 1)
    if span <= maxSpanDays {
      for i in stride(from: 2, to: span, by: 1) { place(PlanDate.addDays(first, i - 1), .middle, i) }
    }
    place(last, .end, span)
  }

  for key in byDate.keys { byDate[key]?.sort(by: entryPrecedes) }
  unscheduled.sort { $0.createdAt < $1.createdAt }

  let dated = byDate.keys.sorted()
  func day(_ date: String, _ number: Int?) -> PlanDay {
    PlanDay(date: date, dayNumber: number, entries: byDate[date] ?? [])
  }

  if let start, let end, end >= start, PlanDate.daysBetween(start, end) < maxTripDays {
    let total = PlanDate.daysBetween(start, end) + 1
    return PlanLayout(
      before: dated.filter { $0 < start }.map { day($0, nil) },
      days: (0..<total).map { day(PlanDate.addDays(start, $0), $0 + 1) },
      after: dated.filter { $0 > end }.map { day($0, nil) },
      unscheduled: unscheduled)
  }

  // Only a start date: number the days from it, and show it even when empty so
  // there is somewhere to add the first item.
  if let start, end == nil {
    let dates = Set([start] + dated.filter { $0 >= start }).sorted()
    return PlanLayout(
      before: dated.filter { $0 < start }.map { day($0, nil) },
      days: dates.map { day($0, PlanDate.daysBetween(start, $0) + 1) },
      after: [], unscheduled: unscheduled)
  }

  return PlanLayout(before: [], days: dated.map { day($0, nil) }, after: [], unscheduled: unscheduled)
}

/// What the page draws for a run of days, as `PlanRun` in `src/lib/plan.ts`.
public enum PlanRun: Equatable, Identifiable, Sendable {
  /// A day with something happening on it.
  case day(PlanDay)
  /// Consecutive days with nothing new on them, oldest first.
  case quiet(days: [PlanDay], carrying: [PlanItem])

  public var id: String {
    switch self {
    case .day(let day): day.date
    case .quiet(let days, _): "quiet-\(days.first?.date ?? "")"
    }
  }
}

/// A quiet stretch shorter than this stays as ordinary days: folding one or two
/// days between full ones reads as a gap in the trip, not a tidier page.
public let minFoldDays = 3

/// Folds the quiet days of a long trip so the page isn't a wall of empty days
/// and "Night 6 of 14". A day is quiet when nothing starts or ends on it: it is
/// empty, or a stay or tour is only carrying on through it. Consecutive quiet
/// days with the same things carrying on become one run, when there are at
/// least `minFoldDays` of them. Today is never folded, so the page can still
/// open on it.
public func foldPlanDays(_ days: [PlanDay], today: String) -> [PlanRun] {
  var runs: [PlanRun] = []
  for day in days {
    let isQuiet = day.date != today && day.entries.allSatisfy { $0.role == .middle }
    guard isQuiet else {
      runs.append(.day(day))
      continue
    }
    let carrying = day.entries.map(\.item)
    if case .quiet(let previous, let held)? = runs.last, let last = previous.last,
      PlanDate.addDays(last.date, 1) == day.date, held.map(\.id) == carrying.map(\.id)
    {
      runs[runs.count - 1] = .quiet(days: previous + [day], carrying: held)
    } else {
      runs.append(.quiet(days: [day], carrying: carrying))
    }
  }
  return runs.flatMap { run -> [PlanRun] in
    if case .quiet(let days, _) = run, days.count < minFoldDays { return days.map(PlanRun.day) }
    return [run]
  }
}

/// The second line of a quiet run: "Nothing planned", "Staying at Hotel Avenida".
public func quietSummary(_ carrying: [PlanItem]) -> String {
  if carrying.isEmpty { return "Nothing planned" }
  return carrying.map { $0.kind == .stays ? "Staying at \($0.title)" : $0.title }
    .joined(separator: " · ")
}

/// Within a day: things at a set time in time order, then things with no time,
/// then the stays and tours carrying on from yesterday, which are the backdrop
/// to the day rather than events in it.
private func entryPrecedes(_ a: PlanEntry, _ b: PlanEntry) -> Bool {
  func rank(_ entry: PlanEntry) -> Int { entry.role == .middle ? 2 : entryTime(entry) != nil ? 0 : 1 }
  if rank(a) != rank(b) { return rank(a) < rank(b) }
  let (timeA, timeB) = (entryTime(a) ?? "", entryTime(b) ?? "")
  if timeA != timeB { return timeA < timeB }
  if a.item.createdAt != b.item.createdAt { return a.item.createdAt < b.item.createdAt }
  return a.item.id < b.item.id
}

/// The clock time this entry happens at on its day, if it has one.
public func entryTime(_ entry: PlanEntry) -> String? {
  switch entry.role {
  case .end: entry.item.endTime.map(hhmm)
  case .middle: nil
  case .single, .start: entry.item.startTime.map(hhmm)
  }
}

/// "07:40:00" -> "07:40".
public func hhmm(_ time: String) -> String { String(time.prefix(5)) }

private struct PlanWords {
  let start: String
  let end: String
  let middle: (Int, Int) -> String
}

private func planWords(_ kind: PlanKind) -> PlanWords {
  switch kind {
  case .stays:
    PlanWords(start: "Check-in", end: "Check-out") { i, span in "Night \(i) of \(span - 1)" }
  case .flights, .transport:
    PlanWords(start: "Departs", end: "Arrives") { _, _ in "In transit" }
  case .activities, .food, .other:
    PlanWords(start: "Starts", end: "Ends") { i, span in "Day \(i) of \(span)" }
  }
}

private let months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]

/// "2026-12-14" -> "Dec 14".
public func monthDay(_ iso: String) -> String {
  let parts = iso.prefix(10).split(separator: "-").compactMap { Int($0) }
  guard parts.count == 3, (1...12).contains(parts[1]) else { return iso }
  return "\(months[parts[1] - 1]) \(parts[2])"
}

private func nightsWord(_ nights: Int) -> String { "\(nights) \(nights == 1 ? "night" : "nights")" }

/// The short line that says where in the item this day falls:
/// "07:40 – 08:35", "Check-in · 15:00 · 2 nights, until Dec 14", "Night 2 of 3",
/// "Check-out · 11:00 · after 2 nights", "Arrives 06:05".
public func entryWhen(_ entry: PlanEntry) -> String {
  let item = entry.item
  let words = planWords(item.kind)
  let start = item.startTime.map(hhmm)
  let end = item.endTime.map(hhmm)
  switch entry.role {
  case .single:
    if item.kind == .stays { return start.map { "Check-in · \($0)" } ?? "" }
    if let start, let end, end != start { return "\(start) – \(end)" }
    return start ?? end.map { "Until \($0)" } ?? ""
  case .start:
    if item.kind == .stays {
      // Say when it ends, so a stay is readable from its first day alone.
      let until = item.endDate.map { ", until \(monthDay($0))" } ?? ""
      return [words.start, start, nightsWord(entry.span - 1) + until]
        .compactMap { $0 }.joined(separator: " · ")
    }
    return start.map { "\(words.start) \($0)" } ?? words.start
  case .end:
    if item.kind == .stays {
      return [words.end, end, "after \(nightsWord(entry.span - 1))"].compactMap { $0 }.joined(separator: " · ")
    }
    return end.map { "\(words.end) \($0)" } ?? words.end
  case .middle:
    return words.middle(entry.index, entry.span)
  }
}

/// On today's page during the trip: the first thing still to come. Untimed
/// entries never count as "next"; there is no telling when they happen.
public func nextEntryId(_ day: PlanDay, now: String) -> String? {
  let current = hhmm(now)
  return day.entries.first { entry in entryTime(entry).map { $0 >= current } ?? false }?.id
}

// MARK: - Form

/// What the item form edits: every field as the string an input holds.
public struct PlanDraft: Equatable, Sendable {
  public var kind: PlanKind
  public var title = ""
  public var startDate = ""
  public var startTime = ""
  public var endDate = ""
  public var endTime = ""
  public var location = ""
  public var confirmation = ""
  public var note = ""
  public var details: [PlanDetailField: String] = [:]

  public init(kind: PlanKind = .activities, startDate: String = "") {
    self.kind = kind
    self.startDate = startDate
  }

  public init(_ item: PlanItem) {
    kind = item.kind
    title = item.title
    startDate = item.startDate ?? ""
    startTime = item.startTime.map(hhmm) ?? ""
    endDate = item.endDate ?? ""
    endTime = item.endTime.map(hhmm) ?? ""
    location = item.location ?? ""
    confirmation = item.confirmation ?? ""
    note = item.note ?? ""
    for field in PlanDetailField.allCases {
      if let value = item.details[field] { details[field] = value }
    }
  }
}

/// Which `details` fields each kind's form offers. Anything else is dropped on save.
public func planDetailFields(_ kind: PlanKind) -> [PlanDetailField] {
  switch kind {
  case .flights: [.airline, .flightNumber, .from, .to, .terminal, .seat]
  case .stays: [.phone, .url]
  case .activities: [.url]
  case .transport: [.mode, .from, .to]
  case .food: [.phone, .url]
  case .other: [.url]
  }
}

public struct PlanErrors: Equatable, Sendable {
  public var title: String?
  public var startTime: String?
  public var endDate: String?
  public var endTime: String?
  public var isEmpty: Bool { title == nil && startTime == nil && endDate == nil && endTime == nil }
  public init() {}
}

/// The same rules the database enforces, worded for a person.
public func validatePlanDraft(_ draft: PlanDraft) -> PlanErrors {
  var errors = PlanErrors()
  let title = draft.title.trimmingCharacters(in: .whitespacesAndNewlines)
  if title.isEmpty {
    errors.title = draft.kind == .stays ? "Where are you staying?" : "Give it a name."
  } else if title.count > 120 {
    errors.title = "Keep it under 120 characters."
  }
  if draft.startDate.isEmpty {
    if !draft.startTime.isEmpty { errors.startTime = "Pick a date for this time." }
    if !draft.endDate.isEmpty {
      errors.endDate = "Pick a start date first."
    } else if !draft.endTime.isEmpty {
      errors.endTime = "Pick a date for this time."
    }
    return errors
  }
  if !draft.endDate.isEmpty && draft.endDate < draft.startDate {
    errors.endDate =
      draft.kind == .stays ? "Check-out can't be before check-in." : "This can't be before the start."
  } else if !draft.startTime.isEmpty, !draft.endTime.isEmpty,
    draft.endDate.isEmpty || draft.endDate == draft.startDate, draft.endTime < draft.startTime
  {
    errors.endTime =
      draft.kind == .flights || draft.kind == .transport
      ? "Arriving the next day? Set the arrival date." : "This can't be before the start time."
  }
  return errors
}

/// The editable columns of a plan item, as they are written. `estimated_cost`
/// and `expense_id` are left alone: the form does not edit them.
public struct PlanItemInput: Equatable, Sendable {
  public var kind: PlanKind
  public var title: String
  public var startDate: String?
  public var startTime: String?
  public var endDate: String?
  public var endTime: String?
  public var location: String?
  public var confirmation: String?
  public var details: PlanDetails
  public var note: String?
}

/// The draft as the row to save. Blank strings become nils; foreign detail fields go.
public func planInput(_ draft: PlanDraft) -> PlanItemInput {
  func clean(_ value: String) -> String? {
    let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
    return trimmed.isEmpty ? nil : trimmed
  }
  var details = PlanDetails()
  for field in planDetailFields(draft.kind) { details[field] = draft.details[field].flatMap(clean) }
  let startDate = draft.startDate.isEmpty ? nil : draft.startDate
  // An end on the start day is stored as no end date: the item ends the day it starts.
  let endDate =
    startDate != nil && !draft.endDate.isEmpty && draft.endDate != startDate ? draft.endDate : nil
  return PlanItemInput(
    kind: draft.kind,
    title: draft.title.trimmingCharacters(in: .whitespacesAndNewlines),
    startDate: startDate,
    startTime: startDate != nil && !draft.startTime.isEmpty ? draft.startTime : nil,
    endDate: endDate,
    endTime: startDate != nil && !draft.endTime.isEmpty ? draft.endTime : nil,
    location: clean(draft.location),
    confirmation: clean(draft.confirmation),
    details: details,
    note: clean(draft.note))
}

// MARK: - Dates

/// Calendar arithmetic on "YYYY-MM-DD" strings by day count, so no time zone or
/// daylight-saving change can move a day (Howard Hinnant's civil-date algorithm).
public enum PlanDate {
  public static func addDays(_ iso: String, _ days: Int) -> String {
    guard let base = ordinal(iso) else { return iso }
    return string(base + days)
  }

  public static func daysBetween(_ from: String, _ to: String) -> Int {
    guard let a = ordinal(from), let b = ordinal(to) else { return 0 }
    return b - a
  }

  /// Days since 1970-01-01.
  static func ordinal(_ iso: String) -> Int? {
    let parts = iso.prefix(10).split(separator: "-").compactMap { Int($0) }
    guard parts.count == 3, (1...12).contains(parts[1]), (1...31).contains(parts[2]) else {
      return nil
    }
    let (m, d) = (parts[1], parts[2])
    let y = m <= 2 ? parts[0] - 1 : parts[0]
    let era = (y >= 0 ? y : y - 399) / 400
    let yoe = y - era * 400
    let doy = (153 * (m > 2 ? m - 3 : m + 9) + 2) / 5 + d - 1
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146_097 + doe - 719_468
  }

  static func string(_ ordinal: Int) -> String {
    let z = ordinal + 719_468
    let era = (z >= 0 ? z : z - 146_096) / 146_097
    let doe = z - era * 146_097
    let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146_096) / 365
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    let mp = (5 * doy + 2) / 153
    let d = doy - (153 * mp + 2) / 5 + 1
    let m = mp < 10 ? mp + 3 : mp - 9
    let y = yoe + era * 400 + (m <= 2 ? 1 : 0)
    return String(format: "%04d-%02d-%02d", y, m, d)
  }
}
