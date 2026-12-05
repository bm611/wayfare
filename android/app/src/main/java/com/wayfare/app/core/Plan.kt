package com.wayfare.app.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/*
 * The trip plan: a day-by-day itinerary beside the budget. Ported from
 * `src/lib/plan.ts`, which is the source of truth; keep the two in step.
 *
 * Dates and times are local wall-clock values with no zone, read exactly as a
 * ticket prints them. [LocalDate] and [LocalTime] carry no zone either, so
 * nothing here shifts when the phone changes time zone mid-trip.
 */

/** The expense categories minus shopping, so a paid item keeps its glyph. */
enum class PlanKind(val wireName: String, val label: String, val category: Category) {
    Flights("flights", "Flights", Category.Flights),
    Stays("stays", "Stays", Category.Stays),
    Activities("activities", "Activities", Category.Activities),
    Transport("transport", "Transport", Category.Transport),
    Food("food", "Food", Category.Food),
    Other("other", "Other", Category.Other);

    companion object {
        fun fromWire(value: String) = entries.firstOrNull { it.wireName == value } ?: Other
    }
}

/** Keys of the `details` JSON object, as `PlanDetails` in `src/lib/types.ts` names them. */
object PlanDetail {
    const val AIRLINE = "airline"
    const val FLIGHT_NUMBER = "flight_number"
    const val TERMINAL = "terminal"
    const val SEAT = "seat"
    const val FROM = "from"
    const val TO = "to"
    const val MODE = "mode"
    const val PHONE = "phone"
    const val URL = "url"
}

/** Transport modes the `mode` detail may hold, with the label the form shows. */
val TRANSPORT_MODES = listOf(
    "train" to "Train", "bus" to "Bus", "car" to "Car", "ferry" to "Ferry", "taxi" to "Taxi", "other" to "Other",
)

data class PlanItem(
    val id: String,
    val tripId: String,
    val createdBy: String,
    val kind: PlanKind,
    val title: String,
    val startDate: LocalDate?,
    val startTime: LocalTime?,
    val endDate: LocalDate?,
    val endTime: LocalTime?,
    val location: String?,
    val confirmation: String?,
    /** Only string values: the fields [DETAIL_FIELDS] lists for its kind, and whatever else the web saved. */
    val details: Map<String, String>,
    /** In the trip's currency, like every amount in the app. */
    val estimatedCost: java.math.BigDecimal?,
    /** The expense that paid for this, once one has. Always on the same trip. */
    val expenseId: String?,
    val note: String?,
    val createdAt: String,
    val updatedAt: String,
)

/* ------------------------------------------------------------------ layout */

/** How an item appears on one particular day. */
enum class PlanRole {
    /** Starts and ends on this day. */
    Single,
    /** The first day of something longer: a check-in, a departure. */
    Start,
    /** A day in between: a night of a stay, a day of a multi-day tour. */
    Middle,
    /** The last day: a check-out, an arrival. */
    End,
}

data class PlanEntry(
    val item: PlanItem,
    val role: PlanRole,
    /** Which day of the item this is, from 1, and how many days it covers. */
    val index: Int,
    val span: Int,
) {
    /** Stable across recompositions: an item appears at most once per role per day. */
    val key: String get() = "${item.id}:${role.name.lowercase()}"
}

data class PlanDay(
    val date: LocalDate,
    /** "Day 3" within the trip's dates; null outside them or on an undated trip. */
    val dayNumber: Int?,
    val entries: List<PlanEntry>,
)

data class PlanLayout(
    /** Days before the trip starts that have something on them, oldest first. */
    val before: List<PlanDay>,
    /** Every day of the trip, empty or not; or, for a trip without both dates, each day with something on it. */
    val days: List<PlanDay>,
    /** Days after the trip ends that have something on them. */
    val after: List<PlanDay>,
    /** Items without a date yet, oldest first. */
    val unscheduled: List<PlanItem>,
)

/** A long item can't make a runaway loop: past this, its middle days are not drawn. */
private const val MAX_SPAN_DAYS = 120

/** Nor can a trip with mistyped dates draw thousands of empty days. */
private const val MAX_TRIP_DAYS = 366

fun layoutPlan(items: List<PlanItem>, tripStart: LocalDate?, tripEnd: LocalDate?): PlanLayout {
    val byDate = mutableMapOf<LocalDate, MutableList<PlanEntry>>()
    val unscheduled = mutableListOf<PlanItem>()

    for (item in items) {
        val start = item.startDate
        if (start == null) {
            unscheduled += item
            continue
        }
        val last = item.endDate?.takeIf { it > start } ?: start
        val span = daysBetween(start, last).toInt() + 1
        fun place(date: LocalDate, role: PlanRole, index: Int) {
            byDate.getOrPut(date) { mutableListOf() } += PlanEntry(item, role, index, span)
        }
        if (span == 1) {
            place(start, PlanRole.Single, 1)
            continue
        }
        place(start, PlanRole.Start, 1)
        if (span <= MAX_SPAN_DAYS) {
            for (i in 2 until span) place(start.plusDays((i - 1).toLong()), PlanRole.Middle, i)
        }
        place(last, PlanRole.End, span)
    }

    byDate.values.forEach { it.sortWith(ENTRY_ORDER) }
    unscheduled.sortBy { it.createdAt }

    val dated = byDate.keys.sorted()
    fun day(date: LocalDate, dayNumber: Int?) = PlanDay(date, dayNumber, byDate[date].orEmpty())

    if (tripStart != null && tripEnd != null && tripEnd >= tripStart && daysBetween(tripStart, tripEnd) < MAX_TRIP_DAYS) {
        val total = daysBetween(tripStart, tripEnd).toInt() + 1
        return PlanLayout(
            before = dated.filter { it < tripStart }.map { day(it, null) },
            days = List(total) { i -> day(tripStart.plusDays(i.toLong()), i + 1) },
            after = dated.filter { it > tripEnd }.map { day(it, null) },
            unscheduled = unscheduled,
        )
    }

    // Only a start date: number the days from it, and show it even when empty so
    // there is somewhere to add the first item.
    if (tripStart != null && tripEnd == null) {
        val dates = (listOf(tripStart) + dated.filter { it >= tripStart }).distinct().sorted()
        return PlanLayout(
            before = dated.filter { it < tripStart }.map { day(it, null) },
            days = dates.map { day(it, daysBetween(tripStart, it).toInt() + 1) },
            after = emptyList(),
            unscheduled = unscheduled,
        )
    }

    return PlanLayout(emptyList(), dated.map { day(it, null) }, emptyList(), unscheduled)
}

fun layoutPlan(items: List<PlanItem>, trip: Trip): PlanLayout = layoutPlan(items, trip.startDate, trip.endDate)

/** What the page draws for a run of days, as `PlanRun` in `src/lib/plan.ts`. */
sealed interface PlanRun {
    /** A day with something happening on it. */
    data class Day(val day: PlanDay) : PlanRun

    /** Consecutive days with nothing new on them, oldest first. */
    data class Quiet(val days: List<PlanDay>, val carrying: List<PlanItem>) : PlanRun
}

/**
 * A quiet stretch shorter than this stays as ordinary days: folding one or two
 * days between full ones reads as a gap in the trip, not a tidier page.
 */
const val MIN_FOLD_DAYS = 3

/**
 * Folds the quiet days of a long trip so the page isn't a wall of empty days
 * and "Night 6 of 14". A day is quiet when nothing starts or ends on it: it is
 * empty, or a stay or tour is only carrying on through it. Consecutive quiet
 * days with the same things carrying on become one run, when there are at
 * least [MIN_FOLD_DAYS] of them. Today is never folded, so the page can still
 * open on it.
 */
fun foldPlanDays(days: List<PlanDay>, today: LocalDate): List<PlanRun> {
    val runs = mutableListOf<PlanRun>()
    for (day in days) {
        val isQuiet = day.date != today && day.entries.all { it.role == PlanRole.Middle }
        if (!isQuiet) {
            runs += PlanRun.Day(day)
            continue
        }
        val carrying = day.entries.map { it.item }
        val last = runs.lastOrNull()
        if (
            last is PlanRun.Quiet && last.days.last().date.plusDays(1) == day.date &&
            last.carrying.map { it.id } == carrying.map { it.id }
        ) {
            runs[runs.lastIndex] = last.copy(days = last.days + day)
        } else {
            runs += PlanRun.Quiet(listOf(day), carrying)
        }
    }
    return runs.flatMap { run ->
        if (run is PlanRun.Quiet && run.days.size < MIN_FOLD_DAYS) run.days.map(PlanRun::Day) else listOf(run)
    }
}

/** The second line of a quiet run: "Nothing planned", "Staying at Hotel Avenida". */
fun quietSummary(carrying: List<PlanItem>): String =
    if (carrying.isEmpty()) "Nothing planned"
    else carrying.joinToString(" · ") { if (it.kind == PlanKind.Stays) "Staying at ${it.title}" else it.title }

/**
 * Within a day: things at a set time in time order, then things with no time,
 * then the stays and tours carrying on from yesterday, which are the backdrop
 * to the day rather than events in it.
 */
private val ENTRY_ORDER = Comparator<PlanEntry> { a, b ->
    fun rank(entry: PlanEntry) = when {
        entry.role == PlanRole.Middle -> 2
        entryTime(entry) != null -> 0
        else -> 1
    }
    rank(a).compareTo(rank(b)).takeIf { it != 0 }
        ?: (entryTime(a)?.let(::hhmm) ?: "").compareTo(entryTime(b)?.let(::hhmm) ?: "").takeIf { it != 0 }
        ?: a.item.createdAt.compareTo(b.item.createdAt).takeIf { it != 0 }
        ?: a.item.id.compareTo(b.item.id)
}

/** The clock time this entry happens at on its day, if it has one. */
fun entryTime(entry: PlanEntry): LocalTime? = when (entry.role) {
    PlanRole.End -> entry.item.endTime
    PlanRole.Middle -> null
    else -> entry.item.startTime
}

private val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** 07:40:00 -> "07:40". */
fun hhmm(time: LocalTime): String = time.format(HHMM)

private class Words(val start: String, val end: String, val middle: (Int, Int) -> String)

private fun words(kind: PlanKind) = when (kind) {
    PlanKind.Stays -> Words("Check-in", "Check-out") { i, span -> "Night $i of ${span - 1}" }
    PlanKind.Flights, PlanKind.Transport -> Words("Departs", "Arrives") { _, _ -> "In transit" }
    else -> Words("Starts", "Ends") { i, span -> "Day $i of $span" }
}

private val MONTH_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", java.util.Locale.US)

/** 2026-12-14 -> "Dec 14". */
fun monthDay(date: LocalDate): String = date.format(MONTH_DAY)

private fun nightsWord(nights: Int) = "$nights ${if (nights == 1) "night" else "nights"}"

/**
 * The short line that says where in the item this day falls:
 * "07:40 – 08:35", "Check-in · 15:00 · 2 nights, until Dec 14", "Night 2 of 3",
 * "Check-out · 11:00 · after 2 nights", "Arrives 06:05".
 */
fun entryWhen(entry: PlanEntry): String {
    val item = entry.item
    val words = words(item.kind)
    val start = item.startTime?.let(::hhmm)
    val end = item.endTime?.let(::hhmm)
    return when (entry.role) {
        PlanRole.Single -> when {
            item.kind == PlanKind.Stays -> if (start != null) "Check-in · $start" else ""
            start != null && end != null && end != start -> "$start – $end"
            else -> start ?: end?.let { "Until $it" } ?: ""
        }
        PlanRole.Start -> if (item.kind == PlanKind.Stays) {
            // Say when it ends, so a stay is readable from its first day alone.
            val until = item.endDate?.let { ", until ${monthDay(it)}" }.orEmpty()
            listOfNotNull(words.start, start, nightsWord(entry.span - 1) + until).joinToString(" · ")
        } else {
            start?.let { "${words.start} $it" } ?: words.start
        }
        PlanRole.End -> if (item.kind == PlanKind.Stays) {
            listOfNotNull(words.end, end, "after ${nightsWord(entry.span - 1)}").joinToString(" · ")
        } else {
            end?.let { "${words.end} $it" } ?: words.end
        }
        PlanRole.Middle -> words.middle(entry.index, entry.span)
    }
}

/** "Lisbon → Porto" for a flight or transfer that names both ends. */
fun entryRoute(item: PlanItem): String? {
    val from = item.details[PlanDetail.FROM]?.trim().orEmpty()
    val to = item.details[PlanDetail.TO]?.trim().orEmpty()
    return if (from.isNotEmpty() && to.isNotEmpty()) "$from → $to" else null
}

/**
 * The second line of a row: when, then where. A night in the middle of a stay
 * is the backdrop to the day, so it leaves out the address it already showed.
 */
fun entryDetail(entry: PlanEntry): String {
    val where = if (entry.role == PlanRole.Middle) null
    else entryRoute(entry.item) ?: entry.item.location?.trim()?.takeIf(String::isNotEmpty)
    return listOf(entryWhen(entry), where).filterNot { it.isNullOrEmpty() }.joinToString(" · ")
}

/**
 * On today's page during the trip: the first thing still to come. Untimed
 * entries never count as "next"; there is no telling when they happen.
 * Compared to the minute, as the web does, so 14:00:30 still points at 14:00.
 */
fun nextEntryKey(day: PlanDay, now: LocalTime): String? {
    val current = now.truncatedTo(ChronoUnit.MINUTES)
    return day.entries.firstOrNull { entry -> entryTime(entry)?.let { it >= current } == true }?.key
}

/**
 * Where a new item lands when it is added from the floating button: today during
 * the trip, the first day before it, and undated otherwise.
 */
fun defaultPlanDate(trip: Trip, today: LocalDate = LocalDate.now()): LocalDate? = when (tripPhase(trip, today)) {
    is TripPhase.Active -> today
    is TripPhase.Upcoming -> trip.startDate
    else -> null
}

/* ------------------------------------------------------------------ form */

/** What the item form edits. Java-serializable so the open form survives rotation. */
data class PlanDraft(
    val kind: PlanKind = PlanKind.Activities,
    val title: String = "",
    val startDate: LocalDate? = null,
    val startTime: LocalTime? = null,
    val endDate: LocalDate? = null,
    val endTime: LocalTime? = null,
    val location: String = "",
    val confirmation: String = "",
    val note: String = "",
    val details: Map<String, String> = emptyMap(),
) : java.io.Serializable

/** Which `details` fields each kind's form offers. Anything else is dropped on save. */
val DETAIL_FIELDS: Map<PlanKind, List<String>> = mapOf(
    PlanKind.Flights to listOf(
        PlanDetail.AIRLINE, PlanDetail.FLIGHT_NUMBER, PlanDetail.FROM, PlanDetail.TO, PlanDetail.TERMINAL, PlanDetail.SEAT,
    ),
    PlanKind.Stays to listOf(PlanDetail.PHONE, PlanDetail.URL),
    PlanKind.Activities to listOf(PlanDetail.URL),
    PlanKind.Transport to listOf(PlanDetail.MODE, PlanDetail.FROM, PlanDetail.TO),
    PlanKind.Food to listOf(PlanDetail.PHONE, PlanDetail.URL),
    PlanKind.Other to listOf(PlanDetail.URL),
)

/** A dinner reservation is a moment: food has no end. Every other kind does. */
fun PlanKind.hasEnd(): Boolean = this != PlanKind.Food

data class PlanErrors(
    val title: String? = null,
    val startTime: String? = null,
    val endDate: String? = null,
    val endTime: String? = null,
) {
    val isEmpty: Boolean get() = title == null && startTime == null && endDate == null && endTime == null
}

/** The same rules the database enforces, worded for a person. */
fun validatePlanDraft(draft: PlanDraft): PlanErrors {
    val title = draft.title.trim()
    val titleError = when {
        title.isEmpty() -> if (draft.kind == PlanKind.Stays) "Where are you staying?" else "Give it a name."
        title.length > 120 -> "Keep it under 120 characters."
        else -> null
    }
    val startDate = draft.startDate
    if (startDate == null) {
        return PlanErrors(
            title = titleError,
            startTime = if (draft.startTime != null) "Pick a date for this time." else null,
            endDate = if (draft.endDate != null) "Pick a start date first." else null,
            endTime = if (draft.endDate == null && draft.endTime != null) "Pick a date for this time." else null,
        )
    }
    val endDate = draft.endDate
    if (endDate != null && endDate < startDate) {
        return PlanErrors(
            title = titleError,
            endDate = if (draft.kind == PlanKind.Stays) "Check-out can't be before check-in." else "This can't be before the start.",
        )
    }
    val start = draft.startTime
    val end = draft.endTime
    if (start != null && end != null && (endDate == null || endDate == startDate) && end < start) {
        return PlanErrors(
            title = titleError,
            endTime = if (draft.kind == PlanKind.Flights || draft.kind == PlanKind.Transport) {
                "Arriving the next day? Set the arrival date."
            } else {
                "This can't be before the start time."
            },
        )
    }
    return PlanErrors(title = titleError)
}

/** The draft as the row to save. Blank strings become nulls; foreign detail fields go. */
fun PlanDraft.toWrite(): PlanItemWrite {
    val details = DETAIL_FIELDS.getValue(kind).mapNotNull { key ->
        this.details[key]?.trim()?.takeIf(String::isNotEmpty)?.let { key to it }
    }.toMap()
    val start = startDate
    // An end on the start day is stored as no end date: the item ends the day it starts.
    val end = if (start != null && endDate != null && endDate != start) endDate else null
    return PlanItemWrite(
        kind = kind.wireName,
        title = title.trim(),
        startDate = start?.toString(),
        startTime = if (start != null) startTime?.let(::hhmm) else null,
        endDate = end?.toString(),
        endTime = if (start != null) endTime?.let(::hhmm) else null,
        location = location.trim().ifEmpty { null },
        confirmation = confirmation.trim().ifEmpty { null },
        details = details,
        note = note.trim().ifEmpty { null },
    )
}

fun PlanItem.toDraft() = PlanDraft(
    kind = kind,
    title = title,
    startDate = startDate,
    startTime = startTime,
    endDate = endDate,
    endTime = endTime,
    location = location.orEmpty(),
    confirmation = confirmation.orEmpty(),
    note = note.orEmpty(),
    details = details,
)

/* ------------------------------------------------------------------ dates */

fun daysBetween(from: LocalDate, to: LocalDate): Long = ChronoUnit.DAYS.between(from, to)
