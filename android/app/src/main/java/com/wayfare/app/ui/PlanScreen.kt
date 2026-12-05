package com.wayfare.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import com.wayfare.app.core.PlanRun
import com.wayfare.app.core.TRANSPORT_MODES
import com.wayfare.app.core.entryDetail
import com.wayfare.app.core.foldPlanDays
import com.wayfare.app.core.hasEnd
import com.wayfare.app.core.quietSummary
import com.wayfare.app.core.toDraft
import com.wayfare.app.core.validatePlanDraft
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/* ------------------------------------------------------------------ list */

/** "Sat, Sep 5" */
private val LONG_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

fun longDay(date: LocalDate): String = date.format(LONG_DAY)

private val SHORT_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.US)

/** "Sep 7 – 12", or "Sep 28 – Oct 3" across a month. */
private fun dayRange(from: LocalDate, to: LocalDate): String {
    val sameMonth = from.year == to.year && from.month == to.month
    return "${from.format(SHORT_MONTH)} ${from.dayOfMonth} – " +
        (if (sameMonth) "" else "${to.format(SHORT_MONTH)} ") + to.dayOfMonth
}

/** Key of the lazy item that holds a day, so the page can scroll to today. */
fun planDayKey(date: LocalDate) = "plan-day-$date"

/**
 * The plan as rows of the trip page's list: one item per day, so the page can
 * scroll straight to today.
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
    /** Read flights, stays and plans out of a pasted booking. */
    onImport: () -> Unit,
) {
    if (loading) {
        item(key = "plan-loading") { LoadingState("Loading the plan") }
        return
    }
    error?.let {
        item(key = "plan-error") {
            Column {
                Notice(it, true)
                TextButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text("Try again") }
            }
        }
    }
    if (!hasItems && error == null) item(key = "plan-empty") {
        EmptyState(
            Icons.Outlined.Map, MaterialShapes.Clover8Leaf,
            title = "Nothing planned yet",
            body = "Add flights, stays and things to do, and they fall into place day by day. " +
                "Or paste a confirmation email and Wayfare picks out the details.",
        ) {
            SecondaryButton("Paste a booking", icon = Icons.Outlined.ContentPaste, onClick = onImport)
        }
    }

    // Quiet stretches of a long trip fold into one row each, so only the days
    // with something happening take up room.
    fun days(list: List<PlanDay>) = foldPlanDays(list, today).forEach { run ->
        when (run) {
            is PlanRun.Day -> item(key = planDayKey(run.day.date)) {
                PlanDaySection(
                    day = run.day,
                    isToday = run.day.date == today,
                    nextKey = if (run.day.date == today) nextKey else null,
                    onAdd = onAdd,
                    onSelect = onSelect,
                    modifier = Modifier.animateItem(),
                )
            }
            is PlanRun.Quiet -> item(key = "plan-quiet-${run.days.first().date}") {
                QuietRun(run, onAdd, Modifier.animateItem())
            }
        }
    }

    if (layout.before.isNotEmpty()) {
        item(key = "plan-before") { SectionHeader("Before the trip", Modifier.animateItem()) }
        days(layout.before)
    }
    days(layout.days)
    if (layout.after.isNotEmpty()) {
        item(key = "plan-after") { SectionHeader("After the trip", Modifier.animateItem()) }
        days(layout.after)
    }
    if (layout.unscheduled.isNotEmpty() || hasItems) item(key = "plan-unscheduled") {
        Column(Modifier.animateItem()) {
            SectionHeader("Not scheduled yet", count = layout.unscheduled.size.takeIf { it > 0 }) {
                AddButton("Add an idea for later") { onAdd(null) }
            }
            if (layout.unscheduled.isEmpty()) {
                QuietRow("Ideas without a date wait here.") { onAdd(null) }
            } else {
                EntryGroup(layout.unscheduled.map { PlanEntry(it, PlanRole.Single, 1, 1) }, nextKey = null, onSelect = onSelect)
            }
        }
    }
}

@Composable
private fun AddButton(description: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, shape = MaterialShapes.Cookie4Sided.toShape()) {
        Icon(Icons.Outlined.Add, description)
    }
}

/** An empty slot that is itself the way to fill it. */
@Composable
private fun QuietRow(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(text, Modifier.padding(horizontal = 20.dp, vertical = 16.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * A stretch of days with nothing new on them, as one quiet row: "Days 4–9 ·
 * Sep 7 – 12" over "Staying at Hotel Avenida". Tapping it adds to its first day.
 */
@Composable
private fun QuietRun(run: PlanRun.Quiet, onAdd: (LocalDate?) -> Unit, modifier: Modifier = Modifier) {
    val first = run.days.first()
    val last = run.days.last()
    val single = run.days.size == 1
    val numbers = if (first.dayNumber == null || last.dayNumber == null) null
    else if (single) "Day ${first.dayNumber}" else "Days ${first.dayNumber}–${last.dayNumber}"
    val dates = if (single) longDay(first.date) else dayRange(first.date, last.date)
    val summary = quietSummary(run.carrying)
    Surface(
        onClick = { onAdd(first.date) },
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = listOfNotNull(numbers, dates, summary, "add to ${longDay(first.date)}").joinToString(", ")
        },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    numbers?.let {
                        Text(
                            "$it · ",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                        )
                    }
                    Text(dates, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(summary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Outlined.Add, null, Modifier.padding(start = 12.dp).size(20.dp))
        }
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
        Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).semantics(mergeDescendants = true) {
                    heading()
                    contentDescription = listOfNotNull(
                        day.dayNumber?.let { "Day $it" }, label, if (isToday) "today" else null,
                    ).joinToString(", ")
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // One turning thing per screen: today's next entry when there is
                // one, otherwise today's badge.
                DayBadge(day, isToday, spinning = isToday && day.entries.none { it.key == nextKey })
                Column(Modifier.padding(start = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            day.dayNumber?.let { "Day $it" } ?: label,
                            style = MaterialTheme.typography.titleLargeEmphasized,
                        )
                        if (isToday) Text(
                            "Today",
                            Modifier.padding(start = 10.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelMediumEmphasized,
                        )
                    }
                    if (day.dayNumber != null) Text(
                        label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            AddButton("Add to $label") { onAdd(day.date) }
        }
        if (day.entries.isEmpty()) {
            QuietRow("Nothing planned") { onAdd(day.date) }
        } else {
            EntryGroup(day.entries, nextKey, onSelect)
        }
    }
}

/**
 * The day's number in a nine-sided cookie. Today's is filled with the primary
 * colour and, when [spinning], turns slowly — only while no "Next" entry below
 * it is already turning, so the plan has a single moving anchor.
 */
@Composable
private fun DayBadge(day: PlanDay, isToday: Boolean, spinning: Boolean) {
    val spin = if (spinning) rememberSpin(20_000) else ({ 0f })
    val container = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val content = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(52.dp)
                .graphicsLayer { rotationZ = spin() }
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(container),
        )
        val number = day.dayNumber
        if (number != null) {
            Text(number.toString(), color = content, style = MaterialTheme.typography.titleLargeEmphasized)
        } else {
            Icon(Icons.Outlined.Event, null, Modifier.size(22.dp), tint = content)
        }
    }
}

/** A day's entries as one segmented group: rounded at its ends, tight in the middle. */
@Composable
private fun EntryGroup(entries: List<PlanEntry>, nextKey: String?, onSelect: (PlanItem) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        entries.forEachIndexed { index, entry ->
            PlanEntryItem(entry, index, entries.size, isNext = entry.key == nextKey, onSelect = onSelect)
        }
    }
}

/**
 * A glyph in its category's shape, the title, then when and where. The next
 * thing today is lifted into the primary container with its shape turning; a
 * night in the middle of a stay is quieter, since it is the backdrop to the day.
 */
@Composable
private fun PlanEntryItem(entry: PlanEntry, index: Int, count: Int, isNext: Boolean, onSelect: (PlanItem) -> Unit) {
    val item = entry.item
    val backdrop = entry.role == PlanRole.Middle
    val detail = entryDetail(entry)
    val spin = if (isNext) rememberSpin() else ({ 0f })
    SegmentedListItem(
        onClick = { onSelect(item) },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = if (isNext) segmentColors(MaterialTheme.colorScheme.primaryContainer) else segmentColors(),
        leadingContent = {
            ShapedIcon(
                categoryIcon(item.kind.category), categoryShape(item.kind.category),
                contentDescription = item.kind.label,
                containerColor = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (isNext) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                rotation = spin,
            )
        },
        supportingContent = if (detail.isNotEmpty()) {
            { Text(detail, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } else null,
        trailingContent = if (isNext) {
            {
                Text(
                    "Next",
                    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelMediumEmphasized,
                )
            }
        } else null,
    ) {
        Text(
            item.title,
            color = if (backdrop) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            style = if (backdrop) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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

@Composable
fun PlanItemFormDialog(
    item: PlanItem?,
    /** The day a new item starts on, if it was added from a day's header. */
    defaultDate: LocalDate?,
    onDismiss: () -> Unit,
    onSave: suspend (PlanDraft) -> Result<*>,
    onDelete: (suspend () -> Result<*>)? = null,
    /** A new item filled in already, such as one read from a pasted booking. */
    prefill: PlanDraft? = null,
    /** Wording for when the form isn't simply adding to the plan. */
    title: String? = null,
    saveLabel: String? = null,
) {
    val initial = remember(item?.id, defaultDate, prefill) { item?.toDraft() ?: prefill ?: PlanDraft(startDate = defaultDate) }
    var draft by rememberSaveable(item?.id, defaultDate, prefill) { mutableStateOf(initial) }
    var errors by remember { mutableStateOf(com.wayfare.app.core.PlanErrors()) }
    var failure by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    // Open the extra fields whenever something is already in them.
    var more by rememberSaveable(item?.id, prefill) {
        mutableStateOf(
            initial.confirmation.isNotBlank() || initial.note.isNotBlank() ||
                initial.details.any { (key, value) -> key !in MAIN_DETAILS && value.isNotBlank() },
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
        title = title ?: if (item == null) "What's the plan?" else "Change the details",
        confirmButton = {
            PrimaryButton(saveLabel ?: if (item == null) "Add to plan" else "Save changes", busy = busy) {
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
    ) {
        failure?.let { Notice(it, true) }
        ChoiceLabel("Kind")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PlanKind.entries.forEach { kind ->
                FilterChip(
                    selected = draft.kind == kind,
                    onClick = { draft = draft.copy(kind = kind); errors = errors.copy(title = null) },
                    label = { Text(kind.label) },
                    leadingIcon = { Icon(categoryIcon(kind.category), null, Modifier.size(18.dp)) },
                    shape = MaterialTheme.shapes.small,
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
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DateField(
                "${form.start} date",
                draft.startDate,
                { draft = draft.copy(startDate = it); errors = errors.copy(startTime = null, endDate = null, endTime = null) },
                Modifier.weight(1f),
            )
            TimeField(
                "${form.start} time",
                draft.startTime,
                { draft = draft.copy(startTime = it); errors = errors.copy(startTime = null, endTime = null) },
                Modifier.weight(1f),
                error = errors.startTime,
            )
        }
        if (draft.startDate == null) {
            HelperText("Leave the date blank to keep it as an idea for later.")
        }
        if (form.end != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField(
                    "${form.end} date",
                    draft.endDate,
                    { draft = draft.copy(endDate = it); errors = errors.copy(endDate = null, endTime = null) },
                    Modifier.weight(1f),
                    error = errors.endDate,
                )
                TimeField(
                    "${form.end} time",
                    draft.endTime,
                    { draft = draft.copy(endTime = it); errors = errors.copy(endTime = null) },
                    Modifier.weight(1f),
                    error = errors.endTime,
                )
            }
            if (errors.endDate == null && form.endDateHint != null) HelperText(form.endDateHint)
        }
        form.location?.let { label ->
            WayfareInput(
                draft.location, { draft = draft.copy(location = it.take(200)) }, label,
                helper = "Street, area or place name",
            )
        }
        TextButton(onClick = { more = !more }, shapes = ButtonDefaults.shapes()) {
            Icon(if (more) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.size(20.dp))
            Text(
                if (more) "Hide more details" else "More details · booking reference, notes",
                Modifier.padding(start = 8.dp),
            )
        }
        AnimatedVisibility(
            more,
            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                fields.filter { it !in MAIN_DETAILS }.forEach { DetailInput(it) }
                WayfareInput(
                    draft.confirmation, { draft = draft.copy(confirmation = it.take(60)) }, "Booking reference",
                )
                WayfareInput(
                    draft.note, { draft = draft.copy(note = it.take(500)) }, "Note",
                    minLines = 2, maxLines = 4,
                )
            }
        }
        if (item != null && onDelete != null) {
            DestructiveButton("Remove from plan", Modifier.fillMaxWidth(), Icons.Outlined.DeleteOutline) { confirmDelete = true }
        }
    }
    if (confirmDelete && onDelete != null) ConfirmDialog(
        title = "Remove this from the plan?",
        text = "This cannot be undone.",
        confirmLabel = "Remove",
        icon = Icons.Outlined.DeleteOutline,
        destructive = true,
        dismissLabel = "Keep",
        onDismiss = { confirmDelete = false },
        onConfirm = {
            confirmDelete = false
            scope.launch {
                busy = true
                onDelete()
                    .onSuccess { onDismiss() }
                    .onFailure { failure = it.message ?: "Could not remove that from the plan." }
                busy = false
            }
        },
    )
    if (discard) DiscardDialog("This has not been saved to the plan.", onDiscard = onDismiss, onKeep = { discard = false })
}

@Composable
private fun HelperText(text: String) {
    Text(
        text,
        Modifier.padding(start = 16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun ModePicker(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        PickerField(
            detailLabel(PlanDetail.MODE),
            TRANSPORT_MODES.firstOrNull { it.first == value }?.second,
            "Choose…",
            Icons.Outlined.ArrowDropDown,
        ) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            DropdownMenuItem(text = { Text("Choose…") }, onClick = { onChange(""); open = false })
            TRANSPORT_MODES.forEach { (mode, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { onChange(mode); open = false })
            }
        }
    }
}
