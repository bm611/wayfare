import Foundation

/*
 * Reading a pasted booking into plan items. A port of the review half of the
 * web's `src/lib/booking.ts`; keep the two in step. The reading itself happens
 * on the server (`netlify/functions/read-booking.mts`), which already holds
 * every answer to the form's rules, so this only turns its drafts into
 * `PlanDraft`s and words the review list.
 */

/// The longest text one request reads, as `MAX_BOOKING_TEXT` on the web.
public let maxBookingText = 20_000

/// What was found in a pasted booking.
public struct ReadBooking: Equatable, Sendable {
  public var drafts: [PlanDraft]
  /// A sentence for the traveller when something was left out on purpose, or "".
  public var remark: String

  public init(drafts: [PlanDraft], remark: String) {
    self.drafts = drafts
    self.remark = remark
  }
}

/// One draft as the server sends it: the web form's own shape, every field a string.
/// Read with a snake-case decoder (`ReadBookingResponse.decoder()`, or the
/// store's), so `details` keys such as `flight_number` land on `PlanDetails`.
public struct BookingDraftWire: Decodable, Sendable {
  public var kind: String
  public var title: String
  public var startDate: String
  public var startTime: String
  public var endDate: String
  public var endTime: String
  public var location: String
  public var confirmation: String
  public var note: String
  public var details: PlanDetails

  private enum CodingKeys: String, CodingKey {
    case kind, title, startDate, startTime, endDate, endTime, location, confirmation, note, details
  }

  /// A field that is missing or of the wrong type reads as blank.
  public init(from decoder: Decoder) throws {
    let c = try decoder.container(keyedBy: CodingKeys.self)
    func text(_ key: CodingKeys) -> String {
      ((try? c.decodeIfPresent(String.self, forKey: key)) ?? nil) ?? ""
    }
    kind = text(.kind)
    title = text(.title)
    startDate = text(.startDate)
    startTime = text(.startTime)
    endDate = text(.endDate)
    endTime = text(.endTime)
    location = text(.location)
    confirmation = text(.confirmation)
    note = text(.note)
    details = ((try? c.decodeIfPresent(PlanDetails.self, forKey: .details)) ?? nil) ?? PlanDetails()
  }
}

/// The whole answer, or the error the server worded for a person.
public struct ReadBookingResponse: Decodable, Sendable {
  public var drafts: [BookingDraftWire]
  public var remark: String
  public var error: String?

  private enum CodingKeys: String, CodingKey { case drafts, remark, error }

  public init(from decoder: Decoder) throws {
    let c = try decoder.container(keyedBy: CodingKeys.self)
    drafts = ((try? c.decodeIfPresent([BookingDraftWire].self, forKey: .drafts)) ?? nil) ?? []
    remark = ((try? c.decodeIfPresent(String.self, forKey: .remark)) ?? nil) ?? ""
    error = (try? c.decodeIfPresent(String.self, forKey: .error)) ?? nil
  }

  /// The decoder this answer is meant for: snake-case keys, like the store's.
  public static func decoder() -> JSONDecoder {
    let decoder = JSONDecoder()
    decoder.keyDecodingStrategy = .convertFromSnakeCase
    return decoder
  }

  public var booking: ReadBooking {
    ReadBooking(
      drafts: drafts.map(\.draft).filter { !$0.title.isEmpty },
      remark: remark.trimmingCharacters(in: .whitespacesAndNewlines))
  }
}

/// "2026-09-03", and only a date that exists.
private func bookingDate(_ value: String) -> String {
  guard value.count == 10, let ordinal = PlanDate.ordinal(value), PlanDate.string(ordinal) == value
  else { return "" }
  return value
}

/// "07:40" or "07:40:00" -> "07:40"; anything else is blank.
private func bookingTime(_ value: String) -> String {
  let parts = value.split(separator: ":", omittingEmptySubsequences: false)
  guard parts.count == 2 || parts.count == 3, parts[0].count == 2, parts[1].count == 2,
    let hour = Int(parts[0]), let minute = Int(parts[1]), (0..<24).contains(hour),
    (0..<60).contains(minute)
  else { return "" }
  return "\(parts[0]):\(parts[1])"
}

private func trimmed(_ value: String, _ limit: Int) -> String {
  String(value.trimmingCharacters(in: .whitespacesAndNewlines).prefix(limit))
}

extension BookingDraftWire {
  /// Anything that doesn't parse becomes blank, never a crash.
  public var draft: PlanDraft {
    let start = bookingDate(startDate)
    var draft = PlanDraft(kind: PlanKind(rawValue: kind) ?? .other, startDate: start)
    draft.title = trimmed(title, 120)
    if !start.isEmpty {
      draft.startTime = bookingTime(startTime)
      draft.endDate = bookingDate(endDate)
      draft.endTime = bookingTime(endTime)
    }
    draft.location = trimmed(location, 200)
    draft.confirmation = trimmed(confirmation, 60)
    draft.note = trimmed(note, 500)
    for field in PlanDetailField.allCases {
      if let value = details[field]?.trimmingCharacters(in: .whitespacesAndNewlines), !value.isEmpty {
        draft.details[field] = value
      }
    }
    return draft
  }
}

// MARK: - Review

private func same(_ a: String?, _ b: String?) -> Bool {
  (a ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    == (b ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
}

private func withoutSpaces(_ value: String?) -> String {
  (value ?? "").filter { !$0.isWhitespace }
}

/// Whether the plan already holds this booking, so pasting the same email twice
/// doesn't double it. A booking reference alone isn't enough: both legs of a
/// return flight share one, so the kind and the day have to match too.
public func alreadyPlanned(_ draft: PlanDraft, in items: [PlanItem]) -> Bool {
  items.contains { item in
    guard item.kind == draft.kind, (item.startDate ?? "") == draft.startDate else { return false }
    let reference = draft.confirmation.trimmingCharacters(in: .whitespacesAndNewlines)
    let planned = (item.confirmation ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    if !reference.isEmpty && !planned.isEmpty {
      guard same(reference, planned) else { return false }
      let flight = withoutSpaces(draft.details[.flightNumber])
      let plannedFlight = withoutSpaces(item.details.flightNumber)
      return flight.isEmpty || plannedFlight.isEmpty || same(flight, plannedFlight)
    }
    return same(draft.title, item.title) && (item.startTime.map(hhmm) ?? "") == draft.startTime
  }
}

private func noun(_ kind: PlanKind, _ count: Int) -> String {
  let words: (one: String, many: String)
  switch kind {
  case .flights: words = ("flight", "flights")
  case .stays: words = ("stay", "stays")
  case .activities: words = ("activity", "activities")
  case .transport: words = ("journey", "journeys")
  case .food: words = ("reservation", "reservations")
  case .other: words = ("booking", "bookings")
  }
  return "\(count) \(count == 1 ? words.one : words.many)"
}

/// "2 flights and 1 stay".
public func bookingSummary(_ kinds: [PlanKind]) -> String {
  let parts = PlanKind.allCases.compactMap { kind -> String? in
    let count = kinds.filter { $0 == kind }.count
    return count > 0 ? noun(kind, count) : nil
  }
  switch parts.count {
  case 0: return "nothing"
  case 1: return parts[0]
  default: return parts.dropLast().joined(separator: ", ") + " and " + (parts.last ?? "")
  }
}

/// When a draft happens, in one line: "Sep 3 · 07:40 → 10:15",
/// "Sep 3 · 22:10 → Sep 4 · 06:05", "Sep 3 – Sep 6 · 3 nights".
public func draftWhen(_ draft: PlanDraft) -> String {
  guard !draft.startDate.isEmpty else { return "No date yet" }
  let start = [monthDay(draft.startDate), draft.startTime].filter { !$0.isEmpty }.joined(separator: " · ")
  let endDate = draft.endDate == draft.startDate ? "" : draft.endDate
  if draft.kind == .stays && !endDate.isEmpty {
    let nights = PlanDate.daysBetween(draft.startDate, endDate)
    return "\(monthDay(draft.startDate)) – \(monthDay(endDate)) · \(nights) \(nights == 1 ? "night" : "nights")"
  }
  if !endDate.isEmpty {
    let end = [monthDay(endDate), draft.endTime].filter { !$0.isEmpty }.joined(separator: " · ")
    return "\(start) → \(end)"
  }
  return draft.endTime.isEmpty ? start : "\(start) → \(draft.endTime)"
}

/// What else identifies it at a glance: the route, or where it is.
public func draftWhere(_ draft: PlanDraft) -> String {
  let from = draft.details[.from] ?? ""
  let to = draft.details[.to] ?? ""
  let route = !from.isEmpty && !to.isEmpty ? "\(from) → \(to)" : ""
  return [route == draft.title ? "" : route, draft.details[.flightNumber] ?? "", draft.location]
    .filter { !$0.isEmpty }.joined(separator: " · ")
}
