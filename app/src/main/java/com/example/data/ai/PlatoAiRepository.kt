package com.example.data.ai

import android.util.Log
import com.example.BuildConfig
import com.example.data.model.CulinaryOptions
import com.example.data.model.GeneratedMealPlanResult
import com.example.data.model.PantryItem
import com.example.data.model.PlannedMeal
import com.example.data.model.ShoppingItem
import com.example.data.model.UserPreferences
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "PlatoAiRepository"
private const val MODEL_NAME = "gemini-3.8-flash"
private val GROQ_MODELS_BY_EFFECTIVENESS = listOf(
    "openai/gpt-oss-120b" to 24576,
    "qwen/qwen3.8-27b" to 16384,
    "openai/gpt-oss-20b" to 24576,
)
private const val GROQ_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
private const val AI_TIMEOUT_MS = 90_000L

class PlatoAiRepository {

    private val mealSchema = Schema.obj(
        properties = mapOf(
            "dayIndex" to Schema.integer(description = "0 para Lunes hasta 6 para Domingo"),
            "dayName" to Schema.string(description = "Nombre del día en español (ej. Lunes)"),
            "mealType" to Schema.string(description = "Tipo de comida: Desayuno, Comida, Merienda o Cena"),
            "title" to Schema.string(description = "Nombre atractivo del plato en español"),
            "description" to Schema.string(description = "Descripción breve y apetitosa de 1 frase"),
            "prepMinutes" to Schema.integer(description = "Tiempo total de preparación en minutos"),
            "estimatedCost" to Schema.double(description = "Coste total estimado para todas las raciones en la moneda pedida"),
            "calories" to Schema.integer(description = "Calorías por ración"),
            "proteinGrams" to Schema.integer(description = "Gramos de proteína por ración"),
            "carbsGrams" to Schema.integer(description = "Gramos de carbohidratos por ración"),
            "fatGrams" to Schema.integer(description = "Gramos de grasa por ración"),
            "tags" to Schema.array(items = Schema.string(), description = "2 a 4 etiquetas cortas"),
            "ingredients" to Schema.array(
                items = Schema.string(),
                description = "Lista de ingredientes con cantidades exactas escaladas para el número de personas"
            ),
            "steps" to Schema.array(
                items = Schema.string(),
                description = "Pasos claros y numerables de preparación en español"
            ),
            "chefTip" to Schema.string(description = "Consejo práctico de ahorro, batch cooking o sabor"),
        )
    )

    private val shoppingItemSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Nombre del ingrediente"),
            "quantity" to Schema.string(description = "Cantidad total consolidada para toda la semana (ej. 600g, 2 uds)"),
            "category" to Schema.enumeration(
                values = CulinaryOptions.shoppingCategories,
                description = "Categoría de pasillo del supermercado"
            ),
            "supermarket" to Schema.string(
                description = "Supermercado recomendado de los elegidos por el usuario (o vacío si no eligió)"
            ),
            "estimatedPrice" to Schema.double(description = "Precio estimado realista en la moneda indicada"),
        )
    )

    private val weeklyPlanSchema = Schema.obj(
        properties = mapOf(
            "summaryTip" to Schema.string(description = "Resumen breve en español explicando cómo se optimizó el presupuesto y la dieta"),
            "estimatedSavingsFromPantry" to Schema.double(description = "Ahorro estimado al reutilizar ingredientes de la despensa"),
            "meals" to Schema.array(
                items = mealSchema,
                description = "Todas las comidas del plan para los días y franjas solicitados"
            ),
            "shoppingList" to Schema.array(
                items = shoppingItemSchema,
                description = "Lista consolidada de ingredientes a comprar, descontando lo que ya está en la despensa"
            ),
        )
    )

    private val weeklyPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = weeklyPlanSchema
            }
        )
    }

    private val singleMealModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = mealSchema
            }
        )
    }

    suspend fun generateWeeklyPlan(
        prefs: UserPreferences,
        pantryItems: List<PantryItem>,
    ): GeneratedMealPlanResult {
        val slots = prefs.mealSlots.ifEmpty { listOf("Desayuno", "Comida", "Cena") }
        val daysList = CulinaryOptions.dayNames.take(prefs.daysCount.coerceIn(1, 7))
        val expectedMealsCount = daysList.size * slots.size
        val combinationsList = buildString {
            daysList.forEachIndexed { idx, dayName ->
                slots.forEach { slot ->
                    append("($idx: $dayName - $slot), ")
                }
            }
        }.trimEnd(',', ' ')
        val pantryText = if (pantryItems.isEmpty()) {
            "Ninguno registrado"
        } else {
            pantryItems.joinToString(", ") { item ->
                if (item.quantity.isNotBlank()) "${item.name} (${item.quantity})" else item.name
            }
        }
        val allergiesText = prefs.allergies.ifEmpty { listOf("Ninguna") }.joinToString(", ")
        val dislikesText = prefs.dislikes.ifEmpty { listOf("Ninguno") }.joinToString(", ")
        val appliancesText = prefs.appliances.ifEmpty { listOf("Cocina básica") }.joinToString(", ")
        val selectedSupermarkets = prefs.selectedSupermarketsList()
        val supermarketPromptLine = if (selectedSupermarkets.isEmpty()) {
            "El usuario no ha predefinido supermercado esta semana; usa ingredientes habituales y precios medios reales."
        } else {
            val joined = selectedSupermarkets.joinToString(", ")
            "Supermercados donde comprará esta semana: $joined. Adapta los ingredientes, formatos de envase y precios estimados a $joined, y asigna en cada producto de shoppingList el campo supermarket con uno de estos ($joined)."
        }
        val budgetPromptLine = if (prefs.weeklyBudget <= 0.0) {
            "Presupuesto semanal: ILIMITADO pero coherente (usa ingredientes de calidad y buena variedad sin excesos ni desperdicio)."
        } else {
            "Presupuesto semanal MÁXIMO: ${prefs.weeklyBudget} ${prefs.currency} (la suma de shoppingList.estimatedPrice debe ajustarse a este presupuesto o quedar por debajo)."
        }

        val concisenessRule = if (expectedMealsCount >= 12) {
            "4. Al ser un plan amplio ($expectedMealsCount platos), sé conciso en cada plato: description de 1 frase breve, máximo 2 tags, ingredientes claros y 3 pasos directos para no exceder el límite de tokens."
        } else {
            "4. Incluye ingredientes exactos y 3 a 5 pasos claros por plato."
        }

        val prompt = """
            Eres un chef nutricionista y planificador experto en ahorro doméstico en español.
            Diseña un menú realista, delicioso, variado y 100% adaptado a estas condiciones (máximo 7 días):
            - $supermarketPromptLine
            - $budgetPromptLine
            - Número de personas (raciones exactas): ${prefs.servings}. Escala todas las cantidades de ingredientes y costes para ${prefs.servings} personas.
            - Días a planificar (${daysList.size} días, máximo 7): ${daysList.joinToString(", ")} (dayIndex de 0 a ${daysList.size - 1}).
            - Comidas por día (${slots.size}): ${slots.joinToString(", ")}.
            - OBLIGATORIO: el array "meals" DEBE contener EXACTAMENTE $expectedMealsCount platos, uno para cada combinación: $combinationsList. NO devuelvas solo 1 plato.
            - Tipo de dieta (combinación obligatoria): ${prefs.formattedDiets()}.
            - Objetivo: ${prefs.goal}.
            - Tiempo máximo habitual de cocina: ${prefs.maxPrepMinutes} minutos.
            - Nivel de cocina: ${prefs.skillLevel}.
            - Electrodomésticos disponibles: $appliancesText.
            - Batch cooking / aprovechamiento de ingredientes: ${if (prefs.batchCooking) "Sí, reutiliza bases y verduras entre días para ahorrar dinero y tiempo" else "No es necesario"}.
            - ALERGIAS E INTOLERANCIAS (PROHIBIDO incluir estos ingredientes o trazas): $allergiesText.
            - INGREDIENTES QUE NO GUSTAN (NO incluir): $dislikesText.
            - INGREDIENTES YA EN DESPENSA (úsalos en las recetas y NO los incluyas en shoppingList si ya hay suficiente): $pantryText.

            Requisitos de calidad:
            1. Todas las recetas en español natural, con ingredientes exactos para ${prefs.servings} personas.
            2. Consolida la lista de la compra (shoppingList) sumando cantidades de ingredientes repetidos durante la semana para comprar de forma inteligente.
            3. Respeta rigurosamente las alergias, dieta, presupuesto y el número exacto de $expectedMealsCount platos.
            $concisenessRule
        """.trimIndent()

        return try {
            val rawJson = if (hasGroqKey()) {
                val groqJsonPrompt = """
                    $prompt

                    Responde EXCLUSIVAMENTE con un objeto JSON válido (sin texto adicional ni bloques markdown).
                    El array "meals" DEBE tener los $expectedMealsCount platos completos con esta estructura:
                    {
                      "summaryTip": "string",
                      "estimatedSavingsFromPantry": 0.0,
                      "meals": [
                        {
                          "dayIndex": 0,
                          "dayName": "Lunes",
                          "mealType": "Comida",
                          "title": "string",
                          "description": "string",
                          "prepMinutes": 25,
                          "estimatedCost": 5.0,
                          "calories": 450,
                          "proteinGrams": 25,
                          "carbsGrams": 45,
                          "fatGrams": 15,
                          "tags": ["string"],
                          "ingredients": ["string"],
                          "steps": ["string"],
                          "chefTip": "string"
                        }
                      ],
                      "shoppingList": [
                        {
                          "name": "string",
                          "quantity": "string",
                          "category": "Verduras y Frutas | Carnes y Pescados | Lácteos y Huevos | Despensa y Granos | Congelados | Panadería | Especias y Salsas | Otros",
                          "supermarket": "string",
                          "estimatedPrice": 2.0
                        }
                      ]
                    }
                """.trimIndent()
                callGroqJson(groqJsonPrompt)
            } else {
                val response = withTimeout(AI_TIMEOUT_MS) {
                    weeklyPlanModel.generateContent(prompt)
                }
                response.text
                    ?: throw IllegalStateException("La IA devolvió una respuesta vacía.")
            }
            parseWeeklyPlan(extractJsonObject(rawJson), prefs.servings, selectedSupermarkets)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Weekly plan generation timed out", e)
            throw IllegalStateException("La generación tardó demasiado. Inténtalo de nuevo.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Weekly plan generation failed", e)
            throw IllegalStateException(toSpanishAiError(e))
        }
    }

    suspend fun swapSingleMeal(
        currentMeal: PlannedMeal,
        prefs: UserPreferences,
        pantryItems: List<PantryItem>,
        existingTitles: List<String>,
    ): PlannedMeal {
        val pantryText = pantryItems.joinToString(", ") { it.name }.ifBlank { "Ninguno" }
        val prompt = """
            Eres un chef nutricionista en español. Sugiere UNA receta alternativa diferente para sustituir "${currentMeal.title}" del ${currentMeal.dayName} (${currentMeal.mealType}).
            Condiciones obligatorias:
            - NO repitas ninguno de estos platos ya presentes en la semana: ${existingTitles.joinToString(", ")}.
            - dayIndex debe ser ${currentMeal.dayIndex}, dayName debe ser "${currentMeal.dayName}", mealType debe ser "${currentMeal.mealType}".
            - Raciones exactas: ${prefs.servings} personas.
            - Dieta: ${prefs.formattedDiets()}. Objetivo: ${prefs.goal}.
            - Tiempo máximo: ${prefs.maxPrepMinutes} min. Nivel: ${prefs.skillLevel}.
            - Presupuesto objetivo para este plato: alrededor de ${"%.2f".format(currentMeal.estimatedCost.coerceAtLeast(3.0))} ${prefs.currency}.
            - Electrodomésticos: ${prefs.appliances.joinToString(", ").ifBlank { "Básicos" }}.
            - PROHIBIDO por alergias: ${prefs.allergies.joinToString(", ").ifBlank { "Ninguna" }}.
            - NO gustan: ${prefs.dislikes.joinToString(", ").ifBlank { "Ninguno" }}.
            - Despensa disponible: $pantryText.
            Devuelve la receta completa en español con ingredientes escalados para ${prefs.servings} personas y pasos claros.
        """.trimIndent()

        return try {
            val rawJson = if (hasGroqKey()) {
                callGroqJson(singleMealJsonPrompt(prompt))
            } else {
                val response = withTimeout(AI_TIMEOUT_MS) {
                    singleMealModel.generateContent(prompt)
                }
                response.text
                    ?: throw IllegalStateException("La IA no devolvió receta alternativa.")
            }
            parseSingleMeal(JSONObject(extractJsonObject(rawJson)), prefs.servings).copy(
                id = currentMeal.id,
                dayIndex = currentMeal.dayIndex,
                dayName = currentMeal.dayName,
                mealType = currentMeal.mealType,
                favorite = false,
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Swap meal timed out", e)
            throw IllegalStateException("Tiempo de espera agotado al buscar alternativa.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Swap meal failed", e)
            throw IllegalStateException(toSpanishAiError(e))
        }
    }

    suspend fun generatePantryRecipe(
        prefs: UserPreferences,
        pantryItems: List<PantryItem>,
    ): PlannedMeal {
        val pantryText = pantryItems.joinToString(", ") { item ->
            if (item.quantity.isNotBlank()) "${item.name} (${item.quantity})" else item.name
        }
        val prompt = """
            Eres un chef experto en cocina de aprovechamiento en español.
            Crea UNA receta deliciosa y creativa usando PRINCIPALMENTE estos ingredientes que el usuario ya tiene en su despensa:
            $pantryText.
            Requisitos:
            - Escala para ${prefs.servings} personas.
            - Dieta: ${prefs.formattedDiets()}.
            - PROHIBIDO por alergias: ${prefs.allergies.joinToString(", ").ifBlank { "Ninguna" }}.
            - NO gustan: ${prefs.dislikes.joinToString(", ").ifBlank { "Ninguno" }}.
            - Tiempo máximo: ${prefs.maxPrepMinutes} min.
            - dayIndex = 0, dayName = "Despensa", mealType = "Aprovechamiento".
            - Minimiza compras adicionales y explica en chefTip cómo aprovechar sobras.
        """.trimIndent()

        return try {
            val rawJson = if (hasGroqKey()) {
                callGroqJson(singleMealJsonPrompt(prompt))
            } else {
                val response = withTimeout(AI_TIMEOUT_MS) {
                    singleMealModel.generateContent(prompt)
                }
                response.text
                    ?: throw IllegalStateException("La IA no devolvió receta.")
            }
            parseSingleMeal(JSONObject(extractJsonObject(rawJson)), prefs.servings).copy(
                dayName = "Aprovechamiento",
                mealType = "Con tu despensa",
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Pantry recipe timed out", e)
            throw IllegalStateException("Tiempo de espera agotado al crear la receta.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Pantry recipe failed", e)
            throw IllegalStateException(toSpanishAiError(e))
        }
    }

    private fun parseWeeklyPlan(
        rawJson: String,
        servings: Int,
        selectedSupermarkets: List<String>,
    ): GeneratedMealPlanResult {
        val root = JSONObject(rawJson)
        val summaryTip = root.optString("summaryTip", "").take(300)
        val savings = root.optDouble("estimatedSavingsFromPantry", 0.0).coerceIn(0.0, 500.0)

        val mealsArray = root.optJSONArray("meals") ?: JSONArray()
        val meals = (0 until mealsArray.length()).mapNotNull { idx ->
            mealsArray.optJSONObject(idx)?.let { parseSingleMeal(it, servings) }
        }

        val shoppingArray = root.optJSONArray("shoppingList") ?: JSONArray()
        val shoppingItems = (0 until shoppingArray.length()).mapNotNull { idx ->
            shoppingArray.optJSONObject(idx)?.let { obj ->
                val name = obj.optString("name", "").trim().take(100)
                if (name.isBlank()) return@mapNotNull null
                val rawCategory = obj.optString("category", "Otros").trim()
                val validCategory = CulinaryOptions.shoppingCategories.firstOrNull {
                    it.equals(rawCategory, ignoreCase = true)
                } ?: "Otros"
                val itemMarket = obj.optString("supermarket", "").trim()
                    .takeIf { it.isNotBlank() }
                    ?: selectedSupermarkets.firstOrNull().orEmpty()
                ShoppingItem(
                    name = name,
                    quantity = obj.optString("quantity", "1 ud").trim().take(60),
                    category = validCategory,
                    supermarket = itemMarket.take(60),
                    estimatedPrice = obj.optDouble("estimatedPrice", 1.5).coerceIn(0.0, 500.0),
                    purchased = false,
                    fromPlan = true,
                )
            }
        }

        return GeneratedMealPlanResult(
            summaryTip = summaryTip,
            estimatedSavingsFromPantry = savings,
            meals = meals,
            shoppingItems = shoppingItems,
        )
    }

    private fun parseSingleMeal(obj: JSONObject, defaultServings: Int): PlannedMeal {
        val dayIndex = obj.optInt("dayIndex", 0).coerceIn(0, 6)
        val dayName = obj.optString("dayName", CulinaryOptions.dayNames[dayIndex])
            .trim()
            .ifBlank { CulinaryOptions.dayNames[dayIndex] }
            .take(20)
        val mealType = obj.optString("mealType", "Comida").trim().ifBlank { "Comida" }.take(30)
        val title = obj.optString("title", "Receta saludable").trim().ifBlank { "Receta saludable" }.take(120)
        val description = obj.optString("description", "").trim().take(400)
        val prepMinutes = obj.optInt("prepMinutes", 25).coerceIn(1, 300)
        val estimatedCost = obj.optDouble("estimatedCost", 6.0).coerceIn(0.0, 500.0)
        val calories = obj.optInt("calories", 450).coerceIn(0, 5000)
        val protein = obj.optInt("proteinGrams", 25).coerceIn(0, 500)
        val carbs = obj.optInt("carbsGrams", 45).coerceIn(0, 500)
        val fat = obj.optInt("fatGrams", 15).coerceIn(0, 500)
        val tags = obj.optJSONArray("tags").toStringList(10)
        val ingredients = obj.optJSONArray("ingredients").toStringList(40)
        val steps = obj.optJSONArray("steps").toStringList(30)
        val chefTip = obj.optString("chefTip", "").trim().take(300)

        return PlannedMeal(
            dayIndex = dayIndex,
            dayName = dayName,
            mealType = mealType,
            title = title,
            description = description,
            prepMinutes = prepMinutes,
            servings = defaultServings.coerceIn(1, 12),
            estimatedCost = estimatedCost,
            calories = calories,
            proteinGrams = protein,
            carbsGrams = carbs,
            fatGrams = fat,
            tags = tags,
            ingredients = ingredients,
            steps = steps,
            chefTip = chefTip,
            favorite = false,
        )
    }

    private fun JSONArray?.toStringList(maxItems: Int): List<String> {
        if (this == null) return emptyList()
        val count = minOf(length(), maxItems)
        return (0 until count).mapNotNull { i ->
            optString(i, "").trim().takeIf { it.isNotBlank() }
        }
    }

    private fun hasGroqKey(): Boolean {
        val key = BuildConfig.GROQ_API_KEY.trim()
        return key.isNotBlank() && key != "MY_GROQ_API_KEY"
    }

    private fun singleMealJsonPrompt(basePrompt: String): String = """
        $basePrompt

        Responde EXCLUSIVAMENTE con un objeto JSON válido con esta estructura:
        {
          "dayIndex": 0,
          "dayName": "string",
          "mealType": "string",
          "title": "string",
          "description": "string",
          "prepMinutes": 25,
          "estimatedCost": 5.0,
          "calories": 450,
          "proteinGrams": 25,
          "carbsGrams": 45,
          "fatGrams": 15,
          "tags": ["string"],
          "ingredients": ["string"],
          "steps": ["string"],
          "chefTip": "string"
        }
    """.trimIndent()

    private suspend fun callGroqJson(prompt: String): String = withTimeout(AI_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            var lastError: Exception? = null
            for ((modelName, maxOutTokens) in GROQ_MODELS_BY_EFFECTIVENESS) {
                try {
                    return@withContext executeGroqRequest(
                        prompt = prompt,
                        modelName = modelName,
                        maxOutputTokens = maxOutTokens,
                        enforceJsonMode = true,
                    )
                } catch (e: GroqJsonValidationException) {
                    Log.w(TAG, "Groq JSON validation failed on $modelName, retrying without strict json_object mode", e)
                    try {
                        return@withContext executeGroqRequest(
                            prompt = prompt,
                            modelName = modelName,
                            maxOutputTokens = maxOutTokens,
                            enforceJsonMode = false,
                        )
                    } catch (inner: GroqRetryableException) {
                        lastError = inner
                    }
                } catch (e: GroqRetryableException) {
                    Log.w(TAG, "Groq model $modelName failed, trying next model", e)
                    lastError = e
                }
            }
            throw (lastError ?: IllegalStateException("No hay modelos de IA disponibles en este momento. Inténtalo más tarde."))
        }
    }

    private class GroqRetryableException(message: String) : IllegalStateException(message)
    private class GroqJsonValidationException(message: String) : IllegalStateException(message)

    private fun executeGroqRequest(
        prompt: String,
        modelName: String,
        maxOutputTokens: Int,
        enforceJsonMode: Boolean,
    ): String {
        val apiKey = BuildConfig.GROQ_API_KEY.trim()
        val url = URL(GROQ_ENDPOINT)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 80_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        val body = JSONObject().apply {
            put("model", modelName)
            put("temperature", 0.6)
            put("max_completion_tokens", maxOutputTokens)
            if (enforceJsonMode) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject()
                            .put("role", "system")
                            .put("content", "Eres un asistente culinario experto en español. Responde únicamente con un objeto JSON válido, sin texto fuera del JSON.")
                    )
                    put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", prompt)
                    )
                }
            )
        }

        conn.outputStream.use { os ->
            os.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val code = conn.responseCode
        val responseText = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            .orEmpty()
        conn.disconnect()

        if (code == 429) {
            throw GroqRetryableException("Se ha agotado temporalmente el límite gratuito de la IA. Inténtalo en unos minutos o mañana.")
        }
        if (code == 400) {
            if (enforceJsonMode) {
                throw GroqJsonValidationException("La IA no pudo validar el formato JSON de la respuesta.")
            }
            throw GroqRetryableException("La petición superó el formato o límite de tokens del modelo. Probando alternativa.")
        }
        if (code == 404 || code >= 500) {
            throw GroqRetryableException("El servicio de IA no está disponible temporalmente ($code).")
        }
        if (code == 401 || code == 403) {
            throw IllegalStateException("La clave de acceso a la IA no es válida o no tiene permisos ($code).")
        }
        if (code !in 200..299) {
            throw IllegalStateException("No se pudo generar el contenido con la IA (error $code). Revisa tu conexión a internet.")
        }

        val json = JSONObject(responseText)
        val content = json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.trim()
            .orEmpty()

        if (content.isBlank()) {
            throw IllegalStateException("La IA devolvió una respuesta vacía. Inténtalo de nuevo.")
        }
        return content
    }

    private fun extractJsonObject(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        return if (start >= 0 && end > start) {
            cleaned.substring(start, end + 1)
        } else {
            cleaned
        }
    }

    private fun toSpanishAiError(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            e is java.net.UnknownHostException || e is java.net.ConnectException ->
                "Sin conexión a internet. Comprueba tu red e inténtalo de nuevo."
            e is java.net.SocketTimeoutException ->
                "La conexión con la IA tardó demasiado. Inténtalo de nuevo."
            msg.contains("json", ignoreCase = true) ->
                "No se pudo interpretar la respuesta de la IA. Inténtalo de nuevo."
            msg.isNotBlank() && !msg.contains("failed to", ignoreCase = true) && !msg.contains("error:", ignoreCase = true) ->
                msg
            else ->
                "No se pudo completar la petición con la IA. Revisa tu conexión e inténtalo de nuevo."
        }
    }
}
