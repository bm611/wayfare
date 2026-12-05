package com.wayfare.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wayfare.app.AppContainer
import com.wayfare.app.core.TripPhase
import com.wayfare.app.core.TripSummary
import com.wayfare.app.core.dateRange
import com.wayfare.app.core.tripPhase
import com.wayfare.app.feature.TripsViewModel
import kotlinx.coroutines.launch

@Composable
fun TripsScreen(
    viewModel: TripsViewModel,
    container: AppContainer,
    onOpenTrip: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingInvite by container.preferences.pendingInvite.collectAsState(initial = null)
    var showTripForm by remember { mutableStateOf(false) }
    var showJoin by remember { mutableStateOf(false) }
    var inviteSeed by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteAccount by remember { mutableStateOf(false) }

    LaunchedEffect(pendingInvite) {
        pendingInvite?.let {
            inviteSeed = it
            showJoin = true
        }
    }

    OnResume(viewModel::onResume)

    val active = state.trips.filter { tripPhase(it.trip) is TripPhase.Active }
    val upcoming = state.trips.filter { tripPhase(it.trip) is TripPhase.Upcoming }
    val undated = state.trips.filter { tripPhase(it.trip) is TripPhase.Undated }
    val past = state.trips.filter { tripPhase(it.trip) is TripPhase.Past }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    // The FAB says "New trip" at the top of the list and tucks into a bare plus
    // once the list is being read.
    val fabExpanded by remember { derivedStateOf { !listState.canScrollBackward } }
    val empty = !state.loading && state.trips.isEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Your trips", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                subtitle = { Text(tripsSubtitle(active.size, upcoming.size + undated.size, past.size), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                // A quiet mark, not a second primary: the hero card and the FAB
                // are where the colour goes on this page.
                navigationIcon = {
                    BrandMark(
                        Modifier.padding(start = 12.dp, end = 4.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                },
                // Two matching tonal buttons, each named on long press.
                actions = {
                    TopBarAction("Join a trip", onClick = { showJoin = true }) {
                        Icon(Icons.Outlined.GroupAdd, "Join a trip")
                    }
                    Box(Modifier.padding(end = 8.dp)) {
                        TopBarAction("Account", onClick = { showMenu = true }) {
                            Icon(Icons.Outlined.Person, "Account")
                        }
                        AccountMenu(
                            expanded = showMenu,
                            onDismiss = { showMenu = false },
                            onRefresh = viewModel::refresh,
                            onSignOut = onSignOut,
                            onDeleteAccount = { showDeleteAccount = true },
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        floatingActionButton = {
            if (!state.loading && !empty) MediumExtendedFloatingActionButton(
                text = { Text("New trip") },
                icon = { Icon(Icons.Outlined.Add, null) },
                onClick = { showTripForm = true },
                expanded = fabExpanded,
            )
        },
    ) { insets ->
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize().padding(top = insets.calculateTopPadding()),
            state = pullState,
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullState,
                    isRefreshing = state.refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            // The top bar listens on the list itself, inside pull-to-refresh, so a
            // drag back down re-expands the title before it can start a refresh.
            // Outside it, the refresh took the drag and the title stayed collapsed.
            LazyColumn(
                Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
                state = listState,
                // Clear of the FAB (a 80dp medium FAB plus its margin) and the gesture bar.
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 8.dp,
                    bottom = insets.calculateBottomPadding() + 112.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.error?.let { message -> item(key = "error") { Notice(message, true) } }
                when {
                    state.loading -> item(key = "loading") { LoadingState("Loading trips") }
                    empty -> item(key = "empty") {
                        EmptyState(
                            Icons.Outlined.Explore, MaterialShapes.Cookie9Sided,
                            title = "Good trips start here",
                            body = "Add a trip, set a budget, and log each cost as it lands.",
                        ) {
                            PrimaryButton("New trip", icon = Icons.Outlined.Add) { showTripForm = true }
                            TextButton(onClick = { showJoin = true }, shapes = ButtonDefaults.shapes()) {
                                Text("I have an invite code")
                            }
                        }
                    }
                    else -> {
                        if (active.isNotEmpty()) {
                            item(key = "h-active") { SectionHeader("Under way", Modifier.animateItem()) }
                            items(active, key = { it.trip.id }) { summary ->
                                ActiveTripCard(summary, Modifier.animateItem()) { onOpenTrip(summary.trip.id) }
                            }
                        }
                        if (upcoming.isNotEmpty()) {
                            item(key = "h-upcoming") { SectionHeader("Coming up", Modifier.animateItem().padding(top = 8.dp), count = upcoming.size) }
                            items(upcoming, key = { it.trip.id }) { summary ->
                                TripCard(summary, Modifier.animateItem()) { onOpenTrip(summary.trip.id) }
                            }
                        }
                        if (undated.isNotEmpty()) {
                            item(key = "h-undated") { SectionHeader("Dates open", Modifier.animateItem().padding(top = 8.dp), count = undated.size) }
                            items(undated, key = { it.trip.id }) { summary ->
                                TripCard(summary, Modifier.animateItem()) { onOpenTrip(summary.trip.id) }
                            }
                        }
                        // Finished trips are collected, stamps on a passport page, two across.
                        if (past.isNotEmpty()) {
                            item(key = "h-past") { SectionHeader("Past trips", Modifier.animateItem().padding(top = 8.dp), count = past.size) }
                            items(past.chunked(2), key = { row -> "past-" + row.first().trip.id }) { row ->
                                // Both tiles take the taller one's height, so a wrapped line
                                // at a large font size never leaves the pair ragged.
                                Row(
                                    Modifier.fillMaxWidth().height(IntrinsicSize.Max).animateItem(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    row.forEach { summary ->
                                        StampTile(summary, Modifier.weight(1f).fillMaxHeight()) { onOpenTrip(summary.trip.id) }
                                    }
                                    if (row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTripForm) TripFormDialog(
        onDismiss = { showTripForm = false },
        onSave = viewModel::createTrip,
    )
    if (showJoin) JoinTripDialog(
        initialCode = inviteSeed,
        onDismiss = { showJoin = false },
        onJoin = { code ->
            viewModel.joinTrip(code).onSuccess { tripId ->
                container.preferences.setPendingInvite(null)
                showJoin = false
                inviteSeed = ""
                onOpenTrip(tripId)
            }
        },
    )
    if (showDeleteAccount) {
        val accountId = container.repository.currentUserId()
        val owned = state.trips.filter { it.trip.ownerId == accountId }
        DeleteAccountDialog(
            trips = owned.size,
            expenses = owned.sumOf { it.entries },
            onDismiss = { showDeleteAccount = false },
            onDelete = {
                viewModel.deleteAccount().onSuccess {
                    container.preferences.setPendingInvite(null)
                }
            },
        )
    }
}

/** A tonal icon button in the top bar that names itself in a tooltip on long press. */
@Composable
private fun TopBarAction(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        FilledTonalIconButton(onClick = onClick, content = icon)
    }
}

private fun tripsSubtitle(active: Int, ahead: Int, past: Int): String =
    listOfNotNull(
        active.takeIf { it > 0 }?.let { "$it under way" },
        ahead.takeIf { it > 0 }?.let { "$it ahead" },
        past.takeIf { it > 0 }?.let { "$it stamped" },
    ).joinToString(" · ").ifEmpty { "Go places. Keep count." }

@Composable
private fun AccountMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, shape = MaterialTheme.shapes.large) {
        DropdownMenuItem(
            text = { Text("Refresh") },
            leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
            onClick = { onDismiss(); onRefresh() },
        )
        DropdownMenuItem(
            text = { Text("Sign out") },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, null) },
            onClick = { onDismiss(); onSignOut() },
        )
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        DropdownMenuItem(
            text = { Text("Delete account", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onDeleteAccount() },
        )
    }
}

/* ------------------------------------------------------------------ cards */

/**
 * A trip under way, as the hero of the page: the stamp, the day it is, and a
 * wave that has travelled as far through the trip as you have. Wears the
 * trip's own colours.
 */
@Composable
private fun ActiveTripCard(summary: TripSummary, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val trip = summary.trip
    val phase = tripPhase(trip) as? TripPhase.Active ?: return
    TripTheme(trip) {
        val interaction = rememberInteraction()
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().pressScale(interaction),
            shape = MaterialTheme.shapes.extraLargeIncreased,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            interactionSource = interaction,
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // The card is the stamp's own hue; the mat keeps its edge.
                    Stamp(trip, matted = true)
                    Column(Modifier.padding(start = 20.dp).weight(1f)) {
                        Overline("Under way")
                        Text(
                            trip.name, Modifier.padding(top = 4.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                        )
                        Text(
                            dateRange(trip.startDate, trip.endDate), Modifier.padding(top = 2.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .75f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.Bottom) {
                    Text("Day ${phase.day}", style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text(
                        " of ${phase.total}", Modifier.padding(bottom = 4.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .75f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        spendText(summary), Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.labelLargeEmphasized.tabular(),
                    )
                }
                LinearWavyProgressIndicator(
                    progress = { (phase.day.toFloat() / phase.total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .16f),
                )
            }
        }
    }
}

/**
 * A trip still to come, led by its stamp, on a surface tinted with the
 * stamp's own hue. A countdown pill says how soon.
 */
@Composable
private fun TripCard(summary: TripSummary, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val trip = summary.trip
    TripTheme(trip) {
        val interaction = rememberInteraction()
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().pressScale(interaction),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            interactionSource = interaction,
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Stamp(trip)
                Column(Modifier.padding(start = 20.dp).weight(1f)) {
                    if (tripPhase(trip) is TripPhase.Upcoming) {
                        Text(
                            phaseLabel(trip),
                            Modifier.padding(bottom = 10.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelLargeEmphasized,
                        )
                    }
                    Text(
                        trip.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    // An undated trip's section and stamp already say so; don't say it a third time.
                    if (trip.startDate != null || trip.endDate != null) Text(
                        dateRange(trip.startDate, trip.endDate), Modifier.padding(top = 2.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        spendText(summary), Modifier.padding(top = 12.dp),
                        color = if (summary.spent.signum() > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, style = MaterialTheme.typography.labelLargeEmphasized.tabular(),
                    )
                    if (trip.budget.signum() > 0 && summary.spent.signum() > 0) {
                        BudgetMeter(summary.spent, trip.budget, Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

/** A finished trip as a stamp on the passport page, its total underneath. */
@Composable
private fun StampTile(summary: TripSummary, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val trip = summary.trip
    TripTheme(trip) {
        val interaction = rememberInteraction()
        Surface(
            onClick = onClick,
            modifier = modifier.pressScale(interaction),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            interactionSource = interaction,
        ) {
            Column(
                Modifier.padding(horizontal = 12.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Stamp(trip)
                Text(
                    trip.name, Modifier.padding(top = 14.dp), maxLines = 1,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMediumEmphasized,
                )
                Text(
                    if (summary.spent.signum() > 0) moneyShort(summary.spent, trip.currency) else "No expenses",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ dialogs */

/**
 * Play requires an app that lets people create an account to let them delete it
 * from inside the app as well.
 *
 * The consequence that catches people out is that a trip they own goes for every
 * traveller on it, so the counts are on screen before the button is reachable.
 */
@Composable
internal fun DeleteAccountDialog(
    trips: Int,
    expenses: Int,
    onDismiss: () -> Unit,
    onDelete: suspend () -> Result<*>,
) {
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Outlined.PersonRemove, null) },
        iconContentColor = MaterialTheme.colorScheme.error,
        title = { Text("Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (trips == 0) {
                        "Your account is removed immediately, along with everything stored on it."
                    } else {
                        "Your account is removed immediately, along with the " +
                            "${trips} ${if (trips == 1) "trip" else "trips"} you own and the " +
                            "${expenses} ${if (expenses == 1) "expense" else "expenses"} logged on them."
                    },
                )
                Text("Trips someone else owns stay with them — you just lose access.")
                Text(
                    error ?: "This cannot be undone.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMediumEmphasized,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                onClick = {
                    scope.launch {
                        busy = true
                        error = null
                        // Not the exception text: that is the whole REST exchange, bearer
                        // token included.
                        onDelete().onFailure { error = "Could not delete the account. Check your connection and try again." }
                        busy = false
                    }
                },
            ) { Text(if (busy) "Deleting…" else "Delete", style = MaterialTheme.typography.labelLargeEmphasized) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
        },
    )
}

@Composable
internal fun JoinTripDialog(
    initialCode: String,
    onDismiss: () -> Unit,
    onJoin: suspend (String) -> Result<*>,
) {
    var code by rememberSaveable(initialCode) { mutableStateOf(initialCode.uppercase().take(8)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ShapedIcon(
                Icons.Outlined.ConfirmationNumber, MaterialShapes.Cookie7Sided, size = 56.dp, iconSize = 26.dp,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        },
        title = { Text("Join a trip") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Enter the eight-character code your travel companion sent you.")
                WayfareInput(
                    code, { code = it.uppercase().filter(Char::isLetterOrDigit).take(8); error = null },
                    "Invite code", error = error,
                    textStyle = MaterialTheme.typography.titleLargeEmphasized.copy(letterSpacing = MaterialTheme.typography.titleLarge.fontSize * 0.2f),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                onClick = {
                    if (code.length != 8) error = "Enter all eight characters."
                    else scope.launch {
                        busy = true
                        onJoin(code).onFailure { error = it.message ?: "That code did not work." }
                        busy = false
                    }
                },
            ) { Text(if (busy) "Joining…" else "Join", style = MaterialTheme.typography.labelLargeEmphasized) }
        },
        dismissButton = { TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") } },
    )
}
