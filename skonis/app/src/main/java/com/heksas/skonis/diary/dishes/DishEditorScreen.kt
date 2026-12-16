package com.heksas.skonis

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DishEditorScreen(
    initialDish: DishUi?,
    onBack: () -> Unit,
    onConfirm: (DishUi) -> Unit,
    customCategories: List<DishCategory> = emptyList(),
    onCreateCategory: ((String) -> String)? = null,
    existingDishes: List<CatalogDish> = emptyList(),
    isNewObservation: Boolean = initialDish == null,
    confirmLabel: Int? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val dishId = rememberSaveable(initialDish?.id) {
        initialDish?.id ?: UUID.randomUUID().toString()
    }

    val catalogDishId = rememberSaveable(initialDish?.id) {
        initialDish?.catalogDishId ?: UUID.randomUUID().toString()
    }
    var categoryId by rememberSaveable(initialDish?.id) { mutableStateOf(initialDish?.categoryId) }
    var showCategoryPicker by rememberSaveable { mutableStateOf(false) }

    var name by rememberSaveable(initialDish?.id) {
        mutableStateOf(initialDish?.name.orEmpty())
    }
    var ratingText by rememberSaveable(initialDish?.id) {
        mutableStateOf(initialDish?.rating?.toString().orEmpty())
    }
    var priceText by rememberSaveable(initialDish?.id) {
        mutableStateOf(initialDish?.priceCents?.let(::priceInput).orEmpty())
    }
    var orderAgainKey by rememberSaveable(initialDish?.id) {
        mutableStateOf(initialDish?.orderAgain?.name)
    }
    var note by rememberSaveable(initialDish?.id) {
        mutableStateOf(initialDish?.note.orEmpty())
    }
    var photoUri by rememberSaveable(initialDish?.id) {
        mutableStateOf(initialDish?.photoUri)
    }
    var photoDescription by rememberSaveable(initialDish?.id) { mutableStateOf(initialDish?.photoDescription.orEmpty()) }
    var photoRevision by rememberSaveable(initialDish?.id) { mutableStateOf(0) }
    var photoSelectionFailed by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    val pickPhoto = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        // Keep the old photo if the picker is cancelled.
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                if (photoUri != uri.toString()) photoDescription = ""
                photoUri = uri.toString()
                photoRevision += 1
                photoSelectionFailed = false
            } catch (error: SecurityException) {
                // Keep the old photo if access fails.
                photoSelectionFailed = true
            }
        }
    }

    val rating = ratingText.toIntOrNull()
    val ratingIsValid = ratingText.isEmpty() || (rating != null && rating in 1..10)
    val priceIsValid = isValidPriceInput(priceText)
    val canConfirm = name.isNotBlank() && ratingIsValid && priceIsValid
    val hasChanges =
        name != initialDish?.name.orEmpty() ||
        ratingText != initialDish?.rating?.toString().orEmpty() ||
        orderAgainKey != initialDish?.orderAgain?.name ||
        note != initialDish?.note.orEmpty() ||
        photoUri != initialDish?.photoUri ||
        photoDescription != initialDish?.photoDescription.orEmpty() ||
        categoryId != initialDish?.categoryId ||
        priceText != initialDish?.priceCents?.let(::priceInput).orEmpty()

    fun requestBack() {
        if (hasChanges) showDiscardDialog = true else onBack()
    }

    BackHandler { requestBack() }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            BistroTopBar(
                title = { Text(stringResource(R.string.dish_editor_title)) },
                navigationIcon = {
                    BistroTextButton(onClick = { requestBack() }) {
                        Text(stringResource(R.string.back))
                    }
                },
                actions = { ProfileLanguageAction() }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(16.dp)) {
                BistroOutlinedButton(
                    enabled = canConfirm,
                    onClick = {
                        onConfirm(
                            DishUi(
                                id = dishId,
                                name = name.trim(),
                                rating = rating,
                                orderAgain = orderAgainKey?.let { OrderAgain.valueOf(it) },
                                note = note.trim(),
                                photoUri = photoUri,
                                catalogDishId = catalogDishId, categoryId = categoryId,
                                priceCents = parsePriceCents(priceText), photoDescription = if (photoUri == null) "" else photoDescription.trim()
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(
                        confirmLabel ?: if (isNewObservation) R.string.add_to_visit else R.string.update_dish
                    ))
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.dish_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { showCategoryPicker = true }) {
                Text(stringResource(R.string.category_field, categoryLabel(categoryId, customCategories)))
            }

            Text(
                stringResource(R.string.photo_heading),
                style = MaterialTheme.typography.titleSmall
            )

            photoUri?.let { uri ->
                key(uri, photoRevision) {
                    DishPhoto(
                        photoUri = uri,
                        description = photoDescription.ifBlank { stringResource(R.string.photo_description) }
                    )
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BistroOutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        focusManager.clearFocus()
                        pickPhoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    }
                ) {
                    Text(stringResource(
                        if (photoUri == null) R.string.photo_choose else R.string.photo_replace
                    ))
                }
                if (photoUri != null) {
                    BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        photoUri = null
                        photoDescription = ""
                        photoSelectionFailed = false
                    }) {
                        Text(stringResource(R.string.photo_remove))
                    }
                }
            }

            if (photoUri != null) OutlinedTextField(photoDescription, { photoDescription = it.take(1000) },
                label = { Text(stringResource(R.string.a11y_photo_description_label)) },
                supportingText = { Text(stringResource(R.string.a11y_photo_description_hint)) },
                modifier = Modifier.fillMaxWidth())
            if (photoSelectionFailed) {
                Text(
                    stringResource(R.string.photo_selection_failed),
                    color = MaterialTheme.colorScheme.error
                )
            }

            OutlinedTextField(
                value = ratingText,
                onValueChange = { value ->
                    if (value.length <= 2 && value.all { it in '0'..'9' }) ratingText = value
                },
                label = { Text(stringResource(R.string.dish_rating_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = !ratingIsValid,
                supportingText = {
                    if (!ratingIsValid) Text(stringResource(R.string.rating_error))
                },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = priceText, onValueChange = { priceText = it },
                label = { Text(stringResource(R.string.price_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true, isError = !priceIsValid,
                supportingText = { if (!priceIsValid) Text(stringResource(R.string.price_error)) },
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                stringResource(R.string.order_again_question),
                style = MaterialTheme.typography.titleSmall
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrderAgain.entries.forEach { option ->
                    BistroFilterControl(label = orderAgainLabel(option), selected = orderAgainKey == option.name,
                        onClick = { orderAgainKey = if (orderAgainKey == option.name) null else option.name },
                        modifier = Modifier.weight(1f))
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.dish_note_label)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showCategoryPicker) {
        CategoryPickerSheet(customCategories = customCategories, selectedId = categoryId,
            onSelect = { categoryId = it; showCategoryPicker = false },
            onCreate = onCreateCategory, onDismiss = { showCategoryPicker = false })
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

@Composable
internal fun orderAgainLabel(value: OrderAgain): String = stringResource(
    when (value) {
        OrderAgain.YES -> R.string.answer_yes
        OrderAgain.MAYBE -> R.string.answer_maybe
        OrderAgain.NO -> R.string.answer_no
    }
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DishCard(dish: DishUi, onEdit: () -> Unit, onRemove: () -> Unit, customCategories: List<DishCategory> = emptyList()) {
    BistroPanel(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            dish.photoUri?.let { uri ->
                DishPhoto(
                    photoUri = uri,
                    description = dishPhotoDescription(dish)
                )
            }
            BistroNameRating(dish.name, dish.rating)
            Text(categoryLabel(dish.categoryId, customCategories))
            DishPrice(dish.priceCents)
            dish.orderAgain?.let {
                Text(stringResource(R.string.order_again_summary, orderAgainLabel(it)))
            }
            if (dish.note.isNotBlank()) {
                Text(dish.note, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            FlowRow {
                BistroTextButton(onClick = onEdit) { ContextualActionText(R.string.edit, dish.name) }
                BistroTextButton(onClick = onRemove) { ContextualActionText(R.string.remove, dish.name) }
            }
        }
    }
}
