package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CulinaryOptions
import com.example.data.model.PlannedMeal
import com.example.data.model.ShoppingItem
import com.example.data.model.UserPreferences
import com.example.data.pdf.PdfExportType
import com.example.ui.components.PdfExportDialog
import com.example.ui.viewmodel.AiTaskState
import com.example.ui.viewmodel.DataUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanScreen(
    preferences: UserPreferences,
    mealsState: DataUiState<List<PlannedMeal>>,
    shoppingItems: List<ShoppingItem>,
    selectedDayIndex: Int,
    aiState: AiTaskState,
    aiPlanSummary: String?,
    estimatedSavings: Double,
    remainingAiUses: Int = 3,
    maxDailyAiUses: Int = 3,
    onSelectDay: (Int) -> Unit,
    onGeneratePlan: (UserPreferences) -> Unit,
    onSwapMeal: (PlannedMeal) -> Unit,
    onToggleFavorite: (PlannedMeal) -> Unit,
    onOpenRecipe: (PlannedMeal) -> Unit,
    onOpenProfile: () -> Unit,
    onDismissAiError: () -> Unit,
) {
    var showNewPlanDialog by remember { mutableStateOf(false) }
    var showPdfDialog by remember { mutableStateOf(false) }

    val meals = (mealsState as? DataUiState.Success)?.data ?: emptyList()
    var showQuickAdjustments by remember(meals.isEmpty()) { mutableStateOf(meals.isEmpty()) }

    var quickDays by remember { mutableIntStateOf(preferences.daysCount) }
    var quickServings by remember { mutableIntStateOf(preferences.servings) }
    var quickBudget by remember { mutableDoubleStateOf(preferences.weeklyBudget) }
    var quickMealSlots by remember { mutableStateOf(preferences.mealSlots) }
    var quickSupermarkets by remember { mutableStateOf(preferences.selectedSupermarketsList()) }
    var quickDiets by remember { mutableStateOf(preferences.selectedDietsList()) }
    var customSupermarketInput by remember { mutableStateOf("") }

    LaunchedEffect(preferences) {
        quickDays = preferences.daysCount
        quickServings = preferences.servings
        quickBudget = preferences.weeklyBudget
        quickMealSlots = preferences.mealSlots
        quickSupermarkets = preferences.selectedSupermarketsList()
        quickDiets = preferences.selectedDietsList()
    }

    fun buildQuickPreferences(): UserPreferences = preferences.copy(
        daysCount = quickDays.coerceIn(1, 7),
        servings = quickServings.coerceIn(1, 12),
        weeklyBudget = quickBudget.coerceIn(0.0, 2000.0),
        mealSlots = quickMealSlots.ifEmpty { listOf("Comida", "Cena") },
        preferredSupermarket = quickSupermarkets.joinToString(", ").take(60),
        dietType = quickDiets.ifEmpty { listOf("Mediterránea") }.joinToString(", ").take(50),
    )

    val dayMeals = remember(meals, selectedDayIndex) {
        meals.filter { it.dayIndex == selectedDayIndex }
    }
    val mealCountsByDay = remember(meals) {
        meals.groupingBy { it.dayIndex }.eachCount()
    }
    val currency = preferences.currencySymbol()
    val supermarket = quickSupermarkets.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Sin preferencia"
    val estimatedPlanCost = remember(shoppingItems, meals) {
        if (shoppingItems.isNotEmpty()) {
            shoppingItems.sumOf { it.estimatedPrice }
        } else {
            meals.sumOf { it.estimatedCost }
        }
    }
    val isUnlimitedBudget = preferences.weeklyBudget <= 0.0
    val budgetRatio = if (isUnlimitedBudget) {
        0f
    } else {
        (estimatedPlanCost / preferences.weeklyBudget.coerceAtLeast(1.0))
            .toFloat()
            .coerceIn(0f, 1f)
    }
    val isOverBudget = !isUnlimitedBudget && estimatedPlanCost > preferences.weeklyBudget
    val quickBudgetLabel = if (quickBudget <= 0.0) "Ilimitado" else "${"%.0f".format(quickBudget)}$currency"
    val isGenerating = aiState is AiTaskState.GeneratingPlan
    val hasAiQuota = remainingAiUses > 0

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Compact Editorial Plan Banner
            item {
                Card(
                    shape = RoundedCornerShape(26.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 164.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_mediterranean_1796125953564),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.22f),
                                            Color.Black.copy(alpha = 0.78f),
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 164.dp)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f, fill = false),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Groups,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "${preferences.servings} pers · ${preferences.dietType}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.weight(1f, fill = true))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        onClick = { showPdfDialog = true },
                                        color = Color.White.copy(alpha = 0.24f),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.testTag("plan_export_pdf_chip"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PictureAsPdf,
                                                contentDescription = "Exportar a PDF",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "PDF",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { showQuickAdjustments = !showQuickAdjustments },
                                        color = Color.White.copy(alpha = 0.24f),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.testTag("plan_edit_preferences_chip"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "Ajustar dieta y presupuesto",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "Ajustar",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (meals.isNotEmpty()) "Tu Plan Activo" else "Tu Menú Semanal",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = Color.White,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Storefront,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "$supermarket · $quickDays días · $quickBudgetLabel",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.92f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Weekly Settings Card (Days, Supermarkets, Budget, Servings, Diet)
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showQuickAdjustments = !showQuickAdjustments },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ajustes rápidos de esta semana",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "$quickDays días · $quickServings pers. · $supermarket · IA hoy: $remainingAiUses/$maxDailyAiUses",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasAiQuota) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = if (showQuickAdjustments) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showQuickAdjustments) "Ocultar ajustes" else "Mostrar ajustes",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }

                        AnimatedVisibility(visible = showQuickAdjustments) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                // Days
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "¿Cuántos días quieres planificar?",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items((1..7).toList()) { dayCount ->
                                            FilterChip(
                                                selected = quickDays == dayCount,
                                                onClick = { quickDays = dayCount },
                                                label = { Text(if (dayCount == 1) "1 día" else "$dayCount días") },
                                                modifier = Modifier.testTag("plan_days_chip_$dayCount"),
                                            )
                                        }
                                    }
                                }

                                // Servings & Budget
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            IconButton(
                                                onClick = { if (quickServings > 1) quickServings-- },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(Icons.Rounded.Remove, contentDescription = "Menos personas", modifier = Modifier.size(18.dp))
                                            }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("$quickServings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                Text("pers.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            IconButton(
                                                onClick = { if (quickServings < 12) quickServings++ },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = "Más personas", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }

                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1.2f),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    quickBudget = when {
                                                        quickBudget <= 0.0 -> 0.0
                                                        quickBudget <= 5.0 -> 0.0
                                                        else -> quickBudget - 5.0
                                                    }
                                                },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(Icons.Rounded.Remove, contentDescription = "Menos presupuesto", modifier = Modifier.size(18.dp))
                                            }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = if (quickBudget <= 0.0) "Ilimitado" else "${"%.0f".format(quickBudget)}$currency",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                                Text(
                                                    text = if (quickBudget <= 0.0) "0$currency · coherente" else "presupuesto",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(
                                                onClick = { if (quickBudget <= 1995.0) quickBudget += 5.0 },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = "Más presupuesto", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }

                                // Meal slots
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Comidas del día",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        CulinaryOptions.allMealSlots.forEach { slot ->
                                            val selected = slot in quickMealSlots
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    if (selected && quickMealSlots.size > 1) {
                                                        quickMealSlots = quickMealSlots - slot
                                                    } else if (!selected) {
                                                        quickMealSlots = quickMealSlots + slot
                                                    }
                                                },
                                                label = { Text(slot) },
                                            )
                                        }
                                    }
                                }

                                // Multi-select Supermarkets (not predefined)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "¿Dónde quieres comprar esta semana? (elige uno o varios)",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    val allMarkets = (CulinaryOptions.supermarkets + quickSupermarkets).distinct()
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        allMarkets.forEach { market ->
                                            val isSelected = quickSupermarkets.any { it.equals(market, ignoreCase = true) }
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    quickSupermarkets = if (isSelected) {
                                                        quickSupermarkets.filterNot { it.equals(market, ignoreCase = true) }
                                                    } else {
                                                        quickSupermarkets + market
                                                    }
                                                },
                                                label = { Text(market) },
                                                modifier = Modifier.testTag("plan_supermarket_$market"),
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = customSupermarketInput,
                                            onValueChange = { customSupermarketInput = it },
                                            label = { Text("Otro supermercado") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = {
                                                val clean = customSupermarketInput.trim().take(30)
                                                if (clean.isNotBlank() && quickSupermarkets.none { it.equals(clean, ignoreCase = true) }) {
                                                    quickSupermarkets = quickSupermarkets + clean
                                                    customSupermarketInput = ""
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Añadir supermercado")
                                        }
                                    }
                                }

                                // Diet quick selector (up to 2 combined)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Tipo de dieta (elige 1 o 2)",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(CulinaryOptions.dietTypes) { diet ->
                                            val isSelected = quickDiets.any { it.equals(diet, ignoreCase = true) }
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    quickDiets = when {
                                                        isSelected && quickDiets.size > 1 ->
                                                            quickDiets.filterNot { it.equals(diet, ignoreCase = true) }
                                                        !isSelected && quickDiets.size < 2 ->
                                                            quickDiets + diet
                                                        !isSelected ->
                                                            quickDiets.drop(1) + diet
                                                        else -> quickDiets
                                                    }
                                                },
                                                label = { Text(diet) },
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenProfile,
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            text = "Más filtros",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            showQuickAdjustments = false
                                            onGeneratePlan(buildQuickPreferences())
                                        },
                                        enabled = !isGenerating && hasAiQuota,
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .heightIn(min = 48.dp)
                                            .testTag("plan_quick_generate_button"),
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (hasAiQuota) "Generar ($remainingAiUses/$maxDailyAiUses)" else "Sin usos hoy",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Generating Plan Progress Banner
            if (isGenerating) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.plan_generating_ai),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "Calculando recetas, precios en $supermarket y lista de la compra…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                            }
                        }
                    }
                }
            }

            // AI Error Banner
            if (aiState is AiTaskState.Error) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = aiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onDismissAiError) {
                                Text("Cerrar")
                            }
                        }
                    }
                }
            }

            // Budget & Pantry Savings Meter for Created Plan
            if (meals.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${stringResource(R.string.plan_budget_summary)} ($supermarket)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (isUnlimitedBudget) {
                                        "${"%.2f".format(estimatedPlanCost)}$currency · Ilimitado"
                                    } else {
                                        "${"%.2f".format(estimatedPlanCost)}$currency / ${"%.0f".format(preferences.weeklyBudget)}$currency"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOverBudget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                )
                            }
                            if (!isUnlimitedBudget) {
                                LinearProgressIndicator(
                                    progress = { budgetRatio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50)),
                                    color = if (isOverBudget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val perPerson = estimatedPlanCost / preferences.servings.coerceAtLeast(1)
                                Text(
                                    text = "${meals.size} platos · ~${"%.2f".format(perPerson)}$currency/persona",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (estimatedSavings > 0.0) {
                                    Text(
                                        text = "Ahorro despensa: ${"%.2f".format(estimatedSavings)}$currency",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // AI Chef Summary Tip
            item {
                AnimatedVisibility(visible = !aiPlanSummary.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = aiPlanSummary.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            // Content based on Firestore state
            when (mealsState) {
                is DataUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is DataUiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = mealsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                is DataUiState.Success -> {
                    if (meals.isEmpty()) {
                        item {
                            EmptyPlanCard(
                                preferences = buildQuickPreferences(),
                                isGenerating = isGenerating || !hasAiQuota,
                                onConfigureProfile = onOpenProfile,
                                onGeneratePlan = {
                                    showQuickAdjustments = false
                                    onGeneratePlan(buildQuickPreferences())
                                },
                            )
                        }
                    } else {
                        // Horizontal Day Selector
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                val activeDays = maxOf(
                                    preferences.daysCount,
                                    (meals.maxOfOrNull { it.dayIndex } ?: 0) + 1
                                ).coerceAtMost(7)
                                itemsIndexed(CulinaryOptions.dayShortNames.take(activeDays)) { index, shortName ->
                                    val selected = index == selectedDayIndex
                                    val count = mealCountsByDay[index] ?: 0
                                    Surface(
                                        onClick = { onSelectDay(index) },
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        border = if (selected) null else BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier.testTag("day_chip_$index"),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Text(
                                                text = shortName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                            Text(
                                                text = "$count platos",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Selected Day Header
                        item {
                            val dayTitle = CulinaryOptions.dayNames.getOrElse(selectedDayIndex) { "Lunes" }
                            val dayCalories = dayMeals.sumOf { it.calories }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = dayTitle,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = "$dayCalories kcal/pers",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                    }
                                }
                            }
                        }

                        // Meals for Selected Day
                        if (dayMeals.isEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "No hay comidas planificadas para este día.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp),
                                    )
                                }
                            }
                        } else {
                            items(
                                dayMeals,
                                key = { it.id.ifBlank { "${it.dayIndex}_${it.mealType}_${it.title}" } }
                            ) { meal ->
                                val isSwapping = aiState is AiTaskState.SwappingMeal && aiState.mealId == meal.id
                                MealCard(
                                    meal = meal,
                                    currencySymbol = currency,
                                    isSwapping = isSwapping,
                                    onOpen = { onOpenRecipe(meal) },
                                    onSwap = { onSwapMeal(meal) },
                                    onToggleFavorite = { onToggleFavorite(meal) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating Action Button: "Nuevo Plan"
        ExtendedFloatingActionButton(
            onClick = {
                if (!isGenerating && hasAiQuota) {
                    if (meals.isEmpty()) {
                        showQuickAdjustments = false
                        onGeneratePlan(buildQuickPreferences())
                    } else {
                        showNewPlanDialog = true
                    }
                } else if (!hasAiQuota) {
                    onGeneratePlan(buildQuickPreferences())
                }
            },
            containerColor = if (hasAiQuota) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (hasAiQuota) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("new_plan_fab"),
            icon = {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                    )
                }
            },
            text = {
                Text(
                    text = when {
                        isGenerating -> "Generando…"
                        !hasAiQuota -> "0/$maxDailyAiUses hoy (00:00)"
                        else -> "Nuevo Plan ($remainingAiUses/$maxDailyAiUses)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            },
        )
    }

    if (showPdfDialog) {
        PdfExportDialog(
            initialType = PdfExportType.BOTH,
            preferences = preferences,
            meals = meals,
            shoppingItems = shoppingItems,
            onDismiss = { showPdfDialog = false },
        )
    }

    if (showNewPlanDialog) {
        AlertDialog(
            onDismissRequest = { showNewPlanDialog = false },
            title = { Text("Generar Nuevo Plan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Se creará un nuevo menú semanal y se actualizará tu lista de la compra con tu configuración actual:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "• $quickDays días · $quickServings personas",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "• Presupuesto: $quickBudgetLabel · Súper: $supermarket",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "• Dieta: ${quickDiets.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showNewPlanDialog = false
                            showQuickAdjustments = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                    ) {
                        Text("Editar ajustes primero")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewPlanDialog = false
                        showQuickAdjustments = false
                        onGeneratePlan(buildQuickPreferences())
                    },
                    modifier = Modifier.testTag("confirm_new_plan_button"),
                ) {
                    Text("Generar ahora")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlanDialog = false }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun MealCard(
    meal: PlannedMeal,
    currencySymbol: String,
    isSwapping: Boolean,
    onOpen: () -> Unit,
    onSwap: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("meal_card_${meal.dayIndex}_${meal.mealType}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = meal.mealType.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onSwap,
                        enabled = !isSwapping,
                        modifier = Modifier.size(48.dp),
                    ) {
                        if (isSwapping) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.plan_swap_meal),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = if (meal.favorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Guardar receta favorita",
                            tint = if (meal.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = meal.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (meal.description.isNotBlank()) {
                Text(
                    text = meal.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Meta stats bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${meal.prepMinutes} min",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = "${meal.calories} kcal · ${meal.proteinGrams}g prot",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${"%.2f".format(meal.estimatedCost)}$currencySymbol",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            if (meal.tags.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(meal.tags.take(4)) { tag ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPlanCard(
    preferences: UserPreferences,
    isGenerating: Boolean,
    onConfigureProfile: () -> Unit,
    onGeneratePlan: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restaurant,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = stringResource(R.string.plan_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.plan_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Configuración actual:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    val emptyBudgetLabel = if (preferences.weeklyBudget <= 0.0) {
                        "Ilimitado"
                    } else {
                        "${"%.0f".format(preferences.weeklyBudget)}${preferences.currencySymbol()}/semana"
                    }
                    Text(
                        text = "• ${preferences.servings} personas · $emptyBudgetLabel · ${preferences.daysCount} días",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "• Dieta: ${preferences.dietType} · Súper: ${preferences.formattedSupermarkets()}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (preferences.allergies.isNotEmpty()) {
                        Text(
                            text = "• Alergias: ${preferences.allergies.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (preferences.dislikes.isNotEmpty()) {
                        Text(
                            text = "• Sin: ${preferences.dislikes.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onConfigureProfile,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text("Personalizar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onGeneratePlan,
                    enabled = !isGenerating,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text("Generar ahora", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
