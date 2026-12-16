package com.heksas.skonis

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.UUID
import java.util.Locale
import androidx.core.os.ConfigurationCompat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisitEditorScreen(
    onBack: () -> Unit,
    onSave: (VisitUi, List<DishCategory>) -> Unit,
    initialVisit: VisitUi? = null,
    initialRestaurant: RestaurantUi? = null,
    pickedRestaurant: RestaurantUi? = null,
    onPickConsumed: () -> Unit = {},
    onChooseRestaurant: () -> Unit = {},
    dishCatalog: List<CatalogDish> = emptyList(),
    customCategories: List<DishCategory> = emptyList(),
    initialDishId: String? = null,
    canPublish: Boolean = false,
    restaurants: List<RestaurantUi> = emptyList()
) {
    val context = LocalContext.current
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0]
        ?: Locale.getDefault()
    val visitId = rememberSaveable(initialVisit?.id) {
        initialVisit?.id ?: UUID.randomUUID().toString()
    }
    var restaurant by rememberSaveable(initialVisit?.id) {
        mutableStateOf(initialVisit?.restaurant ?: initialRestaurant?.name.orEmpty())
    }
    var restaurantId by rememberSaveable(initialVisit?.id) {
        mutableStateOf(initialVisit?.restaurantId ?: initialRestaurant?.id)
    }
    val initialDate = rememberSaveable(initialVisit?.id) {
        initialVisit?.dateMillis ?: Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    var dateMillis by rememberSaveable(initialVisit?.id) { mutableStateOf(initialDate) }
    var ratingText by rememberSaveable(initialVisit?.id) {
        mutableStateOf(initialVisit?.rating?.toString().orEmpty())
    }
    var note by rememberSaveable(initialVisit?.id) {
        mutableStateOf(initialVisit?.note?.ifBlank { initialVisit.publishedReview?.text.orEmpty() }.orEmpty())
    }
    var dishes by rememberSaveable(initialVisit?.id, stateSaver = DishListSaver) {
        mutableStateOf(initialVisit?.dishes.orEmpty())
    }
    var placePhotos by rememberSaveable(initialVisit?.id, stateSaver = PlacePhotoListSaver) {
        mutableStateOf(initialVisit?.placePhotoUris.orEmpty())
    }
    var placePhotoDescription by rememberSaveable(initialVisit?.id) { mutableStateOf(initialVisit?.placePhotoDescription.orEmpty()) }
    var addedCategories by rememberSaveable(initialVisit?.id, stateSaver = CategoryListSaver) {
        mutableStateOf(emptyList<DishCategory>())
    }
    var isPublic by rememberSaveable(initialVisit?.id) {
        mutableStateOf(initialVisit?.publishedReview != null)
    }
    var city by rememberSaveable(initialVisit?.id) {
        mutableStateOf(initialVisit?.publishedReview?.city.orEmpty())
    }
    var showPublishInfo by rememberSaveable { mutableStateOf(false) }
    var showRestaurantEntryMenu by rememberSaveable { mutableStateOf(false) }
    var focusRestaurantName by remember { mutableStateOf(false) }
    val restaurantFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusRestaurantName) {
        if (focusRestaurantName) {
            restaurantFocus.requestFocus()
            keyboard?.show()
            focusRestaurantName = false
        }
    }
    // Use the restaurant location when publishing.
    LaunchedEffect(pickedRestaurant?.id) {
        pickedRestaurant?.let { place ->
            if (restaurantId != place.id) city = ""
            restaurant = place.name
            restaurantId = place.id
            onPickConsumed()
        }
    }
    LaunchedEffect(canPublish, isPublic, restaurantId) {
        if (canPublish && isPublic && city.isBlank()) {
            val place = restaurants.firstOrNull { it.id == restaurantId } ?: initialRestaurant?.takeIf { it.id == restaurantId }
            if (place != null) try {
                val resolved = com.heksas.skonis.cloud.cityForCoordinates(context, place.latitude, place.longitude)
                if (city.isBlank() && resolved != null) city = resolved
            } catch (error: kotlinx.coroutines.CancellationException) { throw error }
            catch (_: Exception) { /* Manual city entry remains available. */ }
        }
    }
    val availableCategories = customCategories + addedCategories
    var pendingNewDish by rememberSaveable(initialVisit?.id, stateSaver = DishListSaver) {
        mutableStateOf(emptyList<DishUi>())
    }
    var showExistingDishPicker by rememberSaveable(initialVisit?.id) { mutableStateOf(false) }
    val scope = dishScope(restaurantId, visitId)
    val knownDishes = dishCatalog.filter { it.scope == scope }
    val draftDefinitions = dishes.map { dish -> CatalogDish(
        id = dish.catalogDishId ?: dish.id, scope = scope, name = dish.name, categoryId = dish.categoryId
    ) }
    // Use the draft details while editing.
    val choices = (draftDefinitions + knownDishes).distinctBy { it.id }.sortedBy { normalizedName(it.name) }

    val directReview = initialDishId != null && initialVisit?.dishes?.any { it.id == initialDishId } == true
    var showDishEditor by rememberSaveable(initialVisit?.id) { mutableStateOf(directReview) }
    var editingDishId by rememberSaveable(initialVisit?.id) { mutableStateOf(if (directReview) initialDishId else null) }
    var showDiscardDialog by rememberSaveable(initialVisit?.id) { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    fun openNewDish() {
        pendingNewDish = emptyList()
        editingDishId = null
        showExistingDishPicker = false
        showDishEditor = true
    }
    fun chooseExistingDish(definition: CatalogDish) {
        editingDishId = null
        pendingNewDish = listOf(definition.newObservation())
        showExistingDishPicker = false
        showDishEditor = true
    }

    // These declarations stay above this branch so the parent draft stays mounted.
    if (showDishEditor) {
        DishEditorScreen(
            initialDish = dishes.firstOrNull { it.id == editingDishId } ?: pendingNewDish.firstOrNull(),
            isNewObservation = editingDishId == null,
            confirmLabel = if (directReview) R.string.browse_save_review else null,
            customCategories = availableCategories, existingDishes = choices,
            onCreateCategory = { name ->
                DishCategories.findByName(name, availableCategories)?.id ?: UUID.randomUUID().toString().also { id ->
                    addedCategories = addedCategories + DishCategory(id, name.trim())
                }
            },
            onBack = { if (directReview) onBack() else { showDishEditor = false; editingDishId = null; pendingNewDish = emptyList() } },
            onConfirm = { dish ->
                val updatedDishes = if (editingDishId == null) dishes + dish
                    else dishes.map { if (it.id == editingDishId) dish else it }
                if (directReview) {
                    onSave(checkNotNull(initialVisit).copy(dishes = updatedDishes), addedCategories)
                } else {
                    dishes = updatedDishes
                    showDishEditor = false
                    editingDishId = null
                    pendingNewDish = emptyList()
                }
            }
        )
        return
    }

    val publication = if (canPublish && isPublic) PublishedReview(city.trim(), note.trim().take(2000).ifBlank { restaurant.trim() }, wholeVisit = true) else null
    val publicationIsValid = publication == null ||
        (publication.city.isNotEmpty() && publication.city.length <= 120 &&
            publication.text.isNotEmpty() && publication.text.length <= 2000 && restaurant.trim().length <= 256)

    val rating = ratingText.toIntOrNull()
    val ratingIsValid = ratingText.isEmpty() || (rating != null && rating in 1..10)
    val hasChanges = restaurant != (initialVisit?.restaurant ?: initialRestaurant?.name.orEmpty()) ||
        restaurantId != (initialVisit?.restaurantId ?: initialRestaurant?.id) ||
        dateMillis != initialDate ||
        ratingText != initialVisit?.rating?.toString().orEmpty() ||
        note != initialVisit?.note.orEmpty() ||
        dishes != initialVisit?.dishes.orEmpty() ||
        placePhotos != initialVisit?.placePhotoUris.orEmpty() || addedCategories.isNotEmpty() ||
        placePhotoDescription != initialVisit?.placePhotoDescription.orEmpty() ||
        publication != initialVisit?.publishedReview

    fun requestBack() {
        if (hasChanges) showDiscardDialog = true else onBack()
    }
    BackHandler { requestBack() }

    val publishLabel = stringResource(R.string.explore_publish)
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            BistroTopBar(
                title = { Text(stringResource(
                    if (initialVisit == null) R.string.visit_editor_title else R.string.edit_visit_title
                )) },
                navigationIcon = {
                    BistroTextButton(onClick = { requestBack() }) { Text(stringResource(R.string.back)) }
                },
                actions = { ProfileLanguageAction() }
            )
        },
        bottomBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(16.dp)) {
                BistroButton(
                    onClick = {
                        onSave(VisitUi(
                            id = visitId,
                            restaurant = restaurant.trim(),
                            dateMillis = dateMillis,
                            rating = rating,
                            note = note.trim(),
                            dishes = dishes.toList(),
                            placePhotoUris = placePhotos.toList(),
                            placePhotoDescription = if (placePhotos.isEmpty()) "" else placePhotoDescription.trim(),
                            restaurantId = restaurantId,
                            publishedReview = publication,
                            conflictOf = initialVisit?.conflictOf
                        ), addedCategories)
                    },
                    enabled = restaurant.isNotBlank() && ratingIsValid && publicationIsValid,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.save_visit)) }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
                .verticalScroll(scrollState).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = restaurant,
                onValueChange = { restaurant = it },
                label = { Text(stringResource(R.string.restaurant_label)) },
                readOnly = restaurantId != null,
                singleLine = true,
                trailingIcon = {
                    Box {
                        IconButton(onClick = { showRestaurantEntryMenu = true }) {
                            Icon(painterResource(R.drawable.ic_map), stringResource(R.string.restaurant_entry_options))
                        }
                        DropdownMenu(expanded = showRestaurantEntryMenu, onDismissRequest = { showRestaurantEntryMenu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.map_choose_place)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_map), null) },
                                onClick = { showRestaurantEntryMenu = false; onChooseRestaurant() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.restaurant_type_name)) },
                                onClick = {
                                    showRestaurantEntryMenu = false
                                    restaurantId = null
                                    city = ""
                                    focusRestaurantName = true
                                })
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().focusRequester(restaurantFocus)
            )
            Text(
                stringResource(if (restaurantId == null) R.string.map_unlinked_visit else R.string.map_linked_visit),
                style = MaterialTheme.typography.bodySmall
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.explore_publish), Modifier.weight(1f))
                IconButton(onClick = { showPublishInfo = true }) { Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_info), stringResource(R.string.explore_publish)) }
                Switch(checked = canPublish && isPublic, onCheckedChange = { isPublic = it },
                    enabled = canPublish, modifier = Modifier.semantics {
                        contentDescription = publishLabel
                    })
            }
            if (canPublish && isPublic) {
                OutlinedTextField(city, { if (it.length <= 120) city = it },
                    label = { Text(stringResource(R.string.explore_city)) }, singleLine = true,
                    supportingText = { Text(stringResource(R.string.explore_restaurant_city_hint)) },
                    modifier = Modifier.fillMaxWidth())

            }
            BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                val selected = Calendar.getInstance().apply { timeInMillis = dateMillis }
                DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        dateMillis = Calendar.getInstance().apply {
                            clear()
                            set(year, month, day)
                        }.timeInMillis
                    },
                    selected.get(Calendar.YEAR), selected.get(Calendar.MONTH),
                    selected.get(Calendar.DAY_OF_MONTH)
                ).show()
            }) {
                Text(stringResource(
                    R.string.visit_date,
                    DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(dateMillis))
                ))
            }
            OutlinedTextField(
                value = ratingText,
                onValueChange = { value ->
                    if (value.length <= 2 && value.all { it in '0'..'9' }) ratingText = value
                },
                label = { Text(stringResource(R.string.overall_rating_label)) },
                trailingIcon = { PublicationIcon(canPublish && isPublic) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = !ratingIsValid,
                supportingText = {
                    if (!ratingIsValid) Text(stringResource(R.string.rating_error))
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.visit_note_label)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            VisitPhotosEditor(photoUris = placePhotos, onPhotosChange = { placePhotos = it },
                restaurantName = restaurant, photoDescription = placePhotoDescription)
            if (placePhotos.isNotEmpty()) OutlinedTextField(placePhotoDescription, { placePhotoDescription = it.take(1000) },
                label = { Text(stringResource(R.string.a11y_place_photo_description_label)) },
                supportingText = { Text(stringResource(R.string.a11y_photo_description_hint)) }, modifier = Modifier.fillMaxWidth())
            HorizontalDivider()
            Text(stringResource(R.string.dishes_title), style = MaterialTheme.typography.titleMedium)
            dishes.forEach { dish ->
                androidx.compose.runtime.key(dish.id) {
                    DishCard(
                        dish = dish,
                        onEdit = { editingDishId = dish.id; showDishEditor = true },
                        onRemove = { dishes = dishes.filterNot { it.id == dish.id } },
                        customCategories = availableCategories
                    )
                }
            }
            BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { if (choices.isEmpty()) openNewDish() else showExistingDishPicker = true }) {
                Text(stringResource(R.string.add_dish))
            }
        }
    }
    if (showPublishInfo) AlertDialog(onDismissRequest = { showPublishInfo = false },
        title = { Text(stringResource(R.string.explore_publish)) },
        text = { Text(stringResource(if (canPublish) R.string.publish_whole_visit else R.string.explore_publish_cloud_only)) },
        confirmButton = { BistroTextButton(onClick = { showPublishInfo = false }) { Text(stringResource(R.string.storage_ok)) } })
    if (showExistingDishPicker) {
        ExistingDishSheet(choices, availableCategories, ::chooseExistingDish, ::openNewDish,
            onDismiss = { showExistingDishPicker = false })
    }
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.discard_title)) },
            text = { Text(stringResource(R.string.discard_message)) },
            confirmButton = {
                BistroTextButton(onClick = { showDiscardDialog = false; onBack() }) {
                    Text(stringResource(R.string.discard))
                }
            },
            dismissButton = {
                BistroTextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.keep_editing))
                }
            }
        )
    }
}
