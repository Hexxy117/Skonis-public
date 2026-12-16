package com.heksas.skonis

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

val LocalExploreEnabled = staticCompositionLocalOf { false }
val LocalOpenAccount = staticCompositionLocalOf<(() -> Unit)?> { null }

enum class HomeTab(val route: String, val label: Int, val icon: Int, val available: Boolean = true) {
    DIARY("diary", R.string.bistro_diary_tab, R.drawable.ic_diary),
    MAP("map", R.string.map_title, R.drawable.ic_map),
    SAVED("saved", R.string.saved_title, R.drawable.ic_saved),
    EXPLORE("explore", R.string.nav_explore, R.drawable.ic_explore)
}

/** Four tabs around the main action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeBottomBar(selected: HomeTab, onSelect: (HomeTab) -> Unit, onAddVisit: () -> Unit) {
    val showLabels = LocalDensity.current.fontScale <= 1.3f
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Column {
            Spacer(Modifier.height(24.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup(),
                verticalAlignment = Alignment.CenterVertically) {
                HomeTab.entries.forEachIndexed { index, tab ->
                    if (index == 2) Spacer(Modifier.width(64.dp))
                    val label = stringResource(tab.label)
                    val active = selected == tab
                    val available = tab.available && (tab != HomeTab.EXPLORE || LocalExploreEnabled.current)
                    val color = when {
                        !available -> MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
                        active -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    // Put the weight on the Row child so tooltips do not squash the tabs.
                    key(tab) {
                    Box(Modifier.weight(1f)) {
                    TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = { PlainTooltip { Text(label) } }, state = rememberTooltipState(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().heightIn(min = 76.dp).semantics { contentDescription = label }
                        .selectable(selected = active, enabled = available, role = Role.Tab,
                            onClick = { if (available && !active) onSelect(tab) })
                        .padding(horizontal = 2.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                        Icon(painterResource(tab.icon),
                            contentDescription = if (!available) stringResource(R.string.explore_offline_disabled) else null,
                            tint = color, modifier = Modifier.size(23.dp))
                        if (showLabels) Text(label, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.width(22.dp).height(2.dp)
                            .background(if (active) color else MaterialTheme.colorScheme.background))
                    }
                    }
                    }
                    }
                }
            }
        }
        FloatingActionButton(onClick = onAddVisit, shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 2.dp),
            modifier = Modifier.align(Alignment.TopCenter).size(56.dp)) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.add_visit))
        }
    }
}
