package com.heksas.skonis

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MapProperties
import com.google.android.gms.maps.model.MapStyleOptions
import androidx.compose.foundation.isSystemInDarkTheme
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.delay
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MapScreen(
    restaurants: List<RestaurantUi>, visits: List<VisitUi>,
    onSetSaved: (RestaurantUi, Boolean) -> Unit,
    onRecordVisit: (RestaurantUi) -> Unit,
    onOpenRestaurant: (String) -> Unit,
    onSelectTab: (HomeTab) -> Unit,
    focusRestaurantId: String? = null,
    onBack: (() -> Unit)? = null,
    pickerMode: Boolean = false,
    onChooseRestaurant: (RestaurantUi) -> Unit = {},
    onAddVisit: () -> Unit = {}, customCategories: List<DishCategory> = emptyList(),
    focusRequestKey: Long = 0L, onFocusConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var locationBusy by remember { mutableStateOf(false) }
    var locationMessage by remember { mutableStateOf<Int?>(null) }
    var showList by rememberSaveable { mutableStateOf(false) }
    var listQuery by rememberSaveable { mutableStateOf("") }
    var showMapHelp by rememberSaveable { mutableStateOf(false) }
    var addByAddress by rememberSaveable { mutableStateOf(false) }
    var discoveryOpen by rememberSaveable { mutableStateOf(false) }
    var discoveryLatitude by rememberSaveable { mutableStateOf(0.0) }
    var discoveryLongitude by rememberSaveable { mutableStateOf(0.0) }
    var discoveredPlaceId by rememberSaveable { mutableStateOf<String?>(null) }
    var providerInfoId by rememberSaveable { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val mapDescription = stringResource(R.string.a11y_map_description)
    val apiKeyPresent = remember(context) { hasMapApiKey(context) }
    val darkMap = isSystemInDarkTheme()
    val mapStyle = remember(context, darkMap) { MapStyleOptions.loadRawResourceStyle(context,
        if (darkMap) R.raw.bistro_map_dark else R.raw.bistro_map_light) }
    val visiblePlaces = restaurants.filter { it.shouldShowOnMap(visits) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedName by rememberSaveable { mutableStateOf("") }
    var selectedLatitude by rememberSaveable { mutableStateOf(0.0) }
    var selectedLongitude by rememberSaveable { mutableStateOf(0.0) }
    var selectedAddress by rememberSaveable { mutableStateOf("") }
    var customLatitude by rememberSaveable { mutableStateOf<Double?>(null) }
    var customLongitude by rememberSaveable { mutableStateOf<Double?>(null) }
    var mapRevision by rememberSaveable { mutableStateOf(0) }
    var mapLoaded by remember(mapRevision) { mutableStateOf(false) }
    var loadTakingLong by remember(mapRevision) { mutableStateOf(false) }

    val focused = restaurants.firstOrNull { it.id == focusRestaurantId }
    // Starting view before a location is available.
    val initial = focused ?: visiblePlaces.firstOrNull()
    val camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            initial?.let { LatLng(it.latitude, it.longitude) } ?: LatLng(54.6872, 25.2797),
            if (initial == null) 12f else 15f
        )
    }

    fun locate() {
        if (locationBusy) return
        locationBusy = true
        locationMessage = null
        scope.launch {
            try {
                val point = currentMapLocation(context)
                if (point == null) locationMessage = R.string.discovery_location_unavailable
                else {
                    camera.position = CameraPosition.fromLatLngZoom(point, 14f)
                    locationMessage = R.string.a11y_map_location_ready
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                locationMessage = R.string.discovery_location_unavailable
            } finally { locationBusy = false }
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasForegroundLocation(context)) locate()
        else locationMessage = R.string.discovery_location_denied
    }

    fun select(restaurant: RestaurantUi, moveCamera: Boolean = false) {
        selectedId = restaurant.id
        selectedName = restaurant.name
        selectedLatitude = restaurant.latitude
        selectedLongitude = restaurant.longitude
        selectedAddress = restaurant.address
        focusManager.clearFocus()
        if (moveCamera) {
            camera.position = CameraPosition.fromLatLngZoom(LatLng(restaurant.latitude, restaurant.longitude), 16f)
        }
    }

    val selected = selectedId?.let { id ->
        restaurants.firstOrNull { it.id == id } ?: RestaurantUi(
            id = id, name = selectedName, latitude = selectedLatitude,
            longitude = selectedLongitude, address = selectedAddress
        )
    }
    LaunchedEffect(Unit) { if (focused == null && hasForegroundLocation(context)) locate() }
    LaunchedEffect(focusRestaurantId, focusRequestKey) {
        if (focused != null) {
            select(focused, moveCamera = true)
            onFocusConsumed()
        }
    }
    LaunchedEffect(mapRevision, apiKeyPresent) {
        if (apiKeyPresent) {
            delay(20_000)
            if (!mapLoaded) loadTakingLong = true
        }
    }

    Scaffold(
        topBar = {
            BistroTopBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(if (pickerMode) R.string.map_choose_place else R.string.map_title),
                            modifier = Modifier.weight(1f, fill = false))
                        IconButton(onClick = { showMapHelp = true }) {
                            Icon(painterResource(R.drawable.ic_info), contentDescription = stringResource(R.string.ui_map_help))
                        }
                    }
                },
                navigationIcon = {
                    onBack?.let { back -> BistroTextButton(onClick = back) { Text(stringResource(R.string.back)) } }
                },
                actions = { ProfileLanguageAction() }
            )
        },
        bottomBar = { if (onBack == null) HomeBottomBar(HomeTab.MAP, onSelectTab, onAddVisit) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(top = 16.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                val stacked = LocalDensity.current.fontScale > 1.3f || maxWidth < 330.dp
                val actions: @Composable (Modifier) -> Unit = { actionModifier ->
                    BistroButton(modifier = actionModifier, enabled = apiKeyPresent && !locationBusy, onClick = {
                        val point = camera.position.target
                        discoveryLatitude = point.latitude; discoveryLongitude = point.longitude
                        discoveryOpen = true
                    }) { Text(stringResource(R.string.map_area_short), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    BistroOutlinedButton(modifier = actionModifier, enabled = apiKeyPresent && !locationBusy, onClick = {
                        if (hasForegroundLocation(context)) locate()
                        else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                    }) { Text(stringResource(if (locationBusy) R.string.discovery_locating else R.string.map_location_short), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    BistroOutlinedButton(modifier = actionModifier, onClick = { addByAddress = true }) { Text(stringResource(R.string.map_address_short)) }
                }
                if (stacked) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) { actions(Modifier.fillMaxWidth()) }
                else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    actions(Modifier.weight(1f).fillMaxHeight())
                }
            }
            locationMessage?.let { Text(stringResource(it), modifier = Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
            MapLegend(showList, onToggleList = { showList = !showList })
            if (showList) OutlinedTextField(listQuery, { listQuery = it },
                label = { Text(stringResource(R.string.map_search_local)) }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (showList) {
                    AccessibleRestaurantList(visiblePlaces.filter { restaurantMatchesKeywords(it, visits, customCategories, listQuery) }, visits,
                        onSelect = { select(it, moveCamera = true) })
                } else if (!apiKeyPresent) {
                    Text(
                        stringResource(R.string.map_key_missing),
                        modifier = Modifier.align(Alignment.Center).padding(24.dp)
                    )
                } else {
                    key(mapRevision) {
                        GoogleMap(
                            modifier = Modifier.fillMaxSize().semantics { contentDescription = mapDescription },
                            cameraPositionState = camera,
                            properties = MapProperties(mapStyleOptions = mapStyle, isMyLocationEnabled = hasForegroundLocation(context)),
                            uiSettings = MapUiSettings(zoomControlsEnabled = true, mapToolbarEnabled = false),
                            onMapLoaded = { mapLoaded = true; loadTakingLong = false },
                            onPOIClick = { poi ->
                                val id = "google:${poi.placeId}"
                                select(restaurants.firstOrNull { it.id == id } ?: RestaurantUi(
                                    id = id, name = poi.name,
                                    latitude = poi.latLng.latitude, longitude = poi.latLng.longitude
                                ))
                            },
                            onMapLongClick = { point ->
                                focusManager.clearFocus()
                                discoveredPlaceId = null
                                customLatitude = point.latitude
                                customLongitude = point.longitude
                            }
                        ) {
                            visiblePlaces.forEach { restaurant ->
                                key(restaurant.id) {
                                    val count = restaurant.visitCount(visits)
                                    val markerColor = when {
                                        restaurant.isSaved && count > 0 -> SavedVisitedMarkerColor
                                        count > 0 -> VisitedMarkerColor
                                        else -> SavedMarkerColor
                                    }
                                    Marker(
                                        state = rememberUpdatedMarkerState(LatLng(restaurant.latitude, restaurant.longitude)),
                                        title = restaurant.name,
                                        snippet = listOf(restaurant.address, restaurantStatusLabel(restaurant, visits),
                                            stringResource(R.string.map_visit_count, count)).filter { it.isNotBlank() }.joinToString(". "),
                                        icon = bistroMapMarker(markerColor),
                                        onClick = {
                                            select(restaurant)
                                            true
                                        }
                                    )
                                }
                            }
                            // Show the selected place before it is saved.
                            if (selected != null && visiblePlaces.none { it.id == selected.id }) {
                                key(selected.id) {
                                    Marker(
                                        state = rememberUpdatedMarkerState(LatLng(selected.latitude, selected.longitude)),
                                        title = selected.name,
                                        snippet = selected.address,
                                        icon = bistroMapMarker(SavedMarkerColor),
                                        onClick = { true }
                                    )
                                }
                            }
                        }
                    }
                    if (!mapLoaded) {
                        Surface(
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                            shape = MaterialTheme.shapes.medium, tonalElevation = 6.dp
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (loadTakingLong) {
                                    Text(stringResource(R.string.map_load_slow))
                                    BistroTextButton(onClick = { mapRevision += 1 }) {
                                        Text(stringResource(R.string.storage_retry))
                                    }
                                } else {
                                    CircularProgressIndicator()
                                    Text(stringResource(R.string.map_loading))
                                }
                            }
                        }
                    }
                }
            }
            selected?.let { restaurant ->
                Surface(tonalElevation = 2.dp) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 230.dp)
                            .verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BistroName(restaurant.name, Modifier.weight(1f))
                            if (restaurant.isSaved) Icon(painterResource(R.drawable.ic_saved), stringResource(R.string.map_status_saved), Modifier.size(20.dp))
                            if (restaurant.visitCount(visits) > 0) Icon(painterResource(R.drawable.ic_diary), stringResource(R.string.map_status_visited), Modifier.size(20.dp))
                            IconButton(onClick = { selectedId = null }) { Text("×", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = context.getString(R.string.map_close_selection) }) }
                        }
                        if (restaurant.id.startsWith("google:")) BistroTextButton(onClick = { providerInfoId = restaurant.id.removePrefix("google:") }) {
                            Text(restaurant.address.ifBlank { stringResource(R.string.discovery_place_info) })
                        } else if (restaurant.address.isNotBlank()) Text(restaurant.address)
                        Text(stringResource(R.string.map_visit_count, restaurant.visitCount(visits)), style = MaterialTheme.typography.bodySmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (pickerMode) {
                                BistroButton(onClick = { onChooseRestaurant(restaurant) }) {
                                    Text(stringResource(R.string.map_use_place))
                                }
                            } else {
                                BistroButton(onClick = { onRecordVisit(restaurant) }) {
                                    Text(stringResource(R.string.map_record_visit))
                                }
                                BistroOutlinedButton(onClick = { onSetSaved(restaurant, !restaurant.isSaved) }) {
                                    Text(stringResource(if (restaurant.isSaved) R.string.map_remove_saved else R.string.map_save_place))
                                }
                                if (restaurants.any { it.id == restaurant.id }) {
                                    BistroTextButton(onClick = { onOpenRestaurant(restaurant.id) }) {
                                        Text(stringResource(R.string.map_details))
                                    }
                                }
                            }

                        }
                    }
                }
            }
        }
    }
    if (addByAddress) AddPlaceByAddressDialog(onDismiss = { addByAddress = false }, onConfirm = {
        addByAddress = false; select(it, moveCamera = true)
    })
    if (showMapHelp) AlertDialog(onDismissRequest = { showMapHelp = false },
        title = { Text(stringResource(R.string.ui_map_help)) },
        text = { Text(stringResource(R.string.map_browse_hint)) },
        confirmButton = { BistroTextButton(onClick = { showMapHelp = false }) { Text(stringResource(R.string.storage_ok)) } })
    if (discoveryOpen) RestaurantDiscoveryDialog(LatLng(discoveryLatitude, discoveryLongitude),
        onSelected = { placeId, point ->
            discoveryOpen = false
            val known = restaurants.firstOrNull { it.id == "google:$placeId" }
            if (known != null) select(known, moveCamera = true)
            else {
                discoveredPlaceId = placeId
                customLatitude = point.latitude; customLongitude = point.longitude
            }
        }, onDismiss = { discoveryOpen = false })
    providerInfoId?.let { GoogleRestaurantInfoDialog(it, onDismiss = { providerInfoId = null }) }
    customLatitude?.let { latitude ->
        customLongitude?.let { longitude ->
            CustomRestaurantDialog(
                latitude = latitude, longitude = longitude, googlePlaceId = discoveredPlaceId,
                onDismiss = { customLatitude = null; customLongitude = null; discoveredPlaceId = null },
                onConfirm = { restaurant ->
                    select(restaurant, moveCamera = true)
                    discoveredPlaceId = null
                    customLatitude = null
                    customLongitude = null
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapLegend(showList: Boolean, onToggleList: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    FlowRow(
        modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf(
            SavedMarkerColor to R.string.map_status_saved,
            VisitedMarkerColor to R.string.map_status_visited,
            SavedVisitedMarkerColor to R.string.map_status_both
        ).forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(10.dp).background(color, MaterialTheme.shapes.small))
                Text(stringResource(label), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    IconButton(onClick = onToggleList) {
        Icon(painterResource(if (showList) R.drawable.ic_map else R.drawable.ic_list),
            stringResource(if (showList) R.string.map_title else R.string.a11y_places_list))
    }
    }
}


@Composable
private fun CustomRestaurantDialog(
    latitude: Double, longitude: Double,
    onDismiss: () -> Unit, onConfirm: (RestaurantUi) -> Unit, googlePlaceId: String? = null
) {
    var name by rememberSaveable(latitude, longitude) { mutableStateOf("") }
    var address by rememberSaveable(latitude, longitude) { mutableStateOf("") }
    val id = rememberSaveable(latitude, longitude, googlePlaceId) { googlePlaceId?.let { "google:$it" } ?: "custom:${UUID.randomUUID()}" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.map_custom_place_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(if (googlePlaceId == null) R.string.map_custom_place_hint else R.string.discovery_diary_label))
                if (googlePlaceId != null) {
                    var showInfo by rememberSaveable { mutableStateOf(false) }
                    BistroTextButton(onClick = { showInfo = true }) { Text(stringResource(R.string.discovery_place_info)) }
                    if (showInfo) GoogleRestaurantInfoDialog(googlePlaceId, onDismiss = { showInfo = false })
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(stringResource(R.string.restaurant_label)) }, singleLine = true
                )
                OutlinedTextField(
                    value = address, onValueChange = { address = it },
                    label = { Text(stringResource(R.string.map_address_label)) }, minLines = 2
                )
            }
        },
        confirmButton = {
            BistroTextButton(enabled = name.isNotBlank(), onClick = {
                onConfirm(RestaurantUi(id, name.trim(), latitude, longitude, address.trim()))
            }) { Text(stringResource(R.string.map_use_place)) }
        },
        dismissButton = { BistroTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Suppress("DEPRECATION")
private fun hasMapApiKey(context: Context): Boolean = runCatching {
    val metadata = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA).metaData
    val value = metadata?.getString("com.google.android.geo.API_KEY").orEmpty()
    value.isNotBlank() && value != "YOUR_API_KEY" && value != "DEFAULT_API_KEY"
}.getOrDefault(false)
