package com.heksas.skonis

import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

// Keep a marker for empty drafts. Save photo links instead of photo bytes.
val PlacePhotoListSaver = listSaver<List<String>, String>(
    save = { listOf("place-photos-v1") + it },
    restore = { it.drop(1) }
)

@Composable
fun VisitPhotosEditor(photoUris: List<String>, onPhotosChange: (List<String>) -> Unit,
    restaurantName: String = "", photoDescription: String = "") {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var selectionFailed by rememberSaveable { mutableStateOf(false) }
    // The limit is per pick. More photos can be added later.
    val batchLimit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        minOf(10, MediaStore.getPickImagesMaxLimit())
    } else {
        10
    }
    val picker = rememberLauncherForActivityResult(
        PickMultipleVisualMedia(batchLimit)
    ) { selected ->
        if (selected.isNotEmpty()) {
            val existing = photoUris.toSet()
            val added = mutableListOf<String>()
            var failed = false
            selected.distinct().forEach { uri ->
                if (uri.toString() !in existing) {
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                        added += uri.toString()
                    } catch (_: SecurityException) {
                        failed = true
                    }
                }
            }
            // Only add new photos that we can keep reading.
            if (added.isNotEmpty()) onPhotosChange((photoUris + added).distinct())
            selectionFailed = failed
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.core_place_photos_title),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            stringResource(R.string.core_place_photos_hint),
            style = MaterialTheme.typography.bodySmall
        )
        if (photoUris.isNotEmpty()) {
            VisitPhotos(
                photoUris = photoUris,
                restaurantName = restaurantName, photoDescription = photoDescription,
                onRemove = { uri ->
                    onPhotosChange(photoUris.filterNot { it == uri })
                    selectionFailed = false
                }
            )
        }
        BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            focusManager.clearFocus()
            picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }) {
            Text(stringResource(R.string.core_add_place_photos))
        }
        if (selectionFailed) {
            Text(
                stringResource(R.string.photo_selection_failed),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

/** Shared photo strip for editing and viewing. */
@Composable
fun VisitPhotos(photoUris: List<String>, onRemove: ((String) -> Unit)? = null,
    restaurantName: String = "", photoDescription: String = "") {
    var expandedIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(items = photoUris, key = { _, uri -> uri }) { index, uri ->
            Column(
                modifier = Modifier.width(220.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DishPhoto(
                    photoUri = uri,
                    description = stringResource(R.string.a11y_place_photo, index + 1, photoUris.size, restaurantName) +
                        photoDescription.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty(),
                    onOpen = { expandedIndex = index }
                )
                if (onRemove != null) {
                    BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { onRemove(uri) }) {
                        Text(stringResource(R.string.core_remove_place_photo, index + 1))
                    }
                }
            }
        }
    }
    expandedIndex?.let { index ->
        if (photoUris.isNotEmpty()) PhotoGalleryDialog(photoUris, index,
            stringResource(R.string.a11y_place_gallery, restaurantName) +
                photoDescription.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty(), onDismiss = { expandedIndex = null })
    }

}
