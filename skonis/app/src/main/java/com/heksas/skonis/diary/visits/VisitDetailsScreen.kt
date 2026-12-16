package com.heksas.skonis

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.os.ConfigurationCompat
import java.util.Locale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VisitDetailsScreen(
    visit: VisitUi?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenRestaurant: (String) -> Unit = {},
    customCategories: List<DishCategory> = emptyList(),
    onOpenDish: (String, String) -> Unit = { _, _ -> },
    restaurantAddress: String = "", onEditReview: (String, String) -> Unit = { _, _ -> }
) {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0]
        ?: Locale.getDefault()
    var showDeleteDialog by rememberSaveable(visit?.id) { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BistroTopBar(
                title = { Text(stringResource(R.string.visit_details_title)) },
                navigationIcon = {
                    BistroTextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                },
                actions = { ProfileLanguageAction() }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (visit == null) {
                item { Text(stringResource(R.string.visit_unavailable)) }
            } else {
                if (visit.conflictOf != null) item { Text(stringResource(R.string.sync_conflict_copy)) }
                item {
                    BistroPanel(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            BistroNameRating(visit.restaurant, visit.rating)
                            if (restaurantAddress.isNotBlank()) Text(restaurantAddress,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            VisitDateVisibility(stringResource(R.string.visit_date,
                                DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(visit.dateMillis))),
                                visit.publishedReview != null)
                            visit.restaurantId?.let { id ->
                                HorizontalDivider()
                                BistroTextButton(onClick = { onOpenRestaurant(id) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.map_restaurant_details))
                                }
                            }
                        }
                    }
                }
                item {
                    BistroOutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.edit_visit_title)) }
                }
                if (visit.note.isNotBlank()) item {
                    BistroPanel(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.notes_title), style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary)
                            Text(visit.note)
                        }
                    }
                }
                if (visit.placePhotoUris.isNotEmpty()) item {
                    BistroPanel(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.visit_place_photos), style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary)
                            VisitDetailsPhotos(visit)
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.dishes_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (visit.dishes.isEmpty()) {
                    item { Text(stringResource(R.string.no_dishes_recorded)) }
                }
                items(items = visit.dishes, key = { it.id }) { dish ->
                    DishDetailsCard(dish, customCategories, onEditReview = { onEditReview(visit.id, dish.id) },
                        onHistory = { onOpenDish(visit.id, dish.id) })
                }
                item {
                    HorizontalDivider()
                    BistroTextButton(onClick = { showDeleteDialog = true }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text(stringResource(R.string.delete_visit))
                    }
                }
            }
        }
    }

    if (showDeleteDialog && visit != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.delete_visit_title)) },
            text = { Text(stringResource(R.string.delete_visit_message)) },
            confirmButton = {
                BistroTextButton(onClick = { showDeleteDialog = false; onDelete() }) {
                    Text(stringResource(R.string.delete_visit))
                }
            },
            dismissButton = {
                BistroTextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun DishDetailsCard(dish: DishUi, customCategories: List<DishCategory>,
    onEditReview: () -> Unit, onHistory: (() -> Unit)?) {
    BistroPanel(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BistroNameRating(dish.name, dish.rating)
            Text(categoryLabel(dish.categoryId, customCategories))
            DishPrice(dish.priceCents)
            dish.orderAgain?.let {
                Text(stringResource(R.string.order_again_summary, orderAgainLabel(it)))
            }
            if (dish.note.isNotBlank()) Text(dish.note)
            dish.photoUri?.let { uri ->
                DishPhoto(
                    photoUri = uri,
                    description = dishPhotoDescription(dish)
                )
            }
            BistroOutlinedButton(onClick = onEditReview, modifier = Modifier.fillMaxWidth()) { ContextualActionText(R.string.browse_edit_review, dish.name) }
            onHistory?.let { action ->
                BistroTextButton(onClick = action, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ui_dish_review)) }
            }
        }
    }
}

/** Full-width photos retain swipe navigation and the existing fullscreen viewer. */
@Composable
private fun VisitDetailsPhotos(visit: VisitUi) {
    val pager = rememberPagerState(pageCount = { visit.placePhotoUris.size })
    var expanded by rememberSaveable(visit.id) { mutableStateOf<Int?>(null) }
    val description = stringResource(R.string.a11y_place_gallery, visit.restaurant) +
        visit.placePhotoDescription.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
    HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth(), pageSpacing = 12.dp) { index ->
        DishPhoto(visit.placePhotoUris[index], description, onOpen = { expanded = index })
    }
    if (visit.placePhotoUris.size > 1) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BistroTextButton(onClick = { expanded = pager.currentPage }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.gallery_position, pager.currentPage + 1, visit.placePhotoUris.size))
            }
        }
    }
    expanded?.let { index ->
        PhotoGalleryDialog(visit.placePhotoUris, index, description, onDismiss = { expanded = null })
    }
}
