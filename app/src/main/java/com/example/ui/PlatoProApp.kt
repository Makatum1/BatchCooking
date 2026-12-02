package com.example.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.ai.DailyAiQuotaManager
import com.example.data.ai.PlatoAiRepository
import com.example.data.auth.signOut
import com.example.data.model.PlannedMeal
import com.example.data.model.UserPreferences
import com.example.data.repository.PlatoFirestoreRepository
import com.example.data.repository.PlatoLocalRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CookingModeScreen
import com.example.ui.screens.PantryScreen
import com.example.ui.screens.PlanScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RecipeDetailScreen
import com.example.ui.screens.ShoppingScreen
import com.example.ui.viewmodel.DataUiState
import com.example.ui.viewmodel.PlatoViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class PlatoTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    PLAN("plan", R.string.nav_plan, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    SHOPPING("shopping", R.string.nav_shopping, Icons.Rounded.ShoppingCart, Icons.Outlined.ShoppingCart),
    PANTRY("pantry", R.string.nav_pantry, Icons.Rounded.Kitchen, Icons.Outlined.Kitchen),
    PROFILE("profile", R.string.nav_profile, Icons.Rounded.Tune, Icons.Outlined.Tune),
}

private const val SESSION_PREFS = "platopro_session"
private const val KEY_IS_GUEST = "is_guest"
private const val KEY_DISCLAIMER_ACCEPTED = "disclaimer_accepted"
private const val GUEST_USER_ID = "guest_local"

@Composable
fun PlatoProRoot() {
    val context = LocalContext.current
    val sessionPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)
    }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isGuestMode by remember { mutableStateOf(sessionPrefs.getBoolean(KEY_IS_GUEST, false)) }
    var disclaimerAccepted by remember {
        mutableStateOf(sessionPrefs.getBoolean(KEY_DISCLAIMER_ACCEPTED, false))
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    when {
        user != null -> {
            key(user.uid) {
                AuthenticatedPlatoApp(
                    currentUserId = user.uid,
                    userDisplayName = user.displayName.orEmpty(),
                    userEmail = user.email,
                    isGuest = false,
                    onSignedOut = { currentUser = null },
                )
            }
        }

        isGuestMode -> {
            key(GUEST_USER_ID) {
                AuthenticatedPlatoApp(
                    currentUserId = GUEST_USER_ID,
                    userDisplayName = "Invitado",
                    userEmail = null,
                    isGuest = true,
                    onSignedOut = {
                        sessionPrefs.edit().putBoolean(KEY_IS_GUEST, false).apply()
                        isGuestMode = false
                    },
                )
            }
        }

        else -> {
            AuthScreen(
                onAuthSuccess = {
                    sessionPrefs.edit().putBoolean(KEY_IS_GUEST, false).apply()
                    isGuestMode = false
                    currentUser = Firebase.auth.currentUser
                },
                onGuestSignIn = {
                    sessionPrefs.edit().putBoolean(KEY_IS_GUEST, true).apply()
                    isGuestMode = true
                },
            )
        }
    }

    if (!disclaimerAccepted) {
        BackHandler(enabled = true) { }
        AlertDialog(
            onDismissRequest = { },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
            title = { Text("Aviso importante") },
            text = {
                Text(
                    text = "Esta aplicación ofrece sugerencias generadas por IA con fines informativos. No sustituye el consejo médico o nutricional profesional. Consulta a un especialista antes de iniciar cualquier cambio en tu alimentación, especialmente si tienes condiciones de salud preexistentes.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        sessionPrefs.edit().putBoolean(KEY_DISCLAIMER_ACCEPTED, true).apply()
                        disclaimerAccepted = true
                    },
                    modifier = Modifier.testTag("accept_disclaimer_button"),
                ) {
                    Text("Aceptar")
                }
            },
        )
    }
}

@Composable
private fun AuthenticatedPlatoApp(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?,
    isGuest: Boolean,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: PlatoViewModel = viewModel(
        key = "${currentUserId}_$isGuest",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val repository = if (isGuest) {
                    PlatoLocalRepository(app)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    PlatoFirestoreRepository(db)
                }
                PlatoViewModel(
                    repository = repository,
                    aiRepository = PlatoAiRepository(),
                    quotaManager = DailyAiQuotaManager(app),
                    currentUserId = currentUserId,
                    defaultDisplayName = userDisplayName,
                )
            }
        }
    )

    val preferencesState by viewModel.preferencesState.collectAsStateWithLifecycle()
    val mealsState by viewModel.mealsState.collectAsStateWithLifecycle()
    val shoppingState by viewModel.shoppingState.collectAsStateWithLifecycle()
    val pantryState by viewModel.pantryState.collectAsStateWithLifecycle()
    val favoritesState by viewModel.favoritesState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val remainingAiUses by viewModel.remainingAiUses.collectAsStateWithLifecycle()
    val selectedDayIndex by viewModel.selectedDayIndex.collectAsStateWithLifecycle()
    val aiPlanSummary by viewModel.aiPlanSummary.collectAsStateWithLifecycle()
    val estimatedSavings by viewModel.estimatedSavings.collectAsStateWithLifecycle()
    val pantrySuggestedRecipe by viewModel.pantrySuggestedRecipe.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(PlatoTab.PLAN) }
    var activeRecipe by remember { mutableStateOf<PlannedMeal?>(null) }
    var cookingRecipe by remember { mutableStateOf<PlannedMeal?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    LaunchedEffect(pantrySuggestedRecipe) {
        val suggested = pantrySuggestedRecipe ?: return@LaunchedEffect
        activeRecipe = suggested
        viewModel.dismissPantrySuggestedRecipe()
    }

    val preferences = (preferencesState as? DataUiState.Success)?.data
        ?: UserPreferences(userId = currentUserId, displayName = userDisplayName)
    val mealsList = (mealsState as? DataUiState.Success)?.data ?: emptyList()
    val shoppingList = (shoppingState as? DataUiState.Success)?.data ?: emptyList()
    val pantryList = (pantryState as? DataUiState.Success)?.data ?: emptyList()
    val favoritesList = (favoritesState as? DataUiState.Success)?.data ?: emptyList()
    val pendingShoppingCount = shoppingList.count { !it.purchased }

    // Keep open recipe synchronized with live favorite changes
    val liveActiveRecipe = activeRecipe?.let { selected ->
        if (selected.id.isNotBlank()) {
            mealsList.firstOrNull { it.id == selected.id } ?: selected
        } else {
            selected
        }
    }

    when {
        cookingRecipe != null -> {
            CookingModeScreen(
                meal = cookingRecipe!!,
                onBack = { cookingRecipe = null },
            )
        }

        liveActiveRecipe != null -> {
            RecipeDetailScreen(
                meal = liveActiveRecipe,
                currencySymbol = preferences.currencySymbol(),
                pantryItems = pantryList,
                onBack = { activeRecipe = null },
                onToggleFavorite = { viewModel.toggleFavorite(liveActiveRecipe) },
                onStartCookingMode = { cookingRecipe = liveActiveRecipe },
            )
        }

        else -> {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useNavigationRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                PlatoTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                        icon = {
                                            TabIcon(
                                                tab = tab,
                                                selected = selected,
                                                pendingShoppingCount = pendingShoppingCount,
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useNavigationRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                PlatoTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        modifier = Modifier.testTag("nav_rail_${tab.route}"),
                                        icon = {
                                            TabIcon(
                                                tab = tab,
                                                selected = selected,
                                                pendingShoppingCount = pendingShoppingCount,
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 720.dp),
                            ) {
                                when (currentTab) {
                                    PlatoTab.PLAN -> PlanScreen(
                                        preferences = preferences,
                                        mealsState = mealsState,
                                        shoppingItems = shoppingList,
                                        selectedDayIndex = selectedDayIndex,
                                        aiState = aiState,
                                        aiPlanSummary = aiPlanSummary,
                                        estimatedSavings = estimatedSavings,
                                        remainingAiUses = remainingAiUses,
                                        maxDailyAiUses = DailyAiQuotaManager.MAX_DAILY_USES,
                                        onSelectDay = viewModel::selectDay,
                                        onGeneratePlan = { updatedPrefs ->
                                            viewModel.generateWeeklyPlanWithAi(overridePreferences = updatedPrefs)
                                        },
                                        onSwapMeal = viewModel::swapMealWithAi,
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onOpenRecipe = { activeRecipe = it },
                                        onOpenProfile = { currentTab = PlatoTab.PROFILE },
                                        onDismissAiError = viewModel::clearAiError,
                                    )

                                    PlatoTab.SHOPPING -> ShoppingScreen(
                                        preferences = preferences,
                                        shoppingState = shoppingState,
                                        meals = mealsList,
                                        onSelectSupermarket = viewModel::updatePreferredSupermarket,
                                        onToggleItem = viewModel::toggleShoppingItem,
                                        onAddItem = viewModel::addShoppingItem,
                                        onDeleteItem = viewModel::deleteShoppingItem,
                                        onClearPurchased = viewModel::clearPurchasedShoppingItems,
                                        onMovePurchasedToPantry = viewModel::movePurchasedToPantry,
                                    )

                                    PlatoTab.PANTRY -> PantryScreen(
                                        preferences = preferences,
                                        pantryState = pantryState,
                                        mealsCount = mealsList.size,
                                        favoritesCount = favoritesList.size,
                                        estimatedPlanCost = shoppingList.sumOf { it.estimatedPrice }
                                            .takeIf { it > 0.0 } ?: mealsList.sumOf { it.estimatedCost },
                                        aiState = aiState,
                                        remainingAiUses = remainingAiUses,
                                        maxDailyAiUses = DailyAiQuotaManager.MAX_DAILY_USES,
                                        onAddPantryItem = viewModel::addPantryItem,
                                        onDeletePantryItem = viewModel::deletePantryItem,
                                        onGeneratePantryRecipe = viewModel::generateRecipeFromPantry,
                                    )

                                    PlatoTab.PROFILE -> ProfileScreen(
                                        preferences = preferences,
                                        userEmail = userEmail,
                                        isGuest = isGuest,
                                        favoritesState = favoritesState,
                                        aiState = aiState,
                                        onSavePreferences = { updated -> viewModel.savePreferences(updated) },
                                        onSaveAndGeneratePlan = { updated ->
                                            currentTab = PlatoTab.PLAN
                                            viewModel.generateWeeklyPlanWithAi(overridePreferences = updated)
                                        },
                                        onOpenFavoriteRecipe = { activeRecipe = it },
                                        onDeleteFavorite = viewModel::deleteFavorite,
                                        onSignOut = {
                                            if (isGuest) {
                                                onSignedOut()
                                            } else {
                                                signOut(
                                                    credentialManager = credentialManager,
                                                    scope = scope,
                                                    onSignOutComplete = onSignedOut,
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(
    tab: PlatoTab,
    selected: Boolean,
    pendingShoppingCount: Int,
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == PlatoTab.SHOPPING && pendingShoppingCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (pendingShoppingCount > 99) "99+" else "$pendingShoppingCount")
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
    }
}
