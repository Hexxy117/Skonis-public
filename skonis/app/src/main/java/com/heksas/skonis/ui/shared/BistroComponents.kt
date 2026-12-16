package com.heksas.skonis

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import com.heksas.skonis.ui.theme.BistroSlab

/** An outlined card with no elevation. */
@Composable
fun BistroPanel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit) {
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick == null) Surface(modifier, shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface, border = border) { Column(content = content) }
    else Surface(onClick = onClick, modifier = modifier.semantics { role = Role.Button }, shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface, border = border) { Column(content = content) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BistroTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(modifier.background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars)) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                navigationIcon()
                Box(Modifier.weight(1f).padding(horizontal = 4.dp).semantics(mergeDescendants = true) { heading() }) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge) { title() }
                }
                actions()
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
fun BistroBrand() {
    Text(stringResource(R.string.bistro_brand), modifier = Modifier.semantics { heading() }, fontFamily = BistroSlab,
        style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun BistroName(name: String, modifier: Modifier = Modifier) {
    Text(name, modifier = modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.primary)
}

@Composable
fun BistroMetric(label: String, value: String, modifier: Modifier = Modifier, accent: Boolean = false,
    detail: String? = null) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge,
            color = if (accent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
        detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
fun BistroButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled,
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(containerColor = com.heksas.skonis.ui.theme.BistroNavy,
            contentColor = com.heksas.skonis.ui.theme.BistroCream), content = content)
}

@Composable
fun BistroOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else .38f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary), content = content)
}

@Composable
fun BistroTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    content: @Composable RowScope.() -> Unit) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled,
        colors = colors, shape = MaterialTheme.shapes.small, content = content)
}

@Composable
fun BistroFilterChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    FilterChip(selected = selected, onClick = onClick, label = label, enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp), shape = MaterialTheme.shapes.small)
}

/** Keep the filter buttons the same width. */
@Composable
fun BistroFilterControl(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spokenState = stringResource(if (selected) R.string.a11y_filter_active else R.string.a11y_filter_inactive)
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 48.dp).semantics { role = Role.Button; stateDescription = spokenState },
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary) {
        Box(Modifier.padding(horizontal = 4.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** Keep each recorded score beside the name it describes. */
@Composable
fun BistroNameRating(name: String, rating: Int?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BistroName(name, Modifier.weight(1f))
        RatingText(rating, Modifier.padding(top = 4.dp))
    }
}

@Composable
fun PublicationIcon(isPublic: Boolean) {
    var showInfo by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(if (isPublic) R.string.visit_public_status else R.string.visit_private_status)
    IconButton(onClick = { showInfo = true }) {
        Icon(painterResource(if (isPublic) R.drawable.ic_public else R.drawable.ic_lock), label, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (showInfo) AlertDialog(onDismissRequest = { showInfo = false }, title = { Text(label) },
        text = { Text(stringResource(if (isPublic) R.string.publish_whole_visit else R.string.visit_private_info)) },
        confirmButton = { BistroTextButton(onClick = { showInfo = false }) { Text(stringResource(R.string.storage_ok)) } })
}

/** Show the visit's visibility next to its date. */
@Composable
fun VisitDateVisibility(date: String, isPublic: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(date, Modifier.weight(1f))
        PublicationIcon(isPublic)
    }
}
