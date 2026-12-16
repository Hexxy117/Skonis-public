package com.heksas.skonis

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiaryScreen(
    onAddVisit: () -> Unit, visits: List<VisitUi>, restaurants: List<RestaurantUi>,
    dishCatalog: List<CatalogDish>, customCategories: List<DishCategory>,
    onVisitClick: (String) -> Unit, onDishClick: (String, String) -> Unit,
    onSelectTab: (HomeTab) -> Unit, initialShowDishes: Boolean = false, onOpenCloudDiary: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    var showDishes by rememberSaveable { mutableStateOf(initialShowDishes) }
    var query by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var restaurantId by rememberSaveable { mutableStateOf<String?>(null) }
    var from by rememberSaveable { mutableStateOf<Long?>(null) }
    var through by rememberSaveable { mutableStateOf<Long?>(null) }
    var filterSheet by rememberSaveable { mutableStateOf<String?>(null) }
    val visitScroll = rememberLazyListState()
    val dishScroll = rememberLazyListState()
    val allDishes = remember(visits, restaurants, dishCatalog) {
        DiarySnapshot(visits, restaurants, dishCatalog).recordedDishReviews()
    }
    val matchedVisits = remember(visits, restaurants, customCategories, query, restaurantId, from, through) {
        filterDiaryVisits(visits, restaurants, customCategories, query, restaurantId, from, through)
    }
    val matchedDishes = remember(allDishes, customCategories, query, categoryId, restaurantId) {
        filterDishReviews(allDishes, query, customCategories, categoryId, restaurantId)
    }
    fun chooseDate(start: Boolean) {
        val current = Calendar.getInstance().apply { timeInMillis = (if (start) from else through) ?: timeInMillis }
        DatePickerDialog(context, { _, y, m, d ->
            val value = Calendar.getInstance().apply { clear(); set(y, m, d) }.timeInMillis
            val endOfDay = Calendar.getInstance().apply { timeInMillis = value; add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis - 1L
            if (start) { from = value; if (through != null && through!! < value) through = endOfDay }
            else { through = endOfDay; if (from != null && from!! > endOfDay) from = value }
        }, current.get(Calendar.YEAR), current.get(Calendar.MONTH), current.get(Calendar.DAY_OF_MONTH)).show()
    }
    fun dateLabel(value: Long?): String? = value?.let {
        DateFormat.getDateInstance(DateFormat.SHORT, locale).format(Date(it))
    }
    Scaffold(topBar = {
        BistroTopBar(title = { BistroBrand() }, actions = { ProfileLanguageAction(onOpenCloudDiary) })
    }, bottomBar = { HomeBottomBar(HomeTab.DIARY, onSelectTab, onAddVisit) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DiaryViewToggle(showDishes, onChange = { showDishes = it })
                OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text(stringResource(R.string.browse_search)) }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BistroFilterControl(stringResource(R.string.ui_places), restaurantId != null,
                        onClick = { filterSheet = "restaurant" }, modifier = Modifier.weight(1f).fillMaxHeight())
                    if (showDishes) {
                        BistroFilterControl(stringResource(R.string.ui_category), categoryId != null,
                            onClick = { filterSheet = "category" }, modifier = Modifier.weight(1f).fillMaxHeight())
                    } else {
                        BistroFilterControl(stringResource(R.string.ui_from), from != null,
                            onClick = { chooseDate(true) }, modifier = Modifier.weight(1f).fillMaxHeight())
                        BistroFilterControl(stringResource(R.string.ui_through), through != null,
                            onClick = { chooseDate(false) }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
                // Put long selections below the buttons.
                restaurants.firstOrNull { it.id == restaurantId }?.let {
                    Text(it.name, style = MaterialTheme.typography.bodySmall)
                }
                if (showDishes && categoryId != null) Text(categoryLabel(categoryId, customCategories),
                    style = MaterialTheme.typography.bodySmall)
                if (!showDishes && (from != null || through != null)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Spacer(Modifier.weight(1f))
                        Text(dateLabel(from).orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(dateLabel(through).orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (query.isNotBlank() || restaurantId != null ||
                    (showDishes && categoryId != null) || (!showDishes && (from != null || through != null))) {
                    BistroTextButton(onClick = { query = ""; restaurantId = null; categoryId = null; from = null; through = null }) {
                        Text(stringResource(R.string.browse_clear))
                    }
                }
            }
            LazyColumn(Modifier.weight(1f), state = if (showDishes) dishScroll else visitScroll,
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (showDishes) {
                    if (matchedDishes.isEmpty()) item { Text(stringResource(
                        if (allDishes.isEmpty()) R.string.browse_dishes_empty else R.string.browse_no_results)) }
                    items(matchedDishes, key = { it.key }) { dish ->
                        DishReviewCard(dish.observation, customCategories,
                            onClick = { onDishClick(dish.observation.visit.id, dish.observation.dish.id) },
                            restaurantName = dish.restaurantName, address = dish.address)
                    }
                } else {
                    if (matchedVisits.isEmpty()) item { Text(stringResource(
                        if (visits.isEmpty()) R.string.browse_visits_empty else R.string.browse_no_results)) }
                    items(matchedVisits, key = { it.id }) { visit ->
                        CoreVisitCard(visit, restaurants.firstOrNull { it.id == visit.restaurantId }?.address.orEmpty()) {
                            onVisitClick(visit.id)
                        }
                    }
                }
            }
        }
    }
    when (filterSheet) {
        "category" -> CategoryPickerSheet(customCategories, categoryId,
            onSelect = { categoryId = it; filterSheet = null }, onDismiss = { filterSheet = null },
            emptyChoiceLabel = stringResource(R.string.category_all), title = stringResource(R.string.category_filter))
        "restaurant" -> RestaurantFilterSheet(restaurants, restaurantId,
            onSelect = { restaurantId = it; filterSheet = null }, onDismiss = { filterSheet = null })
    }
}

@Composable
private fun CoreVisitCard(visit: VisitUi, address: String, onClick: () -> Unit) {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    BistroPanel(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BistroNameRating(visit.restaurant, visit.rating)
            if (visit.conflictOf != null) Text(stringResource(R.string.sync_conflict_badge), style = MaterialTheme.typography.labelMedium)
            if (address.isNotBlank()) Text(address, style = MaterialTheme.typography.bodySmall)
            VisitDateVisibility(stringResource(R.string.visit_date, DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(visit.dateMillis))), visit.publishedReview != null)
            if (visit.note.isNotBlank()) Text(visit.note, maxLines = 2, overflow = TextOverflow.Ellipsis)
            visit.dishes.forEach { dish -> Text(dish.name + " · " + (dish.rating?.let { stringResource(R.string.rating_value, it) } ?: stringResource(R.string.ui_unrated)),
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
