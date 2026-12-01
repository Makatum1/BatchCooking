package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CulinaryOptions
import com.example.data.model.PlannedMeal
import com.example.data.model.ShoppingItem
import com.example.data.model.UserPreferences
import com.example.data.pdf.PdfExportType
import com.example.ui.components.PdfExportDialog
import com.example.ui.viewmodel.DataUiState

@Composable
fun ShoppingScreen(
    preferences: UserPreferences,
    shoppingState: DataUiState<List<ShoppingItem>>,
    meals: List<PlannedMeal> = emptyList(),
    onSelectSupermarket: (String) -> Unit,
    onToggleItem: (ShoppingItem) -> Unit,
    onAddItem: (name: String, quantity: String, category: String, price: Double, supermarket: String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearPurchased: () -> Unit,
    onMovePurchasedToPantry: () -> Unit,
) {
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var showPdfDialog by remember { mutableStateOf(false) }
    val currency = preferences.currencySymbol()
    val selectedSupermarkets = preferences.selectedSupermarketsList()
    val activeSupermarket = preferences.formattedSupermarkets()
    val items = (shoppingState as? DataUiState.Success)?.data ?: emptyList()
    val totalCount = items.size
    val purchasedCount = remember(items) { items.count { it.purchased } }
    val totalEstimated = remember(items) { items.sumOf { it.estimatedPrice } }
    val grouped = remember(items) { items.groupBy { it.category } }
    val progress = if (totalCount == 0) 0f else purchasedCount.toFloat() / totalCount

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.shopping_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Súper habitual: $activeSupermarket · Agrupada por pasillos",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (items.isNotEmpty() || meals.isNotEmpty()) {
                            IconButton(
                                onClick = { showPdfDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("shopping_export_pdf_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureAsPdf,
                                    contentDescription = "Exportar a PDF",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (items.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val text = buildString {
                                        appendLine("🛒 Lista de la compra Batch Cooking ($activeSupermarket)")
                                        items.groupBy { it.category }.forEach { (cat, list) ->
                                            appendLine("\n$cat:")
                                            list.forEach { item ->
                                                val mark = if (item.purchased) "✅" else "⬜"
                                                val qty = if (item.quantity.isNotBlank()) " (${item.quantity})" else ""
                                                appendLine("$mark ${item.name}$qty")
                                            }
                                        }
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Compartir lista"))
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Compartir lista de la compra",
                                )
                            }
                        }
                    }
                }
            }

            // Quick Supermarket Selector Strip (Multi-select)
            item {
                val supermarketChoices = (CulinaryOptions.supermarkets + selectedSupermarkets).distinct()
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(supermarketChoices) { market ->
                        val isSelected = selectedSupermarkets.any { it.equals(market, ignoreCase = true) }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val nextList = if (isSelected) {
                                    selectedSupermarkets.filterNot { it.equals(market, ignoreCase = true) }
                                } else {
                                    selectedSupermarkets + market
                                }
                                onSelectSupermarket(nextList.joinToString(", ").take(60))
                            },
                            label = { Text(market) },
                            modifier = Modifier.testTag("supermarket_chip_$market"),
                        )
                    }
                }
            }

            // Progress & Cost Card
            if (items.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                                    text = "$purchasedCount de $totalCount comprados",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "~${"%.2f".format(totalEstimated)}$currency",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (totalEstimated <= preferences.weeklyBudget) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = MaterialTheme.colorScheme.secondary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )

                            if (purchasedCount > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = onMovePurchasedToPantry,
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("move_to_pantry_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Kitchen,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "A Despensa",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onClearPurchased,
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                    ) {
                                        Text("Limpiar", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when (shoppingState) {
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
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = shoppingState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                is DataUiState.Success -> {
                    if (items.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ShoppingBasket,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.shopping_empty_title),
                                        style = MaterialTheme.typography.headlineSmall,
                                    )
                                    Text(
                                        text = stringResource(R.string.shopping_empty_body),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        grouped.forEach { (category, categoryItems) ->
                            item(key = "header_$category") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = category,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "${categoryItems.size} uds",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            items(categoryItems, key = { it.id.ifBlank { "${it.category}_${it.name}" } }) { item ->
                                ShoppingRowCard(
                                    item = item,
                                    currencySymbol = currency,
                                    onToggle = { onToggleItem(item) },
                                    onDelete = { onDeleteItem(item.id) },
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("add_shopping_item_fab"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.shopping_add_item),
            )
        }
    }

    if (showPdfDialog) {
        PdfExportDialog(
            initialType = PdfExportType.SHOPPING_LIST,
            preferences = preferences,
            meals = meals,
            shoppingItems = items,
            onDismiss = { showPdfDialog = false },
        )
    }

    if (showAddDialog) {
        AddShoppingItemDialog(
            currencySymbol = currency,
            defaultSupermarket = selectedSupermarkets.firstOrNull().orEmpty(),
            onDismiss = { showAddDialog = false },
            onAdd = { name, qty, cat, price, market ->
                onAddItem(name, qty, cat, price, market)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun ShoppingRowCard(
    item: ShoppingItem,
    currencySymbol: String,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.purchased) {
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (item.purchased) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (item.purchased) "Comprado" else "Pendiente",
                tint = if (item.purchased) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (item.purchased) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (item.purchased) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                val subtitle = listOfNotNull(
                    item.quantity.takeIf { it.isNotBlank() },
                    item.supermarket.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (item.estimatedPrice > 0.0) {
                Text(
                    text = "${"%.2f".format(item.estimatedPrice)}$currencySymbol",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Eliminar producto",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AddShoppingItemDialog(
    currencySymbol: String,
    defaultSupermarket: String,
    onDismiss: () -> Unit,
    onAdd: (String, String, String, Double, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CulinaryOptions.shoppingCategories.first()) }
    var selectedSupermarket by remember { mutableStateOf(defaultSupermarket) }
    val supermarketChoices = remember(defaultSupermarket) {
        (CulinaryOptions.supermarkets + defaultSupermarket).distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shopping_add_item)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Producto") },
                    placeholder = { Text("Ej. Pechuga de pollo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it },
                        label = { Text("Cantidad") },
                        placeholder = { Text("500g") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Precio ($currencySymbol)") },
                        placeholder = { Text("3.50") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text("Supermercado", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(supermarketChoices) { market ->
                        FilterChip(
                            selected = selectedSupermarket == market,
                            onClick = { selectedSupermarket = market },
                            label = { Text(market) },
                        )
                    }
                }
                Text("Categoría", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CulinaryOptions.shoppingCategories) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedPrice = priceText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    onAdd(name.trim(), quantity.trim(), selectedCategory, parsedPrice, selectedSupermarket)
                },
                enabled = name.isNotBlank(),
            ) {
                Text("Añadir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}
