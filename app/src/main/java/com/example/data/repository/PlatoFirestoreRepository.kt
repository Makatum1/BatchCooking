package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.PantryItem
import com.example.data.model.PlannedMeal
import com.example.data.model.SavedRecipe
import com.example.data.model.ShoppingItem
import com.example.data.model.UserPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PlatoFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) : PlatoDataRepository {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Debes iniciar sesión con Google para guardar tus datos.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("La sesión activa cambió; operación cancelada.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun mealsCol(uid: String) = userDoc(uid).collection("meals")
    private fun shoppingCol(uid: String) = userDoc(uid).collection("shopping_items")
    private fun pantryCol(uid: String) = userDoc(uid).collection("pantry_items")
    private fun favoritesCol(uid: String) = userDoc(uid).collection("favorites")

    // --- Real-time Observers ---

    override fun observePreferences(userId: String): Flow<UserPreferences?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    override fun observeMeals(userId: String): Flow<List<PlannedMeal>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/meals"
        emitAll(
            mealsCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PlannedMeal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<PlannedMeal> { it.dayIndex }.thenBy { mealSlotOrder(it.mealType) })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeShoppingItems(userId: String): Flow<List<ShoppingItem>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/shopping_items"
        emitAll(
            shoppingCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ShoppingItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<ShoppingItem> { it.purchased }.thenBy { it.category }.thenBy { it.name })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observePantryItems(userId: String): Flow<List<PantryItem>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/pantry_items"
        emitAll(
            pantryCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PantryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<PantryItem> { it.category }.thenBy { it.name })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeFavorites(userId: String): Flow<List<SavedRecipe>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/favorites"
        emitAll(
            favoritesCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedRecipe::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- Mutations (Always return Result<T>) ---

    override suspend fun savePreferences(userId: String, prefs: UserPreferences): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid)
            val existingSnap = docRef.get().await()

            val sanitizedSlots = prefs.mealSlots.filter { it.isNotBlank() }.take(5)
                .ifEmpty { listOf("Desayuno", "Comida", "Cena") }
            val sanitizedAllergies = prefs.allergies.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20)
            val sanitizedDislikes = prefs.dislikes.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(30)
            val sanitizedAppliances = prefs.appliances.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(15)
            val validCurrency = if (prefs.currency in listOf("EUR", "USD", "MXN")) prefs.currency else "EUR"

            if (existingSnap.exists()) {
                val updatePayload = mapOf(
                    "displayName" to prefs.displayName.trim().take(80),
                    "weeklyBudget" to prefs.weeklyBudget.coerceIn(10.0, 2000.0),
                    "currency" to validCurrency,
                    "servings" to prefs.servings.coerceIn(1, 12),
                    "daysCount" to prefs.daysCount.coerceIn(1, 7),
                    "dietType" to prefs.dietType.trim().ifBlank { "Mediterránea" }.take(50),
                    "goal" to prefs.goal.trim().ifBlank { "Equilibrada y económica" }.take(60),
                    "maxPrepMinutes" to prefs.maxPrepMinutes.coerceIn(10, 180),
                    "skillLevel" to prefs.skillLevel.trim().ifBlank { "Intermedio" }.take(40),
                    "batchCooking" to prefs.batchCooking,
                    "mealSlots" to sanitizedSlots,
                    "allergies" to sanitizedAllergies,
                    "dislikes" to sanitizedDislikes,
                    "appliances" to sanitizedAppliances,
                    "preferredSupermarket" to prefs.preferredSupermarket.trim().take(60),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mapOf(
                    "userId" to uid,
                    "displayName" to prefs.displayName.trim().take(80),
                    "weeklyBudget" to prefs.weeklyBudget.coerceIn(10.0, 2000.0),
                    "currency" to validCurrency,
                    "servings" to prefs.servings.coerceIn(1, 12),
                    "daysCount" to prefs.daysCount.coerceIn(1, 7),
                    "dietType" to prefs.dietType.trim().ifBlank { "Mediterránea" }.take(50),
                    "goal" to prefs.goal.trim().ifBlank { "Equilibrada y económica" }.take(60),
                    "maxPrepMinutes" to prefs.maxPrepMinutes.coerceIn(10, 180),
                    "skillLevel" to prefs.skillLevel.trim().ifBlank { "Intermedio" }.take(40),
                    "batchCooking" to prefs.batchCooking,
                    "mealSlots" to sanitizedSlots,
                    "allergies" to sanitizedAllergies,
                    "dislikes" to sanitizedDislikes,
                    "appliances" to sanitizedAppliances,
                    "preferredSupermarket" to prefs.preferredSupermarket.trim().take(60),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun replaceMealPlanAndShoppingList(
        userId: String,
        newMeals: List<PlannedMeal>,
        newShoppingItems: List<ShoppingItem>,
    ): Result<Unit> {
        val path = "users/$userId/meals"
        return try {
            val uid = requireUserId(userId)

            val existingMeals = mealsCol(uid).get().await()
            val existingShopping = shoppingCol(uid).get().await()

            val batch = db.batch()
            for (doc in existingMeals.documents) {
                batch.delete(doc.reference)
            }
            for (doc in existingShopping.documents) {
                val fromPlan = doc.getBoolean("fromPlan") ?: true
                if (fromPlan) {
                    batch.delete(doc.reference)
                }
            }

            for (meal in newMeals) {
                val docRef = mealsCol(uid).document()
                batch.set(docRef, mealCreatePayload(uid, meal))
            }

            for (item in newShoppingItems) {
                val docRef = shoppingCol(uid).document()
                batch.set(docRef, shoppingCreatePayload(uid, item))
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun replaceSingleMeal(
        userId: String,
        mealId: String,
        newMeal: PlannedMeal,
    ): Result<Unit> {
        val path = "users/$userId/meals/$mealId"
        return try {
            val uid = requireUserId(userId)
            require(mealId.isNotBlank()) { "mealId must not be blank" }
            val docRef = mealsCol(uid).document(mealId)
            val payload = mapOf(
                "dayIndex" to newMeal.dayIndex.coerceIn(0, 6),
                "dayName" to newMeal.dayName.trim().ifBlank { "Lunes" }.take(20),
                "mealType" to newMeal.mealType.trim().ifBlank { "Comida" }.take(30),
                "title" to newMeal.title.trim().ifBlank { "Receta" }.take(120),
                "description" to newMeal.description.trim().take(400),
                "prepMinutes" to newMeal.prepMinutes.coerceIn(1, 300),
                "servings" to newMeal.servings.coerceIn(1, 12),
                "estimatedCost" to newMeal.estimatedCost.coerceIn(0.0, 500.0),
                "calories" to newMeal.calories.coerceIn(0, 5000),
                "proteinGrams" to newMeal.proteinGrams.coerceIn(0, 500),
                "carbsGrams" to newMeal.carbsGrams.coerceIn(0, 500),
                "fatGrams" to newMeal.fatGrams.coerceIn(0, 500),
                "tags" to newMeal.tags.filter { it.isNotBlank() }.take(10),
                "ingredients" to newMeal.ingredients.filter { it.isNotBlank() }.take(40),
                "steps" to newMeal.steps.filter { it.isNotBlank() }.take(30),
                "chefTip" to newMeal.chefTip.trim().take(300),
                "favorite" to newMeal.favorite,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleMealFavorite(userId: String, meal: PlannedMeal): Result<Unit> {
        val path = "users/$userId/meals/${meal.id}"
        return try {
            val uid = requireUserId(userId)
            val nextFavorite = !meal.favorite
            if (meal.id.isNotBlank()) {
                mealsCol(uid).document(meal.id).update(
                    mapOf(
                        "favorite" to nextFavorite,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            if (nextFavorite) {
                saveRecipeToFavorites(uid, meal).getOrThrow()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveRecipeToFavorites(userId: String, meal: PlannedMeal): Result<Unit> {
        val path = "users/$userId/favorites"
        return try {
            val uid = requireUserId(userId)
            val docRef = favoritesCol(uid).document()
            val payload = mapOf(
                "userId" to uid,
                "title" to meal.title.trim().ifBlank { "Receta favorita" }.take(120),
                "description" to meal.description.trim().take(400),
                "mealType" to meal.mealType.trim().ifBlank { "Comida" }.take(30),
                "prepMinutes" to meal.prepMinutes.coerceIn(1, 300),
                "servings" to meal.servings.coerceIn(1, 12),
                "estimatedCost" to meal.estimatedCost.coerceIn(0.0, 500.0),
                "calories" to meal.calories.coerceIn(0, 5000),
                "proteinGrams" to meal.proteinGrams.coerceIn(0, 500),
                "carbsGrams" to meal.carbsGrams.coerceIn(0, 500),
                "fatGrams" to meal.fatGrams.coerceIn(0, 500),
                "tags" to meal.tags.filter { it.isNotBlank() }.take(10),
                "ingredients" to meal.ingredients.filter { it.isNotBlank() }.take(40),
                "steps" to meal.steps.filter { it.isNotBlank() }.take(30),
                "chefTip" to meal.chefTip.trim().take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteFavorite(userId: String, favoriteId: String): Result<Unit> {
        val path = "users/$userId/favorites/$favoriteId"
        return try {
            val uid = requireUserId(userId)
            require(favoriteId.isNotBlank()) { "favoriteId must not be blank" }
            favoritesCol(uid).document(favoriteId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun addShoppingItem(
        userId: String,
        name: String,
        quantity: String,
        category: String,
        estimatedPrice: Double,
        supermarket: String,
    ): Result<Unit> {
        val path = "users/$userId/shopping_items"
        return try {
            val uid = requireUserId(userId)
            val cleanName = name.trim().take(100)
            require(cleanName.isNotBlank()) { "El nombre del producto no puede estar vacío." }
            val docRef = shoppingCol(uid).document()
            val item = ShoppingItem(
                name = cleanName,
                quantity = quantity.trim().take(60),
                category = category.trim().ifBlank { "Otros" }.take(50),
                supermarket = supermarket.trim().take(60),
                estimatedPrice = estimatedPrice.coerceIn(0.0, 500.0),
                purchased = false,
                fromPlan = false,
            )
            docRef.set(shoppingCreatePayload(uid, item)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleShoppingItem(userId: String, itemId: String, purchased: Boolean): Result<Unit> {
        val path = "users/$userId/shopping_items/$itemId"
        return try {
            val uid = requireUserId(userId)
            require(itemId.isNotBlank()) { "itemId must not be blank" }
            shoppingCol(uid).document(itemId).update(
                mapOf(
                    "purchased" to purchased,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteShoppingItem(userId: String, itemId: String): Result<Unit> {
        val path = "users/$userId/shopping_items/$itemId"
        return try {
            val uid = requireUserId(userId)
            require(itemId.isNotBlank()) { "itemId must not be blank" }
            shoppingCol(uid).document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun clearPurchasedShoppingItems(userId: String, items: List<ShoppingItem>): Result<Unit> {
        val path = "users/$userId/shopping_items"
        return try {
            val uid = requireUserId(userId)
            val purchasedItems = items.filter { it.purchased && it.id.isNotBlank() }
            if (purchasedItems.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            for (item in purchasedItems) {
                batch.delete(shoppingCol(uid).document(item.id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun movePurchasedToPantry(userId: String, items: List<ShoppingItem>): Result<Unit> {
        val path = "users/$userId/pantry_items"
        return try {
            val uid = requireUserId(userId)
            val purchasedItems = items.filter { it.purchased && it.id.isNotBlank() }
            if (purchasedItems.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            for (item in purchasedItems) {
                val pantryRef = pantryCol(uid).document()
                batch.set(
                    pantryRef,
                    mapOf(
                        "userId" to uid,
                        "name" to item.name.trim().ifBlank { "Ingrediente" }.take(100),
                        "quantity" to item.quantity.trim().take(60),
                        "category" to item.category.trim().ifBlank { "Despensa y Granos" }.take(50),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                batch.delete(shoppingCol(uid).document(item.id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun addPantryItem(
        userId: String,
        name: String,
        quantity: String,
        category: String,
    ): Result<Unit> {
        val path = "users/$userId/pantry_items"
        return try {
            val uid = requireUserId(userId)
            val cleanName = name.trim().take(100)
            require(cleanName.isNotBlank()) { "El nombre del ingrediente no puede estar vacío." }
            val docRef = pantryCol(uid).document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "quantity" to quantity.trim().take(60),
                    "category" to category.trim().ifBlank { "Despensa y Granos" }.take(50),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deletePantryItem(userId: String, itemId: String): Result<Unit> {
        val path = "users/$userId/pantry_items/$itemId"
        return try {
            val uid = requireUserId(userId)
            require(itemId.isNotBlank()) { "itemId must not be blank" }
            pantryCol(uid).document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun mealCreatePayload(uid: String, meal: PlannedMeal): Map<String, Any> = mapOf(
        "userId" to uid,
        "dayIndex" to meal.dayIndex.coerceIn(0, 6),
        "dayName" to meal.dayName.trim().ifBlank { "Lunes" }.take(20),
        "mealType" to meal.mealType.trim().ifBlank { "Comida" }.take(30),
        "title" to meal.title.trim().ifBlank { "Receta" }.take(120),
        "description" to meal.description.trim().take(400),
        "prepMinutes" to meal.prepMinutes.coerceIn(1, 300),
        "servings" to meal.servings.coerceIn(1, 12),
        "estimatedCost" to meal.estimatedCost.coerceIn(0.0, 500.0),
        "calories" to meal.calories.coerceIn(0, 5000),
        "proteinGrams" to meal.proteinGrams.coerceIn(0, 500),
        "carbsGrams" to meal.carbsGrams.coerceIn(0, 500),
        "fatGrams" to meal.fatGrams.coerceIn(0, 500),
        "tags" to meal.tags.filter { it.isNotBlank() }.take(10),
        "ingredients" to meal.ingredients.filter { it.isNotBlank() }.take(40),
        "steps" to meal.steps.filter { it.isNotBlank() }.take(30),
        "chefTip" to meal.chefTip.trim().take(300),
        "favorite" to meal.favorite,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    private fun shoppingCreatePayload(uid: String, item: ShoppingItem): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to item.name.trim().ifBlank { "Ingrediente" }.take(100),
        "quantity" to item.quantity.trim().take(60),
        "category" to item.category.trim().ifBlank { "Otros" }.take(50),
        "supermarket" to item.supermarket.trim().take(60),
        "estimatedPrice" to item.estimatedPrice.coerceIn(0.0, 500.0),
        "purchased" to item.purchased,
        "fromPlan" to item.fromPlan,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    private fun mealSlotOrder(mealType: String): Int = when {
        mealType.contains("Desayuno", ignoreCase = true) -> 0
        mealType.contains("Comida", ignoreCase = true) -> 1
        mealType.contains("Merienda", ignoreCase = true) -> 2
        mealType.contains("Cena", ignoreCase = true) -> 3
        else -> 4
    }
}
