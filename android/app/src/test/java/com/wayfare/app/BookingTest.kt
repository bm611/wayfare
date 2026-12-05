package com.wayfare.app

import com.wayfare.app.core.PlanDraft
import com.wayfare.app.core.PlanItem
import com.wayfare.app.core.PlanKind
import com.wayfare.app.core.ReadBookingDto
import com.wayfare.app.core.alreadyPlanned
import com.wayfare.app.core.bookingSummary
import com.wayfare.app.core.draftWhen
import com.wayfare.app.core.draftWhere
import com.wayfare.app.core.toReadBooking
import com.wayfare.app.core.toWrite
import com.wayfare.app.core.validatePlanDraft
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** The review half of `tests/unit/booking.mjs`, so a phone reads a booking exactly as the web does. */
class BookingTest {
    private val json = Json { ignoreUnknownKeys = true }

    // What read-booking answers for a return flight and a hotel: the web form's own draft shape.
    private val answer = """
        {"drafts":[
          {"kind":"flights","title":"London → Lisbon","startDate":"2026-09-03","startTime":"07:40","endDate":"","endTime":"10:15",
           "location":"","confirmation":"X7K2PQ","note":"Price: £212.40",
           "details":{"airline":"TAP Air Portugal","flight_number":"TP 1351","from":"London (LHR)","to":"Lisbon (LIS)","terminal":"2","seat":"14A"}},
          {"kind":"flights","title":"Lisbon → New York","startDate":"2026-09-07","startTime":"22:10","endDate":"2026-09-08","endTime":"06:05",
           "location":"","confirmation":"X7K2PQ","note":"","details":{"flight_number":"TP 209","from":"Lisbon","to":"New York"}},
          {"kind":"stays","title":"Hotel Avenida","startDate":"2026-09-03","startTime":"15:00","endDate":"2026-09-07","endTime":"11:00",
           "location":"Av. da Liberdade 123, Lisbon","confirmation":"4471-998","note":"","details":{"phone":"+351 21 000 0000"}}
        ],"remark":"","extra":"ignored"}
    """.trimIndent()

    private fun read() = json.decodeFromString<ReadBookingDto>(answer).toReadBooking()

    @Test fun `the server's drafts become drafts the form accepts as they are`() {
        val (drafts, remark) = read()
        assertEquals("", remark)
        assertEquals(3, drafts.size)
        drafts.forEach { assertTrue(validatePlanDraft(it).isEmpty) }

        val out = drafts[0]
        assertEquals(PlanKind.Flights, out.kind)
        assertEquals(LocalDate.of(2026, 9, 3), out.startDate)
        assertEquals(LocalTime.of(7, 40), out.startTime)
        assertNull(out.endDate)
        val write = out.toWrite()
        assertEquals("07:40", write.startTime)
        assertEquals("10:15", write.endTime)
        assertEquals("X7K2PQ", write.confirmation)
        assertEquals("Price: £212.40", write.note)
        assertEquals(
            mapOf(
                "airline" to "TAP Air Portugal", "flight_number" to "TP 1351", "from" to "London (LHR)",
                "to" to "Lisbon (LIS)", "terminal" to "2", "seat" to "14A",
            ),
            write.details,
        )
        assertEquals(LocalDate.of(2026, 9, 7), drafts[2].endDate)
        assertEquals("2 flights and 1 stay", bookingSummary(drafts.map(PlanDraft::kind)))
    }

    @Test fun `anything that doesn't parse is blank rather than a crash`() {
        val odd = json.decodeFromString<ReadBookingDto>(
            """{"drafts":[
                 {"kind":"rocket","title":"Thing","startDate":"2026-02-30","startTime":"07:40","details":{"url":42,"phone":"1"}},
                 {"kind":"stays","title":"  ","startDate":"2026-09-03"},
                 {"kind":"activities","title":"Fado","startDate":"2026-09-05","startTime":"21","endTime":"23:00:00"}
               ],"remark":"  This email cancels ABC123. "}""",
        ).toReadBooking()
        assertEquals("This email cancels ABC123.", odd.remark)
        assertEquals(2, odd.drafts.size)
        val thing = odd.drafts[0]
        assertEquals(PlanKind.Other, thing.kind)
        assertNull(thing.startDate)
        assertNull(thing.startTime)
        assertEquals(mapOf("phone" to "1"), thing.details)
        val fado = odd.drafts[1]
        assertNull(fado.startTime)
        assertEquals(LocalTime.of(23, 0), fado.endTime)
    }

    @Test fun `an error answer decodes with nothing found`() {
        val failed = json.decodeFromString<ReadBookingDto>("""{"error":"That trip wasn't found."}""")
        assertEquals("That trip wasn't found.", failed.error)
        assertTrue(failed.toReadBooking().drafts.isEmpty())
    }

    private fun planned(
        kind: PlanKind = PlanKind.Flights,
        title: String = "London → Lisbon",
        startTime: LocalTime? = LocalTime.of(7, 40),
        confirmation: String? = "x7k2pq",
        details: Map<String, String> = mapOf("flight_number" to "TP1351"),
    ) = PlanItem(
        id = "x", tripId = "t", createdBy = "me", kind = kind, title = title,
        startDate = LocalDate.of(2026, 9, 3), startTime = startTime, endDate = null, endTime = null,
        location = null, confirmation = confirmation, details = details,
        estimatedCost = null, expenseId = null, note = null, createdAt = "", updatedAt = "",
    )

    @Test fun `pasting the same email again spots what is already planned`() {
        val (out, onward, hotel) = read().drafts
        val plan = listOf(planned())
        assertTrue("same reference, day and flight, spacing aside", alreadyPlanned(out, plan))
        assertFalse("the onward leg shares the reference but not the day", alreadyPlanned(onward, plan))
        assertFalse(alreadyPlanned(hotel, plan))
        assertFalse("a connection on the same day", alreadyPlanned(out, listOf(planned(details = mapOf("flight_number" to "TP 9999")))))
        val typedIn = planned(kind = PlanKind.Stays, title = "hotel avenida", startTime = LocalTime.of(15, 0), confirmation = null, details = emptyMap())
        assertTrue("with a reference on one side only, the title and time decide", alreadyPlanned(hotel, listOf(typedIn)))
        assertFalse(alreadyPlanned(hotel.copy(startTime = LocalTime.of(14, 0)), listOf(typedIn)))
    }

    @Test fun `review lines read the way the plan does`() {
        val (out, onward, hotel) = read().drafts
        assertEquals("Sep 3 · 07:40 → 10:15", draftWhen(out))
        assertEquals("London (LHR) → Lisbon (LIS) · TP 1351", draftWhere(out))
        assertEquals("Sep 7 · 22:10 → Sep 8 · 06:05", draftWhen(onward))
        assertEquals("TP 209", draftWhere(onward))
        assertEquals("Sep 3 – Sep 7 · 4 nights", draftWhen(hotel))
        assertEquals("No date yet", draftWhen(hotel.copy(startDate = null)))
        assertEquals("1 reservation", bookingSummary(listOf(PlanKind.Food)))
        assertEquals(
            "1 flight, 1 stay and 1 activity",
            bookingSummary(listOf(PlanKind.Flights, PlanKind.Stays, PlanKind.Activities)),
        )
        assertEquals("nothing", bookingSummary(emptyList()))
    }
}
