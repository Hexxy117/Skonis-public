package com.heksas.skonis

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun restaurantStatusLabel(restaurant: RestaurantUi, visits: List<VisitUi>): String = stringResource(
    when {
        restaurant.isSaved && restaurant.visitCount(visits) > 0 -> R.string.map_status_both
        restaurant.isSaved -> R.string.map_status_saved
        restaurant.visitCount(visits) > 0 -> R.string.map_status_visited
        else -> R.string.map_status_new
    }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedRestaurantsScreen(
    restaurants: List<RestaurantUi>,
    visits: List<VisitUi>,
    onOpenRestaurant: (String) -> Unit,
    onShowMap: (String) -> Unit,
    onRemove: (RestaurantUi) -> Unit,
    onSelectTab: (HomeTab) -> Unit,
    onAddVisit: () -> Unit, customCategories: List<DishCategory> = emptyList()
) {
    var query by rememberSaveable { mutableStateOf("") }
    val saved = restaurants.filter { it.isSaved }.sortedBy { it.name.lowercase(Locale.ROOT) }
    val results = saved.filter {
        restaurantMatchesKeywords(it, visits, customCategories, query)
    }
    Scaffold(
        topBar = {
            BistroTopBar(title = { Text(stringResource(R.string.saved_title)) }, actions = { ProfileLanguageAction() })
        },
        bottomBar = { HomeBottomBar(HomeTab.SAVED, onSelectTab, onAddVisit) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text(stringResource(R.string.map_search_saved)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            if (saved.isEmpty()) {
                item {
                    Text(stringResource(R.string.map_saved_empty))
                    BistroTextButton(onClick = { onSelectTab(HomeTab.MAP) }) {
                        Text(stringResource(R.string.map_browse))
                    }
                }
            } else if (results.isEmpty()) {
                item { Text(stringResource(R.string.map_search_empty)) }
            }
            items(results, key = { it.id }) { restaurant ->
                SavedRestaurantCard(
                    restaurant = restaurant, visits = visits,
                    onOpen = { onOpenRestaurant(restaurant.id) },
                    onShowMap = { onShowMap(restaurant.id) },
                    onRemove = { onRemove(restaurant) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedRestaurantCard(
    restaurant: RestaurantUi, visits: List<VisitUi>,
    onOpen: () -> Unit, onShowMap: () -> Unit, onRemove: () -> Unit
) {
    BistroPanel(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BistroName(restaurant.name, Modifier.weight(1f))
                val average = personalAverage(visits.filter { it.restaurantId == restaurant.id && it.conflictOf == null }.map { it.rating })
                val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
                average?.let { Text(String.format(locale, "%.1f/10", it.value), Modifier.padding(top = 4.dp)) }
            }
            if (restaurant.address.isNotBlank()) Text(restaurant.address)
            Text(restaurantStatusLabel(restaurant, visits))
            Text(stringResource(R.string.map_visit_count, restaurant.visitCount(visits)))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BistroTextButton(onClick = onShowMap) { ContextualActionText(R.string.map_show_on_map, restaurant.name) }
                BistroTextButton(onClick = onRemove) { ContextualActionText(R.string.map_remove_saved, restaurant.name) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestaurantDetailsScreen(
    restaurant: RestaurantUi?, visits: List<VisitUi>,
    onBack: () -> Unit, onSetSaved: (RestaurantUi, Boolean) -> Unit,
    onRecordVisit: (RestaurantUi) -> Unit, onShowMap: (String) -> Unit,
    onVisitClick: (String) -> Unit,
    dishCatalog: List<CatalogDish> = emptyList(),
    customCategories: List<DishCategory> = emptyList(),
    onDishClick: (String, String) -> Unit = { _, _ -> },
    onUpdateAddress: (String, String) -> Unit = { _, _ -> }
) {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    var showAddressEditor by rememberSaveable(restaurant?.id) { mutableStateOf(false) }
    var showProviderInfo by rememberSaveable(restaurant?.id) { mutableStateOf(false) }
    var showDishes by rememberSaveable(restaurant?.id) { mutableStateOf(false) }
    var categoryFilter by rememberSaveable(restaurant?.id) { mutableStateOf<String?>(null) }
    var showCategoryFilter by rememberSaveable { mutableStateOf(false) }
    val summaries = restaurant?.let {
        DiarySnapshot(visits = visits, restaurants = listOf(it), dishCatalog = dishCatalog)
            .recordedDishReviews().filter { review -> review.restaurantId == it.id }
    }.orEmpty()
    val visibleDishes = summaries.filter { categoryFilter == null || it.observation.dish.categoryId == categoryFilter }
    val history = visits.filter { restaurant != null && it.restaurantId == restaurant.id }
        .sortedByDescending { it.dateMillis }
    Scaffold(topBar = {
        BistroTopBar(
            title = { Text(stringResource(R.string.map_restaurant_details)) },
            navigationIcon = { BistroTextButton(onClick = onBack) { Text(stringResource(R.string.back)) } },
            actions = { ProfileLanguageAction() }
        )
    }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (restaurant == null) {
                item { Text(stringResource(R.string.map_place_unavailable)) }
            } else {
                item {
                    BistroPanel(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BistroName(restaurant.name, Modifier.weight(1f))
                                if (restaurant.id.startsWith("google:")) IconButton(onClick = { showProviderInfo = true }) {
                                    Icon(painterResource(R.drawable.ic_info), stringResource(R.string.discovery_place_info),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(restaurantStatusLabel(restaurant, visits), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            HorizontalDivider()
                            Surface(onClick = { showAddressEditor = true }, modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Icon(painterResource(R.drawable.ic_map), null, Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.primary)
                                    Text(restaurant.address.ifBlank { stringResource(R.string.address_add) }, Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                    Icon(painterResource(if (restaurant.address.isBlank()) R.drawable.ic_add else R.drawable.ic_edit),
                                        stringResource(if (restaurant.address.isBlank()) R.string.address_add else R.string.address_edit),
                                        Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BistroButton(onClick = { onRecordVisit(restaurant) }) {
                            Text(stringResource(R.string.map_record_visit))
                        }
                        BistroOutlinedButton(onClick = { onSetSaved(restaurant, !restaurant.isSaved) }) {
                            Text(stringResource(
                                if (restaurant.isSaved) R.string.map_remove_saved else R.string.map_save_place
                            ))
                        }
                        BistroTextButton(onClick = { onShowMap(restaurant.id) }) {
                            Text(stringResource(R.string.map_show_on_map))
                        }
                    }
                }
                item { RestaurantRatingSummary(history) }
                item {
                    DiaryViewToggle(showDishes, onChange = { showDishes = it })
                }
                if (showDishes) {
                    item {
                        BistroTextButton(onClick = { showCategoryFilter = true }) {
                            Text(if (categoryFilter == null) stringResource(R.string.category_all)
                                else categoryLabel(categoryFilter, customCategories))
                        }
                        if (visibleDishes.isEmpty()) Text(stringResource(
                            if (summaries.isEmpty()) R.string.dish_restaurant_empty else R.string.dish_filter_empty
                        ))
                    }
                    items(visibleDishes, key = { it.key }) { review ->
                        DishReviewCard(review.observation, customCategories) {
                            onDishClick(review.observation.visit.id, review.observation.dish.id)
                        }
                    }
                } else {
                    if (history.isEmpty()) item { Text(stringResource(R.string.map_no_visits)) }
                    items(history, key = { it.id }) { visit ->
                        BistroPanel(onClick = { onVisitClick(visit.id) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(visit.dateMillis)))
                                Text(visit.rating?.let { stringResource(R.string.rating_value, it) }
                                    ?: stringResource(R.string.ui_unrated))
                                if (visit.note.isNotBlank()) Text(visit.note, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(stringResource(R.string.map_dish_count, visit.dishes.size))
                            }
                        }
                    }
                }
            }
        }
    }
    if (showProviderInfo && restaurant != null) {
        GoogleRestaurantInfoDialog(restaurant.id.removePrefix("google:"), onDismiss = { showProviderInfo = false })
    }
    if (showAddressEditor && restaurant != null) {
        RestaurantAddressDialog(restaurant, onUpdateAddress, onDismiss = { showAddressEditor = false })
    }
    if (showCategoryFilter) {
        CategoryPickerSheet(customCategories, categoryFilter,
            onSelect = { categoryFilter = it; showCategoryFilter = false },
            onDismiss = { showCategoryFilter = false },
            emptyChoiceLabel = stringResource(R.string.category_all), title = stringResource(R.string.category_filter))
    }

}

/** One readable two-state control shared by diary and restaurant details. */
@Composable
fun DiaryViewToggle(showDishes: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .selectableGroup().border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
        .clip(MaterialTheme.shapes.small)) {
        listOf(false, true).forEach { dishes ->
            val selected = showDishes == dishes
            Box(Modifier.weight(1f).heightIn(min = 48.dp)
                .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                .selectable(selected = selected, role = Role.Tab, onClick = { onChange(dishes) })
                .padding(horizontal = 8.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(if (dishes) R.string.dish_view_dishes else R.string.dish_view_visits),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
            }
        }
    }
}
