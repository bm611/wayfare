package com.wayfare.app.feature

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wayfare.app.AppContainer
import com.wayfare.app.core.Category
import com.wayfare.app.core.Expense
import com.wayfare.app.core.ExpenseDraft
import com.wayfare.app.core.PlanDraft
import com.wayfare.app.core.PlanItem
import com.wayfare.app.core.TripPhase
import com.wayfare.app.core.toWrite
import com.wayfare.app.core.tripPhase
import com.wayfare.app.core.Trip
import com.wayfare.app.core.TripDraft
import com.wayfare.app.core.TripMember
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The trip page's two halves: what is planned, and what it cost. */
enum class TripView { Plan, Budget }

data class TripDetailUiState(
    val trip: Trip? = null,
    val expenses: List<Expense> = emptyList(),
    val planItems: List<PlanItem> = emptyList(),
    /** True until the plan has come from disk; a trip with nothing planned then shows its empty state. */
    val planLoading: Boolean = true,
    val planError: String? = null,
    /** Null until chosen: the page then opens on [defaultView]. */
    val chosenView: TripView? = null,
    val members: List<TripMember> = emptyList(),
    val loading: Boolean = true,
    /** Only ever true for a refresh the traveller asked for, so the spinner answers a gesture. */
    val refreshing: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val category: Category? = null,
    val payerId: String? = null,
) {
    /** Before and during a trip the plan is what you need; afterwards, what it cost. */
    val view: TripView get() = chosenView
        ?: if (trip != null && tripPhase(trip) == TripPhase.Past) TripView.Budget else TripView.Plan

    val filteredExpenses: List<Expense> get() = expenses.filter { expense ->
        (query.isBlank() || expense.title.contains(query, true) || expense.note?.contains(query, true) == true) &&
            (category == null || expense.category == category) &&
            (payerId == null || expense.userId == payerId)
    }
}

class TripDetailViewModel(
    private val accountId: String,
    private val tripId: String,
    private val container: AppContainer,
) : ViewModel() {
    private val repository = container.repository
    private val _state = MutableStateFlow(TripDetailUiState())
    val state: StateFlow<TripDetailUiState> = _state.asStateFlow()
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeTrip(accountId, tripId).collect { trip ->
                _state.value = _state.value.copy(trip = trip, loading = false)
                trip?.let { container.covers.watch(listOf(it)) }
            }
        }
        viewModelScope.launch {
            repository.observeExpenses(accountId, tripId).collect {
                _state.value = _state.value.copy(expenses = it)
            }
        }
        viewModelScope.launch {
            repository.observePlan(accountId, tripId).collect {
                _state.value = _state.value.copy(planItems = it, planLoading = false)
            }
        }
        viewModelScope.launch {
            repository.observeMembers(accountId, tripId).collect {
                _state.value = _state.value.copy(members = it)
            }
        }
        sync(silent = true)
    }

    /** Pull-to-refresh and the toolbar button: the traveller asked, so show the indicator. */
    fun refresh() = sync(silent = false)

    private fun sync(silent: Boolean) {
        // Foreground and manual refresh share one in-flight request.
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _state.value = _state.value.copy(refreshing = !silent, error = null, planError = null)
            // The ledger and the plan load side by side, and either can fail alone.
            val ledger = launch {
                runCatching { repository.refreshTrip(tripId) }
                    .onFailure { _state.value = _state.value.copy(error = it.message) }
            }
            val plan = launch {
                runCatching { repository.refreshPlan(tripId) }
                    .onFailure { _state.value = _state.value.copy(planError = it.message ?: "Could not load the plan.") }
            }
            ledger.join()
            plan.join()
            _state.value = _state.value.copy(refreshing = false, loading = false)
        }
    }

    /**
     * Called when the screen comes back to the foreground, opening the trip
     * included. The ledger catches up quietly rather than announcing itself with
     * a spinner over content that is already on screen.
     */
    fun onResume() {
        container.refreshRates()
        sync(silent = true)
    }

    fun setView(value: TripView) { _state.value = _state.value.copy(chosenView = value) }
    fun setQuery(value: String) { _state.value = _state.value.copy(query = value) }
    fun setCategory(value: Category?) { _state.value = _state.value.copy(category = value) }
    fun setPayer(value: String?) { _state.value = _state.value.copy(payerId = value) }

    suspend fun updateTrip(draft: TripDraft) = runCatching { repository.updateTrip(tripId, draft) }
    suspend fun deleteTrip() = runCatching { repository.deleteTrip(tripId) }
    suspend fun createExpense(draft: ExpenseDraft) = runCatching { repository.createExpense(tripId, draft) }
    suspend fun updateExpense(id: String, draft: ExpenseDraft) = runCatching { repository.updateExpense(id, draft) }
    suspend fun deleteExpense(id: String) = runCatching { repository.deleteExpense(id) }
    suspend fun retryExpense(id: String) = runCatching { repository.retryExpense(id) }
    suspend fun discardExpense(id: String) = runCatching { repository.discardExpense(id) }
    suspend fun createPlanItem(draft: PlanDraft) = runCatching { repository.createPlanItem(tripId, draft.toWrite()) }
    suspend fun updatePlanItem(id: String, draft: PlanDraft) = runCatching { repository.updatePlanItem(id, draft.toWrite()) }
    suspend fun deletePlanItem(id: String) = runCatching { repository.deletePlanItem(id) }
    suspend fun readBooking(text: String) = runCatching { repository.readBooking(tripId, text, java.time.LocalDate.now()) }
    suspend fun removeMember(userId: String) = runCatching { repository.removeMember(tripId, userId) }
    suspend fun leaveTrip() = runCatching { repository.leaveTrip(tripId) }

    fun memberName(userId: String): String = _state.value.members.firstOrNull { it.userId == userId }
        ?.displayName ?: if (userId == accountId) "You" else "Traveller"
}
