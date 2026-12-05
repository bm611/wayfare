import Foundation
import Testing

@testable import WayfareCore

/// The review half of the web's `tests/unit/booking.mjs` (and Android's
/// BookingTest), so a phone reads a booking exactly as the web does.

/// What read-booking answers for a return flight and a hotel: the web form's own draft shape.
private let answer = """
  {"drafts":[
    {"kind":"flights","title":"London → Lisbon","startDate":"2026-09-03","startTime":"07:40","endDate":"","endTime":"10:15",
     "location":"","confirmation":"X7K2PQ","note":"Price: £212.40",
     "details":{"airline":"TAP Air Portugal","flight_number":"TP 1351","from":"London (LHR)","to":"Lisbon (LIS)","terminal":"2","seat":"14A"}},
    {"kind":"flights","title":"Lisbon → New York","startDate":"2026-09-07","startTime":"22:10","endDate":"2026-09-08","endTime":"06:05",
     "location":"","confirmation":"X7K2PQ","note":"","details":{"flight_number":"TP 209","from":"Lisbon","to":"New York"}},
    {"kind":"stays","title":"Hotel Avenida","startDate":"2026-09-03","startTime":"15:00","endDate":"2026-09-07","endTime":"11:00",
     "location":"Av. da Liberdade 123, Lisbon","confirmation":"4471-998","note":"","details":{"phone":"+351 21 000 0000"}}
  ],"remark":"","extra":"ignored"}
  """

private func decode(_ json: String) throws -> ReadBookingResponse {
  try ReadBookingResponse.decoder().decode(ReadBookingResponse.self, from: Data(json.utf8))
}

private func read() throws -> ReadBooking { try decode(answer).booking }

@Test func serverDraftsBecomeDraftsTheFormAccepts() throws {
  let booking = try read()
  #expect(booking.remark == "")
  #expect(booking.drafts.count == 3)
  for draft in booking.drafts { #expect(validatePlanDraft(draft).isEmpty) }

  let out = booking.drafts[0]
  #expect(out.kind == .flights)
  #expect(out.startDate == "2026-09-03")
  #expect(out.startTime == "07:40")
  #expect(out.endDate == "")
  let input = planInput(out)
  #expect(input.startTime == "07:40")
  #expect(input.endTime == "10:15")
  #expect(input.confirmation == "X7K2PQ")
  #expect(input.note == "Price: £212.40")
  #expect(input.details.airline == "TAP Air Portugal")
  #expect(input.details.flightNumber == "TP 1351")
  #expect(input.details.from == "London (LHR)")
  #expect(input.details.seat == "14A")
  #expect(booking.drafts[2].endDate == "2026-09-07")
  #expect(bookingSummary(booking.drafts.map(\.kind)) == "2 flights and 1 stay")
}

@Test func anythingThatDoesNotParseIsBlank() throws {
  let odd = try decode(
    """
    {"drafts":[
      {"kind":"rocket","title":"Thing","startDate":"2026-02-30","startTime":"07:40","details":{"url":42,"phone":"1"}},
      {"kind":"stays","title":"  ","startDate":"2026-09-03"},
      {"kind":"activities","title":"Fado","startDate":"2026-09-05","startTime":"21","endTime":"23:00:00"}
    ],"remark":"  This email cancels ABC123. "}
    """
  ).booking
  #expect(odd.remark == "This email cancels ABC123.")
  #expect(odd.drafts.count == 2)
  let thing = odd.drafts[0]
  #expect(thing.kind == .other)
  #expect(thing.startDate == "")
  #expect(thing.startTime == "")
  #expect(thing.details == [.phone: "1"])
  let fado = odd.drafts[1]
  #expect(fado.startTime == "")
  #expect(fado.endTime == "23:00")
}

@Test func anErrorAnswerDecodesWithNothingFound() throws {
  let failed = try decode(#"{"error":"That trip wasn't found."}"#)
  #expect(failed.error == "That trip wasn't found.")
  #expect(failed.booking.drafts.isEmpty)
}

private func planned(
  kind: PlanKind = .flights, title: String = "London → Lisbon", startTime: String? = "07:40:00",
  confirmation: String? = "x7k2pq", flightNumber: String? = "TP1351"
) -> PlanItem {
  var details = PlanDetails()
  details.flightNumber = flightNumber
  return PlanItem(
    id: "x", tripId: "t", createdBy: "me", kind: kind, title: title, startDate: "2026-09-03",
    startTime: startTime, confirmation: confirmation, details: details)
}

@Test func pastingTheSameEmailAgainSpotsWhatIsPlanned() throws {
  let drafts = try read().drafts
  let (out, onward, hotel) = (drafts[0], drafts[1], drafts[2])
  let plan = [planned()]
  #expect(alreadyPlanned(out, in: plan), "same reference, day and flight, spacing aside")
  #expect(!alreadyPlanned(onward, in: plan), "the onward leg shares the reference but not the day")
  #expect(!alreadyPlanned(hotel, in: plan))
  #expect(!alreadyPlanned(out, in: [planned(flightNumber: "TP 9999")]), "a connection on the same day")
  let typedIn = planned(
    kind: .stays, title: "hotel avenida", startTime: "15:00:00", confirmation: nil, flightNumber: nil)
  #expect(alreadyPlanned(hotel, in: [typedIn]), "with a reference on one side only, the title and time decide")
  var earlier = hotel
  earlier.startTime = "14:00"
  #expect(!alreadyPlanned(earlier, in: [typedIn]))
}

@Test func reviewLinesReadTheWayThePlanDoes() throws {
  let drafts = try read().drafts
  let (out, onward, hotel) = (drafts[0], drafts[1], drafts[2])
  #expect(draftWhen(out) == "Sep 3 · 07:40 → 10:15")
  #expect(draftWhere(out) == "London (LHR) → Lisbon (LIS) · TP 1351")
  #expect(draftWhen(onward) == "Sep 7 · 22:10 → Sep 8 · 06:05")
  #expect(draftWhere(onward) == "TP 209")
  #expect(draftWhen(hotel) == "Sep 3 – Sep 7 · 4 nights")
  var undated = hotel
  undated.startDate = ""
  #expect(draftWhen(undated) == "No date yet")
  #expect(bookingSummary([.food]) == "1 reservation")
  #expect(bookingSummary([.flights, .stays, .activities]) == "1 flight, 1 stay and 1 activity")
  #expect(bookingSummary([]) == "nothing")
}
