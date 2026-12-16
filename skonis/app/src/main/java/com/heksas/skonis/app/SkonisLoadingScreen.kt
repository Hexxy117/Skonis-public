package com.heksas.skonis

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Matches the native splash; waits only for local diary loading, never network synchronization. */
@Composable
internal fun SkonisLoadingScreen(loading: Boolean, onRetry: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = colorResource(R.color.skonis_brand_background),
        contentColor = colorResource(R.color.skonis_brand_blue)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Image(painterResource(R.drawable.ic_skonis_mark), contentDescription = null, modifier = Modifier.size(96.dp))
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(24.dp))
            if (loading) CircularProgressIndicator(Modifier.size(24.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(if (loading) R.string.storage_loading else R.string.storage_load_failed),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (!loading) BistroButton(onClick = onRetry) { Text(stringResource(R.string.storage_retry)) }
        }
    }
}
