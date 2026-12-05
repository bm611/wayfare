package com.wayfare.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wayfare.app.core.DETAIL_FIELDS
import com.wayfare.app.core.PlanDay
import com.wayfare.app.core.PlanDetail
import com.wayfare.app.core.PlanDraft
import com.wayfare.app.core.PlanEntry
import com.wayfare.app.core.PlanItem
import com.wayfare.app.core.PlanKind
import com.wayfare.app.core.PlanLayout
import com.wayfare.app.core.PlanRole
import com.wayfare.app.core.TRANSPORT_MODES
import com.wayfare.app.core.entryDetail
import com.wayfare.app.core.hasEnd
import com.wayfare.app.core.hhmm
import com.wayfare.app.core.toDraft
import com.wayfare.app.core.validatePlanDraft
import com.wayfare.app.feature.TripView
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/* ------------------------------------------------------------------ switch */

/**
 * Plan or Budget: a two-segment control on a cloud track, the chosen segment
 * lifted onto canvas. Matches the web's ViewSwitch.
 */
@Composable
fun TripViewSwitch(view: TripView, onChange: (TripView) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(SoftCloud).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf(
            Triple(TripView.Plan, "Plan", Icons.Outlined.Map),
            Triple(TripView.Budget, "Budget", Icons.Outlined.AccountBalanceWallet),
        ).forEach { (value, label, icon) ->
            val chosen = view == value
            Row(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(50))
                    .background(if (chosen) CanvasWhite else SoftCloud)
                    .clickable { onChange(value) }
                    .semantics {
                        role = Role.Tab
                        selected = chosen
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, Modifier.size(16.dp), tint = if (chosen) Ink else Ash)
                Text(
                    label,
                    Modifier.padding(start = 8.dp),
                    color = if (chosen) Ink else Ash,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ list */

/** "Sat, Sep 5" */
private val LONG_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

fun longDay(date: LocalDate): String = date.format(LONG_DAY)

/** Key of the lazy item that holds a day, so the page can scroll to today. */
fun planDayKey(date: LocalDate) = "plan-day-$date"

/**
 * The plan as rows of the trip page's list: one item per day, so the list keeps
 * its 24dp rhythm between days and can scroll straight to today.
 */
fun LazyListScope.planSection(
    layout: PlanLayout,
    hasItems: Boolean,
    loading: Boolean,
    error: String?,
    today: LocalDate,
    nextKey: String?,
    onRetry: () -> Unit,
    onAdd: (LocalDate?) -> Unit,
    onSelect: (PlanItem) -> Unit,
) {
    val pad = Modifier.padding(horizontal = 24.dp)
    if (loading) {
        item(key = "plan-loading") { TripLoadingSkeleton(pad, showCover = false) }
        return
    }
    error?.let {
        item(key = "plan-error") {
            Column(pad) {
                Notice(it, true)
                TextButton(onClick = onRetry) { Text("Try again", color = Ink) }
            }
        }
    }
    if (!hasItems && error == null) item(key = "plan-empty") {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(SoftCloud),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Map, null, tint = Ash, modifier = Modifier.size(24.dp)) }
            Text("Nothing planned yet", Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleMedium)
            Text(
                "Add flights, stays and things to do, and they fall into place day by day.",
                Modifier.padding(top = 4.dp),
                color = Ash,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    fun days(list: List<PlanDay>) = list.forEach { day ->
        item(key = planDayKey(day.date)) {
            PlanDaySection(
                day = day,
                isToday = day.date == today,
                nextKey = if (day.date == today) nextKey else null,
                onAdd = onAdd,
                onSelect = onSelect,
                modifier = Modifier.animateItem().then(pad),
            )
        }
    }

    if (layout.before.isNotEmpty()) {
        item(key = "plan-before") { GroupTitle("Before the trip", pad) }
        days(layout.before)
    }
    days(layout.days)
    if (layout.after.isNotEmpty()) {
        item(key = "plan-after") { GroupTitle("After the trip", pad) }
        days(layout.after)
    }
    if (layout.unscheduled.isNotEmpty() || hasItems) item(key = "plan-unscheduled") {
        Column(pad) {
            GroupTitle("Not scheduled yet") {
                CircleIconButton(Icons.Outlined.Add, "Add an idea for later") { onAdd(null) }
            }
            if (layout.unscheduled.isEmpty()) {
                Text("Ideas without a date wait here.", color = Ash, style = MaterialTheme.typography.bodyMedium)
            } else {
                layout.unscheduled.forEach { item ->
                    PlanEntryRow(PlanEntry(item, PlanRole.Single, 1, 1), isNext = false, onSelect = onSelect)
                }
            }
        }
    }
}

@Composable
private fun GroupTitle(title: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        action?.invoke()
    }
}

@Composable
private fun PlanDaySection(
    day: PlanDay,
    isToday: Boolean,
    nextKey: String?,
    onAdd: (LocalDate?) -> Unit,
    onSelect: (PlanItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = longDay(day.date)
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlowRow(
                Modifier.weight(1f).semantics(mergeDescendants = true) {
                    heading()
                    contentDescription = listOfNotNull(
                        day.dayNumber?.let { "Day $it" }, label, if (isToday) "today" else null,
                    ).joinToString(", ")
                },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                day.dayNumber?.let { Text("Day $it", style = MaterialTheme.typography.titleMedium) }
                Text(
                    label,
                    Modifier.align(Alignment.CenterVertically),
                    color = if (day.dayNumber != null) Ash else Ink,
                    style = if (day.dayNumber != null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                )
                if (isToday) Text(
                    "Today",
                    Modifier.align(Alignment.CenterVertically).clip(RoundedCornerShape(4.dp))
                        .background(Accent).padding(horizontal = 6.dp, vertical = 2.dp),
                    color = OnAccent,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            CircleIconButton(Icons.Outlined.Add, "Add to $label") { onAdd(day.date) }
        }
        if (day.entries.isEmpty()) {
            Text("Nothing planned", Modifier.padding(top = 2.dp), color = Ash, style = MaterialTheme.typography.bodyMedium)
        } else {
            day.entries.forEach { entry ->
                PlanEntryRow(entry, isNext = entry.key == nextKey, onSelect = onSelect)
            }
        }
    }
}

/**
 * Same silhouette as an expense row: a glyph in a circle, the title, then when
 * and where. The next thing today takes the accent; a night in the middle of a
 * stay is quieter, since it is the backdrop to the day.
 */
@Composable
private fun PlanEntryRow(entry: PlanEntry, isNext: Boolean, onSelect: (PlanItem) -> Unit) {
    val item = entry.item
    val backdrop = entry.role == PlanRole.Middle
    val detail = entryDetail(entry)
    Row(
        Modifier.fillMaxWidth().clickable { onSelect(item) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(if (isNext) Accent else SoftCloud),
            contentAlignment = Alignment.Center,
        ) {
            Icon(categoryIcon(item.kind.category), item.kind.label, Modifier.size(18.dp), tint = if (isNext) OnAccent else Ink)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                item.title,
                color = if (backdrop) Ash else Ink,
                style = if (backdrop) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) Text(
                detail,
                color = Ash,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isNext) Text("Next", color = AccentInk, style = MaterialTheme.typography.labelMedium)
    }
}

/* ------------------------------------------------------------------ form */

/** Per-kind wording, as `FORM` in the web's PlanItemSheet. */
private class KindForm(
    val title: String,
    val placeholder: String,
    val start: String,
    /** Null: the kind has no end (a dinner reservation is a moment). */
    val end: String?,
    val endDateHint: String? = null,
    /** Null: where it is lives in from/to instead. */
    val location: String?,
)

private fun kindForm(kind: PlanKind) = when (kind) {
    PlanKind.Flights -> KindForm("Flight", "Lisbon → Porto", "Departs", "Arrives", "Only if it lands on a later day.", null)
    PlanKind.Stays -> KindForm("Where you're staying", "Hotel Avenida", "Check-in", "Check-out", null, "Address")
    PlanKind.Activities -> KindForm("What", "Food tour in Alfama", "Starts", "Ends", "Only if it runs over several days.", "Where")
    PlanKind.Transport -> KindForm("What", "Train to Sintra", "Departs", "Arrives", "Only if it arrives on a later day.", null)
    PlanKind.Food -> KindForm("Where", "Taberna da Rua das Flores", "Reservation", null, null, "Address")
    PlanKind.Other -> KindForm("What", "Pick up museum passes", "Starts", "Ends", "Only if it runs over several days.", "Where")
}

/** Detail fields that sit up front; the rest wait behind "More details". */
private val MAIN_DETAILS = setOf(PlanDetail.AIRLINE, PlanDetail.FLIGHT_NUMBER, PlanDetail.MODE, PlanDetail.FROM, PlanDetail.TO)

private fun detailLabel(key: String) = when (key) {
    PlanDetail.AIRLINE -> "Airline"
    PlanDetail.FLIGHT_NUMBER -> "Flight number"
    PlanDetail.FROM -> "From"
    PlanDetail.TO -> "To"
    PlanDetail.TERMINAL -> "Terminal"
    PlanDetail.SEAT -> "Seat"
    PlanDetail.MODE -> "By"
    PlanDetail.PHONE -> "Phone"
    PlanDetail.URL -> "Website"
    else -> key
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanItemFormDialog(
    item: PlanItem?,
    /** The day a new item starts on, if it was added from a day's header. */
    defaultDate: LocalDate?,
    onDismiss: () -> Unit,
    onSave: suspend (PlanDraft) -> Result<*>,
    onDelete: (suspend () -> Result<*>)? = null,
) {
    val initial = remember(item?.id, defaultDate) { item?.toDraft() ?: PlanDraft(startDate = defaultDate) }
    var draft by rememberSaveable(item?.id, defaultDate) { mutableStateOf(initial) }
    var errors by remember { mutableStateOf(com.wayfare.app.core.PlanErrors()) }
    var failure by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var more by rememberSaveable(item?.id) {
        mutableStateOf(
            item != null && (item.confirmation != null || item.note != null || item.details.keys.any { it !in MAIN_DETAILS }),
        )
    }
    val scope = rememberCoroutineScope()
    val form = kindForm(draft.kind)
    val fields = DETAIL_FIELDS.getValue(draft.kind)
    val dirty = draft != initial

    fun dismiss() {
        if (busy) return
        if (dirty) discard = true else onDismiss()
    }

    fun setDetail(key: String, value: String) {
        draft = draft.copy(details = draft.details + (key to value))
    }

    @Composable
    fun DetailInput(key: String, modifier: Modifier = Modifier) {
        if (key == PlanDetail.MODE) {
            ModePicker(draft.details[key].orEmpty(), { setDetail(key, it) }, modifier)
        } else {
            WayfareInput(
                draft.details[key].orEmpty(),
                { setDetail(key, it.take(if (key == PlanDetail.URL) 300 else 80)) },
                detailLabel(key),
                modifier,
                keyboardOptions = when (key) {
                    PlanDetail.URL -> KeyboardOptions(keyboardType = KeyboardType.Uri)
                    PlanDetail.PHONE -> KeyboardOptions(keyboardType = KeyboardType.Phone)
                    else -> KeyboardOptions.Default
                },
            )
        }
    }

    FormSheet(
        onDismissRequest = ::dismiss,
        canDismiss = !dirty && !busy,
        title = { Text(if (item == null) "What's the plan?" else "Change the details", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                failure?.let { Notice(it, true) }
                Text("Kind", color = Ash, style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    PlanKind.entries.forEach { kind ->
                        FilterChip(
                            selected = draft.kind == kind,
                            onClick = { draft = draft.copy(kind = kind); errors = errors.copy(title = null) },
                            label = { Text(kind.label) },
                            leadingIcon = { Icon(categoryIcon(kind.category), null, Modifier.size(18.dp)) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Ink,
                                selectedLabelColor = CanvasWhite,
                                selectedLeadingIconColor = CanvasWhite,
                            ),
                        )
                    }
                }
                WayfareInput(
                    draft.title,
                    { draft = draft.copy(title = it.take(120)); errors = errors.copy(title = null) },
                    form.title,
                    error = errors.title,
                    helper = "For example, ${form.placeholder}",
                )
                fields.filter { it in MAIN_DETAILS }.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { DetailInput(it, Modifier.weight(1f)) }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
                DateField(
                    "${form.start} date",
                    draft.startDate,
                    { draft = draft.copy(startDate = it); errors = errors.copy(startTime = null, endDate = null, endTime = null) },
                    Modifier.fillMaxWidth(),
                )
                if (draft.startDate == null) {
                    Text("Leave blank to keep it as an idea for later.", color = Ash, style = MaterialTheme.typography.bodySmall)
                }
                TimeField(
                    "${form.start} time",
                    draft.startTime,
                    { draft = draft.copy(startTime = it); errors = errors.copy(startTime = null, endTime = null) },
                    error = errors.startTime,
                )
                if (form.end != null) {
                    DateField(
                        "${form.end} date",
                        draft.endDate,
                        { draft = draft.copy(endDate = it); errors = errors.copy(endDate = null, endTime = null) },
                        Modifier.fillMaxWidth(),
                        error = errors.endDate,
                    )
                    if (errors.endDate == null && form.endDateHint != null) {
                        Text(form.endDateHint, color = Ash, style = MaterialTheme.typography.bodySmall)
                    }
                    TimeField(
                        "${form.end} time",
                        draft.endTime,
                        { draft = draft.copy(endTime = it); errors = errors.copy(endTime = null) },
                        error = errors.endTime,
                    )
                }
                form.location?.let { label ->
                    WayfareInput(
                        draft.location, { draft = draft.copy(location = it.take(200)) }, label,
                        helper = "Street, area or place name",
                    )
                }
                TextButton(onClick = { more = !more }) {
                    Text(
                        if (more) "Hide more details" else "More details · booking reference, notes",
                        color = AccentInk,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (more) {
                    fields.filter { it !in MAIN_DETAILS }.forEach { DetailInput(it) }
                    WayfareInput(
                        draft.confirmation, { draft = draft.copy(confirmation = it.take(60)) }, "Booking reference",
                    )
                    WayfareInput(
                        draft.note, { draft = draft.copy(note = it.take(500)) }, "Note",
                        minLines = 2, maxLines = 4,
                    )
                }
                if (item != null && onDelete != null) {
                    SecondaryButton("Remove from plan", Modifier.fillMaxWidth(), pill = true) { confirmDelete = true }
                }
            }
        },
        confirmButton = {
            PrimaryButton(if (item == null) "Add to plan" else "Save changes", busy = busy) {
                // A kind without an end never keeps one left over from another kind.
                val checked = if (draft.kind.hasEnd()) draft else draft.copy(endDate = null, endTime = null)
                errors = validatePlanDraft(checked)
                failure = null
                if (errors.isEmpty) scope.launch {
                    busy = true
                    onSave(checked)
                        .onSuccess { onDismiss() }
                        .onFailure { failure = it.message ?: "Could not save that to the plan." }
                    busy = false
                }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = ::dismiss) { Text("Cancel") } },
    )
    if (confirmDelete && onDelete != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        shape = RoundedCornerShape(14.dp),
        title = { Text("Remove this from the plan?") },
        text = { Text("This cannot be undone.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                scope.launch {
                    busy = true
                    onDelete()
                        .onSuccess { onDismiss() }
                        .onFailure { failure = it.message ?: "Could not remove that from the plan." }
                    busy = false
                }
            }) { Text("Remove", color = ErrorRed, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
    )
    if (discard) AlertDialog(
        onDismissRequest = { discard = false },
        shape = RoundedCornerShape(14.dp),
        title = { Text("Discard your changes?") },
        text = { Text("This has not been saved to the plan.") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("Keep editing") } },
    )
}

@Composable
private fun ModePicker(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(detailLabel(PlanDetail.MODE), color = Ash, style = MaterialTheme.typography.bodyMedium)
        Box {
            SecondaryButton(
                TRANSPORT_MODES.firstOrNull { it.first == value }?.second ?: "Choose…",
                Modifier.fillMaxWidth(),
                pill = true,
            ) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("Choose…") }, onClick = { onChange(""); open = false })
                TRANSPORT_MODES.forEach { (mode, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { onChange(mode); open = false })
                }
            }
        }
    }
}

/** A wall-clock time with no zone, picked on a 24-hour dial to match how tickets print it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(label: String, value: LocalTime?, onChange: (LocalTime?) -> Unit, modifier: Modifier = Modifier, error: String? = null) {
    var open by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Ash, style = MaterialTheme.typography.bodyMedium)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .border(1.dp, if (error != null) ErrorRed else Hairline, RoundedCornerShape(8.dp))
                .clickable { open = true }.padding(16.dp)
                .semantics { contentDescription = "$label, ${value?.let(::hhmm) ?: "No time selected"}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value?.let(::hhmm) ?: "Add a time", Modifier.weight(1f), color = if (value == null) Ash else Ink)
            Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = Ash)
        }
        error?.let { FieldError(it) }
    }
    if (open) {
        val picker = rememberTimePickerState(
            initialHour = value?.hour ?: 9,
            initialMinute = value?.minute ?: 0,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(14.dp),
            text = { TimePicker(picker) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(LocalTime.of(picker.hour, picker.minute))
                    open = false
                }) { Text("Use time", color = Ink, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                Row {
                    if (value != null) TextButton(onClick = { onChange(null); open = false }) { Text("Clear") }
                    TextButton(onClick = { open = false }) { Text("Cancel") }
                }
            },
        )
    }
}
