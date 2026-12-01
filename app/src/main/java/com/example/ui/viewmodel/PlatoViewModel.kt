package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.DailyAiQuotaManager
import com.example.data.ai.PlatoAiRepository
import com.example.data.model.PantryItem
import com.example.data.model.PlannedMeal
import com.example.data.model.SavedRecipe
import com.example.data.model.ShoppingItem
import com.example.data.model.UserPreferences
import com.example.data.repository.PlatoDataRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "PlatoViewModel"
private const val STOP_TIMEOUT_MILLIS = 5000L

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data object GeneratingPlan : AiTaskState
    data class SwappingMeal(val mealId: String) : AiTaskState
    data object GeneratingPantryRecipe : AiTaskState
    data class Error(val message: String) : AiTaskState
}

class PlatoViewModel(
    private val repository: PlatoDataRepository,
    private val aiRepository: PlatoAiRepository,
    private val quotaManager: DailyAiQuotaManager,
    private val currentUserId: String,
    private val defaultDisplayName: String,
    private val isGuestMode: Boolean = false,
) : ViewModel() {

    val remainingAiUses: StateFlow<Int> = quotaManager.remainingUses

    val preferencesState: StateFlow<DataUiState<UserPreferences>> =
        repository.observePreferences(currentUserId)
            .map<UserPreferences?, DataUiState<UserPreferences>> { prefs ->
                DataUiState.Success(
                    prefs ?: UserPreferences(
                        userId = currentUserId,
                        displayName = defaultDisplayName,
                    )
                )
            }
            .catchFirestoreErrors("Error al cargar tus preferencias")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading,
            )

    val mealsState: StateFlow<DataUiState<List<PlannedMeal>>> =
        repository.observeMeals(currentUserId)
            .map<List<PlannedMeal>, DataUiState<List<PlannedMeal>>> { DataUiState.Success(it) }
            .catchFirestoreErrors("Error al cargar el plan semanal")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading,
            )

    val shoppingState: StateFlow<DataUiState<List<ShoppingItem>>> =
        repository.observeShoppingItems(currentUserId)
            .map<List<ShoppingItem>, DataUiState<List<ShoppingItem>>> { DataUiState.Success(it) }
            .catchFirestoreErrors("Error al cargar la lista de la compra")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading,
            )

    val pantryState: StateFlow<DataUiState<List<PantryItem>>> =
        repository.observePantryItems(currentUserId)
            .map<List<PantryItem>, DataUiState<List<PantryItem>>> { DataUiState.Success(it) }
            .catchFirestoreErrors("Error al cargar tu despensa")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading,
            )

    val favoritesState: StateFlow<DataUiState<List<SavedRecipe>>> =
        repository.observeFavorites(currentUserId)
            .map<List<SavedRecipe>, DataUiState<List<SavedRecipe>>> { DataUiState.Success(it) }
            .catchFirestoreErrors("Error al cargar recetas favoritas")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading,
            )

    private val _aiState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val aiState: StateFlow<AiTaskState> = _aiState.asStateFlow()

    private val _selectedDayIndex = MutableStateFlow(0)
    val selectedDayIndex: StateFlow<Int> = _selectedDayIndex.asStateFlow()

    private val _aiPlanSummary = MutableStateFlow<String?>(null)
    val aiPlanSummary: StateFlow<String?> = _aiPlanSummary.asStateFlow()

    private val _estimatedSavings = MutableStateFlow(0.0)
    val estimatedSavings: StateFlow<Double> = _estimatedSavings.asStateFlow()

    private val _pantrySuggestedRecipe = MutableStateFlow<PlannedMeal?>(null)
    val pantrySuggestedRecipe: StateFlow<PlannedMeal?> = _pantrySuggestedRecipe.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    fun selectDay(index: Int) {
        _selectedDayIndex.value = index.coerceIn(0, 6)
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearAiError() {
        if (_aiState.value is AiTaskState.Error) {
            _aiState.value = AiTaskState.Idle
        }
    }

    fun dismissPantrySuggestedRecipe() {
        _pantrySuggestedRecipe.value = null
    }

    fun currentPreferences(): UserPreferences =
        (preferencesState.value as? DataUiState.Success)?.data
            ?: UserPreferences(userId = currentUserId, displayName = defaultDisplayName)

    fun currentPantry(): List<PantryItem> =
        (pantryState.value as? DataUiState.Success)?.data ?: emptyList()

    fun currentMeals(): List<PlannedMeal> =
        (mealsState.value as? DataUiState.Success)?.data ?: emptyList()

    fun savePreferences(updated: UserPreferences, onSaved: (() -> Unit)? = null) {
        viewModelScope.launch {
            val result = repository.savePreferences(currentUserId, updated)
            result.onSuccess {
                _snackbarMessage.value = "Preferencias guardadas"
                onSaved?.invoke()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "No se pudieron guardar las preferencias."
            }
        }
    }

    fun generateWeeklyPlanWithAi(overridePreferences: UserPreferences? = null) {
        if (_aiState.value is AiTaskState.GeneratingPlan) return
        if (!quotaManager.hasRemainingUses()) {
            _aiState.value = AiTaskState.Error(
                "Has agotado tus ${DailyAiQuotaManager.MAX_DAILY_USES} usos diarios gratuitos de IA. Se reinician mañana a las 00:00."
            )
            return
        }
        viewModelScope.launch {
            _aiState.value = AiTaskState.GeneratingPlan
            try {
                val prefs = overridePreferences ?: currentPreferences()
                if (overridePreferences != null) {
                    repository.savePreferences(currentUserId, overridePreferences)
                }
                val pantry = currentPantry()
                val generated = aiRepository.generateWeeklyPlan(
                    prefs = prefs,
                    pantryItems = pantry,
                    allowOfflineFallback = false,
                )
                if (generated.meals.isEmpty()) {
                    _aiState.value = AiTaskState.Error("No se pudieron generar comidas. Intenta de nuevo.")
                    return@launch
                }

                val saveResult = repository.replaceMealPlanAndShoppingList(
                    userId = currentUserId,
                    newMeals = generated.meals,
                    newShoppingItems = generated.shoppingItems,
                )
                saveResult.onSuccess {
                    val left = quotaManager.consumeUse()
                    _aiPlanSummary.value = generated.summaryTip.takeIf { it.isNotBlank() }
                    _estimatedSavings.value = generated.estimatedSavingsFromPantry
                    _selectedDayIndex.value = generated.meals.minOfOrNull { it.dayIndex } ?: 0
                    _aiState.value = AiTaskState.Idle
                    _snackbarMessage.value =
                        "Menú listo: ${generated.meals.size} platos · Usos IA hoy: $left/${DailyAiQuotaManager.MAX_DAILY_USES}"
                }.onFailure { err ->
                    _aiState.value = AiTaskState.Error(
                        err.localizedMessage ?: "No se pudo guardar el menú en la nube."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error generating weekly plan", e)
                _aiState.value = AiTaskState.Error(
                    e.localizedMessage ?: "Error al generar el menú con IA."
                )
            }
        }
    }

    fun swapMealWithAi(meal: PlannedMeal) {
        if (meal.id.isBlank() || _aiState.value is AiTaskState.SwappingMeal) return
        if (!quotaManager.hasRemainingUses()) {
            _aiState.value = AiTaskState.Error(
                "Has agotado tus ${DailyAiQuotaManager.MAX_DAILY_USES} usos diarios gratuitos de IA. Se reinician mañana a las 00:00."
            )
            return
        }
        viewModelScope.launch {
            _aiState.value = AiTaskState.SwappingMeal(meal.id)
            try {
                val prefs = currentPreferences()
                val pantry = currentPantry()
                val existingTitles = currentMeals().map { it.title }
                val replacement = aiRepository.swapSingleMeal(
                    currentMeal = meal,
                    prefs = prefs,
                    pantryItems = pantry,
                    existingTitles = existingTitles,
                    allowOfflineFallback = false,
                )
                val saveResult = repository.replaceSingleMeal(currentUserId, meal.id, replacement)
                saveResult.onSuccess {
                    val left = quotaManager.consumeUse()
                    _aiState.value = AiTaskState.Idle
                    _snackbarMessage.value = "Nuevo plato: ${replacement.title} · Usos hoy: $left/${DailyAiQuotaManager.MAX_DAILY_USES}"
                }.onFailure { err ->
                    _aiState.value = AiTaskState.Error(
                        err.localizedMessage ?: "No se pudo actualizar el plato."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error swapping meal", e)
                _aiState.value = AiTaskState.Error(
                    e.localizedMessage ?: "No se pudo cambiar el plato con IA."
                )
            }
        }
    }

    fun generateRecipeFromPantry() {
        val pantry = currentPantry()
        if (pantry.isEmpty()) {
            _snackbarMessage.value = "Añade al menos un ingrediente a tu despensa primero."
            return
        }
        if (_aiState.value is AiTaskState.GeneratingPantryRecipe) return
        if (!quotaManager.hasRemainingUses()) {
            _aiState.value = AiTaskState.Error(
                "Has agotado tus ${DailyAiQuotaManager.MAX_DAILY_USES} usos diarios gratuitos de IA. Se reinician mañana a las 00:00."
            )
            return
        }
        viewModelScope.launch {
            _aiState.value = AiTaskState.GeneratingPantryRecipe
            try {
                val recipe = aiRepository.generatePantryRecipe(
                    prefs = currentPreferences(),
                    pantryItems = pantry,
                    allowOfflineFallback = false,
                )
                quotaManager.consumeUse()
                _pantrySuggestedRecipe.value = recipe
                _aiState.value = AiTaskState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error generating pantry recipe", e)
                _aiState.value = AiTaskState.Error(
                    e.localizedMessage ?: "No se pudo crear la receta con tu despensa."
                )
            }
        }
    }

    fun toggleFavorite(meal: PlannedMeal) {
        viewModelScope.launch {
            val result = if (meal.id.isNotBlank()) {
                repository.toggleMealFavorite(currentUserId, meal)
            } else {
                repository.saveRecipeToFavorites(currentUserId, meal)
            }
            result.onSuccess {
                _snackbarMessage.value = if (!meal.favorite) {
                    "Guardada en tus favoritas"
                } else {
                    "Quitada de favoritas del plan"
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error al actualizar favoritas."
            }
        }
    }

    fun deleteFavorite(favoriteId: String) {
        viewModelScope.launch {
            repository.deleteFavorite(currentUserId, favoriteId).onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "No se pudo eliminar la favorita."
            }
        }
    }

    fun updatePreferredSupermarket(supermarket: String) {
        val clean = supermarket.trim().take(60)
        val updated = currentPreferences().copy(preferredSupermarket = clean)
        viewModelScope.launch {
            repository.savePreferences(currentUserId, updated)
                .onSuccess {
                    _snackbarMessage.value = if (clean.isBlank()) {
                        "Supermercado: Sin preferencia"
                    } else {
                        "Supermercados: $clean"
                    }
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo cambiar el supermercado."
                }
        }
    }

    fun addShoppingItem(
        name: String,
        quantity: String,
        category: String,
        price: Double,
        supermarket: String = currentPreferences().selectedSupermarketsList().firstOrNull().orEmpty(),
    ) {
        viewModelScope.launch {
            repository.addShoppingItem(currentUserId, name, quantity, category, price, supermarket)
                .onSuccess { _snackbarMessage.value = "Añadido a la compra" }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo añadir el producto."
                }
        }
    }

    fun toggleShoppingItem(item: ShoppingItem) {
        if (item.id.isBlank()) return
        viewModelScope.launch {
            repository.toggleShoppingItem(currentUserId, item.id, !item.purchased)
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo actualizar el producto."
                }
        }
    }

    fun deleteShoppingItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteShoppingItem(currentUserId, itemId)
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo eliminar el producto."
                }
        }
    }

    fun clearPurchasedShoppingItems() {
        val items = (shoppingState.value as? DataUiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.clearPurchasedShoppingItems(currentUserId, items)
                .onSuccess { _snackbarMessage.value = "Productos comprados eliminados" }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudieron limpiar los comprados."
                }
        }
    }

    fun movePurchasedToPantry() {
        val items = (shoppingState.value as? DataUiState.Success)?.data ?: return
        val count = items.count { it.purchased }
        if (count == 0) return
        viewModelScope.launch {
            repository.movePurchasedToPantry(currentUserId, items)
                .onSuccess { _snackbarMessage.value = "$count productos movidos a Mi Despensa" }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudieron mover a la despensa."
                }
        }
    }

    fun addPantryItem(name: String, quantity: String, category: String) {
        viewModelScope.launch {
            repository.addPantryItem(currentUserId, name, quantity, category)
                .onSuccess { _snackbarMessage.value = "Añadido a tu despensa" }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo añadir a la despensa."
                }
        }
    }

    fun deletePantryItem(itemId: String) {
        viewModelScope.launch {
            repository.deletePantryItem(currentUserId, itemId)
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo eliminar de la despensa."
                }
        }
    }

    private fun <T> Flow<DataUiState<T>>.catchFirestoreErrors(fallbackMsg: String): Flow<DataUiState<T>> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, fallbackMsg, rootError)
            emit(DataUiState.Error(rootError.message ?: fallbackMsg))
        }
}
