package com.example.data.ai

import com.example.data.model.CulinaryOptions
import com.example.data.model.GeneratedMealPlanResult
import com.example.data.model.PantryItem
import com.example.data.model.PlannedMeal
import com.example.data.model.ShoppingItem
import com.example.data.model.UserPreferences

/**
 * Planificador local gratuito sin conexión usado como respaldo en Modo Invitado
 * cuando la IA en la nube no está disponible.
 */
object LocalGuestMealPlanner {

    private data class RecipeTemplate(
        val mealType: String,
        val title: String,
        val description: String,
        val prepMinutes: Int,
        val baseCostPerServing: Double,
        val calories: Int,
        val protein: Int,
        val carbs: Int,
        val fat: Int,
        val tags: List<String>,
        val baseIngredients: List<Pair<String, String>>, // (nombre, categoría)
        val steps: List<String>,
        val chefTip: String,
        val allergens: List<String> = emptyList(),
        val veganFriendly: Boolean = false,
        val vegetarianFriendly: Boolean = false,
    )

    private val templates = listOf(
        // Desayunos
        RecipeTemplate(
            mealType = "Desayuno",
            title = "Tostadas integrales con tomate y aguacate",
            description = "Desayuno mediterráneo rápido con grasas saludables y energía sostenida.",
            prepMinutes = 10,
            baseCostPerServing = 1.25,
            calories = 340,
            protein = 9,
            carbs = 38,
            fat = 16,
            tags = listOf("Rápido", "Mediterráneo", "Económico"),
            baseIngredients = listOf(
                "Pan integral" to "Panadería",
                "Tomate maduro" to "Frutas y Verduras",
                "Aguacate" to "Frutas y Verduras",
                "Aceite de oliva virgen extra" to "Despensa y Granos",
            ),
            steps = listOf(
                "Tuesta las rebanadas de pan integral hasta que queden crujientes.",
                "Ralla o tritura el tomate maduro con una pizca de sal y aceite de oliva.",
                "Unta el tomate sobre el pan y añade el aguacate laminado por encima.",
            ),
            chefTip = "Compra aguacates en malla para reducir el coste por unidad.",
            allergens = listOf("Gluten"),
            veganFriendly = true,
            vegetarianFriendly = true,
        ),
        RecipeTemplate(
            mealType = "Desayuno",
            title = "Porridge de avena con plátano y canela",
            description = "Gachas cremosas de avena cocidas a fuego lento con fruta natural.",
            prepMinutes = 10,
            baseCostPerServing = 0.90,
            calories = 320,
            protein = 11,
            carbs = 52,
            fat = 7,
            tags = listOf("Económico", "Saciedad", "Sin lactosa"),
            baseIngredients = listOf(
                "Copos de avena" to "Despensa y Granos",
                "Bebida de avena o leche" to "Lácteos y Huevos",
                "Plátano" to "Frutas y Verduras",
                "Canela molida" to "Especias y Aceites",
            ),
            steps = listOf(
                "Calienta la bebida vegetal o leche con los copos de avena durante 5 minutos removiendo.",
                "Sirve en un bol con el plátano en rodajas y espolvorea canela.",
            ),
            chefTip = "La avena en bolsa grande es de los desayunos más baratos por ración.",
            veganFriendly = true,
            vegetarianFriendly = true,
        ),
        // Comidas
        RecipeTemplate(
            mealType = "Comida",
            title = "Lentejas estofadas con verduras de temporada",
            description = "Plato de cuchara nutritivo, rico en proteína vegetal y muy económico.",
            prepMinutes = 30,
            baseCostPerServing = 1.65,
            calories = 490,
            protein = 24,
            carbs = 68,
            fat = 10,
            tags = listOf("Batch cooking", "Económico", "Alto en fibra"),
            baseIngredients = listOf(
                "Lentejas pardinas" to "Despensa y Granos",
                "Zanahoria" to "Frutas y Verduras",
                "Patata" to "Frutas y Verduras",
                "Cebolla" to "Frutas y Verduras",
                "Pimentón dulce" to "Especias y Aceites",
            ),
            steps = listOf(
                "Sofríe la cebolla y la zanahoria picadas con un chorrito de aceite y pimentón.",
                "Añade las lentejas escurridas, la patata chascada y cubre con agua.",
                "Cuece a fuego medio 25 minutos hasta que estén tiernas.",
            ),
            chefTip = "Prepara el doble de cantidad y congela raciones para otra comida.",
            veganFriendly = true,
            vegetarianFriendly = true,
        ),
        RecipeTemplate(
            mealType = "Comida",
            title = "Arroz salteado con pollo, brócoli y soja",
            description = "Salteado equilibrado en sartén listo en menos de 25 minutos.",
            prepMinutes = 25,
            baseCostPerServing = 2.40,
            calories = 540,
            protein = 36,
            carbs = 58,
            fat = 14,
            tags = listOf("Alta proteína", "Rápido", "Equilibrado"),
            baseIngredients = listOf(
                "Pechuga de pollo" to "Carnes y Pescados",
                "Arroz basmati" to "Despensa y Granos",
                "Brócoli" to "Frutas y Verduras",
                "Salsa de soja" to "Especias y Aceites",
            ),
            steps = listOf(
                "Cuece el arroz en agua con sal durante 12 minutos y escúrrelo.",
                "Saltea el pollo en dados hasta dorar; añade los ramilletes de brócoli 5 minutos.",
                "Incorpora el arroz cocido y un toque de salsa de soja, salteando 2 minutos más.",
            ),
            chefTip = "Puedes usar arroz cocido del día anterior para que quede más suelto.",
            allergens = listOf("Soja"),
        ),
        RecipeTemplate(
            mealType = "Comida",
            title = "Pasta integral con garbanzos, espinacas y tomate",
            description = "Combinación mediterránea rápida y rica en proteína sin carne.",
            prepMinutes = 20,
            baseCostPerServing = 1.75,
            calories = 510,
            protein = 20,
            carbs = 74,
            fat = 12,
            tags = listOf("Vegetariano", "Rápido", "Económico"),
            baseIngredients = listOf(
                "Pasta integral" to "Despensa y Granos",
                "Garbanzos cocidos" to "Despensa y Granos",
                "Espinacas frescas" to "Frutas y Verduras",
                "Tomate triturado" to "Despensa y Granos",
            ),
            steps = listOf(
                "Cuece la pasta según las indicaciones del paquete.",
                "En una sartén, calienta el tomate triturado con los garbanzos y las espinacas.",
                "Mezcla la pasta escurrida con la salsa y sirve caliente.",
            ),
            chefTip = "Los garbanzos en bote ahorran tiempo y energía de cocción.",
            allergens = listOf("Gluten"),
            veganFriendly = true,
            vegetarianFriendly = true,
        ),
        // Meriendas
        RecipeTemplate(
            mealType = "Merienda",
            title = "Yogur natural con fruta de temporada y nueces",
            description = "Merienda ligera rica en calcio, proteína y ácidos grasos saludables.",
            prepMinutes = 5,
            baseCostPerServing = 1.10,
            calories = 220,
            protein = 10,
            carbs = 20,
            fat = 11,
            tags = listOf("Sin cocción", "5 minutos", "Ligero"),
            baseIngredients = listOf(
                "Yogur natural" to "Lácteos y Huevos",
                "Manzana o pera" to "Frutas y Verduras",
                "Nueces" to "Despensa y Granos",
            ),
            steps = listOf(
                "Trocea la fruta y mézclala con el yogur en un bol.",
                "Añade las nueces picadas justo antes de tomar.",
            ),
            chefTip = "El yogur natural sin azúcar añadido es más barato y saludable.",
            allergens = listOf("Lactosa", "Frutos secos"),
            vegetarianFriendly = true,
        ),
        // Cenas
        RecipeTemplate(
            mealType = "Cena",
            title = "Tortilla jugosa de calabacín con ensalada verde",
            description = "Cena ligera, rápida y perfecta para aprovechar verduras.",
            prepMinutes = 20,
            baseCostPerServing = 1.50,
            calories = 360,
            protein = 20,
            carbs = 14,
            fat = 24,
            tags = listOf("Cena ligera", "Sin gluten", "Económico"),
            baseIngredients = listOf(
                "Huevos" to "Lácteos y Huevos",
                "Calabacín" to "Frutas y Verduras",
                "Mezcla de lechugas" to "Frutas y Verduras",
            ),
            steps = listOf(
                "Corta el calabacín en medias lunas finas y póchalo en sartén 10 minutos.",
                "Bate los huevos con sal, mezcla el calabacín y cuaja la tortilla 3 minutos por lado.",
                "Acompaña con la ensalada aliñada con aceite de oliva.",
            ),
            chefTip = "Puedes añadir cebolla si quieres un punto más dulce.",
            allergens = listOf("Huevo"),
            vegetarianFriendly = true,
        ),
        RecipeTemplate(
            mealType = "Cena",
            title = "Salmón o merluza al horno con patata panadera",
            description = "Cena saludable al horno con mínima limpieza y gran sabor.",
            prepMinutes = 25,
            baseCostPerServing = 3.10,
            calories = 430,
            protein = 32,
            carbs = 28,
            fat = 20,
            tags = listOf("Omega 3", "Sin gluten", "Horno"),
            baseIngredients = listOf(
                "Lomos de merluza o salmón" to "Carnes y Pescados",
                "Patata" to "Frutas y Verduras",
                "Limón" to "Frutas y Verduras",
            ),
            steps = listOf(
                "Corta las patatas en rodajas finas y hornéalas 12 minutos a 200 °C con aceite y sal.",
                "Coloca el pescado encima con unas rodajas de limón y hornea 10 minutos más.",
            ),
            chefTip = "Los lomos congelados suelen costar la mitad manteniendo la calidad nutricional.",
            allergens = listOf("Pescado"),
        ),
        RecipeTemplate(
            mealType = "Cena",
            title = "Crema suave de calabaza y zanahoria con picatostes",
            description = "Cena reconfortante, ligera y muy económica para toda la familia.",
            prepMinutes = 25,
            baseCostPerServing = 1.30,
            calories = 280,
            protein = 7,
            carbs = 38,
            fat = 10,
            tags = listOf("Ligera", "Batch cooking", "Económico"),
            baseIngredients = listOf(
                "Calabaza" to "Frutas y Verduras",
                "Zanahoria" to "Frutas y Verduras",
                "Cebolla" to "Frutas y Verduras",
            ),
            steps = listOf(
                "Trocea la calabaza, zanahoria y cebolla y rehógalas 5 minutos.",
                "Cubre con agua y cuece 18 minutos; tritura hasta obtener una crema fina.",
            ),
            chefTip = "Guarda un táper en la nevera para cenar otro día en 2 minutos.",
            veganFriendly = true,
            vegetarianFriendly = true,
        ),
    )

    fun generateWeeklyPlan(
        prefs: UserPreferences,
        pantryItems: List<PantryItem>,
    ): GeneratedMealPlanResult {
        val slots = prefs.mealSlots.ifEmpty { listOf("Desayuno", "Comida", "Cena") }
        val daysCount = prefs.daysCount.coerceIn(1, 7)
        val selectedMarkets = prefs.selectedSupermarketsList()
        val supermarketLabel = prefs.formattedSupermarkets()
        val servings = prefs.servings.coerceIn(1, 12)
        val pantryNames = pantryItems.map { it.name.trim().lowercase() }

        val meals = mutableListOf<PlannedMeal>()
        val ingredientAggregation = linkedMapOf<String, Pair<String, Double>>() // name -> (category, totalPrice)

        for (dayIndex in 0 until daysCount) {
            val dayName = CulinaryOptions.dayNames[dayIndex]
            for ((slotIdx, slot) in slots.withIndex()) {
                val template = pickTemplate(slot, prefs, dayIndex + slotIdx)
                val scaledCost = ((template.baseCostPerServing * servings) * 100).toInt() / 100.0
                val scaledIngredients = template.baseIngredients.map { (name, _) ->
                    "$name (para $servings pers.)"
                }
                meals.add(
                    PlannedMeal(
                        dayIndex = dayIndex,
                        dayName = dayName,
                        mealType = slot,
                        title = template.title,
                        description = template.description,
                        prepMinutes = template.prepMinutes.coerceAtMost(prefs.maxPrepMinutes.coerceAtLeast(15)),
                        servings = servings,
                        estimatedCost = scaledCost,
                        calories = template.calories,
                        proteinGrams = template.protein,
                        carbsGrams = template.carbs,
                        fatGrams = template.fat,
                        tags = template.tags,
                        ingredients = scaledIngredients,
                        steps = template.steps,
                        chefTip = template.chefTip,
                    )
                )

                for ((ingName, category) in template.baseIngredients) {
                    val alreadyInPantry = pantryNames.any { it.contains(ingName.lowercase()) || ingName.lowercase().contains(it) }
                    if (!alreadyInPantry) {
                        val current = ingredientAggregation[ingName]
                        val unitEstimate = (template.baseCostPerServing * servings) / template.baseIngredients.size
                        ingredientAggregation[ingName] = category to ((current?.second ?: 0.0) + unitEstimate)
                    }
                }
            }
        }

        val shoppingItems = ingredientAggregation.entries.mapIndexed { index, (name, info) ->
            val assignedMarket = if (selectedMarkets.isEmpty()) {
                ""
            } else {
                selectedMarkets[index % selectedMarkets.size]
            }
            ShoppingItem(
                name = name,
                quantity = "Para $daysCount días ($servings pers.)",
                category = info.first,
                supermarket = assignedMarket,
                estimatedPrice = ((info.second * 100).toInt() / 100.0).coerceAtLeast(0.80),
                purchased = false,
                fromPlan = true,
            )
        }

        val savings = (pantryItems.size * 1.45).coerceAtMost(18.0)
        return GeneratedMealPlanResult(
            summaryTip = "Plan local gratuito generado sin conexión ($supermarketLabel · $servings pers. · dieta ${prefs.dietType}).",
            estimatedSavingsFromPantry = savings,
            meals = meals,
            shoppingItems = shoppingItems,
        )
    }

    fun swapSingleMeal(
        currentMeal: PlannedMeal,
        prefs: UserPreferences,
        existingTitles: List<String>,
    ): PlannedMeal {
        val candidates = filterTemplates(currentMeal.mealType, prefs)
            .filterNot { tpl -> existingTitles.any { it.equals(tpl.title, ignoreCase = true) } }
            .ifEmpty { filterTemplates(currentMeal.mealType, prefs) }
            .ifEmpty { templates }

        val chosen = candidates.firstOrNull { !it.title.equals(currentMeal.title, ignoreCase = true) }
            ?: candidates.first()

        val servings = prefs.servings.coerceIn(1, 12)
        return currentMeal.copy(
            title = chosen.title,
            description = chosen.description,
            prepMinutes = chosen.prepMinutes,
            servings = servings,
            estimatedCost = ((chosen.baseCostPerServing * servings) * 100).toInt() / 100.0,
            calories = chosen.calories,
            proteinGrams = chosen.protein,
            carbsGrams = chosen.carbs,
            fatGrams = chosen.fat,
            tags = chosen.tags,
            ingredients = chosen.baseIngredients.map { "${it.first} (para $servings pers.)" },
            steps = chosen.steps,
            chefTip = chosen.chefTip,
            favorite = false,
        )
    }

    fun generatePantryRecipe(
        prefs: UserPreferences,
        pantryItems: List<PantryItem>,
    ): PlannedMeal {
        val servings = prefs.servings.coerceIn(1, 12)
        val mainItems = pantryItems.take(4).map { it.name }
        val joined = mainItems.joinToString(", ").ifBlank { "verduras de temporada" }
        return PlannedMeal(
            dayIndex = 0,
            dayName = "Aprovechamiento",
            mealType = "Con tu despensa",
            title = "Salteado de aprovechamiento con $joined",
            description = "Receta rápida creada localmente usando los ingredientes que ya tienes en tu despensa.",
            prepMinutes = 20,
            servings = servings,
            estimatedCost = 0.0,
            calories = 410,
            proteinGrams = 18,
            carbsGrams = 46,
            fatGrams = 14,
            tags = listOf("Despensa", "Cero desperdicio", "Gratis"),
            ingredients = pantryItems.take(6).map { item ->
                if (item.quantity.isNotBlank()) "${item.name} (${item.quantity})" else item.name
            } + listOf("Aceite de oliva, sal y especias al gusto"),
            steps = listOf(
                "Lava y trocea en tamaños similares los ingredientes de tu despensa ($joined).",
                "Saltea primero los ingredientes más duros en una sartén con aceite de oliva durante 6-8 minutos.",
                "Añade el resto, ajusta de sal y especias, y cocina 5 minutos más hasta integrar sabores.",
            ),
            chefTip = "Aprovechar lo que ya tienes en casa reduce el gasto semanal hasta un 20%.",
        )
    }

    private fun pickTemplate(slot: String, prefs: UserPreferences, seed: Int): RecipeTemplate {
        val filtered = filterTemplates(slot, prefs)
            .ifEmpty { templates.filter { it.mealType == slot } }
            .ifEmpty { templates }
        return filtered[seed % filtered.size]
    }

    private fun filterTemplates(slot: String, prefs: UserPreferences): List<RecipeTemplate> {
        val lowerAllergies = prefs.allergies.map { it.lowercase() }
        val lowerDislikes = prefs.dislikes.map { it.lowercase() }
        val isVegan = prefs.dietType.equals("Vegana", ignoreCase = true)
        val isVegetarian = prefs.dietType.equals("Vegetariana", ignoreCase = true)

        return templates.filter { tpl ->
            val matchesSlot = tpl.mealType == slot
            val matchesDiet = when {
                isVegan -> tpl.veganFriendly
                isVegetarian -> tpl.vegetarianFriendly
                else -> true
            }
            val safeAllergens = tpl.allergens.none { a -> lowerAllergies.any { it.contains(a.lowercase()) } }
            val safeDislikes = tpl.baseIngredients.none { (ing, _) ->
                lowerDislikes.any { dis -> ing.lowercase().contains(dis) }
            }
            matchesSlot && matchesDiet && safeAllergens && safeDislikes
        }
    }
}
