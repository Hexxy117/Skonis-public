package com.heksas.skonis

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.core.os.ConfigurationCompat
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun categoryLabel(id: String?, custom: List<DishCategory>): String = when (id) {
    "burgers" -> stringResource(R.string.category_burgers)
    "pizza" -> stringResource(R.string.category_pizza)
    "pasta" -> stringResource(R.string.category_pasta)
    "sushi" -> stringResource(R.string.category_sushi)
    "salads" -> stringResource(R.string.category_salads)
    "soups" -> stringResource(R.string.category_soups)
    "desserts" -> stringResource(R.string.category_desserts)
    "drinks" -> stringResource(R.string.category_drinks)
    else -> custom.firstOrNull { it.id == id }?.name ?: stringResource(R.string.category_none)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryPickerSheet(
    customCategories: List<DishCategory>, selectedId: String?,
    onSelect: (String?) -> Unit, onCreate: ((String) -> String)? = null, onDismiss: () -> Unit,
    emptyChoiceLabel: String? = null, title: String? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Read the labels before building the list.
    val labels = (DishCategories.defaults + customCategories).map { it to categoryLabel(it.id, customCategories) }
    val results = labels.filter { it.second.contains(query.trim(), ignoreCase = true) }
    val match = DishCategories.findByName(query, customCategories)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { Text(title ?: stringResource(R.string.category_choose), style = MaterialTheme.typography.titleLarge) }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text(stringResource(R.string.category_search)) }, modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                BistroFilterChip(selected = selectedId == null, onClick = { onSelect(null) },
                    label = { Text(emptyChoiceLabel ?: stringResource(R.string.category_none)) })
            }
            items(results, key = { it.first.id }) { (category, label) ->
                BistroFilterChip(selected = selectedId == category.id, onClick = { onSelect(category.id) },
                    label = { Text(label) }, modifier = Modifier.fillMaxWidth())
            }
            if (query.isNotBlank() && onCreate != null) {
                item {
                    if (match != null) {
                        BistroTextButton(onClick = { onSelect(match.id) }) {
                            Text(stringResource(R.string.category_use_existing, categoryLabel(match.id, customCategories)))
                        }
                    } else {
                        BistroOutlinedButton(onClick = { onSelect(onCreate(query.trim())) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.category_create, query.trim()))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExistingDishSheet(
    choices: List<CatalogDish>, customCategories: List<DishCategory>,
    onChoose: (CatalogDish) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = choices.filter { it.name.contains(query.trim(), ignoreCase = true) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.dish_choose), style = MaterialTheme.typography.titleLarge) }
            item {
                OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text(stringResource(R.string.dish_search)) }, modifier = Modifier.fillMaxWidth())
            }
            item { BistroOutlinedButton(onClick = onNew, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.dish_create_new))
            } }
            if (results.isEmpty()) item { Text(stringResource(R.string.dish_search_empty)) }
            items(results, key = { it.id }) { dish ->
                BistroPanel(onClick = { onChoose(dish) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BistroName(dish.name)
                        Text(categoryLabel(dish.categoryId, customCategories))
                    }
                }
            }
        }
    }
}

/** One card per dish entry. */
@Composable
fun DishReviewCard(observation: DishObservation, customCategories: List<DishCategory>,
    restaurantName: String? = null, address: String = "", onClick: () -> Unit) {
    val dish = observation.dish
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(observation.visit.dateMillis))
    BoxWithConstraints(Modifier.fillMaxWidth().clickable(role = Role.Button,
        onClickLabel = stringResource(R.string.a11y_open_dish_review, dish.name), onClick = onClick)) {
        val stacked = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.3f
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizontalDivider(thickness = 3.dp, color = MaterialTheme.colorScheme.primary)
            val names: @Composable () -> Unit = {
                BistroNameRating(dish.name, dish.rating)
                restaurantName?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(categoryLabel(dish.categoryId, customCategories),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (address.isNotBlank()) Text(address, style = MaterialTheme.typography.bodySmall)
                VisitDateVisibility(date, observation.visit.publishedReview != null)
            }
            if (stacked) {
                dish.photoUri?.let { DishPhoto(it, dishPhotoDescription(dish)) }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { names() }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    dish.photoUri?.let { uri ->
                        DishPhoto(uri, dishPhotoDescription(dish),
                            modifier = Modifier.size(112.dp), aspectRatio = 1f)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) { names() }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BistroMetric(stringResource(R.string.ui_price),
                    dish.priceCents?.let { formattedPrice(it) } ?: stringResource(R.string.ui_unrated),
                    Modifier.weight(1f), accent = true)
            }
        }
    }
}

@Composable
fun DishReviewScreen(review: RecordedDish?, customCategories: List<DishCategory>,
    onBack: () -> Unit, onVisitClick: (String) -> Unit, onEditReview: (String, String) -> Unit,
    onDeleteReview: (String, String) -> Unit) {
    var confirmDelete by rememberSaveable(review?.key) { mutableStateOf(false) }
    Scaffold(topBar = {
        BistroTopBar(title = { Text(stringResource(R.string.ui_dish_review)) },
            navigationIcon = { BistroTextButton(onClick = onBack) { Text(stringResource(R.string.back)) } },
            actions = { ProfileLanguageAction() })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (review == null) item { Text(stringResource(R.string.ui_review_unavailable)) }
            else {
                val entry = review.observation
                item { DishReviewCard(entry, customCategories, review.restaurantName, review.address,
                    onClick = { onEditReview(entry.visit.id, entry.dish.id) }) }
                entry.dish.orderAgain?.let { answer ->
                    item { Text(stringResource(R.string.order_again_summary, orderAgainLabel(answer))) }
                }
                if (entry.dish.note.isNotBlank()) item { Text(entry.dish.note) }
                item {
                    BistroButton(onClick = { onEditReview(entry.visit.id, entry.dish.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.browse_edit_review))
                    }
                }
                item {
                    BistroTextButton(onClick = { onVisitClick(entry.visit.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.dish_open_visit))
                    }
                }
                item {
                    HorizontalDivider()
                    BistroTextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text(stringResource(R.string.delete_dish_review))
                    }
                }
            }
        }
    }
    if (confirmDelete && review != null) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.delete_dish_review)) },
        text = { Text(stringResource(R.string.delete_dish_review_message, review.observation.dish.name)) },
        confirmButton = {
            BistroTextButton(onClick = {
                confirmDelete = false
                onDeleteReview(review.observation.visit.id, review.observation.dish.id)
            }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(stringResource(R.string.delete_dish_review))
            }
        }, dismissButton = { BistroTextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } })
}
