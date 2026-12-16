package com.heksas.skonis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VisitOperation { SAVED, DELETED, OPEN_VISIT, PLACE_SELECTED, UNSAVED, REVIEW_DELETED }

data class VisitsUiState(
    val accountId: String? = null,
    val visits: List<VisitUi> = emptyList(),
    val restaurants: List<RestaurantUi> = emptyList(),
    val dishCatalog: List<CatalogDish> = emptyList(),
    val customCategories: List<DishCategory> = emptyList(),
    val loading: Boolean = true,
    val ready: Boolean = false,
    val saving: Boolean = false,
    val errorMessage: Int? = null,
    val completedOperation: VisitOperation? = null,
    val completedRestaurantId: String? = null
)

class VisitsViewModel(private val offline: VisitRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(VisitsUiState())
    val state = mutableState.asStateFlow()
    private var observationJob: Job? = null
    private var repository = offline
    private var activeAccount: String? = null
    private var generation = 0

    init { retryLoading() }

    fun selectAccount(accountId: String?) {
        if (activeAccount == accountId) return
        generation++
        activeAccount = accountId
        repository = accountId?.let(offline::forAccount) ?: offline
        mutableState.value = VisitsUiState(accountId = accountId)
        retryLoading()
    }

    fun retryLoading() {
        observationJob?.cancel()
        mutableState.update { it.copy(loading = true, errorMessage = null) }
        observationJob = viewModelScope.launch {
            try {
                repository.diary.collect { snapshot ->
                    mutableState.update { it.copy(
                        visits = snapshot.visits, restaurants = snapshot.restaurants,
                        dishCatalog = snapshot.dishCatalog, customCategories = snapshot.customCategories,
                        loading = false, ready = true
                    ) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableState.update { it.copy(
                    loading = false, ready = false, errorMessage = R.string.storage_load_failed
                ) }
            }
        }
    }

    fun save(visit: VisitUi, addedCategories: List<DishCategory> = emptyList()) =
        mutate(VisitOperation.SAVED, visit.id) { repository.save(visit, addedCategories) }
    fun updateAddress(id: String, address: String) = mutate { repository.updateAddress(id, address) }
    fun deleteDishReview(visitId: String, dishId: String) =
        mutate(VisitOperation.REVIEW_DELETED) { repository.deleteDishReview(visitId, dishId) }
    fun delete(id: String) = mutate(VisitOperation.DELETED) { repository.delete(id) }
    fun setSaved(restaurant: RestaurantUi, saved: Boolean) =
        mutate(if (saved) null else VisitOperation.UNSAVED, restaurant.id) { repository.setSaved(restaurant, saved) }

    // Save the place first so the editor can find it after a restart.
    fun startVisit(restaurant: RestaurantUi) = mutate(VisitOperation.OPEN_VISIT, restaurant.id) {
        repository.ensureRestaurant(restaurant)
    }
    fun selectRestaurant(restaurant: RestaurantUi) = mutate(VisitOperation.PLACE_SELECTED, restaurant.id) {
        repository.ensureRestaurant(restaurant)
    }

    private fun mutate(
        operation: VisitOperation? = null,
        restaurantId: String? = null,
        write: suspend () -> DiarySnapshot
    ) {
        val current = mutableState.value
        if (!current.ready || current.saving || current.completedOperation != null) return
        mutableState.update { it.copy(saving = true, errorMessage = null) }
        val writingGeneration = generation
        viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            try {
                val snapshot = write()
                if (writingGeneration != generation) return@launch
                mutableState.update { it.copy(
                    visits = snapshot.visits, restaurants = snapshot.restaurants,
                        dishCatalog = snapshot.dishCatalog, customCategories = snapshot.customCategories,
                    saving = false, completedOperation = operation,
                    completedRestaurantId = restaurantId
                ) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (writingGeneration == generation) mutableState.update { it.copy(saving = false, errorMessage = R.string.storage_write_failed) }
            }
        }
    }

    fun consumeCompletion() {
        mutableState.update { it.copy(completedOperation = null, completedRestaurantId = null) }
    }
    fun clearError() { mutableState.update { it.copy(errorMessage = null) } }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                VisitsViewModel(VisitRepository(checkNotNull(this[APPLICATION_KEY])))
            }
        }
    }
}
