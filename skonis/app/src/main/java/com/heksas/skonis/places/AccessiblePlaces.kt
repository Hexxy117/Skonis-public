package com.heksas.skonis

import android.location.Geocoder
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

/** Pick the same places from a list. */
@Composable
internal fun AccessibleRestaurantList(places: List<RestaurantUi>, visits: List<VisitUi>,
    onSelect: (RestaurantUi) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (places.isEmpty()) item { Text(stringResource(R.string.a11y_places_empty)) }
        items(places.sortedWith(compareBy<RestaurantUi> { it.name }.thenBy { it.address }.thenBy { it.id }), key = { it.id }) { place ->
            BistroPanel(Modifier.fillMaxWidth(), onClick = { onSelect(place) }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BistroName(place.name)
                    Text(place.address.ifBlank { stringResource(R.string.a11y_address_unknown) })
                    Text(restaurantStatusLabel(place, visits))
                    Text(stringResource(R.string.map_visit_count, place.visitCount(visits)))
                }
            }
        }
    }
}

private data class AddressChoice(val label: String, val latitude: Double, val longitude: Double)

/** Look up an address without long-pressing the map. */
@Suppress("DEPRECATION")
@Composable
internal fun AddPlaceByAddressDialog(onDismiss: () -> Unit, onConfirm: (RestaurantUi) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = rememberSaveable { "custom:${UUID.randomUUID()}" }
    var name by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var choices by remember { mutableStateOf(emptyList<AddressChoice>()) }
    var selected by remember { mutableStateOf<AddressChoice?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.a11y_add_by_address)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(256) }, label = { Text(stringResource(R.string.restaurant_label)) })
                OutlinedTextField(address, { address = it.take(1024); choices = emptyList(); selected = null }, enabled = !busy,
                    label = { Text(stringResource(R.string.map_address_label)) }, supportingText = { Text(stringResource(R.string.a11y_address_search_hint)) })
                BistroOutlinedButton(enabled = address.isNotBlank() && !busy, onClick = search@ {
                    if (busy) return@search
                    busy = true; failed = false; selected = null
                    scope.launch {
                        try {
                            choices = withContext(Dispatchers.IO) {
                                if (!Geocoder.isPresent()) emptyList() else Geocoder(context.applicationContext, Locale.ENGLISH)
                                    .getFromLocationName(address.trim(), 5).orEmpty()
                                    .filter { it.hasLatitude() && it.hasLongitude() }
                                    .map { AddressChoice(it.getAddressLine(0).orEmpty().ifBlank { address.trim() }, it.latitude, it.longitude) }
                            }
                            failed = choices.isEmpty()
                        } catch (error: CancellationException) { throw error }
                        catch (_: Exception) { failed = true }
                        finally { busy = false }
                    }
                }) { Text(stringResource(R.string.a11y_find_address)) }
                if (busy) Text(stringResource(R.string.a11y_address_loading), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (failed) Text(stringResource(R.string.a11y_address_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (!busy && choices.isNotEmpty()) Text(stringResource(R.string.a11y_addresses_found, choices.size),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Column(Modifier.selectableGroup()) {
                    choices.forEach { choice ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected == choice,
                            role = Role.RadioButton, onClick = { selected = choice }), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected == choice, onClick = null)
                            Text(choice.label, Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { BistroTextButton(enabled = !busy && name.isNotBlank() && selected != null, onClick = {
            selected?.let { onConfirm(RestaurantUi(id, name.trim(), it.latitude, it.longitude, it.label)) }
        }) { Text(stringResource(R.string.map_use_place)) } },
        dismissButton = { BistroTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
