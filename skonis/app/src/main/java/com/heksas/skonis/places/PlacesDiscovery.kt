package com.heksas.skonis

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.compose.AndroidFragment
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.CircularBounds
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.SearchByTextRequest
import com.google.android.libraries.places.api.net.SearchNearbyRequest
import com.google.android.libraries.places.widget.PlaceDetailsCompactFragment
import com.google.android.libraries.places.widget.PlaceLoadListener
import com.google.android.libraries.places.widget.PlaceSearchFragment
import com.google.android.libraries.places.widget.PlaceSearchFragmentListener
import com.google.android.libraries.places.widget.model.Orientation

@Suppress("DEPRECATION")
internal fun mapApiKey(context: Context): String = runCatching {
    context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        .metaData?.getString("com.google.android.geo.API_KEY").orEmpty()
}.getOrDefault("")

internal fun initializePlaces(context: Context): Boolean = runCatching {
    val key = mapApiKey(context)
    if (key.isBlank() || key.contains("YOUR_", true) || key.contains("DEFAULT_", true)) return false
    Places.initializeWithNewPlacesApiEnabled(context.applicationContext, key,
        androidx.core.os.ConfigurationCompat.getLocales(context.resources.configuration)[0] ?: java.util.Locale.getDefault())
    true
}.getOrDefault(false)

/** Search only on submit, since each request can cost money. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestaurantDiscoveryDialog(
    center: LatLng, onSelected: (String, LatLng) -> Unit, onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val ready = remember(context) { initializePlaces(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var radiusKm by rememberSaveable { mutableStateOf(2) }
    var submittedQuery by rememberSaveable { mutableStateOf("") }
    var submittedRadius by rememberSaveable { mutableStateOf(2) }
    var requestId by rememberSaveable { mutableStateOf(1L) }
    var loading by remember(requestId) { mutableStateOf(true) }
    var failed by remember(requestId) { mutableStateOf(false) }
    var empty by remember(requestId) { mutableStateOf(false) }
    var errorCode by remember(requestId) { mutableStateOf<Int?>(null) }
    LaunchedEffect(requestId, ready) {
        if (ready) {
            kotlinx.coroutines.delay(25_000)
            if (loading) { loading = false; failed = true }
        }
    }
    val currentSelected by rememberUpdatedState(onSelected)
    fun search() {
        focus.clearFocus()
        submittedQuery = query.trim()
        submittedRadius = radiusKm
        requestId++
    }
    BackHandler { onDismiss() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().imePadding()) {
            Scaffold(topBar = {
                BistroTopBar(title = { Text(stringResource(R.string.discovery_title)) }, navigationIcon = {
                    BistroTextButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
                })
            }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    OutlinedTextField(query, onValueChange = { query = it },
                        label = { Text(stringResource(R.string.discovery_query)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (ready && !loading) search() }),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 5).forEach { km ->
                            BistroFilterChip(selected = radiusKm == km, onClick = { radiusKm = km },
                                label = { Text(stringResource(R.string.discovery_radius, km)) })
                        }
                        BistroButton(onClick = { search() }, enabled = ready && !loading) {
                            Text(stringResource(R.string.discovery_search))
                        }
                    }
                    Text(stringResource(R.string.discovery_results_for, submittedQuery.ifBlank { stringResource(R.string.discovery_nearby) }, submittedRadius),
                        style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp))
                    Text(stringResource(R.string.discovery_hint), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    if (!ready) Text(stringResource(R.string.discovery_setup), modifier = Modifier.padding(16.dp))
                    else {
                        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (failed) Column(Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.discovery_failed), color = MaterialTheme.colorScheme.error)
                            errorCode?.let { Text(stringResource(R.string.discovery_error_code, it)) }
                            BistroTextButton(onClick = { search() }) { Text(stringResource(R.string.storage_retry)) }
                        }
                        if (empty) Text(stringResource(R.string.discovery_empty), modifier = Modifier.padding(16.dp))
                        key(requestId) {
                            val args = remember { PlaceSearchFragment.newInstance(
                                listOf(PlaceSearchFragment.Content.ADDRESS), Orientation.VERTICAL,
                                R.style.SkonisPlacesTheme).arguments ?: Bundle.EMPTY }
                            var active by remember { mutableStateOf<PlaceSearchFragment?>(null) }
                            var attached by remember { mutableStateOf(true) }
                            DisposableEffect(Unit) { onDispose { attached = false; active?.unregisterListener() } }
                            AndroidFragment<PlaceSearchFragment>(modifier = Modifier.fillMaxWidth().weight(1f), arguments = args,
                                onUpdate = update@ { fragment ->
                                    if (active === fragment) return@update
                                    active = fragment
                                    fragment.selectable = true
                                    fragment.registerListener(object : PlaceSearchFragmentListener {
                                        override fun onLoad(places: List<Place>) {
                                            if (!attached) return
                                            loading = false; failed = false; empty = places.isEmpty()
                                        }
                                        override fun onRequestError(e: Exception) {
                                            if (!attached) return
                                            loading = false; failed = true
                                            errorCode = (e as? com.google.android.gms.common.api.ApiException)?.statusCode
                                        }
                                        override fun onPlaceSelected(place: Place) {
                                            if (!attached) return
                                            val id = place.id
                                            val point = place.location
                                            if (id != null && point != null) currentSelected(id, point)
                                            else { failed = true; loading = false }
                                        }
                                    })
                                    // UI Kit renders provider names/addresses with its own attribution.
                                    val fields = listOf(Place.Field.ID, Place.Field.LOCATION)
                                    val bounds = CircularBounds.newInstance(center, submittedRadius * 1000.0)
                                    if (submittedQuery.isBlank()) {
                                        fragment.configureFromSearchNearbyRequest(SearchNearbyRequest.builder(bounds, fields)
                                            .setIncludedTypes(listOf("restaurant", "cafe"))
                                            .setRankPreference(SearchNearbyRequest.RankPreference.DISTANCE)
                                            .setMaxResultCount(20).build())
                                    } else {
                                        fragment.configureFromSearchByTextRequest(SearchByTextRequest.builder(submittedQuery, fields)
                                            .setLocationBias(bounds).setIncludedType("restaurant")
                                            .setStrictTypeFiltering(true).setMaxResultCount(20).build())
                                    }
                                })
                        }
                    }
                }
            }
        }
    }
}

/** Show the provider address on demand and keep the saved address as it is. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleRestaurantInfoDialog(placeId: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val ready = remember(context) { initializePlaces(context) }
    var failed by remember(placeId) { mutableStateOf(false) }
    var revision by remember { mutableStateOf(0) }
    var loading by remember(placeId, revision) { mutableStateOf(true) }
    LaunchedEffect(placeId, revision, ready) {
        if (ready) {
            kotlinx.coroutines.delay(25_000)
            if (loading) { loading = false; failed = true }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().imePadding()) {
            Scaffold(topBar = { BistroTopBar(title = { Text(stringResource(R.string.discovery_place_info)) }, navigationIcon = {
                BistroTextButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
            }) }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    if (!ready) Text(stringResource(R.string.discovery_setup), modifier = Modifier.padding(16.dp))
                    else {
                        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (failed) Column(Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.discovery_failed))
                            BistroTextButton(onClick = { failed = false; revision++ }) { Text(stringResource(R.string.storage_retry)) }
                        }
                        key(placeId, revision) {
                            var configured by remember { mutableStateOf<PlaceDetailsCompactFragment?>(null) }
                            var attached by remember { mutableStateOf(true) }
                            DisposableEffect(Unit) { onDispose { attached = false } }
                            val args = remember { PlaceDetailsCompactFragment.newInstance(
                                listOf(PlaceDetailsCompactFragment.Content.ADDRESS), Orientation.VERTICAL,
                                R.style.SkonisPlacesTheme).arguments ?: Bundle.EMPTY }
                            AndroidFragment<PlaceDetailsCompactFragment>(modifier = Modifier.fillMaxWidth().weight(1f),
                                arguments = args, onUpdate = update@ { fragment ->
                                    if (configured === fragment) return@update
                                    configured = fragment
                                    fragment.setPlaceLoadListener(object : PlaceLoadListener {
                                        override fun onSuccess(place: Place) { if (attached) { loading = false; failed = false } }
                                        override fun onFailure(e: Exception) { if (attached) { loading = false; failed = true } }
                                    })
                                    fragment.loadWithPlaceId(placeId)
                                })
                        }
                    }
                }
            }
        }
    }
}
