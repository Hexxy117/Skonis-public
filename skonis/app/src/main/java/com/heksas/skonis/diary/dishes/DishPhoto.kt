package com.heksas.skonis

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import coil3.compose.AsyncImage

@Composable
fun DishPhoto(photoUri: String, description: String, modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null, aspectRatio: Float = 16f / 9f) {
    var expanded by rememberSaveable(photoUri) { mutableStateOf(false) }
    PhotoImage(photoUri, description, modifier = modifier.fillMaxWidth().aspectRatio(aspectRatio)
        .clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.gallery_open)) { if (onOpen != null) onOpen() else expanded = true })
    if (expanded) PhotoGalleryDialog(listOf(photoUri), 0, description, onDismiss = { expanded = false })
}

@Composable
internal fun PhotoImage(photoUri: String, description: String,
    modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    if (LocalInspectionMode.current) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_dishes), contentDescription = description,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
        }
        return
    }
    var loading by remember(photoUri) { mutableStateOf(true) }
    var failed by remember(photoUri) { mutableStateOf(false) }
    val cacheVersion by com.heksas.skonis.cloud.PhotoCacheUpdates.version.collectAsState()
    val status = if (loading) stringResource(R.string.a11y_photo_loading) else if (failed) stringResource(R.string.photo_unavailable) else ""
    Box(modifier.semantics(mergeDescendants = true) { contentDescription = description; stateDescription = status }, contentAlignment = Alignment.Center) {
        key(if (photoUri.startsWith("file:")) cacheVersion else 0L) {
        AsyncImage(model = Uri.parse(photoUri), contentDescription = null,
            contentScale = contentScale, modifier = Modifier.fillMaxSize(),
            onLoading = { loading = true; failed = false }, onSuccess = { loading = false; failed = false },
            onError = { loading = false; failed = true })
        }
        if (loading) CircularProgressIndicator(Modifier.clearAndSetSemantics {}, color = LocalContentColor.current)
        if (failed) Text(stringResource(R.string.photo_unavailable),
            modifier = Modifier.padding(16.dp).clearAndSetSemantics {}, textAlign = TextAlign.Center)
    }
}
