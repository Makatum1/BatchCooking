package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val weeklyBudget: Double = 75.0,
    val currency: String = "EUR",
    val servings: Int = 2,
    val daysCount: Int = 5,
    val dietType: String = "Mediterránea",
    val goal: String = "Equilibrada y económica",
    val maxPrepMinutes: Int = 30,
    val skillLevel: String = "Intermedio",
    val batchCooking: Boolean = true,
    val mealSlots: List<String> = listOf("Desayuno", "Comida", "Cena"),
    val allergies: List<String> = emptyList(),
    val dislikes: List<String> = emptyList(),
    val appliances: List<String> = listOf("Horno", "Microondas"),
    val preferredSupermarket: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun currencySymbol(): String = when (currency) {
        "USD" -> "$"
        "MXN" -> "MX$"
        else -> "€"
    }

    fun selectedSupermarketsList(): List<String> =
        preferredSupermarket
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    fun formattedSupermarkets(): String =
        selectedSupermarketsList().takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Sin preferencia"

    fun selectedDietsList(): List<String> =
        dietType
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
            .ifEmpty { listOf("Mediterránea") }

    fun formattedDiets(): String = selectedDietsList().joinToString(", ")
}

@Keep
@IgnoreExtraProperties
data class PlannedMeal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dayIndex: Int = 0,
    val dayName: String = "Lunes",
    val mealType: String = "Comida",
    val title: String = "",
    val description: String = "",
    val prepMinutes: Int = 25,
    val servings: Int = 2,
    val estimatedCost: Double = 0.0,
    val calories: Int = 0,
    val proteinGrams: Int = 0,
    val carbsGrams: Int = 0,
    val fatGrams: Int = 0,
    val tags: List<String> = emptyList(),
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    val chefTip: String = "",
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ShoppingItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val quantity: String = "",
    val category: String = "Otros",
    val supermarket: String = "",
    val estimatedPrice: Double = 0.0,
    val purchased: Boolean = false,
    val fromPlan: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PantryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val quantity: String = "",
    val category: String = "Despensa y Granos",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedRecipe(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val mealType: String = "Comida",
    val prepMinutes: Int = 25,
    val servings: Int = 2,
    val estimatedCost: Double = 0.0,
    val calories: Int = 0,
    val proteinGrams: Int = 0,
    val carbsGrams: Int = 0,
    val fatGrams: Int = 0,
    val tags: List<String> = emptyList(),
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    val chefTip: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class GeneratedMealPlanResult(
    val summaryTip: String,
    val estimatedSavingsFromPantry: Double,
    val meals: List<PlannedMeal>,
    val shoppingItems: List<ShoppingItem>,
)

object CulinaryOptions {
    val dietTypes = listOf(
        "Mediterránea",
        "Omnívora",
        "Vegetariana",
        "Vegana",
        "Alta en proteína",
        "Baja en carbohidratos",
        "Keto",
        "Sin gluten",
        "Pescatariana",
        "Flexitariana",
    )

    val goals = listOf(
        "Equilibrada y económica",
        "Ahorrar al máximo",
        "Perder grasa",
        "Ganar masa muscular",
        "Cocina rápida diaria",
        "Menú familiar",
    )

    val skillLevels = listOf("Principiante", "Intermedio", "Chef en casa")

    val allMealSlots = listOf("Desayuno", "Comida", "Merienda", "Cena")

    val commonAllergies = listOf(
        "Gluten",
        "Lactosa",
        "Frutos secos",
        "Marisco",
        "Huevo",
        "Soja",
        "Cacahuetes",
        "Pescado",
        "Sésamo",
        "Apio",
    )

    val commonDislikes = listOf(
        "Cilantro",
        "Brócoli",
        "Aceitunas",
        "Cebolla cruda",
        "Picante",
        "Champiñones",
        "Coliflor",
        "Hígado",
        "Berenjena",
        "Pepino",
    )

    val appliances = listOf(
        "Airfryer",
        "Horno",
        "Microondas",
        "Thermomix",
        "Robot de cocina",
        "Batidora",
        "Olla rápida",
        "Plancha",
    )

    val supermarkets = listOf(
        "Mercadona",
        "Lidl",
        "Carrefour",
        "Aldi",
        "SuperDumbo",
        "LESCO",
        "Día",
        "Alcampo",
        "Consum",
        "Eroski",
        "Hipercor",
    )

    val shoppingCategories = listOf(
        "Verduras y Frutas",
        "Carnes y Pescados",
        "Lácteos y Huevos",
        "Despensa y Granos",
        "Congelados",
        "Panadería",
        "Especias y Salsas",
        "Otros",
    )

    val quickPantryStaples = listOf(
        "Aceite de oliva" to "Despensa y Granos",
        "Arroz" to "Despensa y Granos",
        "Pasta" to "Despensa y Granos",
        "Huevos" to "Lácteos y Huevos",
        "Leche" to "Lácteos y Huevos",
        "Ajo" to "Verduras y Frutas",
        "Cebolla" to "Verduras y Frutas",
        "Tomate triturado" to "Despensa y Granos",
        "Patatas" to "Verduras y Frutas",
        "Lentejas" to "Despensa y Granos",
    )

    val dayNames = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
    val dayShortNames = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
}
