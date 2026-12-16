package com.heksas.skonis

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/** Keep URIs in state and load the photos when shown. */
@Composable
fun PhotoGalleryDialog(photoUris: List<String>, initialIndex: Int, description: String, onDismiss: () -> Unit) {
    if (photoUris.isEmpty()) return
    val pager = rememberPagerState(initialPage = initialIndex.coerceIn(photoUris.indices), pageCount = { photoUris.size })
    val scope = rememberCoroutineScope()
    val viewerTitle = stringResource(R.string.a11y_photo_viewer)
    Dialog(onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().semantics { paneTitle = viewerTitle }, color = Color.Black, contentColor = Color.White) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BistroTextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = Color.White, disabledContentColor = Color.White.copy(alpha = .38f))) {
                        Text(stringResource(R.string.gallery_close))
                    }
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.gallery_position, pager.currentPage + 1, photoUris.size),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Spacer(Modifier.width(16.dp))
                }
                HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                    PhotoImage(photoUris[page], stringResource(R.string.a11y_gallery_photo, description, page + 1, photoUris.size), contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize())
                }
                if (photoUris.size > 1) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        BistroTextButton(enabled = pager.currentPage > 0, onClick = {
                            scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) }
                        }, colors = ButtonDefaults.textButtonColors(contentColor = Color.White, disabledContentColor = Color.White.copy(alpha = .38f))) {
                            Text(stringResource(R.string.gallery_previous))
                        }
                        BistroTextButton(enabled = pager.currentPage < photoUris.lastIndex, onClick = {
                            scope.launch { pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(photoUris.lastIndex)) }
                        }, colors = ButtonDefaults.textButtonColors(contentColor = Color.White, disabledContentColor = Color.White.copy(alpha = .38f))) {
                            Text(stringResource(R.string.gallery_next))
                        }
                    }
                }
            }
        }
    }
}
