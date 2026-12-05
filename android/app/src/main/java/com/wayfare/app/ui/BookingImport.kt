package com.wayfare.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wayfare.app.core.MAX_BOOKING_TEXT
import com.wayfare.app.core.PlanDraft
import com.wayfare.app.core.PlanItem
import com.wayfare.app.core.ReadBooking
import com.wayfare.app.core.alreadyPlanned
import com.wayfare.app.core.bookingSummary
import com.wayfare.app.core.draftWhen
import com.wayfare.app.core.draftWhere
import com.wayfare.app.core.validatePlanDraft
import kotlinx.coroutines.launch

/** One draft on the review list. */
private data class Found(val draft: PlanDraft, val chosen: Boolean, val duplicate: Boolean)

/**
 * Paste a confirmation email, an itinerary or plain notes; get back the
 * flights, stays and plans in it to look over before they join the plan.
 * Ported from the web's `BookingImportSheet.tsx`. Nothing is saved until the
 * traveller says so, and each item can be corrected first in the usual form.
 */
@Composable
fun BookingImportSheet(
    /** The plan as it stands, to spot bookings that are already in it. */
    planItems: List<PlanItem>,
    onDismiss: () -> Unit,
    onRead: suspend (String) -> Result<ReadBooking>,
    onAdd: suspend (PlanDraft) -> Result<*>,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Found>?>(null) }
    var remark by remember { mutableStateOf("") }
    var reading by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var discard by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val list = found
    val chosen = list.orEmpty().filter(Found::chosen)
    val busy = reading || adding
    val dirty = if (list != null) chosen.isNotEmpty() else text.isNotBlank()

    fun dismiss() {
        if (busy) return
        if (dirty) discard = true else onDismiss()
    }

    fun read() {
        if (busy || text.isBlank()) return
        scope.launch {
            reading = true
            failure = null
            onRead(text)
                .onSuccess { result ->
                    found = result.drafts.map { draft ->
                        val duplicate = alreadyPlanned(draft, planItems)
                        Found(draft, chosen = !duplicate, duplicate = duplicate)
                    }
                    remark = result.remark
                }
                .onFailure { failure = it.message ?: "Couldn't read that booking." }
            reading = false
        }
    }

    fun addChosen() {
        val current = found ?: return
        if (busy || chosen.isEmpty()) return
        scope.launch {
            adding = true
            failure = null
            // One at a time, so a failure part-way leaves a list of exactly what's left.
            val remaining = current.toMutableList()
            for (entry in chosen) {
                val saved = onAdd(entry.draft)
                if (saved.isFailure) {
                    found = remaining
                    failure = saved.exceptionOrNull()?.message ?: "Couldn't add everything to the plan."
                    adding = false
                    return@launch
                }
                remaining.remove(entry)
            }
            adding = false
            onDismiss()
        }
    }

    fun update(index: Int, change: (Found) -> Found) {
        found = found?.mapIndexed { i, entry -> if (i == index) change(entry) else entry }
    }

    FormSheet(
        onDismissRequest = ::dismiss,
        canDismiss = !dirty && !busy,
        title = when {
            list == null -> "Paste a booking"
            list.isEmpty() -> "Nothing to add"
            else -> "Found ${bookingSummary(list.map { it.draft.kind })}"
        },
        confirmButton = {
            when {
                list == null -> PrimaryButton(
                    if (reading) "Reading…" else "Read booking",
                    busy = reading,
                    enabled = text.isNotBlank(),
                    onClick = ::read,
                )
                list.isEmpty() -> SecondaryButton("Try different text", icon = Icons.Outlined.Refresh) { found = null }
                else -> PrimaryButton(
                    if (chosen.isEmpty()) "Choose what to add" else "Add ${chosen.size} to plan",
                    busy = adding,
                    enabled = chosen.isNotEmpty(),
                    onClick = ::addChosen,
                )
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = ::dismiss) { Text("Cancel") } },
    ) {
        failure?.let { Notice(it, true) }
        if (list == null) {
            WayfareInput(
                text,
                { text = it.take(MAX_BOOKING_TEXT) },
                "Confirmation email, itinerary or notes",
                helper = "The text goes to Wayfare's AI provider to pick out the details, and isn't kept. " +
                    "You'll check everything before it's added.",
                minLines = 8,
                maxLines = 14,
            )
        } else {
            if (remark.isNotBlank()) Notice(remark)
            if (list.isEmpty()) {
                Text(
                    if (remark.isNotBlank()) "There was nothing else to add."
                    else "There were no flights, stays or plans in that text that could be read.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEachIndexed { index, entry ->
                        FoundRow(
                            entry = entry,
                            enabled = !busy,
                            onToggle = { update(index) { it.copy(chosen = !it.chosen) } },
                            onEdit = { editing = index },
                        )
                    }
                }
                TextButton(enabled = !busy, onClick = { found = null }, shapes = ButtonDefaults.shapes()) {
                    Text("Paste different text")
                }
            }
        }
    }

    // The usual item form, on top of the review: saving here only corrects the draft.
    editing?.let { index ->
        list?.getOrNull(index)?.let { entry ->
            PlanItemFormDialog(
                item = null,
                defaultDate = null,
                prefill = entry.draft,
                title = "Check the details",
                saveLabel = "Done",
                onDismiss = { editing = null },
                onSave = { draft ->
                    update(index) { it.copy(draft = draft, chosen = true) }
                    Result.success(Unit)
                },
            )
        }
    }
    if (discard) DiscardDialog(
        if (list != null) "What was found hasn't been added to the plan." else "The pasted text will be lost.",
        onDiscard = onDismiss,
        onKeep = { discard = false },
    )
}

@Composable
private fun FoundRow(entry: Found, enabled: Boolean, onToggle: () -> Unit, onEdit: () -> Unit) {
    val draft = entry.draft
    val where = draftWhere(draft)
    // The form's own rules; the server mends most things, but say so if not.
    val incomplete = !validatePlanDraft(draft).isEmpty
    Surface(
        checked = entry.chosen,
        onCheckedChange = { onToggle() },
        enabled = enabled && !incomplete,
        shape = MaterialTheme.shapes.large,
        color = if (entry.chosen) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (entry.chosen) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The whole row toggles; the box only shows the state.
            Checkbox(checked = entry.chosen, onCheckedChange = null, enabled = enabled && !incomplete, modifier = Modifier.padding(12.dp))
            ShapedIcon(
                categoryIcon(draft.kind.category), categoryShape(draft.kind.category),
                contentDescription = draft.kind.label,
            )
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    draft.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (entry.chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(draftWhen(draft), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (where.isNotEmpty()) Text(
                    where,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.duplicate) Text(
                    "Already in your plan",
                    Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (incomplete) Text(
                    "Needs a fix before it can be added",
                    Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            IconButton(onClick = onEdit, enabled = enabled) {
                Icon(Icons.Outlined.Edit, "Edit ${draft.title}", Modifier.size(20.dp))
            }
        }
    }
}
