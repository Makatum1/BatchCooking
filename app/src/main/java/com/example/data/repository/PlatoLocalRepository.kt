package com.example.data.repository

import android.content.Context
import com.example.data.model.PantryItem
import com.example.data.model.PlannedMeal
import com.example.data.model.SavedRecipe
import com.example.data.model.ShoppingItem
import com.example.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val PREFS_NAME = "platopro_guest_storage"
private const val KEY_PREFERENCES = "preferences"
private const val KEY_MEALS = "meals"
private const val KEY_SHOPPING = "shopping_items"
private const val KEY_PANTRY = "pantry_items"
private const val KEY_FAVORITES = "favorites"

class PlatoLocalRepository(context: Context) : PlatoDataRepository {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val preferencesFlow = MutableStateFlow(loadPreferences())
    private val mealsFlow = MutableStateFlow(loadMeals())
    private val shoppingFlow = MutableStateFlow(loadShoppingItems())
    private val pantryFlow = MutableStateFlow(loadPantryItems())
    private val favoritesFlow = MutableStateFlow(loadFavorites())

    override fun observePreferences(userId: String): Flow<UserPreferences?> = preferencesFlow.asStateFlow()
    override fun observeMeals(userId: String): Flow<List<PlannedMeal>> = mealsFlow.asStateFlow()
    override fun observeShoppingItems(userId: String): Flow<List<ShoppingItem>> = shoppingFlow.asStateFlow()
    override fun observePantryItems(userId: String): Flow<List<PantryItem>> = pantryFlow.asStateFlow()
    override fun observeFavorites(userId: String): Flow<List<SavedRecipe>> = favoritesFlow.asStateFlow()

    override suspend fun savePreferences(userId: String, prefs: UserPreferences): Result<Unit> = runCatching {
        synchronized(lock) {
            val updated = prefs.copy(userId = userId)
            this.prefs.edit().putString(KEY_PREFERENCES, encodePreferences(updated).toString()).apply()
            preferencesFlow.value = updated
        }
    }

    override suspend fun replaceMealPlanAndShoppingList(
        userId: String,
        newMeals: List<PlannedMeal>,
        newShoppingItems: List<ShoppingItem>,
    ): Result<Unit> = runCatching {
        synchronized(lock) {
            val savedMeals = newMeals.map { meal ->
                meal.copy(
                    id = meal.id.ifBlank { UUID.randomUUID().toString() },
                    userId = userId,
                )
            }.sortedWith(compareBy<PlannedMeal> { it.dayIndex }.thenBy { slotOrder(it.mealType) })

            val manualItems = shoppingFlow.value.filter { !it.fromPlan }
            val planItems = newShoppingItems.map { item ->
                item.copy(
                    id = item.id.ifBlank { UUID.randomUUID().toString() },
                    userId = userId,
                    fromPlan = true,
                )
            }
            val combinedShopping = (manualItems + planItems)
                .sortedWith(compareBy<ShoppingItem> { it.purchased }.thenBy { it.category }.thenBy { it.name })

            saveMealsList(savedMeals)
            saveShoppingList(combinedShopping)
        }
    }

    override suspend fun replaceSingleMeal(
        userId: String,
        oldMealId: String,
        replacement: PlannedMeal,
    ): Result<Unit> = runCatching {
        synchronized(lock) {
            val updated = mealsFlow.value.map { existing ->
                if (existing.id == oldMealId) {
                    replacement.copy(id = oldMealId, userId = userId)
                } else {
                    existing
                }
            }.sortedWith(compareBy<PlannedMeal> { it.dayIndex }.thenBy { slotOrder(it.mealType) })
            saveMealsList(updated)
        }
    }

    override suspend fun toggleMealFavorite(userId: String, meal: PlannedMeal): Result<Unit> = runCatching {
        synchronized(lock) {
            val nextFav = !meal.favorite
            val updatedMeals = mealsFlow.value.map {
                if (it.id == meal.id) it.copy(favorite = nextFav) else it
            }
            saveMealsList(updatedMeals)

            if (nextFav) {
                addFavoriteInternal(userId, meal)
            }
        }
    }

    override suspend fun saveRecipeToFavorites(userId: String, meal: PlannedMeal): Result<Unit> = runCatching {
        synchronized(lock) {
            addFavoriteInternal(userId, meal)
        }
    }

    override suspend fun deleteFavorite(userId: String, favoriteId: String): Result<Unit> = runCatching {
        synchronized(lock) {
            val updated = favoritesFlow.value.filterNot { it.id == favoriteId }
            saveFavoritesList(updated)
        }
    }

    override suspend fun addShoppingItem(
        userId: String,
        name: String,
        quantity: String,
        category: String,
        estimatedPrice: Double,
        supermarket: String,
    ): Result<Unit> = runCatching {
        synchronized(lock) {
            val cleanName = name.trim()
            require(cleanName.isNotBlank()) { "El nombre del producto no puede estar vacío." }
            val newItem = ShoppingItem(
                id = UUID.randomUUID().toString(),
                userId = userId,
                name = cleanName,
                quantity = quantity.trim().ifBlank { "1 ud" },
                category = category.trim().ifBlank { "Otros" },
                supermarket = supermarket.trim().take(60),
                estimatedPrice = estimatedPrice.coerceAtLeast(0.0),
                purchased = false,
                fromPlan = false,
            )
            val updated = (shoppingFlow.value + newItem)
                .sortedWith(compareBy<ShoppingItem> { it.purchased }.thenBy { it.category }.thenBy { it.name })
            saveShoppingList(updated)
        }
    }

    override suspend fun toggleShoppingItem(
        userId: String,
        itemId: String,
        purchased: Boolean,
    ): Result<Unit> = runCatching {
        synchronized(lock) {
            val updated = shoppingFlow.value.map {
                if (it.id == itemId) it.copy(purchased = purchased) else it
            }.sortedWith(compareBy<ShoppingItem> { it.purchased }.thenBy { it.category }.thenBy { it.name })
            saveShoppingList(updated)
        }
    }

    override suspend fun deleteShoppingItem(userId: String, itemId: String): Result<Unit> = runCatching {
        synchronized(lock) {
            saveShoppingList(shoppingFlow.value.filterNot { it.id == itemId })
        }
    }

    override suspend fun clearPurchasedShoppingItems(
        userId: String,
        items: List<ShoppingItem>,
    ): Result<Unit> = runCatching {
        synchronized(lock) {
            val purchasedIds = items.filter { it.purchased }.map { it.id }.toSet()
            saveShoppingList(shoppingFlow.value.filterNot { it.id in purchasedIds })
        }
    }

    override suspend fun movePurchasedToPantry(
        userId: String,
        items: List<ShoppingItem>,
    ): Result<Unit> = runCatching {
        synchronized(lock) {
            val purchased = items.filter { it.purchased && it.id.isNotBlank() }
            if (purchased.isEmpty()) return@runCatching
            val newPantry = purchased.map { item ->
                PantryItem(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    name = item.name,
                    quantity = item.quantity,
                    category = item.category,
                )
            }
            val purchasedIds = purchased.map { it.id }.toSet()
            savePantryList((pantryFlow.value + newPantry).sortedBy { it.name.lowercase() })
            saveShoppingList(shoppingFlow.value.filterNot { it.id in purchasedIds })
        }
    }

    override suspend fun addPantryItem(
        userId: String,
        name: String,
        quantity: String,
        category: String,
    ): Result<Unit> = runCatching {
        synchronized(lock) {
            val cleanName = name.trim()
            require(cleanName.isNotBlank()) { "El ingrediente no puede estar vacío." }
            val newItem = PantryItem(
                id = UUID.randomUUID().toString(),
                userId = userId,
                name = cleanName,
                quantity = quantity.trim().ifBlank { "Disponible" },
                category = category.trim().ifBlank { "Despensa y Granos" },
            )
            savePantryList((pantryFlow.value + newItem).sortedBy { it.name.lowercase() })
        }
    }

    override suspend fun deletePantryItem(userId: String, itemId: String): Result<Unit> = runCatching {
        synchronized(lock) {
            savePantryList(pantryFlow.value.filterNot { it.id == itemId })
        }
    }

    private fun addFavoriteInternal(userId: String, meal: PlannedMeal) {
        if (favoritesFlow.value.any { it.title.equals(meal.title, ignoreCase = true) }) return
        val saved = SavedRecipe(
            id = UUID.randomUUID().toString(),
            userId = userId,
            title = meal.title,
            description = meal.description,
            mealType = meal.mealType,
            prepMinutes = meal.prepMinutes,
            servings = meal.servings,
            estimatedCost = meal.estimatedCost,
            calories = meal.calories,
            proteinGrams = meal.proteinGrams,
            carbsGrams = meal.carbsGrams,
            fatGrams = meal.fatGrams,
            tags = meal.tags,
            ingredients = meal.ingredients,
            steps = meal.steps,
            chefTip = meal.chefTip,
        )
        saveFavoritesList(favoritesFlow.value + saved)
    }

    private fun saveMealsList(list: List<PlannedMeal>) {
        val array = JSONArray()
        list.forEach { array.put(encodeMeal(it)) }
        prefs.edit().putString(KEY_MEALS, array.toString()).apply()
        mealsFlow.value = list
    }

    private fun saveShoppingList(list: List<ShoppingItem>) {
        val array = JSONArray()
        list.forEach { array.put(encodeShopping(it)) }
        prefs.edit().putString(KEY_SHOPPING, array.toString()).apply()
        shoppingFlow.value = list
    }

    private fun savePantryList(list: List<PantryItem>) {
        val array = JSONArray()
        list.forEach { array.put(encodePantry(it)) }
        prefs.edit().putString(KEY_PANTRY, array.toString()).apply()
        pantryFlow.value = list
    }

    private fun saveFavoritesList(list: List<SavedRecipe>) {
        val array = JSONArray()
        list.forEach { array.put(encodeFavorite(it)) }
        prefs.edit().putString(KEY_FAVORITES, array.toString()).apply()
        favoritesFlow.value = list
    }

    private fun loadPreferences(): UserPreferences? {
        val raw = prefs.getString(KEY_PREFERENCES, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            UserPreferences(
                id = obj.optString("id"),
                userId = obj.optString("userId"),
                displayName = obj.optString("displayName", "Invitado"),
                weeklyBudget = obj.optDouble("weeklyBudget", 75.0),
                currency = obj.optString("currency", "EUR"),
                servings = obj.optInt("servings", 2),
                daysCount = obj.optInt("daysCount", 5),
                dietType = obj.optString("dietType", "Mediterránea"),
                goal = obj.optString("goal", "Equilibrada y económica"),
                maxPrepMinutes = obj.optInt("maxPrepMinutes", 30),
                skillLevel = obj.optString("skillLevel", "Intermedio"),
                batchCooking = obj.optBoolean("batchCooking", true),
                mealSlots = obj.optJSONArray("mealSlots").toStringList().ifEmpty { listOf("Desayuno", "Comida", "Cena") },
                allergies = obj.optJSONArray("allergies").toStringList(),
                dislikes = obj.optJSONArray("dislikes").toStringList(),
                appliances = obj.optJSONArray("appliances").toStringList().ifEmpty { listOf("Horno", "Microondas") },
                preferredSupermarket = obj.optString("preferredSupermarket", ""),
            )
        }.getOrNull()
    }

    private fun loadMeals(): List<PlannedMeal> {
        val raw = prefs.getString(KEY_MEALS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        PlannedMeal(
                            id = obj.optString("id"),
                            userId = obj.optString("userId"),
                            dayIndex = obj.optInt("dayIndex", 0),
                            dayName = obj.optString("dayName", "Lunes"),
                            mealType = obj.optString("mealType", "Comida"),
                            title = obj.optString("title"),
                            description = obj.optString("description"),
                            prepMinutes = obj.optInt("prepMinutes", 25),
                            servings = obj.optInt("servings", 2),
                            estimatedCost = obj.optDouble("estimatedCost", 0.0),
                            calories = obj.optInt("calories", 0),
                            proteinGrams = obj.optInt("proteinGrams", 0),
                            carbsGrams = obj.optInt("carbsGrams", 0),
                            fatGrams = obj.optInt("fatGrams", 0),
                            tags = obj.optJSONArray("tags").toStringList(),
                            ingredients = obj.optJSONArray("ingredients").toStringList(),
                            steps = obj.optJSONArray("steps").toStringList(),
                            chefTip = obj.optString("chefTip"),
                            favorite = obj.optBoolean("favorite", false),
                        )
                    )
                }
            }.sortedWith(compareBy<PlannedMeal> { it.dayIndex }.thenBy { slotOrder(it.mealType) })
        }.getOrDefault(emptyList())
    }

    private fun loadShoppingItems(): List<ShoppingItem> {
        val raw = prefs.getString(KEY_SHOPPING, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        ShoppingItem(
                            id = obj.optString("id"),
                            userId = obj.optString("userId"),
                            name = obj.optString("name"),
                            quantity = obj.optString("quantity"),
                            category = obj.optString("category", "Otros"),
                            supermarket = obj.optString("supermarket"),
                            estimatedPrice = obj.optDouble("estimatedPrice", 0.0),
                            purchased = obj.optBoolean("purchased", false),
                            fromPlan = obj.optBoolean("fromPlan", true),
                        )
                    )
                }
            }.sortedWith(compareBy<ShoppingItem> { it.purchased }.thenBy { it.category }.thenBy { it.name })
        }.getOrDefault(emptyList())
    }

    private fun loadPantryItems(): List<PantryItem> {
        val raw = prefs.getString(KEY_PANTRY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        PantryItem(
                            id = obj.optString("id"),
                            userId = obj.optString("userId"),
                            name = obj.optString("name"),
                            quantity = obj.optString("quantity"),
                            category = obj.optString("category", "Despensa y Granos"),
                        )
                    )
                }
            }.sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    private fun loadFavorites(): List<SavedRecipe> {
        val raw = prefs.getString(KEY_FAVORITES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        SavedRecipe(
                            id = obj.optString("id"),
                            userId = obj.optString("userId"),
                            title = obj.optString("title"),
                            description = obj.optString("description"),
                            mealType = obj.optString("mealType", "Comida"),
                            prepMinutes = obj.optInt("prepMinutes", 25),
                            servings = obj.optInt("servings", 2),
                            estimatedCost = obj.optDouble("estimatedCost", 0.0),
                            calories = obj.optInt("calories", 0),
                            proteinGrams = obj.optInt("proteinGrams", 0),
                            carbsGrams = obj.optInt("carbsGrams", 0),
                            fatGrams = obj.optInt("fatGrams", 0),
                            tags = obj.optJSONArray("tags").toStringList(),
                            ingredients = obj.optJSONArray("ingredients").toStringList(),
                            steps = obj.optJSONArray("steps").toStringList(),
                            chefTip = obj.optString("chefTip"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePreferences(p: UserPreferences): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("userId", p.userId)
        put("displayName", p.displayName)
        put("weeklyBudget", p.weeklyBudget)
        put("currency", p.currency)
        put("servings", p.servings)
        put("daysCount", p.daysCount)
        put("dietType", p.dietType)
        put("goal", p.goal)
        put("maxPrepMinutes", p.maxPrepMinutes)
        put("skillLevel", p.skillLevel)
        put("batchCooking", p.batchCooking)
        put("mealSlots", JSONArray(p.mealSlots))
        put("allergies", JSONArray(p.allergies))
        put("dislikes", JSONArray(p.dislikes))
        put("appliances", JSONArray(p.appliances))
        put("preferredSupermarket", p.preferredSupermarket)
    }

    private fun encodeMeal(m: PlannedMeal): JSONObject = JSONObject().apply {
        put("id", m.id)
        put("userId", m.userId)
        put("dayIndex", m.dayIndex)
        put("dayName", m.dayName)
        put("mealType", m.mealType)
        put("title", m.title)
        put("description", m.description)
        put("prepMinutes", m.prepMinutes)
        put("servings", m.servings)
        put("estimatedCost", m.estimatedCost)
        put("calories", m.calories)
        put("proteinGrams", m.proteinGrams)
        put("carbsGrams", m.carbsGrams)
        put("fatGrams", m.fatGrams)
        put("tags", JSONArray(m.tags))
        put("ingredients", JSONArray(m.ingredients))
        put("steps", JSONArray(m.steps))
        put("chefTip", m.chefTip)
        put("favorite", m.favorite)
    }

    private fun encodeShopping(s: ShoppingItem): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("userId", s.userId)
        put("name", s.name)
        put("quantity", s.quantity)
        put("category", s.category)
        put("supermarket", s.supermarket)
        put("estimatedPrice", s.estimatedPrice)
        put("purchased", s.purchased)
        put("fromPlan", s.fromPlan)
    }

    private fun encodePantry(p: PantryItem): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("userId", p.userId)
        put("name", p.name)
        put("quantity", p.quantity)
        put("category", p.category)
    }

    private fun encodeFavorite(f: SavedRecipe): JSONObject = JSONObject().apply {
        put("id", f.id)
        put("userId", f.userId)
        put("title", f.title)
        put("description", f.description)
        put("mealType", f.mealType)
        put("prepMinutes", f.prepMinutes)
        put("servings", f.servings)
        put("estimatedCost", f.estimatedCost)
        put("calories", f.calories)
        put("proteinGrams", f.proteinGrams)
        put("carbsGrams", f.carbsGrams)
        put("fatGrams", f.fatGrams)
        put("tags", JSONArray(f.tags))
        put("ingredients", JSONArray(f.ingredients))
        put("steps", JSONArray(f.steps))
        put("chefTip", f.chefTip)
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val value = optString(i)
                if (value.isNotBlank()) add(value)
            }
        }
    }

    private fun slotOrder(mealType: String): Int = when (mealType) {
        "Desayuno" -> 0
        "Comida" -> 1
        "Merienda" -> 2
        "Cena" -> 3
        else -> 4
    }
}
