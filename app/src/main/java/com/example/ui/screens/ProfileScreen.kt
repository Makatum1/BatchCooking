package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CulinaryOptions
import com.example.data.model.PlannedMeal
import com.example.data.model.SavedRecipe
import com.example.data.model.UserPreferences
import com.example.ui.viewmodel.AiTaskState
import com.example.ui.viewmodel.DataUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    preferences: UserPreferences,
    userEmail: String?,
    isGuest: Boolean = false,
    favoritesState: DataUiState<List<SavedRecipe>>,
    aiState: AiTaskState,
    onSavePreferences: (UserPreferences) -> Unit,
    onSaveAndGeneratePlan: (UserPreferences) -> Unit,
    onOpenFavoriteRecipe: (PlannedMeal) -> Unit,
    onDeleteFavorite: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    var weeklyBudget by remember { mutableDoubleStateOf(preferences.weeklyBudget) }
    var currency by remember { mutableStateOf("EUR") }
    var servings by remember { mutableIntStateOf(preferences.servings) }
    var daysCount by remember { mutableIntStateOf(preferences.daysCount) }
    var selectedDiets by remember { mutableStateOf(preferences.selectedDietsList()) }
    var goal by remember { mutableStateOf(preferences.goal) }
    var maxPrepMinutes by remember { mutableIntStateOf(preferences.maxPrepMinutes) }
    var skillLevel by remember { mutableStateOf(preferences.skillLevel) }
    var batchCooking by remember { mutableStateOf(preferences.batchCooking) }
    var mealSlots by remember { mutableStateOf(preferences.mealSlots) }
    var allergies by remember { mutableStateOf(preferences.allergies) }
    var dislikes by remember { mutableStateOf(preferences.dislikes) }
    var appliances by remember { mutableStateOf(preferences.appliances) }
    var selectedSupermarkets by remember { mutableStateOf(preferences.selectedSupermarketsList()) }

    var customAllergyInput by remember { mutableStateOf("") }
    var customDislikeInput by remember { mutableStateOf("") }
    var customSupermarketInput by remember { mutableStateOf("") }

    LaunchedEffect(preferences) {
        weeklyBudget = preferences.weeklyBudget
        currency = "EUR"
        servings = preferences.servings
        daysCount = preferences.daysCount
        selectedDiets = preferences.selectedDietsList()
        goal = preferences.goal
        maxPrepMinutes = preferences.maxPrepMinutes
        skillLevel = preferences.skillLevel
        batchCooking = preferences.batchCooking
        mealSlots = preferences.mealSlots
        allergies = preferences.allergies
        dislikes = preferences.dislikes
        appliances = preferences.appliances
        selectedSupermarkets = preferences.selectedSupermarketsList()
    }

    fun buildUpdatedPrefs(): UserPreferences = preferences.copy(
        weeklyBudget = weeklyBudget,
        currency = currency,
        servings = servings,
        daysCount = daysCount,
        dietType = selectedDiets.ifEmpty { listOf("Mediterránea") }.joinToString(", ").take(50),
        goal = goal,
        maxPrepMinutes = maxPrepMinutes,
        skillLevel = skillLevel,
        batchCooking = batchCooking,
        mealSlots = mealSlots.ifEmpty { listOf("Comida", "Cena") },
        allergies = allergies,
        dislikes = dislikes,
        appliances = appliances,
        preferredSupermarket = selectedSupermarkets.joinToString(", ").take(60),
    )

    val currencySymbol = "€"
    val favorites = (favoritesState as? DataUiState.Success)?.data ?: emptyList()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.profile_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Define tu presupuesto, personas, dieta, alergias y gustos para que la IA acierte siempre.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 1. Budget & Household Size
        item {
            SectionCard(title = "Presupuesto y comensales") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Presupuesto semanal",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (weeklyBudget <= 0.0) "Ilimitado (0$currencySymbol)" else "${weeklyBudget.roundToInt()}$currencySymbol",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Slider(
                    value = weeklyBudget.toFloat().coerceIn(0f, 300f),
                    onValueChange = { weeklyBudget = (it / 5f).roundToInt() * 5.0 },
                    valueRange = 0f..300f,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = true,
                        onClick = { currency = "EUR" },
                        label = { Text("Euro (€)") },
                        modifier = Modifier.testTag("currency_eur_chip"),
                    )
                }

                // Household size stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    ) {
                        Text(
                            text = "Número de personas",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Escalaremos todas las recetas y la compra",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (servings > 1) servings -= 1 },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Menos personas")
                        }
                        Text(
                            text = "$servings",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        IconButton(
                            onClick = { if (servings < 12) servings += 1 },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Más personas")
                        }
                    }
                }

                // Days & Meal Slots
                Text(text = "Días a planificar", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(3, 5, 7).forEach { days ->
                        FilterChip(
                            selected = daysCount == days,
                            onClick = { daysCount = days },
                            label = { Text("$days días") },
                        )
                    }
                }

                Text(text = "Comidas al día", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CulinaryOptions.allMealSlots.forEach { slot ->
                        val selected = slot in mealSlots
                        FilterChip(
                            selected = selected,
                            onClick = {
                                mealSlots = if (selected && mealSlots.size > 1) {
                                    mealSlots - slot
                                } else if (!selected) {
                                    mealSlots + slot
                                } else {
                                    mealSlots
                                }
                            },
                            label = { Text(slot) },
                        )
                    }
                }
            }
        }

        // 1b. Preferred Supermarkets (Multi-select)
        item {
            SectionCard(title = "Supermercados habituales") {
                Text(
                    text = "Elige uno o varios supermercados para adaptar los precios y formatos de tu compra (no hay ninguno predefinido).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val allSupermarkets = (CulinaryOptions.supermarkets + selectedSupermarkets)
                        .filter { it.isNotBlank() }
                        .distinct()
                    allSupermarkets.forEach { market ->
                        val isSelected = selectedSupermarkets.any { it.equals(market, ignoreCase = true) }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedSupermarkets = if (isSelected) {
                                    selectedSupermarkets.filterNot { it.equals(market, ignoreCase = true) }
                                } else {
                                    selectedSupermarkets + market
                                }
                            },
                            label = { Text(market) },
                            modifier = Modifier.testTag("profile_supermarket_$market"),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = customSupermarketInput,
                        onValueChange = { customSupermarketInput = it },
                        label = { Text("Otro supermercado") },
                        placeholder = { Text("Ej. Ahorramas, Gadis, Bonpreu") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val clean = customSupermarketInput.trim().take(30)
                            if (clean.isNotBlank() && selectedSupermarkets.none { it.equals(clean, ignoreCase = true) }) {
                                selectedSupermarkets = selectedSupermarkets + clean
                                customSupermarketInput = ""
                            }
                        },
                        modifier = Modifier.height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Añadir otro supermercado")
                    }
                }
            }
        }

        // 2. Diet Type (up to 2) & Goal
        item {
            SectionCard(title = "Tipo de dieta y objetivo") {
                Text(
                    text = "Puedes combinar hasta 2 tipos de dieta (ej. Mediterránea + Alta en proteína).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CulinaryOptions.dietTypes.forEach { option ->
                        val isSelected = selectedDiets.any { it.equals(option, ignoreCase = true) }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedDiets = when {
                                    isSelected && selectedDiets.size > 1 ->
                                        selectedDiets.filterNot { it.equals(option, ignoreCase = true) }
                                    !isSelected && selectedDiets.size < 2 ->
                                        selectedDiets + option
                                    !isSelected ->
                                        selectedDiets.drop(1) + option
                                    else -> selectedDiets
                                }
                            },
                            label = { Text(option) },
                        )
                    }
                }

                Text(
                    text = "Objetivo principal",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CulinaryOptions.goals.forEach { g ->
                        FilterChip(
                            selected = goal == g,
                            onClick = { goal = g },
                            label = { Text(g) },
                        )
                    }
                }
            }
        }

        // 3. Allergies & Intolerances
        item {
            SectionCard(title = "Alergias e intolerancias") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val allShown = (CulinaryOptions.commonAllergies + allergies).distinct()
                    allShown.forEach { item ->
                        val selected = item in allergies
                        FilterChip(
                            selected = selected,
                            onClick = {
                                allergies = if (selected) allergies - item else allergies + item
                            },
                            label = { Text(item) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = customAllergyInput,
                        onValueChange = { customAllergyInput = it },
                        label = { Text("Añadir otra alergia") },
                        placeholder = { Text("Ej. Kiwi, Mostaza") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val clean = customAllergyInput.trim()
                            if (clean.isNotBlank() && clean !in allergies && allergies.size < 20) {
                                allergies = allergies + clean
                                customAllergyInput = ""
                            }
                        },
                        modifier = Modifier.height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Añadir alergia")
                    }
                }
            }
        }

        // 4. Dislikes
        item {
            SectionCard(title = "Cosas que no te gustan") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val allDislikes = (CulinaryOptions.commonDislikes + dislikes).distinct()
                    allDislikes.forEach { item ->
                        val selected = item in dislikes
                        InputChip(
                            selected = selected,
                            onClick = {
                                dislikes = if (selected) dislikes - item else dislikes + item
                            },
                            label = { Text(item) },
                            trailingIcon = if (selected) {
                                { Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = customDislikeInput,
                        onValueChange = { customDislikeInput = it },
                        label = { Text("No me gusta…") },
                        placeholder = { Text("Ej. Remolacha, Queso azul") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val clean = customDislikeInput.trim()
                            if (clean.isNotBlank() && clean !in dislikes && dislikes.size < 30) {
                                dislikes = dislikes + clean
                                customDislikeInput = ""
                            }
                        },
                        modifier = Modifier.height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Añadir ingrediente que no gusta")
                    }
                }
            }
        }

        // 5. Kitchen Setup, Prep Time & Batch Cooking
        item {
            SectionCard(title = "Tu cocina y tiempo") {
                Text(text = "Tiempo máximo habitual", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(15, 30, 45, 60).forEach { mins ->
                        FilterChip(
                            selected = maxPrepMinutes == mins,
                            onClick = { maxPrepMinutes = mins },
                            label = { Text("$mins min") },
                        )
                    }
                }

                Text(text = "Nivel de cocina", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CulinaryOptions.skillLevels.forEach { level ->
                        FilterChip(
                            selected = skillLevel == level,
                            onClick = { skillLevel = level },
                            label = { Text(level) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Modo Batch Cooking",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Reutiliza bases e ingredientes entre varios días para ahorrar tiempo y dinero",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = batchCooking,
                        onCheckedChange = { batchCooking = it },
                    )
                }

                Text(text = "Electrodomésticos disponibles", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CulinaryOptions.appliances.forEach { app ->
                        val selected = app in appliances
                        FilterChip(
                            selected = selected,
                            onClick = {
                                appliances = if (selected) appliances - app else appliances + app
                            },
                            label = { Text(app) },
                        )
                    }
                }
            }
        }

        // Save Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onSaveAndGeneratePlan(buildUpdatedPrefs()) },
                    enabled = aiState !is AiTaskState.GeneratingPlan,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("save_and_generate_button"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Guardar y generar menú con IA", style = MaterialTheme.typography.titleSmall)
                }
                OutlinedButton(
                    onClick = { onSavePreferences(buildUpdatedPrefs()) },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("save_preferences_button"),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_save))
                }
            }
        }

        // Saved Favorites Section
        if (favorites.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.profile_favorites_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            items(favorites, key = { it.id.ifBlank { it.title } }) { fav ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onOpenFavoriteRecipe(
                                PlannedMeal(
                                    id = "",
                                    dayName = "Favorita",
                                    mealType = fav.mealType,
                                    title = fav.title,
                                    description = fav.description,
                                    prepMinutes = fav.prepMinutes,
                                    servings = fav.servings,
                                    estimatedCost = fav.estimatedCost,
                                    calories = fav.calories,
                                    proteinGrams = fav.proteinGrams,
                                    carbsGrams = fav.carbsGrams,
                                    fatGrams = fav.fatGrams,
                                    tags = fav.tags,
                                    ingredients = fav.ingredients,
                                    steps = fav.steps,
                                    chefTip = fav.chefTip,
                                    favorite = true,
                                )
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fav.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${fav.mealType} · ${fav.prepMinutes} min · ${fav.calories} kcal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onDeleteFavorite(fav.id) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Eliminar receta favorita",
                            )
                        }
                    }
                }
            }
        }

        // Account & Sign Out
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isGuest) "Modo Invitado" else preferences.displayName.ifBlank { "Cuenta conectada" },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (isGuest) {
                            Text(
                                text = "Guardado local en este dispositivo · IA gratuita",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isGuest) "Salir" else stringResource(R.string.profile_sign_out))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}
