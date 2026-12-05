package com.wayfare.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wayfare.app.core.Category
import com.wayfare.app.core.Expense
import com.wayfare.app.core.ExpenseDraft
import com.wayfare.app.core.SyncState
import com.wayfare.app.core.Trip
import com.wayfare.app.core.TripDraft
import com.wayfare.app.core.hhmm
import com.wayfare.app.core.money
import com.wayfare.app.core.shortDate
import com.wayfare.app.core.symbolFor
import com.wayfare.app.data.FxRepository
import kotlinx.coroutines.launch
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/* ------------------------------------------------------------------ trip */

@Composable
fun TripFormDialog(
    trip: Trip? = null,
    onDismiss: () -> Unit,
    onSave: suspend (TripDraft) -> Result<*>,
) {
    var name by rememberSaveable(trip?.id) { mutableStateOf(trip?.name.orEmpty()) }
    var destination by rememberSaveable(trip?.id) { mutableStateOf(trip?.destination.orEmpty()) }
    var start by rememberSaveable(trip?.id) { mutableStateOf(trip?.startDate) }
    var end by rememberSaveable(trip?.id) { mutableStateOf(trip?.endDate) }
    var budget by rememberSaveable(trip?.id) { mutableStateOf(trip?.budget?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var fieldErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dirty = name != trip?.name.orEmpty() || destination != trip?.destination.orEmpty() ||
        start != trip?.startDate || end != trip?.endDate || budget != trip?.budget?.stripTrailingZeros()?.toPlainString().orEmpty()

    fun dismiss() { if (busy) return; if (dirty) discard = true else onDismiss() }

    FormSheet(
        onDismissRequest = ::dismiss,
        canDismiss = !dirty && !busy,
        title = if (trip == null) "Where are you headed?" else "Update your trip",
        confirmButton = {
            PrimaryButton(
                text = if (trip == null) "Start the ledger" else "Save changes",
                busy = busy,
            ) {
                val amount = budget.ifBlank { "0" }.toBigDecimalOrNull()
                error = null
                fieldErrors = when {
                    name.isBlank() -> mapOf("name" to "Give the trip a name.")
                    amount == null || amount.signum() < 0 -> mapOf("budget" to "Budget must be zero or more.")
                    start != null && end != null && end!! < start!! -> mapOf("dates" to "Return must be on or after departure.")
                    else -> emptyMap()
                }
                if (fieldErrors.isEmpty()) scope.launch {
                    busy = true
                    onSave(TripDraft(name.trim(), destination.trim().ifBlank { null }, start, end, amount!!))
                        .onSuccess { onDismiss() }
                        .onFailure { error = it.message ?: "Could not save the trip." }
                    busy = false
                }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = ::dismiss) { Text("Cancel") } },
    ) {
        error?.let { Notice(it, true) }
        WayfareInput(name, { name = it.take(80); fieldErrors = fieldErrors - "name" }, "Trip name", error = fieldErrors["name"])
        WayfareInput(destination, { destination = it.take(120) }, "Destination", helper = "City, region or country")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DateField("Departure", start, { start = it; fieldErrors = fieldErrors - "dates" }, Modifier.weight(1f))
            DateField("Return", end, { end = it; fieldErrors = fieldErrors - "dates" }, Modifier.weight(1f), error = fieldErrors["dates"])
        }
        WayfareInput(
            budget, { budget = it; fieldErrors = fieldErrors - "budget" }, "Budget",
            error = fieldErrors["budget"], helper = "Leave blank to track spend without a limit.",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            prefix = { Text(symbolFor(trip?.currency ?: "EUR")) },
        )
    }
    if (discard) DiscardDialog("The details you entered have not been saved.", onDiscard = onDismiss, onKeep = { discard = false })
}

/* ------------------------------------------------------------------ expense */

@Composable
fun ExpenseFormDialog(
    expense: Expense? = null,
    readOnly: Boolean = false,
    currency: String = "EUR",
    initialPaidIn: String = currency,
    fx: FxRepository,
    payer: String? = null,
    onDismiss: () -> Unit,
    onSave: suspend (ExpenseDraft) -> Result<*>,
    onDelete: (suspend () -> Result<*>)? = null,
    onRememberCurrency: suspend (String) -> Unit = {},
) {
    if (readOnly && expense != null) {
        ReadOnlyExpenseSheet(expense, currency, payer, onDismiss)
        return
    }

    val snapshot by fx.snapshot.collectAsStateWithLifecycle()
    var title by rememberSaveable(expense?.id) { mutableStateOf(expense?.title.orEmpty()) }
    var amount by rememberSaveable(expense?.id) { mutableStateOf((expense?.originalAmount ?: expense?.amount)?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var paidIn by rememberSaveable(expense?.id, initialPaidIn) { mutableStateOf(expense?.originalCurrency ?: initialPaidIn) }
    var category by rememberSaveable(expense?.id) { mutableStateOf(expense?.category ?: Category.Food) }
    var spentOn by rememberSaveable(expense?.id) { mutableStateOf(expense?.spentOn ?: LocalDate.now()) }
    var note by rememberSaveable(expense?.id) { mutableStateOf(expense?.note.orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var fieldErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val parsed = amount.toBigDecimalOrNull()
    val converted = parsed?.let { fx.convert(it, paidIn, currency, snapshot) }
    val dirty = title != expense?.title.orEmpty() || amount != (expense?.originalAmount ?: expense?.amount)?.stripTrailingZeros()?.toPlainString().orEmpty() ||
        paidIn != (expense?.originalCurrency ?: initialPaidIn) || category != (expense?.category ?: Category.Food) ||
        spentOn != (expense?.spentOn ?: LocalDate.now()) || note != expense?.note.orEmpty()

    fun dismiss() {
        if (busy) return
        if (dirty) discard = true else onDismiss()
    }

    FormSheet(
        onDismissRequest = ::dismiss,
        canDismiss = !dirty && !busy,
        title = if (expense == null) "What did it cost?" else "Fix the details",
        confirmButton = {
            PrimaryButton(
                text = if (expense == null) "Add to ledger" else "Save changes",
                busy = busy,
            ) {
                val rate = if (paidIn == currency) null else fx.rateBetween(paidIn, currency, snapshot)
                error = null
                fieldErrors = when {
                    parsed == null || parsed.signum() <= 0 -> mapOf("amount" to "Enter an amount above zero.")
                    title.isBlank() -> mapOf("title" to "What was it for?")
                    paidIn != currency && rate == null -> mapOf("currency" to "No rate is available for $paidIn to $currency.")
                    else -> emptyMap()
                }
                if (fieldErrors.isEmpty()) scope.launch {
                    busy = true
                    val draft = ExpenseDraft(
                        title.trim(), converted ?: parsed!!.setScale(2, RoundingMode.HALF_UP),
                        if (paidIn == currency) null else parsed!!.setScale(2, RoundingMode.HALF_UP),
                        paidIn.takeIf { it != currency }, rate, category, spentOn, note.trim().ifBlank { null },
                    )
                    onSave(draft).onSuccess {
                        onRememberCurrency(paidIn)
                        onDismiss()
                    }.onFailure { error = it.message ?: "Could not save that expense." }
                    busy = false
                }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = ::dismiss) { Text("Cancel") } },
    ) {
        error?.let { Notice(it, true) }
        // The amount is the point of the form, so it is set large, with the
        // currency it was paid in right beside it.
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WayfareInput(
                amount, { amount = it; fieldErrors = fieldErrors - "amount" }, "Amount paid",
                Modifier.weight(1f),
                error = fieldErrors["amount"],
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.headlineSmallEmphasized,
            )
            CurrencyPicker(paidIn, { paidIn = it; fieldErrors = fieldErrors - "currency" }, Modifier.padding(top = 8.dp))
        }
        fieldErrors["currency"]?.let { FieldError(it) }
        if (paidIn != currency && converted != null) {
            Notice("≈ ${money(converted, currency)} · 1 $paidIn = ${fx.rateBetween(paidIn, currency, snapshot)?.setScale(4, RoundingMode.HALF_UP)} $currency${if (snapshot.stale) " · offline rate" else ""}")
        }
        WayfareInput(title, { title = it.take(120); fieldErrors = fieldErrors - "title" }, "What did you spend on?", error = fieldErrors["title"])
        ChoiceLabel("Category")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Category.entries.forEach { item ->
                FilterChip(
                    selected = category == item,
                    onClick = { category = item },
                    label = { Text(item.label) },
                    leadingIcon = { Icon(categoryIcon(item), null, Modifier.size(18.dp)) },
                    shape = MaterialTheme.shapes.small,
                )
            }
        }
        DateField("Date", spentOn, { spentOn = it ?: LocalDate.now() }, Modifier.fillMaxWidth())
        WayfareInput(note, { note = it.take(500) }, "Note (optional)", minLines = 2, maxLines = 4)
        if (expense != null && onDelete != null) {
            DestructiveButton("Delete entry", Modifier.fillMaxWidth(), Icons.Outlined.DeleteOutline) { confirmDelete = true }
        }
    }
    if (confirmDelete && onDelete != null) ConfirmDialog(
        title = "Delete this entry?",
        text = "This cannot be undone.",
        confirmLabel = "Delete",
        icon = Icons.Outlined.DeleteOutline,
        destructive = true,
        onConfirm = { scope.launch { onDelete().onSuccess { onDismiss() }.onFailure { error = it.message }; confirmDelete = false } },
        onDismiss = { confirmDelete = false },
        dismissLabel = "Keep",
    )
    if (discard) DiscardDialog("The expense has not been saved.", onDiscard = onDismiss, onKeep = { discard = false })
}

@Composable
private fun ReadOnlyExpenseSheet(expense: Expense, currency: String, payer: String?, onDismiss: () -> Unit) {
    FormSheet(
        onDismissRequest = onDismiss,
        title = expense.title,
        confirmButton = { SecondaryButton("Close", onClick = onDismiss) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShapedIcon(
                categoryIcon(expense.category), categoryShape(expense.category),
                size = 56.dp, iconSize = 26.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Column(Modifier.padding(start = 16.dp)) {
                Text(money(expense.amount, currency), style = MaterialTheme.typography.headlineMediumEmphasized)
                Text(
                    "${expense.category.label} · ${shortDate(expense.spentOn)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        expense.originalCurrency?.let {
            Text("Originally ${expense.originalAmount} $it", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        expense.note?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.EditOff, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Paid by ${payer ?: "another traveller"}. Only the person who added this expense can edit it.",
                Modifier.padding(start = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** An entry that never reached the server: kept, explained, retried or discarded. */
@Composable
fun UnsyncedExpenseDialog(
    expense: Expense,
    currency: String,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
) {
    val failed = expense.syncState == SyncState.Failed
    FormSheet(
        onDismissRequest = onDismiss,
        title = if (failed) "This expense was not saved" else "Waiting to sync",
        confirmButton = { PrimaryButton("Try again", onClick = onRetry) },
        dismissButton = {
            Row {
                if (failed) TextButton(onClick = onDiscard, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Discard") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShapedIcon(
                Icons.Outlined.CloudOff, MaterialShapes.Cookie6Sided,
                containerColor = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                expense.title,
                Modifier.weight(1f).padding(horizontal = 12.dp),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(money(expense.amount, currency), style = MaterialTheme.typography.titleMediumEmphasized)
        }
        Text(
            if (failed) "It is kept on this device so nothing is lost, but it is not counted in the trip total and other travellers cannot see it yet."
            else "It is saved on this device and will sync as soon as there is a connection. You can edit it once it lands.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        expense.syncError?.let { Notice(it, error = failed) }
    }
}

/* ------------------------------------------------------------------ sheet */

/**
 * Every form in the app arrives the same way: a sheet up from the bottom edge,
 * an emphasized title, a scrolling body, then the actions pinned under it.
 */
@Composable
internal fun FormSheet(
    onDismissRequest: () -> Unit,
    title: String,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit = {},
    canDismiss: Boolean = true,
    content: @Composable () -> Unit,
) {
    val currentCanDismiss by rememberUpdatedState(canDismiss)
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value ->
            if (value == SheetValue.Hidden && !currentCanDismiss) {
                currentOnDismiss()
                false
            } else true
        },
    )
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        // M3's 640dp cap: full width on a phone, a centred sheet on a tablet or in landscape.
        sheetMaxWidth = BottomSheetDefaults.SheetMaxWidth,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                title,
                Modifier.padding(horizontal = 24.dp).padding(bottom = 20.dp),
                style = MaterialTheme.typography.headlineSmallEmphasized,
            )
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) { content() }
            FlowRow(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                dismissButton()
                confirmButton()
            }
        }
    }
}

/** A yes/no question. Destructive ones put their verb in the error colour. */
@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
    icon: ImageVector? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    AlertDialog(
        onDismissRequest = { if (enabled) onDismiss() },
        icon = icon?.let { { Icon(it, null) } },
        iconContentColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = {
                    // A firm tick under the finger for the one press that removes something.
                    if (destructive) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onConfirm()
                },
                enabled = enabled,
                shapes = ButtonDefaults.shapes(),
                colors = if (destructive) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error) else ButtonDefaults.textButtonColors(),
            ) { Text(confirmLabel, style = MaterialTheme.typography.labelLargeEmphasized) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = enabled, shapes = ButtonDefaults.shapes()) { Text(dismissLabel) }
        },
    )
}

@Composable
internal fun DiscardDialog(text: String, onDiscard: () -> Unit, onKeep: () -> Unit) = ConfirmDialog(
    title = "Discard your changes?",
    text = text,
    confirmLabel = "Discard",
    onConfirm = onDiscard,
    onDismiss = onKeep,
    dismissLabel = "Keep editing",
)

/* ------------------------------------------------------------------ fields */

/** Persistent floating labels and local feedback, shared by every form. */
@Composable
internal fun WayfareInput(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    helper: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    minLines: Int = 1,
    maxLines: Int = 1,
    textStyle: TextStyle? = null,
    prefix: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    // A one-line field that doesn't say otherwise moves on to the next field,
    // so a form can be filled top to bottom without leaving the keyboard.
    val singleLine = maxLines == 1
    val options = if (singleLine && keyboardOptions.imeAction == ImeAction.Unspecified) {
        keyboardOptions.copy(imeAction = ImeAction.Next)
    } else keyboardOptions
    LaunchedEffect(error) { if (error != null) focus.requestFocus() }
    OutlinedTextField(
        value, onChange,
        modifier.fillMaxWidth().focusRequester(focus),
        label = { Text(label) },
        isError = error != null,
        supportingText = when {
            error != null -> { { Text(error, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } }
            helper != null -> { { Text(helper) } }
            else -> null
        },
        singleLine = singleLine, minLines = minLines, maxLines = maxLines,
        keyboardOptions = options, keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        textStyle = textStyle ?: MaterialTheme.typography.bodyLarge,
        prefix = prefix,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = MaterialTheme.shapes.large,
    )
}

/** A password field with an eye to show what was typed, for checking it before sending. */
@Composable
internal fun PasswordInput(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    imeAction: ImeAction = ImeAction.Next,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    WayfareInput(
        value, onChange, label, modifier,
        error = error,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = keyboardActions,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    if (visible) "Hide password" else "Show password",
                )
            }
        },
    )
}

@Composable
internal fun FieldError(message: String, modifier: Modifier = Modifier) {
    Text(
        message,
        modifier.padding(start = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
internal fun ChoiceLabel(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
}

/**
 * A field that opens a picker rather than taking typing. Drawn to sit in a
 * column of outlined text fields as one of them.
 */
@Composable
internal fun PickerField(
    label: String,
    value: String?,
    placeholder: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    error: String? = null,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val accent = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
                .border(if (error != null) 2.dp else 1.dp, if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline, shape)
                .clickable(onClick = onClick)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "$label, ${value ?: placeholder}"
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, color = accent, style = MaterialTheme.typography.bodySmall)
                Text(
                    value ?: placeholder,
                    color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(icon, null, Modifier.size(20.dp), tint = accent)
        }
        error?.let { FieldError(it, Modifier.padding(top = 4.dp)) }
    }
}

@Composable
fun DateField(label: String, value: LocalDate?, onChange: (LocalDate?) -> Unit, modifier: Modifier = Modifier, error: String? = null) {
    var open by remember { mutableStateOf(false) }
    PickerField(label, value?.let(::shortDate), "Add a date", Icons.Outlined.CalendarMonth, modifier, error) { open = true }
    if (open) {
        val millis = value?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        val picker = rememberDatePickerState(initialSelectedDateMillis = millis)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(picker.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() })
                    open = false
                }) { Text("Use date", style = MaterialTheme.typography.labelLargeEmphasized) }
            },
            dismissButton = {
                Row {
                    if (value != null) TextButton(onClick = { onChange(null); open = false }) { Text("Clear") }
                    TextButton(onClick = { open = false }) { Text("Cancel") }
                }
            },
        ) { DatePicker(picker) }
    }
}

/**
 * A wall-clock time with no zone, picked on a 24-hour dial to match how tickets
 * print it. The dialog's toggle swaps the dial for typed hours and minutes,
 * the quicker way to copy an exact departure off a ticket; a screen too short
 * for the dial opens on typing.
 */
@Composable
fun TimeField(label: String, value: LocalTime?, onChange: (LocalTime?) -> Unit, modifier: Modifier = Modifier, error: String? = null) {
    var open by remember { mutableStateOf(false) }
    PickerField(label, value?.let(::hhmm), "Add a time", Icons.Outlined.Schedule, modifier, error) { open = true }
    if (open) {
        val picker = rememberTimePickerState(
            initialHour = value?.hour ?: 9,
            initialMinute = value?.minute ?: 0,
            is24Hour = true,
        )
        val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        val roomForDial = windowHeight >= TimePickerDialogDefaults.MinHeightForTimePicker
        var mode by remember { mutableStateOf(if (roomForDial) TimePickerDisplayMode.Picker else TimePickerDisplayMode.Input) }
        TimePickerDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            modeToggleButton = {
                if (roomForDial) TimePickerDialogDefaults.DisplayModeToggle(
                    onDisplayModeChange = {
                        mode = if (mode == TimePickerDisplayMode.Picker) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker
                    },
                    displayMode = mode,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onChange(LocalTime.of(picker.hour, picker.minute))
                    open = false
                }) { Text("Use time", style = MaterialTheme.typography.labelLargeEmphasized) }
            },
            dismissButton = {
                Row {
                    if (value != null) TextButton(onClick = { onChange(null); open = false }) { Text("Clear") }
                    TextButton(onClick = { open = false }) { Text("Cancel") }
                }
            },
        ) {
            if (mode == TimePickerDisplayMode.Picker) TimePicker(picker) else TimeInput(picker)
        }
    }
}

/** A tonal button showing the chosen option, opening a menu of the rest. */
@Composable
internal fun <T> MenuButton(
    label: String,
    options: List<Pair<String, T>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        FilledTonalButton(
            onClick = { open = true },
            shapes = ButtonDefaults.shapes(),
            modifier = (if (fill) Modifier.fillMaxWidth() else Modifier).heightIn(min = 56.dp),
        ) {
            Text(label, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.size(4.dp))
            Icon(Icons.Outlined.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            options.forEach { (text, value) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(value); open = false })
            }
        }
    }
}

@Composable
private fun CurrencyPicker(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    MenuButton(value, FxRepository.CURRENCIES.map { it to it }, onChange, modifier.semantics { contentDescription = "Paid in $value" })
}
