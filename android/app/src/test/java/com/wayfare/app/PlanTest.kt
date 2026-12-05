package com.wayfare.app

import com.wayfare.app.core.PlanDay
import com.wayfare.app.core.PlanDraft
import com.wayfare.app.core.PlanItem
import com.wayfare.app.core.PlanKind
import com.wayfare.app.core.PlanRole
import com.wayfare.app.core.PlanRun
import com.wayfare.app.core.daysBetween
import com.wayfare.app.core.entryDetail
import com.wayfare.app.core.entryWhen
import com.wayfare.app.core.foldPlanDays
import com.wayfare.app.core.layoutPlan
import com.wayfare.app.core.nextEntryKey
import com.wayfare.app.core.parsePlanTime
import com.wayfare.app.core.quietSummary
import com.wayfare.app.core.toDraft
import com.wayfare.app.core.toWrite
import com.wayfare.app.core.validatePlanDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** A line-for-line port of `tests/unit/plan.mjs`, so the phone lays a plan out exactly as the web does. */
class PlanTest {
    private var seq = 0

    private fun item(
        title: String = "Thing",
        kind: PlanKind = PlanKind.Activities,
        id: String? = null,
        startDate: String? = null,
        startTime: String? = null,
        endDate: String? = null,
        endTime: String? = null,
        location: String? = null,
        details: Map<String, String> = emptyMap(),
    ): PlanItem {
        seq += 1
        return PlanItem(
            id = id ?: "item-$seq", tripId = "trip", createdBy = "me", kind = kind, title = title,
            startDate = startDate?.let(LocalDate::parse), startTime = parsePlanTime(startTime),
            endDate = endDate?.let(LocalDate::parse), endTime = parsePlanTime(endTime),
            location = location, confirmation = null, details = details, estimatedCost = null, expenseId = null,
            note = null, createdAt = "2026-09-01T00:00:${seq.toString().padStart(2, '0')}Z",
            updatedAt = "2026-09-01T00:00:00Z",
        )
    }

    private val start = LocalDate.parse("2026-09-03")
    private val end = LocalDate.parse("2026-09-07")
    private fun layout(vararg items: PlanItem) = layoutPlan(items.toList(), start, end)
    private fun summary(day: PlanDay) = day.entries.map { "${it.item.title}:${it.role.name.lowercase()}" }
    private fun date(value: String) = LocalDate.parse(value)

    @Test fun `every trip day is present, numbered, and empty days stay in the list`() {
        val plan = layout()
        assertEquals(
            listOf("2026-09-03" to 1, "2026-09-04" to 2, "2026-09-05" to 3, "2026-09-06" to 4, "2026-09-07" to 5),
            plan.days.map { it.date.toString() to it.dayNumber },
        )
        assertTrue(plan.days.all { it.entries.isEmpty() })
        assertTrue(plan.before.isEmpty() && plan.after.isEmpty() && plan.unscheduled.isEmpty())
    }

    @Test fun `a stay shows on check-in, each night between, and check-out`() {
        val stay = item("Hotel", PlanKind.Stays, startDate = "2026-09-03", startTime = "15:00:00", endDate = "2026-09-06", endTime = "11:00:00")
        val days = layout(stay).days
        assertEquals(
            listOf(
                "2026-09-03 Check-in · 15:00 · 3 nights, until Sep 6",
                "2026-09-04 Night 2 of 3",
                "2026-09-05 Night 3 of 3",
                "2026-09-06 Check-out · 11:00 · after 3 nights",
            ),
            days.flatMap { day -> day.entries.map { "${day.date} ${entryWhen(it)}" } },
        )
        assertEquals(0, days[4].entries.size)
    }

    @Test fun `an overnight flight departs one day and arrives the next`() {
        val flight = item("LIS → GRU", PlanKind.Flights, startDate = "2026-09-07", startTime = "23:10", endDate = "2026-09-08", endTime = "06:05")
        val plan = layout(flight)
        assertEquals("Departs 23:10", entryWhen(plan.days[4].entries[0]))
        assertEquals(
            listOf(Triple("2026-09-08", null, "Arrives 06:05")),
            plan.after.map { Triple(it.date.toString(), it.dayNumber, entryWhen(it.entries[0])) },
        )
    }

    @Test fun `same-day items read as a time range, a start time, or nothing`() {
        val day = "2026-09-04"
        val entries = layout(
            item("Tour", startDate = day, startTime = "10:00", endTime = "13:30"),
            item("Lunch", PlanKind.Food, startDate = day, startTime = "13:45"),
            item("Wander", startDate = day),
        ).days[1].entries
        assertEquals(listOf("10:00 – 13:30", "13:45", ""), entries.map(::entryWhen))
    }

    @Test fun `within a day timed in order, then untimed, then what carries on from yesterday`() {
        val day = "2026-09-05"
        val plan = layout(
            item("Untimed", startDate = day),
            item("Stay", PlanKind.Stays, startDate = "2026-09-04", endDate = "2026-09-07"),
            item("Late", startDate = day, startTime = "20:00"),
            item("Early", startDate = day, startTime = "08:00"),
            item("Checkout", PlanKind.Stays, startDate = "2026-09-03", endDate = day, endTime = "11:00"),
        )
        assertEquals(
            listOf("Early:single", "Checkout:end", "Late:single", "Untimed:single", "Stay:middle"),
            summary(plan.days[2]),
        )
    }

    @Test fun `items outside the trip land before or after it, undated ones are unscheduled`() {
        val plan = layout(
            item("Outbound", PlanKind.Flights, startDate = "2026-09-02", startTime = "18:00"),
            item("Idea B"),
            item("Idea A"),
        )
        assertEquals(listOf("2026-09-02" to listOf("Outbound:single")), plan.before.map { it.date.toString() to summary(it) })
        assertEquals(listOf("Idea B", "Idea A"), plan.unscheduled.map { it.title })
    }

    @Test fun `a trip without dates lists only the days that have something on them`() {
        val plan = layoutPlan(
            listOf(item("B", startDate = "2026-10-02"), item("A", startDate = "2026-10-01")),
            null, null,
        )
        assertEquals(listOf("2026-10-01" to null, "2026-10-02" to null), plan.days.map { it.date.toString() to it.dayNumber })
    }

    @Test fun `a trip with only a start date numbers from it and always shows that day`() {
        val plan = layoutPlan(listOf(item("Later", startDate = "2026-09-05")), start, null)
        assertEquals(listOf("2026-09-03" to 1, "2026-09-05" to 3), plan.days.map { it.date.toString() to it.dayNumber })
    }

    @Test fun `runaway dates cannot draw thousands of days`() {
        val long = item("Year", PlanKind.Stays, startDate = "2026-01-01", endDate = "2027-06-01")
        val plan = layoutPlan(listOf(long), date("2026-01-01"), date("2030-01-01"))
        val count = plan.before.size + plan.days.size + plan.after.size
        assertTrue("drew $count days", count <= 3)
    }

    @Test fun `quiet days fold into runs, days with something starting or ending stay whole`() {
        val stay = item("Hotel", PlanKind.Stays, startDate = "2026-09-02", endDate = "2026-09-09")
        val tour = item("Tour", startDate = "2026-09-05")
        val days = layoutPlan(listOf(stay, tour), date("2026-09-01"), date("2026-09-20")).days
        val shape = foldPlanDays(days, date("2026-01-01")).map { run ->
            when (run) {
                is PlanRun.Day -> run.day.dayNumber.toString()
                is PlanRun.Quiet -> "${run.days.first().dayNumber}-${run.days.last().dayNumber}:${quietSummary(run.carrying)}"
            }
        }
        assertEquals(
            listOf("1", "2", "3", "4", "5", "6-8:Staying at Hotel", "9", "10-20:Nothing planned"),
            shape,
        )
    }

    @Test fun `a short trip with a two-night stay shows every day whole`() {
        val stay = item("Holiday Inn", PlanKind.Stays, startDate = "2026-12-12", endDate = "2026-12-14")
        val days = layoutPlan(listOf(stay), date("2026-12-12"), date("2026-12-16")).days
        val runs = foldPlanDays(days, date("2026-12-01"))
        assertEquals(listOf(1, 2, 3, 4, 5), runs.map { (it as PlanRun.Day).day.dayNumber })
        assertEquals(
            listOf("Check-in · 2 nights, until Dec 14", "Night 2 of 2", "Check-out · after 2 nights"),
            days.take(3).map { entryWhen(it.entries.single()) },
        )
    }

    @Test fun `today is never folded away, and folding needs consecutive dates`() {
        val days = layoutPlan(emptyList(), date("2026-09-01"), date("2026-09-10")).days
        val shape = foldPlanDays(days, date("2026-09-04")).map { run ->
            when (run) {
                is PlanRun.Day -> run.day.date.toString()
                is PlanRun.Quiet -> run.days.size.toString()
            }
        }
        assertEquals(listOf("3", "2026-09-04", "6"), shape)

        val apart = listOf("2026-08-01", "2026-08-02", "2026-08-03", "2026-08-05", "2026-08-06", "2026-08-07")
            .map { PlanDay(date(it), null, emptyList()) }
        assertEquals(
            listOf(3, 3),
            foldPlanDays(apart, date("2026-01-01")).map { (it as PlanRun.Quiet).days.size },
        )
    }

    @Test fun `next up is the first timed entry still to come today`() {
        val day = "2026-09-05"
        val days = layout(
            item("Breakfast", id = "breakfast", startDate = day, startTime = "08:00"),
            item("Museum", id = "museum", startDate = day, startTime = "14:00"),
            item("Whenever", id = "whenever", startDate = day),
        ).days
        assertEquals("museum:single", nextEntryKey(days[2], LocalTime.parse("12:30")))
        assertEquals("museum:single", nextEntryKey(days[2], LocalTime.parse("14:00:30")))
        assertNull(nextEntryKey(days[2], LocalTime.parse("21:00")))
    }

    @Test fun `the second line gives when, then the route or the place, but not on a night between`() {
        val flight = item("TAP", PlanKind.Flights, startDate = "2026-09-04", startTime = "07:40", details = mapOf("from" to "Lisbon", "to" to "Porto"))
        val stay = item("Hotel", PlanKind.Stays, startDate = "2026-09-04", endDate = "2026-09-06", location = "Rua Augusta 1")
        val plan = layout(flight, stay)
        assertEquals(listOf("07:40 · Lisbon → Porto", "Check-in · 2 nights, until Sep 6 · Rua Augusta 1"), plan.days[1].entries.map(::entryDetail))
        assertEquals(listOf("Night 2 of 2"), plan.days[2].entries.map(::entryDetail))
    }

    private fun draft(
        kind: PlanKind = PlanKind.Activities,
        title: String = "Tour",
        startDate: String? = null,
        startTime: String? = null,
        endDate: String? = null,
        endTime: String? = null,
        confirmation: String = "",
        details: Map<String, String> = emptyMap(),
    ) = PlanDraft(
        kind, title, startDate?.let(LocalDate::parse), startTime?.let(LocalTime::parse),
        endDate?.let(LocalDate::parse), endTime?.let(LocalTime::parse), confirmation = confirmation, details = details,
    )

    @Test fun `validation mirrors the database rules`() {
        assertTrue(validatePlanDraft(draft()).isEmpty)
        assertEquals("Give it a name.", validatePlanDraft(draft(title = "  ")).title)
        assertEquals("Where are you staying?", validatePlanDraft(draft(PlanKind.Stays, title = "")).title)
        assertNotNull(validatePlanDraft(draft(startTime = "10:00")).startTime)
        assertNotNull(validatePlanDraft(draft(endDate = "2026-09-04")).endDate)
        assertNotNull(validatePlanDraft(draft(startDate = "2026-09-05", endDate = "2026-09-04")).endDate)
        assertTrue(
            validatePlanDraft(draft(PlanKind.Flights, startDate = "2026-09-05", startTime = "23:00", endTime = "06:00"))
                .endTime!!.contains("next day"),
        )
        assertTrue(
            validatePlanDraft(
                draft(PlanKind.Flights, startDate = "2026-09-05", startTime = "23:00", endDate = "2026-09-06", endTime = "06:00"),
            ).isEmpty,
        )
    }

    @Test fun `saving trims, nulls blanks, keeps only the details its kind has, and folds a same-day end`() {
        val row = draft(
            PlanKind.Flights, " LIS → OPO ", "2026-09-06", "07:40", "2026-09-06", "08:35",
            confirmation = " ABC123 ", details = mapOf("flight_number" to "TP 1944", "seat" to " ", "phone" to "+351"),
        ).toWrite()
        assertEquals("flights", row.kind)
        assertEquals("LIS → OPO", row.title)
        assertEquals("2026-09-06", row.startDate)
        assertEquals("07:40", row.startTime)
        assertNull(row.endDate)
        assertEquals("08:35", row.endTime)
        assertNull(row.location)
        assertEquals("ABC123", row.confirmation)
        assertEquals(mapOf("flight_number" to "TP 1944"), row.details)
        assertNull(row.note)
    }

    @Test fun `a saved item reads back into the same draft`() {
        val saved = item(
            "Hotel", PlanKind.Stays, startDate = "2026-09-03", startTime = "15:00:00", endDate = "2026-09-06",
            endTime = "11:00:00", details = mapOf("phone" to "+351"),
        )
        val back = saved.toDraft()
        assertEquals(LocalTime.of(15, 0), back.startTime)
        assertEquals(LocalTime.of(11, 0), back.endTime)
        assertEquals(mapOf("phone" to "+351"), back.toWrite().details)
        assertEquals("15:00", back.toWrite().startTime)
    }

    @Test fun `date arithmetic ignores the device time zone`() {
        assertEquals(date("2026-03-30"), date("2026-03-28").plusDays(2))
        assertEquals(date("2027-01-01"), date("2026-12-31").plusDays(1))
        assertEquals(3L, daysBetween(date("2026-10-24"), date("2026-10-27")))
    }

    @Test fun `roles name a multi-day item's days`() {
        val tour = item("Tour", startDate = "2026-09-04", endDate = "2026-09-06")
        assertEquals(
            listOf(PlanRole.Start, PlanRole.Middle, PlanRole.End),
            layout(tour).days.flatMap { it.entries }.map { it.role },
        )
    }
}
