package com.heksas.skonis

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestaurantFilterSheet(restaurants: List<RestaurantUi>, selectedId: String?,
    onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val choices = restaurants.filter { matchesKeywords(query, listOf(it.name, it.address)) }.sortedBy { it.name }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.imePadding(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text(stringResource(R.string.browse_place_filter), style = MaterialTheme.typography.titleLarge) }
            item { OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.map_search_local)) },
                singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { BistroFilterChip(selectedId == null, { onSelect(null) },
                label = { Text(stringResource(R.string.browse_all_places)) }) }
            items(choices, key = { it.id }) { place ->
                BistroFilterChip(selectedId == place.id, { onSelect(place.id) }, modifier = Modifier.fillMaxWidth(), label = {
                    Column { Text(place.name); if (place.address.isNotBlank()) Text(place.address) }
                })
            }
        }
    }
}

