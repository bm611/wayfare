package com.wayfare.app.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/*
 * Reading a pasted booking into plan items. Ported from the review half of
 * `src/lib/booking.ts`; keep the two in step. The reading itself happens on
 * the server (`netlify/functions/read-booking.mts`), which already holds every
 * answer to the form's rules, so this only turns its drafts into [PlanDraft]s
 * and words the review list.
 */

/** The longest text one request reads, as `MAX_BOOKING_TEXT` on the web. */
const val MAX_BOOKING_TEXT = 20_000

/** One draft as the server sends it: the web form's own shape, every field a string. */
@Serializable
data class BookingDraftDto(
    val kind: String = "other",
    val title: String = "",
    val startDate: String = "",
    val startTime: String = "",
    val endDate: String = "",
    val endTime: String = "",
    val location: String = "",
    val confirmation: String = "",
    val note: String = "",
    /** Any JSON object; only its string values are kept. */
    val details: JsonObject? = null,
)

/** The whole answer, or the error the server worded for a person. */
@Serializable
data class ReadBookingDto(
    val drafts: List<BookingDraftDto> = emptyList(),
    val remark: String = "",
    val error: String? = null,
)

data class ReadBooking(val drafts: List<PlanDraft>, val remark: String)

private fun parseDate(value: String): LocalDate? =
    value.takeIf { it.length == 10 }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** Anything the server sends that doesn't parse becomes blank, never a crash. */
fun BookingDraftDto.toDraft(): PlanDraft {
    val start = parseDate(startDate)
    return PlanDraft(
        kind = PlanKind.fromWire(kind),
        title = title.trim().take(120),
        startDate = start,
        startTime = if (start != null) parsePlanTime(startTime) else null,
        endDate = if (start != null) parseDate(endDate) else null,
        endTime = if (start != null) parsePlanTime(endTime) else null,
        location = location.trim().take(200),
        confirmation = confirmation.trim().take(60),
        note = note.trim().take(500),
        details = details.stringValues().filterValues(String::isNotBlank),
    )
}

fun ReadBookingDto.toReadBooking() = ReadBooking(
    drafts = drafts.map(BookingDraftDto::toDraft).filter { it.title.isNotBlank() },
    remark = remark.trim(),
)

/* ------------------------------------------------------------------ review */

private fun same(a: String?, b: String?) = a.orEmpty().trim().equals(b.orEmpty().trim(), ignoreCase = true)

/**
 * Whether the plan already holds this booking, so pasting the same email twice
 * doesn't double it. A booking reference alone isn't enough: both legs of a
 * return flight share one, so the kind and the day have to match too.
 */
fun alreadyPlanned(draft: PlanDraft, items: List<PlanItem>): Boolean = items.any { item ->
    if (item.kind != draft.kind || item.startDate != draft.startDate) return@any false
    val reference = draft.confirmation.trim()
    if (reference.isNotEmpty() && !item.confirmation.isNullOrBlank()) {
        if (!same(reference, item.confirmation)) return@any false
        val flight = draft.details[PlanDetail.FLIGHT_NUMBER]?.filterNot(Char::isWhitespace).orEmpty()
        val planned = item.details[PlanDetail.FLIGHT_NUMBER]?.filterNot(Char::isWhitespace).orEmpty()
        flight.isEmpty() || planned.isEmpty() || same(flight, planned)
    } else {
        same(draft.title, item.title) && item.startTime == draft.startTime
    }
}

private fun noun(kind: PlanKind, count: Int): String {
    val (one, many) = when (kind) {
        PlanKind.Flights -> "flight" to "flights"
        PlanKind.Stays -> "stay" to "stays"
        PlanKind.Activities -> "activity" to "activities"
        PlanKind.Transport -> "journey" to "journeys"
        PlanKind.Food -> "reservation" to "reservations"
        PlanKind.Other -> "booking" to "bookings"
    }
    return "$count ${if (count == 1) one else many}"
}

/** "2 flights and 1 stay". */
fun bookingSummary(kinds: List<PlanKind>): String {
    val parts = PlanKind.entries.mapNotNull { kind ->
        kinds.count { it == kind }.takeIf { it > 0 }?.let { noun(kind, it) }
    }
    return when (parts.size) {
        0 -> "nothing"
        1 -> parts.single()
        else -> parts.dropLast(1).joinToString(", ") + " and " + parts.last()
    }
}

/**
 * When a draft happens, in one line: "Sep 3 · 07:40 → 10:15",
 * "Sep 3 · 22:10 → Sep 4 · 06:05", "Sep 3 – Sep 6 · 3 nights".
 */
fun draftWhen(draft: PlanDraft): String {
    val startDate = draft.startDate ?: return "No date yet"
    val start = listOfNotNull(monthDay(startDate), draft.startTime?.let(::hhmm)).joinToString(" · ")
    val endDate = draft.endDate?.takeIf { it != startDate }
    if (draft.kind == PlanKind.Stays && endDate != null) {
        val nights = daysBetween(startDate, endDate)
        return "${monthDay(startDate)} – ${monthDay(endDate)} · $nights ${if (nights == 1L) "night" else "nights"}"
    }
    if (endDate != null) {
        return "$start → " + listOfNotNull(monthDay(endDate), draft.endTime?.let(::hhmm)).joinToString(" · ")
    }
    return draft.endTime?.let { "$start → ${hhmm(it)}" } ?: start
}

/** What else identifies it at a glance: the route, or where it is. */
fun draftWhere(draft: PlanDraft): String {
    val from = draft.details[PlanDetail.FROM].orEmpty()
    val to = draft.details[PlanDetail.TO].orEmpty()
    val route = if (from.isNotEmpty() && to.isNotEmpty()) "$from → $to" else ""
    return listOf(
        route.takeIf { it != draft.title }.orEmpty(),
        draft.details[PlanDetail.FLIGHT_NUMBER].orEmpty(),
        draft.location,
    ).filter(String::isNotBlank).joinToString(" · ")
}
