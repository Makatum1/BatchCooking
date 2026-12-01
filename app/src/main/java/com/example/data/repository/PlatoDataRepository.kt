package com.example.data.repository

import com.example.data.model.PantryItem
import com.example.data.model.PlannedMeal
import com.example.data.model.SavedRecipe
import com.example.data.model.ShoppingItem
import com.example.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface PlatoDataRepository {
    fun observePreferences(userId: String): Flow<UserPreferences?>
    fun observeMeals(userId: String): Flow<List<PlannedMeal>>
    fun observeShoppingItems(userId: String): Flow<List<ShoppingItem>>
    fun observePantryItems(userId: String): Flow<List<PantryItem>>
    fun observeFavorites(userId: String): Flow<List<SavedRecipe>>

    suspend fun savePreferences(userId: String, prefs: UserPreferences): Result<Unit>
    suspend fun replaceMealPlanAndShoppingList(
        userId: String,
        newMeals: List<PlannedMeal>,
        newShoppingItems: List<ShoppingItem>,
    ): Result<Unit>

    suspend fun replaceSingleMeal(
        userId: String,
        mealId: String,
        newMeal: PlannedMeal,
    ): Result<Unit>

    suspend fun toggleMealFavorite(userId: String, meal: PlannedMeal): Result<Unit>
    suspend fun saveRecipeToFavorites(userId: String, meal: PlannedMeal): Result<Unit>
    suspend fun deleteFavorite(userId: String, favoriteId: String): Result<Unit>

    suspend fun addShoppingItem(
        userId: String,
        name: String,
        quantity: String,
        category: String,
        estimatedPrice: Double,
        supermarket: String = "",
    ): Result<Unit>

    suspend fun toggleShoppingItem(userId: String, itemId: String, purchased: Boolean): Result<Unit>
    suspend fun deleteShoppingItem(userId: String, itemId: String): Result<Unit>
    suspend fun clearPurchasedShoppingItems(userId: String, items: List<ShoppingItem>): Result<Unit>
    suspend fun movePurchasedToPantry(userId: String, items: List<ShoppingItem>): Result<Unit>

    suspend fun addPantryItem(
        userId: String,
        name: String,
        quantity: String,
        category: String,
    ): Result<Unit>

    suspend fun deletePantryItem(userId: String, itemId: String): Result<Unit>
}
