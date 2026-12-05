package com.wayfare.app.ui

import android.content.ClipData
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FilterListOff
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.FloatingToolbarScrollBehavior
import androidx.compose.material3.FloatingToolbarState
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.toShape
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wayfare.app.AppContainer
import com.wayfare.app.core.Category
import com.wayfare.app.core.Expense
import com.wayfare.app.core.PlanItem
import com.wayfare.app.core.PlanRun
import com.wayfare.app.core.SyncState
import com.wayfare.app.core.Trip
import com.wayfare.app.core.TripMember
import com.wayfare.app.core.TripPhase
import com.wayfare.app.core.budgetSummary
import com.wayfare.app.core.dateRange
import com.wayfare.app.core.dayLabel
import com.wayfare.app.core.defaultPlanDate
import com.wayfare.app.core.foldPlanDays
import com.wayfare.app.core.layoutPlan
import com.wayfare.app.core.money
import com.wayfare.app.core.nextEntryKey
import com.wayfare.app.core.tripPhase
import com.wayfare.app.feature.TripDetailUiState
import com.wayfare.app.feature.TripDetailViewModel
import com.wayfare.app.feature.TripView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun TripDetailScreen(
    accountId: String,
    viewModel: TripDetailViewModel,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val trip = state.trip
    val paidIn by container.preferences.paidIn(trip?.id.orEmpty()).collectAsState(initial = "EUR")
    var showExpense by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<Expense?>(null) }
    var readOnlyExpense by remember { mutableStateOf<Expense?>(null) }
    var unsyncedExpense by remember { mutableStateOf<Expense?>(null) }
    var showEditTrip by remember { mutableStateOf(false) }
    var showDeleteTrip by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    var showPlanItem by remember { mutableStateOf(false) }
    var editingPlanItem by remember { mutableStateOf<PlanItem?>(null) }
    var planDate by remember { mutableStateOf<LocalDate?>(null) }
    var showImport by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun openPlanItem(item: PlanItem?, date: LocalDate?) {
        editingPlanItem = item
        planDate = date
        showPlanItem = true
    }

    OnResume(viewModel::onResume)

    // The whole page, dialogs included, wears the trip's stamp colours.
    TripTheme(trip) {
        val appBarScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val toolbarScroll = FloatingToolbarDefaults.exitAlwaysScrollBehavior(exitDirection = FloatingToolbarExitDirection.Bottom)
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                LargeFlexibleTopAppBar(
                    title = { Text(trip?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    // Where, or failing that when; the hero below carries the rest.
                    subtitle = {
                        Text(trip?.let(::tripSubtitle).orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        FilledTonalIconButton(onClick = onBack, Modifier.padding(start = 8.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                        }
                    },
                    actions = {
                        if (trip != null) {
                            IconButton(onClick = { showShare = true }) { Icon(Icons.Outlined.Group, "Share") }
                            Box(Modifier.padding(end = 4.dp)) {
                                IconButton(onClick = { showActions = true }) { Icon(Icons.Outlined.MoreVert, "Trip options") }
                                DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }, shape = MaterialTheme.shapes.large) {
                                    DropdownMenuItem(
                                        text = { Text("Refresh") },
                                        leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                                        onClick = { showActions = false; viewModel.refresh() },
                                    )
                                    if (trip.ownerId == accountId) {
                                        DropdownMenuItem(
                                            text = { Text("Edit trip") },
                                            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                            onClick = { showActions = false; showEditTrip = true },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete trip", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                            onClick = { showActions = false; showDeleteTrip = true },
                                        )
                                    }
                                }
                            }
                        }
                    },
                    scrollBehavior = appBarScroll,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            },
            floatingActionButtonPosition = FabPosition.Center,
            floatingActionButton = {
                if (trip != null) TripToolbar(
                    view = state.view,
                    onChange = viewModel::setView,
                    scrollBehavior = toolbarScroll,
                    onPaste = { showImport = true },
                    onAdd = {
                        if (state.view == TripView.Plan) {
                            openPlanItem(null, defaultPlanDate(trip))
                        } else {
                            editingExpense = null
                            showExpense = true
                        }
                    },
                )
            },
        ) { insets ->
            when {
                state.loading && trip == null -> LoadingState("Loading trip details", Modifier.padding(insets))
                trip == null -> Column(Modifier.padding(insets).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Notice(state.error ?: "That trip is no longer available.", true)
                    SecondaryButton("Back to all trips", onClick = onBack)
                }
                else -> {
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
                        // The bars listen inside pull-to-refresh, so a drag back down
                        // re-expands them before it can start a refresh.
                        Box(Modifier.nestedScroll(appBarScroll.nestedScrollConnection).nestedScroll(toolbarScroll)) {
                            TripDetailContent(
                                trip = trip,
                                state = state,
                                viewModel = viewModel,
                                // Clear of the floating toolbar and the gesture bar.
                                bottomPadding = insets.calculateBottomPadding() + 104.dp,
                                toolbarScroll = toolbarScroll,
                                onShare = { showShare = true },
                                onSetBudget = { showEditTrip = true },
                                isOwner = trip.ownerId == accountId,
                                onAddPlanItem = { date -> openPlanItem(null, date) },
                                onOpenPlanItem = { item -> openPlanItem(item, item.startDate) },
                                onImport = { showImport = true },
                                onOpenExpense = { expense ->
                                    when {
                                        expense.syncState != SyncState.Synced -> unsyncedExpense = expense
                                        expense.userId == accountId -> { editingExpense = expense; showExpense = true }
                                        else -> readOnlyExpense = expense
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        if (trip != null && showPlanItem) PlanItemFormDialog(
            item = editingPlanItem,
            defaultDate = planDate,
            onDismiss = { showPlanItem = false; editingPlanItem = null },
            onSave = { draft ->
                editingPlanItem?.let { viewModel.updatePlanItem(it.id, draft) } ?: viewModel.createPlanItem(draft)
            },
            onDelete = editingPlanItem?.let { item -> suspend { viewModel.deletePlanItem(item.id) } },
        )
        if (trip != null && showImport) BookingImportSheet(
            planItems = state.planItems,
            onDismiss = { showImport = false },
            onRead = viewModel::readBooking,
            onAdd = viewModel::createPlanItem,
        )
        if (trip != null && showExpense) ExpenseFormDialog(
            expense = editingExpense,
            currency = trip.currency,
            initialPaidIn = paidIn,
            fx = container.fx,
            onDismiss = { showExpense = false; editingExpense = null },
            onSave = { draft ->
                editingExpense?.let { viewModel.updateExpense(it.id, draft) } ?: viewModel.createExpense(draft)
            },
            onDelete = editingExpense?.let { expense -> suspend { viewModel.deleteExpense(expense.id) } },
            onRememberCurrency = { container.preferences.rememberPaidIn(trip.id, it) },
        )
        if (trip != null && readOnlyExpense != null) ExpenseFormDialog(
            expense = readOnlyExpense,
            readOnly = true,
            currency = trip.currency,
            fx = container.fx,
            payer = viewModel.memberName(readOnlyExpense!!.userId),
            onDismiss = { readOnlyExpense = null },
            onSave = { Result.failure<Unit>(IllegalStateException("Read only")) },
        )
        unsyncedExpense?.let { expense ->
            UnsyncedExpenseDialog(
                expense = expense,
                currency = trip?.currency ?: "EUR",
                onDismiss = { unsyncedExpense = null },
                onRetry = { scope.launch { viewModel.retryExpense(expense.id); unsyncedExpense = null } },
                onDiscard = { scope.launch { viewModel.discardExpense(expense.id); unsyncedExpense = null } },
            )
        }
        if (trip != null && showEditTrip) TripFormDialog(
            trip,
            onDismiss = { showEditTrip = false },
            onSave = viewModel::updateTrip,
        )
        if (trip != null && showShare) ShareTripSheet(
            trip, state.members, accountId,
            onDismiss = { showShare = false },
            onRemove = viewModel::removeMember,
            onLeave = {
                viewModel.leaveTrip().onSuccess { showShare = false; onBack() }
            },
        )
        if (trip != null && showDeleteTrip) ConfirmDialog(
            title = "Delete ${trip.name}?",
            text = "The trip and its entire expense ledger will be removed for every traveller.",
            confirmLabel = "Delete",
            dismissLabel = "Keep trip",
            icon = Icons.Outlined.Delete,
            destructive = true,
            onDismiss = { showDeleteTrip = false },
            onConfirm = { scope.launch { viewModel.deleteTrip().onSuccess { onBack() }; showDeleteTrip = false } },
        )
    }
}

/**
 * Plan or Budget, and the one way to add to whichever is showing: a floating
 * toolbar along the bottom that tucks away while the page is read downwards.
 */
@Composable
private fun TripToolbar(
    view: TripView,
    onChange: (TripView) -> Unit,
    onAdd: () -> Unit,
    onPaste: () -> Unit,
    scrollBehavior: FloatingToolbarScrollBehavior,
) {
    // A tonal, raised bar holds the Plan/Budget switch, so the list never shows
    // through between the segments. The add button is the one solid primary;
    // the chosen segment is only a container tone, so it never competes with it.
    val haptics = LocalHapticFeedback.current
    val colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
        toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        fabContainerColor = MaterialTheme.colorScheme.primary,
        fabContentColor = MaterialTheme.colorScheme.onPrimary,
    )
    HorizontalFloatingToolbar(
        expanded = true,
        floatingActionButton = {
            FloatingToolbarDefaults.StandardFloatingActionButton(
                onClick = onAdd,
                containerColor = colors.fabContainerColor,
                contentColor = colors.fabContentColor,
            ) {
                Icon(Icons.Outlined.Add, if (view == TripView.Plan) "Add to plan" else "Add expense")
            }
        },
        colors = colors,
        contentPadding = PaddingValues(4.dp),
        scrollBehavior = scrollBehavior,
    ) {
        // Reading a pasted booking belongs to the plan only, so it folds away on
        // Budget. It reads the booking with AI, so it wears the sparkle.
        AnimatedVisibility(
            visible = view == TripView.Plan,
            enter = fadeIn() + scaleIn(initialScale = 0.6f) + expandHorizontally(),
            exit = fadeOut() + scaleOut(targetScale = 0.6f) + shrinkHorizontally(),
        ) {
            AiSparkleButton(onClick = onPaste, label = "Paste a booking", modifier = Modifier.padding(end = ButtonGroupDefaults.ConnectedSpaceBetween))
        }
        // Only the chosen segment has a container: it morphs into a full pill,
        // and the other sits straight on the bar, so there is one tone, not three.
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            listOf(
                Triple(TripView.Plan, "Plan", Icons.Outlined.Map),
                Triple(TripView.Budget, "Budget", Icons.Outlined.AccountBalanceWallet),
            ).forEachIndexed { index, (value, label, icon) ->
                val checked = view == value
                ToggleButton(
                    checked = checked,
                    onCheckedChange = {
                        if (!checked) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onChange(value)
                    },
                    modifier = Modifier.height(56.dp).semantics { role = Role.Tab },
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
                    else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    colors = ToggleButtonDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Icon(icon, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                    Text(label, style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        }
    }
}

/**
 * The bar's one AI action. It sits straight on the bar like an unchosen tab, so
 * only the sparkle marks it: shaded from the trip's primary into its tertiary
 * tone. The solid add button stays the primary action.
 */
@Composable
private fun AiSparkleButton(onClick: () -> Unit, label: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val ink = Brush.linearGradient(listOf(scheme.primary, scheme.tertiary))
    Box(
        modifier
            .size(56.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick, role = Role.Button)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.AutoAwesome,
            contentDescription = null,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithCache {
                    onDrawWithContent {
                        drawContent()
                        drawRect(ink, blendMode = BlendMode.SrcAtop)
                    }
                },
        )
    }
}

@Composable
private fun TripDetailContent(
    trip: Trip,
    state: TripDetailUiState,
    viewModel: TripDetailViewModel,
    bottomPadding: androidx.compose.ui.unit.Dp,
    toolbarScroll: FloatingToolbarScrollBehavior,
    onShare: () -> Unit,
    onSetBudget: () -> Unit,
    isOwner: Boolean,
    onAddPlanItem: (LocalDate?) -> Unit,
    onOpenPlanItem: (PlanItem) -> Unit,
    onImport: () -> Unit,
    onOpenExpense: (Expense) -> Unit,
) {
    // Failed entries never reached the server, so they stay out of every figure
    // the web app would also show.
    val counted = remember(state.expenses) { state.expenses.filter { it.syncState != SyncState.Failed } }
    val filtered = remember(state.expenses, state.query, state.category, state.payerId) { state.filteredExpenses }
    // Expenses arrive newest day first; each run of one day becomes a group.
    val days = remember(filtered) { filtered.groupConsecutiveBy(Expense::spentOn) }
    val budget = budgetSummary(trip, state.expenses)
    var searchOpen by remember { mutableStateOf(false) }
    var filtersOpen by remember { mutableStateOf(false) }
    // A control stays on screen while it is narrowing the ledger, and hiding it
    // clears it, so a search or filter can never keep working out of sight.
    val showSearch = searchOpen || state.query.isNotBlank()
    val showFilters = filtersOpen || state.category != null || state.payerId != null
    // Plan and Budget each keep their own place, so switching never lands
    // halfway down the other one.
    val planList = rememberLazyListState()
    val budgetList = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val layout = remember(state.planItems, trip.startDate, trip.endDate) { layoutPlan(state.planItems, trip) }
    val today = LocalDate.now()
    val todayInTrip = layout.days.firstOrNull { it.date == today && it.dayNumber != null }
    val nextKey = todayInTrip?.let { nextEntryKey(it, LocalTime.now()) }
    // Rows above the view's own content: the refresh error and the trip hero.
    val viewStart = (if (state.error != null) 1 else 0) + 1

    fun clearFilters() {
        searchOpen = false
        filtersOpen = false
        viewModel.setQuery("")
        viewModel.setCategory(null)
        viewModel.setPayer(null)
    }

    // During the trip, open on today rather than day 1. Once per trip, after the
    // plan has loaded, so a later edit never yanks the page back.
    var scrolledToToday by rememberSaveable(trip.id) { mutableStateOf(false) }
    LaunchedEffect(trip.id, state.view, state.planLoading) {
        if (state.view != TripView.Plan || state.planLoading || scrolledToToday) return@LaunchedEffect
        scrolledToToday = true
        if (todayInTrip == null || todayInTrip.dayNumber == 1) return@LaunchedEffect
        // Quiet days fold into runs, so count rows rather than days.
        val dayIndex = foldPlanDays(layout.days, today).indexOfFirst { it is PlanRun.Day && it.day.date == today }
        if (dayIndex < 0) return@LaunchedEffect
        val index = viewStart +
            (if (state.planError != null) 1 else 0) +
            (if (state.planItems.isEmpty() && state.planError == null) 1 else 0) +
            (if (layout.before.isNotEmpty()) 1 + foldPlanDays(layout.before, today).size else 0) +
            dayIndex
        planList.scrollToItem(index)
    }

    // The toolbar tucks away while reading down. Bring it back on a switch, and
    // once the showing list has nothing more below: at the end of the page (or
    // on one too short to scroll) there is no scroll up left to fetch it.
    val activeList = if (state.view == TripView.Plan) planList else budgetList
    val atEnd by remember(activeList) { derivedStateOf { !activeList.canScrollForward } }
    val revealSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(state.view) { revealToolbar(toolbarScroll.state, revealSpec) }
    LaunchedEffect(atEnd) { if (atEnd) revealToolbar(toolbarScroll.state, revealSpec) }

    val viewIn = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val viewOut = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = state.view,
        transitionSpec = { fadeIn(viewIn) togetherWith fadeOut(viewOut) },
        label = "trip-view",
    ) { view ->
        val planning = view == TripView.Plan
        val listState = if (planning) planList else budgetList
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            state.error?.let { item(key = "error") { Notice(it, true) } }
            item(key = "hero") { TripHero(trip, state.members.size, onShare) }
            if (planning) {
                planSection(
                    layout = layout,
                    hasItems = state.planItems.isNotEmpty(),
                    loading = state.planLoading,
                    error = state.planError,
                    today = today,
                    nextKey = nextKey,
                    onRetry = viewModel::refresh,
                    onAdd = onAddPlanItem,
                    onSelect = onOpenPlanItem,
                    onImport = onImport,
                )
                return@LazyColumn
            }
            item(key = "budget") {
                BudgetPanel(
                    trip = trip,
                    spent = budget.spent,
                    remaining = budget.remaining,
                    availablePerDay = budget.availablePerDay,
                    daysLeft = budget.daysLeft,
                    memberCount = state.members.size,
                    isOwner = isOwner,
                    onSetBudget = onSetBudget,
                )
            }
            if (counted.isNotEmpty()) item(key = "breakdown") {
                Column {
                    SectionHeader("Spending by category")
                    CategoryBreakdown(counted, trip.currency, state.category) { category ->
                        haptics.performHapticFeedback(if (category == null) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                        viewModel.setCategory(category)
                        if (category != null) {
                            filtersOpen = true
                            // The hero, the budget panel, then this breakdown: the ledger follows.
                            scope.launch { budgetList.animateScrollToItem(viewStart + 2) }
                        }
                    }
                }
            }
            item(key = "ledger") {
                Column {
                    SectionHeader("Expenses", count = filtered.size.takeIf { it > 0 }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilledTonalIconToggleButton(
                                checked = showSearch,
                                onCheckedChange = {
                                    haptics.performHapticFeedback(if (showSearch) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                    if (showSearch) {
                                        searchOpen = false
                                        viewModel.setQuery("")
                                    } else {
                                        searchOpen = true
                                    }
                                },
                            ) { Icon(Icons.Outlined.Search, if (showSearch) "Hide search" else "Show search") }
                            FilledTonalIconToggleButton(
                                checked = showFilters,
                                onCheckedChange = {
                                    haptics.performHapticFeedback(if (showFilters) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                    if (showFilters) {
                                        filtersOpen = false
                                        viewModel.setCategory(null)
                                        viewModel.setPayer(null)
                                    } else {
                                        filtersOpen = true
                                    }
                                },
                            ) { Icon(Icons.Outlined.FilterList, if (showFilters) "Hide filters" else "Show filters") }
                        }
                    }
                    AnimatedVisibility(
                        showSearch,
                        enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                    ) {
                        OutlinedTextField(
                            state.query, viewModel::setQuery,
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            placeholder = { Text("Search titles and notes") },
                            leadingIcon = { Icon(Icons.Outlined.Search, null) },
                            trailingIcon = if (state.query.isNotEmpty()) {
                                { IconButton(onClick = { viewModel.setQuery("") }) { Icon(Icons.Outlined.Close, "Clear search") } }
                            } else null,
                            singleLine = true,
                            shape = CircleShape,
                        )
                    }
                    AnimatedVisibility(
                        showFilters,
                        enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                    ) {
                        FlowRow(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterMenuChip(
                                label = state.category?.label ?: "All categories",
                                selected = state.category != null,
                                options = listOf("All categories" to null) + Category.entries.map { it.label to it },
                                onSelect = viewModel::setCategory,
                            )
                            if (state.members.size > 1) FilterMenuChip(
                                label = state.payerId?.let(viewModel::memberName) ?: "All travellers",
                                selected = state.payerId != null,
                                options = listOf("All travellers" to null) + state.members.map { (it.displayName ?: "Traveller") to it.userId },
                                onSelect = viewModel::setPayer,
                            )
                        }
                    }
                }
            }
            if (filtered.isEmpty()) item(key = "ledger-empty") {
                val nothingYet = state.expenses.isEmpty()
                EmptyState(
                    Icons.Outlined.Payments, MaterialShapes.Cookie6Sided,
                    title = if (nothingYet) "No expenses yet" else "Nothing matches",
                    body = if (nothingYet) "Add the first one when it lands." else "No entries match these filters.",
                    actions = if (nothingYet) null else {
                        { SecondaryButton("Clear filters", icon = Icons.Outlined.FilterListOff, onClick = ::clearFilters) }
                    },
                )
            }
            days.forEach { (date, expenses) ->
                item(key = "day-$date") {
                    ExpenseDay(
                        date, expenses, trip.currency,
                        payerName = if (state.members.size > 1) viewModel::memberName else null,
                        onOpen = onOpenExpense,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

/** Slides the floating toolbar back into view on the motion scheme's spring. */
private suspend fun revealToolbar(state: FloatingToolbarState, spec: androidx.compose.animation.core.AnimationSpec<Float>) {
    if (state.offset == 0f) return
    animate(state.offset, 0f, animationSpec = spec) { value, _ -> state.offset = value }
}

/** Splits a list into runs of neighbours that share a key, keeping order. */
private fun <T, K> List<T>.groupConsecutiveBy(key: (T) -> K): List<Pair<K, List<T>>> {
    val out = mutableListOf<Pair<K, MutableList<T>>>()
    forEach { item ->
        val k = key(item)
        if (out.isNotEmpty() && out.last().first == k) out.last().second += item
        else out += k to mutableListOf(item)
    }
    return out
}

/** The top bar's second line: where the trip goes, or when when it has no place yet. */
private fun tripSubtitle(trip: Trip): String =
    trip.destination?.trim()?.ifEmpty { null } ?: dateRange(trip.startDate, trip.endDate)

/**
 * When, and how far along, set beside the stamp — whatever the top bar's
 * subtitle hasn't already said. During the trip a wave runs along the bottom
 * as far as the trip has gone. Who is on the trip is a pill that opens sharing.
 */
@Composable
private fun TripHero(trip: Trip, memberCount: Int, onShare: () -> Unit) {
    val phase = tripPhase(trip)
    val subtitle = tripSubtitle(trip)
    val lines = listOf(phaseLabel(trip), dateRange(trip.startDate, trip.endDate)).distinct().filter { it != subtitle }
    Surface(
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Stamp(trip)
                Column(Modifier.padding(start = 20.dp).weight(1f)) {
                    if (lines.size > 1) Overline(lines.first(), color = MaterialTheme.colorScheme.primary)
                    lines.lastOrNull()?.let {
                        Text(
                            it,
                            Modifier.padding(top = if (lines.size > 1) 4.dp else 0.dp),
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TravellersPill(memberCount, onShare, Modifier.padding(top = 12.dp))
                }
            }
            if (phase is TripPhase.Active) LinearWavyProgressIndicator(
                progress = { (phase.day.toFloat() / phase.total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            )
        }
    }
}

/** "Just you" or "4 travellers" as a tonal pill; tapping it opens the share sheet. */
@Composable
private fun TravellersPill(memberCount: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            Modifier.padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Group, null, Modifier.size(18.dp))
            Text(
                if (memberCount <= 1) "Just you" else "$memberCount travellers",
                Modifier.padding(start = 6.dp),
                style = MaterialTheme.typography.labelLargeEmphasized,
            )
        }
    }
}

/**
 * What is left, set as large as the screen allows, then how it was spent and
 * what that leaves per day.
 */
@Composable
private fun BudgetPanel(
    trip: Trip,
    spent: BigDecimal,
    remaining: BigDecimal,
    availablePerDay: BigDecimal?,
    daysLeft: Long?,
    memberCount: Int,
    isOwner: Boolean,
    onSetBudget: () -> Unit,
) {
    val hasBudget = trip.budget.signum() > 0
    val finished = tripPhase(trip) == TripPhase.Past
    val over = hasBudget && remaining.signum() < 0
    val showBalance = hasBudget && !finished
    var infoOpen by remember { mutableStateOf(false) }
    val container = if (over) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val content = if (over) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(shape = MaterialTheme.shapes.extraLargeIncreased, color = container, contentColor = content) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Overline(if (showBalance) if (over) "Over budget" else "Left to spend" else "Total spent", Modifier.weight(1f))
                if (memberCount > 1) IconButton(onClick = { infoOpen = true }) {
                    Icon(Icons.Outlined.Info, "About the group budget")
                }
            }
            Text(
                money(if (showBalance) remaining.abs() else spent, trip.currency),
                maxLines = 1,
                style = MaterialTheme.typography.displayMediumEmphasized.tabular(),
                autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 45.sp),
            )
            if (hasBudget) {
                Text(
                    if (finished) "${money(remaining.abs(), trip.currency)} ${if (over) "over" else "under"} budget"
                    else "${money(spent, trip.currency)} spent of ${money(trip.budget, trip.currency)}",
                    Modifier.padding(top = 4.dp),
                    color = content.copy(alpha = .8f),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                )
                BudgetMeter(
                    spent, trip.budget, Modifier.padding(top = 14.dp),
                    color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = content.copy(alpha = .16f),
                )
            } else if (isOwner) {
                Button(onClick = onSetBudget, shapes = ButtonDefaults.shapes(), modifier = Modifier.padding(top = 12.dp)) {
                    Text("Set a budget")
                }
            }
            if (!over && availablePerDay != null && daysLeft != null) {
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(money(availablePerDay, trip.currency), "available per day", Modifier.weight(1f))
                    StatTile(daysLeft.toString(), if (daysLeft == 1L) "day left, including today" else "days left, including today", Modifier.weight(1f))
                }
            }
        }
    }
    if (infoOpen) AlertDialog(
        onDismissRequest = { infoOpen = false },
        icon = { Icon(Icons.Outlined.Group, null) },
        title = { Text("Group budget") },
        text = { Text("Includes everyone's expenses. This tracks spending, not who owes whom.") },
        confirmButton = { TextButton(onClick = { infoOpen = false }, shapes = ButtonDefaults.shapes()) { Text("Done") } },
    )
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(MaterialTheme.shapes.largeIncreased)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = .55f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(value, maxLines = 1, style = MaterialTheme.typography.titleLargeEmphasized.tabular(), autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 22.sp))
        Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 2)
    }
}

/**
 * A bar per category: its glyph in its own shape, its share and amount, and a
 * thick rounded bar sized to its share. Tapping one filters the ledger to it;
 * the filtered one is lifted into the secondary container, and tapping it
 * again clears the filter. Bars grow to their share on the spatial spring.
 */
@Composable
private fun CategoryBreakdown(
    expenses: List<Expense>,
    currency: String,
    selected: Category?,
    onSelect: (Category?) -> Unit,
) {
    val largeText = LocalDensity.current.fontScale > 1.3f
    val total = expenses.fold(BigDecimal.ZERO) { sum, item -> sum + item.amount }
    val groups = expenses.groupBy(Expense::category).mapValues { (_, rows) -> rows.fold(BigDecimal.ZERO) { sum, item -> sum + item.amount } }
        .toList().sortedByDescending { it.second }
    val barSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val still = reducedMotion()
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(8.dp),
    ) {
        groups.forEach { (category, amount) ->
            val percent = if (total.signum() == 0) 0 else amount.multiply(BigDecimal(100)).divide(total, 0, RoundingMode.HALF_UP).toInt()
            val share = if (total.signum() == 0) 0f else amount.divide(total, 4, RoundingMode.HALF_UP).toFloat()
            val bar = remember(category) { Animatable(if (still) share else 0f) }
            LaunchedEffect(share) { if (still) bar.snapTo(share) else bar.animateTo(share, barSpec) }
            val isSelected = category == selected
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                    .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable(
                        onClickLabel = if (isSelected) "Show all expenses" else "Show ${category.label} expenses",
                    ) { onSelect(if (isSelected) null else category) }
                    .semantics { this.selected = isSelected }
                    .padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShapedIcon(
                        categoryIcon(category), categoryShape(category),
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(category.label, style = MaterialTheme.typography.titleMedium)
                        if (largeText) Text(
                            "${money(amount, currency)} · $percent%",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                        )
                    }
                    if (!largeText) {
                        Text("$percent%", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.tabular())
                        Text(money(amount, currency), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMediumEmphasized.tabular())
                    }
                }
                Box(
                    Modifier.padding(top = 10.dp, start = 52.dp).fillMaxWidth().height(10.dp)
                        .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    Box(
                        Modifier.widthIn(min = 10.dp).fillMaxWidth(bar.value.coerceIn(0f, 1f)).fillMaxHeight()
                            .clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

/** One day of the ledger: its label, then its entries as a segmented group. */
@Composable
private fun ExpenseDay(
    date: LocalDate,
    expenses: List<Expense>,
    currency: String,
    payerName: ((String) -> String)?,
    onOpen: (Expense) -> Unit,
    modifier: Modifier = Modifier,
) {
    val largeText = LocalDensity.current.fontScale > 1.3f
    // Failed entries aren't in any total, so they aren't in the day's either.
    val subtotal = expenses.filter { it.syncState != SyncState.Failed }.fold(BigDecimal.ZERO) { sum, item -> sum + item.amount }
    Column(modifier) {
        Row(
            Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                dayLabel(date),
                Modifier.weight(1f).semantics { heading() },
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLargeEmphasized,
            )
            Text(
                money(subtotal, currency),
                Modifier.semantics { contentDescription = "Day total ${money(subtotal, currency)}" },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLargeEmphasized.tabular(),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            expenses.forEachIndexed { index, expense ->
                val meta = listOfNotNull(expense.category.label, payerName?.invoke(expense.userId)).joinToString(" · ")
                SegmentedListItem(
                    onClick = { onOpen(expense) },
                    shapes = ListItemDefaults.segmentedShapes(index, expenses.size),
                    colors = segmentColors(),
                    leadingContent = {
                        ShapedIcon(
                            categoryIcon(expense.category), categoryShape(expense.category),
                            contentDescription = expense.category.label,
                        )
                    },
                    supportingContent = {
                        Column {
                            Text(meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (largeText) {
                                Text(money(expense.amount, currency), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMediumEmphasized.tabular())
                                SyncBadge(expense.syncState)
                            }
                        }
                    },
                    trailingContent = if (!largeText) {
                        {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(money(expense.amount, currency), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMediumEmphasized.tabular())
                                SyncBadge(expense.syncState)
                            }
                        }
                    } else null,
                ) {
                    Text(
                        expense.title,
                        maxLines = if (largeText) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

/** A filter chip that opens the choices it filters between. */
@Composable
private fun <T> FilterMenuChip(label: String, selected: Boolean, options: List<Pair<String, T>>, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Box {
        FilterChip(
            selected = selected,
            onClick = { open = true },
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp)) },
            shape = MaterialTheme.shapes.small,
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            options.forEach { (text, value) ->
                DropdownMenuItem(text = { Text(text) }, onClick = {
                    haptics.performHapticFeedback(if (value == null) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    onSelect(value)
                    open = false
                })
            }
        }
    }
}

@Composable
private fun ShareTripSheet(
    trip: Trip,
    members: List<TripMember>,
    accountId: String,
    onDismiss: () -> Unit,
    onRemove: suspend (String) -> Result<*>,
    onLeave: suspend () -> Result<*>,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<TripMember?>(null) }
    var leaving by remember { mutableStateOf(false) }
    val link = "https://getwayfare.netlify.app/join/${trip.shareCode}"
    FormSheet(
        onDismissRequest = onDismiss,
        title = "Share ${trip.name}",
        confirmButton = { TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Done") } },
    ) {
        trip.shareCode?.let { code ->
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Overline("Invite code", color = MaterialTheme.colorScheme.onPrimaryContainer)
                // Tap the code to copy it; the hint underneath confirms, then resets.
                Column(
                    Modifier.padding(vertical = 4.dp).clip(MaterialTheme.shapes.large)
                        .clickable(onClickLabel = "Copy invite code") {
                            scope.launch {
                                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Invite code", code)))
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                copied = true
                                delay(2_000)
                                copied = false
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        code,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.displaySmallEmphasized.copy(letterSpacing = 6.sp),
                    )
                    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                    AnimatedContent(
                        targetState = copied,
                        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
                        label = "copied",
                    ) { done ->
                        Row(
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (done) Icons.Outlined.Done else Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                            Text(
                                if (done) "Copied" else "Tap to copy",
                                Modifier.padding(start = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Share invite link", Modifier.fillMaxWidth(), icon = Icons.Outlined.Share) {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Join ${trip.name} on Wayfare: $link")
                    }, "Share trip"))
                }
            }
        }
        ChoiceLabel("On this trip")
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            members.forEachIndexed { index, member ->
                val name = member.displayName ?: "Traveller"
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(index, members.size),
                    colors = segmentColors(MaterialTheme.colorScheme.surfaceContainerHigh),
                    leadingContent = {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.size(40.dp).clip(MaterialShapes.Cookie6Sided.toShape())
                                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                            )
                            Text(
                                name.take(1).uppercase(),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                style = MaterialTheme.typography.titleMediumEmphasized,
                            )
                        }
                    },
                    supportingContent = { Text(if (member.role == "owner") "Organiser" else "Member") },
                    trailingContent = if (trip.ownerId == accountId && member.userId != accountId) {
                        {
                            IconButton(onClick = { removing = member }) {
                                Icon(Icons.Outlined.PersonRemove, "Remove $name")
                            }
                        }
                    } else null,
                ) { Text(name, color = MaterialTheme.colorScheme.onSurface) }
            }
        }
        error?.let { Notice(it, true) }
        if (trip.ownerId != accountId) {
            DestructiveButton("Leave this trip", Modifier.fillMaxWidth(), Icons.AutoMirrored.Outlined.Logout) { leaving = true }
        }
    }
    removing?.let { member ->
        ConfirmDialog(
            title = "Remove ${member.displayName ?: "this traveller"}?",
            text = "They will lose access to this shared ledger.",
            confirmLabel = "Remove",
            dismissLabel = "Keep",
            icon = Icons.Outlined.PersonRemove,
            destructive = true,
            onDismiss = { removing = null },
            onConfirm = {
                removing = null
                scope.launch { onRemove(member.userId).onFailure { error = it.message } }
            },
        )
    }
    if (leaving) ConfirmDialog(
        title = "Leave ${trip.name}?",
        text = "You will lose access to this shared ledger until someone invites you again.",
        confirmLabel = "Leave trip",
        dismissLabel = "Stay",
        icon = Icons.AutoMirrored.Outlined.Logout,
        destructive = true,
        onDismiss = { leaving = false },
        onConfirm = {
            leaving = false
            scope.launch { onLeave().onFailure { error = it.message } }
        },
    )
}
