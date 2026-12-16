package com.heksas.skonis.cloud

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.heksas.skonis.*
import com.heksas.skonis.R
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CityFeedScreen(onSelectTab: (HomeTab) -> Unit, onAddVisit: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { ExplorePreferences(context.applicationContext) }
    val api = remember {
        CloudConfiguration.parse(BuildConfig.SKONIS_SUPABASE_URL, BuildConfig.SKONIS_SUPABASE_KEY,
            BuildConfig.DEBUG)?.let(::CloudDiaryApi)
    }
    var demo by rememberSaveable { mutableStateOf(false) }
    val refreshState = rememberPullToRefreshState()
    var city by rememberSaveable { mutableStateOf(preferences.city) }
    var top by rememberSaveable { mutableStateOf(false) }
    var previousCity by rememberSaveable { mutableStateOf<String?>(null) }
    var chooseCity by rememberSaveable { mutableStateOf(false) }
    var cities by remember { mutableStateOf(emptyList<String>()) }
    var reviews by remember(city, top, demo) { mutableStateOf(emptyList<CityReview>()) }
    var restaurants by remember(city, top, demo) { mutableStateOf(emptyList<PublicRestaurant>()) }
    var offset by remember(city, top, demo) { mutableStateOf(0) }
    var more by remember(city, top, demo) { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    var consumedRefresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var limited by remember { mutableStateOf(false) }
    var requestGeneration by remember { mutableStateOf(0) }
    var locating by remember { mutableStateOf(false) }
    var locationRequest by remember {
        mutableStateOf(if (preferences.automatic && hasForegroundLocation(context)) 1 else 0)
    }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedName by rememberSaveable { mutableStateOf("") }
    var showRankingInfo by rememberSaveable { mutableStateOf(false) }
    fun selectCity(value: String, automatic: Boolean) {
        val selected = resolveCityChoice(value, cities)
        if (selected.isNotBlank()) { city = selected; preferences.select(selected, automatic) }
    }
    fun openRestaurant(id: String, name: String) { selectedId = id; selectedName = name }

    LaunchedEffect(locationRequest) {
        if (locationRequest == 0) return@LaunchedEffect
        locating = true
        try {
            val point = currentMapLocation(context)
            val located = point?.let { cityForCoordinates(context, it.latitude, it.longitude) }
            if (located != null && !demo) selectCity(located, automatic = true)
        } catch (error: CancellationException) { throw error }
        catch (_: Exception) { /* Leave the city unselected if location is unavailable. */ }
        finally { locating = false }
    }
    LaunchedEffect(city, top, offset, refresh, demo) {
        val generation = ++requestGeneration
        val forceRefresh = refresh != consumedRefresh
        consumedRefresh = refresh
        loading = true
        failed = false
        limited = false
        try {
            if (demo) {
                cities = listOf("Kaunas")
                restaurants = if (top) ExploreDemo.restaurants else emptyList()
                reviews = if (!top) ExploreDemo.reviews() else emptyList()
                more = false
                return@LaunchedEffect
            }
            val client = checkNotNull(api)
            if (offset == 0) cities = client.cities(forceRefresh)
            city?.let { selected ->
                if (top) {
                    val page = client.topRestaurants(selected, offset, forceRefresh)
                    restaurants = if (offset == 0) page else restaurants + page
                    more = page.size == 30
                } else {
                    val page = client.cityReviews(selected, offset, forceRefresh)
                    reviews = if (offset == 0) page else reviews + page
                    more = page.size == 30
                }
            }
        } catch (error: CancellationException) { throw error }
        catch (error: Exception) { if (generation == requestGeneration) { failed = true; limited = error is CloudHttpError && error.status == 429 } }
        finally { if (generation == requestGeneration) loading = false }
    }

    if (selectedId != null) {
        PublicRestaurantScreen(checkNotNull(selectedId), selectedName, api, onBack = { selectedId = null })
        return
    }
    Scaffold(
        topBar = { BistroTopBar(title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.explore_title))
                IconButton(onClick = { showRankingInfo = true }) { Icon(painterResource(R.drawable.ic_info), stringResource(R.string.explore_ranking_info)) }
            }
        }, actions = {
            IconButton(onClick = { offset = 0; refresh++ }, enabled = !loading) {
                Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.explore_refresh))
            }
            ProfileLanguageAction()
        }) },
        bottomBar = { HomeBottomBar(HomeTab.EXPLORE, onSelectTab, onAddVisit) }
    ) { padding ->
        PullToRefreshBox(isRefreshing = loading, onRefresh = { offset = 0; refresh++ }, modifier = Modifier.fillMaxSize().padding(padding), state = refreshState,
            indicator = { PullToRefreshDefaults.Indicator(modifier = Modifier.align(Alignment.TopCenter), isRefreshing = loading, state = refreshState) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BistroOutlinedButton(onClick = { chooseCity = true }, enabled = !locating && !demo, modifier = Modifier.weight(1f)) {
                            city?.let { LabeledValueText(R.string.explore_city, it) }
                                ?: Text(stringResource(R.string.explore_choose_city))
                        }
                    }
                    if (BuildConfig.DEBUG) BistroTextButton(onClick = {
                        if (!demo) { previousCity = city; city = "Kaunas"; top = true }
                        else city = previousCity
                        demo = !demo
                        offset = 0
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (demo) R.string.explore_demo_exit else R.string.explore_demo_open))
                    }
                    if (demo) Text(stringResource(R.string.explore_demo_notice), style = MaterialTheme.typography.bodySmall)
                    @Suppress("DEPRECATION")
                    TabRow(selectedTabIndex = if (top) 1 else 0) {
                        Tab(selected = !top, onClick = { top = false }, text = { Text(stringResource(R.string.explore_recent)) })
                        Tab(selected = top, onClick = { top = true }, text = { Text(stringResource(R.string.explore_top)) })
                    }

                }
            }
            if (failed) item {
                Text(stringResource(when { api == null -> R.string.account_unconfigured; limited -> R.string.api_rate_limited; else -> R.string.explore_load_failed }))
            }
            if (!loading && !failed && (if (top) restaurants.isEmpty() else reviews.isEmpty())) item {
                Text(stringResource(when {
                    city == null -> R.string.explore_choose_prompt
                    top -> R.string.explore_top_empty
                    else -> R.string.explore_empty
                }))
            }
            if (top) items(restaurants, key = { it.id }) { restaurant ->
                PublicRestaurantCard(restaurant) { openRestaurant(restaurant.id, restaurant.name) }
            } else items(reviews) { review ->
                PublicReviewCard(review, truncate = true,
                    onOpen = review.restaurantId?.let { id -> { openRestaurant(id, review.restaurant) } })
            }
            if (!loading && !failed && more) item {
                BistroOutlinedButton(onClick = { offset = if (top) restaurants.size else reviews.size }) {
                    Text(stringResource(R.string.explore_more))
                }
            }
        }
    }
    }
    if (chooseCity) CityChoiceDialog(city.orEmpty(), cities,
        onDismiss = { chooseCity = false }, onChoose = { selectCity(it, automatic = false); chooseCity = false })
    if (showRankingInfo) RankingExplanation(onDismiss = { showRankingInfo = false })
}

@Composable
private fun CityChoiceDialog(initial: String, available: List<String>, onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    var input by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.explore_choose_city)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(input, { if (it.length <= 120) input = it }, singleLine = true,
                    label = { Text(stringResource(R.string.explore_city)) }, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(available.filter { input.isBlank() || it.contains(input, ignoreCase = true) }) { candidate ->
                        BistroTextButton(onClick = { onChoose(candidate) }, modifier = Modifier.fillMaxWidth()) { Text(candidate) }
                    }
                }
            }
        },
        confirmButton = { BistroTextButton(onClick = { onChoose(input) }, enabled = input.isNotBlank()) { Text(stringResource(R.string.explore_choose_action)) } },
        dismissButton = { BistroTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
