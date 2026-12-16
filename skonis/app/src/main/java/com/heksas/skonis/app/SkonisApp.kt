package com.heksas.skonis

import android.net.Uri
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.heksas.skonis.cloud.CloudDiaryScreen
import com.heksas.skonis.cloud.CloudDiaryViewModel
import com.heksas.skonis.cloud.CityFeedScreen
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.semantics.*
import com.heksas.skonis.cloud.AccountStatus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

@Composable
fun SkonisApp() {
    val model: VisitsViewModel = viewModel(factory = VisitsViewModel.Factory)
    val state by model.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val cloud: CloudDiaryViewModel = viewModel()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, cloud) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            cloud.setForeground(lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        cloud.setForeground(lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); cloud.setForeground(false) }
    }
    val account by cloud.state.collectAsStateWithLifecycle()
    val accountScope = account.accountId.takeIf { account.cloudMode }
    LaunchedEffect(accountScope) { model.selectAccount(accountScope) }

    val context = LocalContext.current
    val onboarding = remember { context.getSharedPreferences("onboarding", android.content.Context.MODE_PRIVATE) }
    var needsWelcome by rememberSaveable { mutableStateOf(!onboarding.getBoolean("mode_chosen", false) && !account.cloudMode) }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    LaunchedEffect(needsWelcome) {
        if (needsWelcome) return@LaunchedEffect
        if (!onboarding.getBoolean("location_requested", false)) {
            onboarding.edit().putBoolean("location_requested", true).apply()
            if (!hasForegroundLocation(context)) locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
        }
    }
    fun finishWelcome() {
        onboarding.edit().putBoolean("mode_chosen", true).apply()
        needsWelcome = false
    }
    var mapFocusId by rememberSaveable { mutableStateOf<String?>(null) }
    var mapFocusRequest by rememberSaveable { mutableStateOf(0L) }
    val snackbarHost = remember { SnackbarHostState() }
    var undoRemoval by remember { mutableStateOf<RestaurantUi?>(null) }
    var savedVisitId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(accountScope) { undoRemoval = null; savedVisitId = null }
    LaunchedEffect(undoRemoval, accountScope) {
        val removed = undoRemoval ?: return@LaunchedEffect
        val result = snackbarHost.showSnackbar(context.getString(R.string.saved_removed_notice, removed.name),
            actionLabel = context.getString(R.string.action_undo), withDismissAction = true,
            duration = androidx.compose.material3.SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) model.setSaved(removed, true)
        undoRemoval = null
    }
    fun requestSaved(restaurant: RestaurantUi, saved: Boolean) { model.setSaved(restaurant, saved) }
    fun addVisit() { nav.navigate("visit_editor") { launchSingleTop = true } }
    fun selectTab(tab: HomeTab) {
        if (!tab.available || (tab == HomeTab.EXPLORE && !account.cloudMode)) return
        nav.navigate(tab.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    fun openRestaurant(id: String) {
        nav.navigate("restaurant_details/${Uri.encode(id)}") { launchSingleTop = true }
    }
    fun showOnMap(id: String) {
        mapFocusId = id
        mapFocusRequest += 1L
        selectTab(HomeTab.MAP)
    }
    fun openVisit(id: String) {
        nav.navigate("visit_details/${Uri.encode(id)}") { launchSingleTop = true }
    }

    fun openDish(visitId: String, dishId: String) {
        nav.navigate("dish_review/${Uri.encode(visitId)}/${Uri.encode(dishId)}") { launchSingleTop = true }
    }
    fun editReview(visitId: String, dishId: String) {
        nav.navigate("visit_editor?visitId=${Uri.encode(visitId)}&dishId=${Uri.encode(dishId)}") { launchSingleTop = true }
    }

    LaunchedEffect(state.completedOperation, state.completedRestaurantId) {
        when (state.completedOperation) {
            VisitOperation.SAVED -> { savedVisitId = state.completedRestaurantId; nav.popBackStack() }
            VisitOperation.REVIEW_DELETED -> { savedVisitId = null; nav.popBackStack() }
            VisitOperation.UNSAVED -> {
                savedVisitId = null
                undoRemoval = state.restaurants.firstOrNull { it.id == state.completedRestaurantId }
            }
            VisitOperation.DELETED -> { savedVisitId = null; nav.popBackStack("diary", inclusive = false) }
            VisitOperation.OPEN_VISIT -> state.completedRestaurantId?.let { id ->
                nav.navigate("visit_editor?restaurantId=${Uri.encode(id)}") { launchSingleTop = true }
            }
            VisitOperation.PLACE_SELECTED -> state.completedRestaurantId?.let { id ->
                nav.previousBackStackEntry?.savedStateHandle?.set("pickedRestaurantId", id)
                nav.popBackStack()
            }
            null -> return@LaunchedEffect
        }
        model.consumeCompletion()
    }

    val currentEntry by nav.currentBackStackEntryAsState()
    LaunchedEffect(account.cloudMode, currentEntry?.destination?.route) {
        if (!account.cloudMode && currentEntry?.destination?.route == "explore") selectTab(HomeTab.DIARY)
    }
    if (currentEntry?.destination?.route != "cloud_diary" && (!state.ready || state.accountId != accountScope)) {
        SkonisLoadingScreen(state.loading || state.accountId != accountScope, model::retryLoading)
        return
    }

    Box(Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalExploreEnabled provides account.cloudMode,
        LocalOpenAccount provides { nav.navigate("cloud_diary") { launchSingleTop = true } }) {
    NavHost(navController = nav, startDestination = "diary") {
        composable("diary") {
            DiaryScreen(
                visits = state.visits,
                onAddVisit = ::addVisit, restaurants = state.restaurants,
                dishCatalog = state.dishCatalog, customCategories = state.customCategories,
                onDishClick = ::openDish,
                onVisitClick = ::openVisit,
                onSelectTab = ::selectTab,
                onOpenCloudDiary = { nav.navigate("cloud_diary") { launchSingleTop = true } }
            )
        }
        composable("cloud_diary") { CloudDiaryScreen(cloud, onBack = { nav.popBackStack() }) }
        composable("explore") { CityFeedScreen(onSelectTab = ::selectTab, onAddVisit = ::addVisit) }
        composable("map") {
            MapScreen(
                restaurants = state.restaurants, visits = state.visits,
                onSetSaved = ::requestSaved, onRecordVisit = model::startVisit,
                onOpenRestaurant = ::openRestaurant, onSelectTab = ::selectTab,
                onAddVisit = ::addVisit, customCategories = state.customCategories,
                focusRestaurantId = mapFocusId, focusRequestKey = mapFocusRequest,
                onFocusConsumed = { mapFocusId = null }
            )
        }
        composable("saved") {
            SavedRestaurantsScreen(
                restaurants = state.restaurants, visits = state.visits,
                onOpenRestaurant = ::openRestaurant, onShowMap = ::showOnMap,
                onRemove = { requestSaved(it, false) }, onSelectTab = ::selectTab,
                onAddVisit = ::addVisit, customCategories = state.customCategories
            )
        }
        composable("map_picker") {
            MapScreen(
                restaurants = state.restaurants, visits = state.visits,
                onSetSaved = ::requestSaved, onRecordVisit = model::startVisit,
                onOpenRestaurant = ::openRestaurant, onSelectTab = ::selectTab,
                onBack = { nav.popBackStack() }, pickerMode = true,
                onChooseRestaurant = model::selectRestaurant
            )
        }
        composable(
            "restaurant_details/{restaurantId}",
            arguments = listOf(navArgument("restaurantId") { type = NavType.StringType })
        ) { entry ->
            val restaurant = state.restaurants.firstOrNull { it.id == entry.arguments?.getString("restaurantId") }
            RestaurantDetailsScreen(
                restaurant = restaurant, visits = state.visits,
                onBack = { nav.popBackStack() }, onSetSaved = ::requestSaved,
                onRecordVisit = model::startVisit, onShowMap = ::showOnMap,
                onVisitClick = ::openVisit, dishCatalog = state.dishCatalog,
                customCategories = state.customCategories, onDishClick = ::openDish,
                onUpdateAddress = model::updateAddress
            )
        }
        composable("dish_review/{visitId}/{dishId}",
            arguments = listOf(navArgument("visitId") { type = NavType.StringType },
                navArgument("dishId") { type = NavType.StringType })
        ) { entry ->
            val found = DiarySnapshot(state.visits, state.restaurants, state.dishCatalog)
                .recordedDishReviews().firstOrNull {
                    it.observation.visit.id == entry.arguments?.getString("visitId") &&
                        it.observation.dish.id == entry.arguments?.getString("dishId")
                }
            DishReviewScreen(found, state.customCategories, onBack = { nav.popBackStack() },
                onVisitClick = ::openVisit, onEditReview = ::editReview, onDeleteReview = model::deleteDishReview)
        }
        composable(
            "visit_details/{visitId}",
            arguments = listOf(navArgument("visitId") { type = NavType.StringType })
        ) { entry ->
            val visit = state.visits.firstOrNull { it.id == entry.arguments?.getString("visitId") }
            VisitDetailsScreen(
                visit = visit, onBack = { nav.popBackStack() },
                onEdit = {
                    visit?.let { nav.navigate("visit_editor?visitId=${Uri.encode(it.id)}") { launchSingleTop = true } }
                },
                onDelete = { visit?.let { model.delete(it.id) } },
                onOpenRestaurant = ::openRestaurant,
                customCategories = state.customCategories, onOpenDish = ::openDish,
                restaurantAddress = state.restaurants.firstOrNull { it.id == visit?.restaurantId }?.address.orEmpty(),
                onEditReview = ::editReview
            )
        }
        composable(
            "visit_editor?visitId={visitId}&restaurantId={restaurantId}&dishId={dishId}",
            arguments = listOf(
                navArgument("visitId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("restaurantId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("dishId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { entry ->
            val id = entry.arguments?.getString("visitId")
            val visit = state.visits.firstOrNull { it.id == id }
            val initialRestaurant = state.restaurants.firstOrNull {
                it.id == entry.arguments?.getString("restaurantId")
            }
            val pickedId by entry.savedStateHandle.getStateFlow<String?>("pickedRestaurantId", null)
                .collectAsStateWithLifecycle()
            if (id == null || visit != null) {
                VisitEditorScreen(
                    initialVisit = visit, initialRestaurant = initialRestaurant,
                    initialDishId = entry.arguments?.getString("dishId"),
                    pickedRestaurant = state.restaurants.firstOrNull { it.id == pickedId },
                    onPickConsumed = { entry.savedStateHandle.set<String?>("pickedRestaurantId", null) },
                    onChooseRestaurant = { nav.navigate("map_picker") { launchSingleTop = true } },
                    onBack = { nav.popBackStack() }, onSave = model::save,
                    canPublish = account.cloudMode && account.configured && visit?.conflictOf == null,
                    restaurants = state.restaurants,
                    dishCatalog = state.dishCatalog, customCategories = state.customCategories
                )
            } else {
                VisitDetailsScreen(visit = null, onBack = { nav.popBackStack() }, onEdit = {}, onDelete = {})
            }
        }
    }
    }
    val homeRoute = currentEntry?.destination?.route in listOf("diary", "map", "saved", "explore")
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
        .padding(horizontal = 12.dp).padding(bottom = if (homeRoute) 104.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        savedVisitId?.let { id ->
            val currentVisit = state.visits.firstOrNull { it.id == id }
            val acknowledged = account.syncedDiary?.visits?.firstOrNull { it.id == id }
            val status = when {
                !account.cloudMode -> R.string.visit_saved_device
                currentVisit != null && currentVisit == acknowledged && account.status != AccountStatus.PHOTOS_PENDING -> R.string.visit_saved_synced
                else -> R.string.visit_saved_waiting
            }
            Snackbar(action = { BistroTextButton(onClick = { savedVisitId = null }, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = androidx.compose.material3.MaterialTheme.colorScheme.inversePrimary)) { Text(stringResource(R.string.storage_ok)) } }) {
                Text(stringResource(status), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        SnackbarHost(snackbarHost)
    }
    }
    if (needsWelcome) AlertDialog(onDismissRequest = {},
        title = { Text(stringResource(R.string.welcome_title)) },
        text = { Text(stringResource(R.string.welcome_message)) },
        confirmButton = { BistroButton(onClick = { finishWelcome(); nav.navigate("cloud_diary") }) { Text(stringResource(R.string.account_sign_in)) } },
        dismissButton = { BistroTextButton(onClick = { cloud.setMode(false); finishWelcome() }) { Text(stringResource(R.string.account_use_offline)) } })
    if (state.saving) {
        AlertDialog(
            onDismissRequest = {}, title = { Text(stringResource(R.string.storage_saving)) },
            text = { CircularProgressIndicator() }, confirmButton = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        )
    }
    state.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = model::clearError,
            title = { Text(stringResource(R.string.storage_error_title)) },
            text = { Text(stringResource(message)) },
            confirmButton = {
                BistroTextButton(onClick = model::clearError) { Text(stringResource(R.string.storage_ok)) }
            }
        )
    }
}
