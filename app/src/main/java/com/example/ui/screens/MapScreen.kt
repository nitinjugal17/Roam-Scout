package com.example.ui.screens

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Streetview
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.PlaceEntity
import com.example.data.model.AppPreferences
import com.example.data.model.NetworkStatus
import com.example.data.model.TileCacheProgress
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.remote.MapLayerType
import com.example.data.remote.OsmTileCacheHelper
import com.example.ui.Formatters
import com.example.ui.components.GoogleMapsEmbedView
import com.example.ui.components.PlaceTypeBadge
import com.example.ui.components.PlaceTypeDot
import com.example.ui.components.PlaceTypeVisuals
import com.example.ui.components.StreetViewExplorerSheet
import com.example.ui.components.StreetViewTarget
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun MapScreen(
    prefs: AppPreferences,
    networkStatus: NetworkStatus,
    places: List<PlaceEntity>,
    scheduledPlaceIds: Set<String> = emptySet(),
    tileCacheProgress: TileCacheProgress,
    onMoveCenter: (Double, Double, String) -> Unit,
    onRadiusChange: (Double) -> Unit,
    onOpenAreaPicker: () -> Unit,
    onUseRecentLocation: () -> Unit,
    onCacheAreaOffline: () -> Unit,
    onOpenPlace: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedPlace by remember { mutableStateOf<PlaceEntity?>(null) }
    var radiusSlider by remember(prefs.radiusKm) { mutableFloatStateOf(prefs.radiusKm.toFloat()) }

    // Default to native crisp Street Detail tiles so the map is ALWAYS visible immediately (no blank WebView)
    var activeLayer by remember { mutableStateOf(MapLayerType.STREET) }
    val useGoogleMaps = activeLayer == MapLayerType.GOOGLE_LIVE && !networkStatus.effectiveOffline
    var currentZoom by remember { mutableDoubleStateOf(14.5) }
    var showZoomPresets by remember { mutableStateOf(false) }
    var streetViewTarget by remember { mutableStateOf<StreetViewTarget?>(null) }

    // Advanced map filter state: empty categories = all shown
    var selectedCategories by remember { mutableStateOf(emptySet<String>()) }
    var onlyBookmarkedItinerary by remember { mutableStateOf(false) }

    val primaryColorInt = MaterialTheme.colorScheme.primary.toArgb()
    val secondaryColorInt = MaterialTheme.colorScheme.secondary.toArgb()
    val centerColorInt = MaterialTheme.colorScheme.tertiary.toArgb()
    val bookmarkColorInt = PositiveEmerald.toArgb()

    val isFilterActive = selectedCategories.isNotEmpty() || onlyBookmarkedItinerary

    val touristCount = remember(places, onlyBookmarkedItinerary, scheduledPlaceIds) {
        places.count { p ->
            p.category == "TOURIST" &&
                (!onlyBookmarkedItinerary || p.isSaved || p.id in scheduledPlaceIds)
        }
    }
    val foodCount = remember(places, onlyBookmarkedItinerary, scheduledPlaceIds) {
        places.count { p ->
            p.category == "FOOD" &&
                (!onlyBookmarkedItinerary || p.isSaved || p.id in scheduledPlaceIds)
        }
    }
    val pitStopsCount = remember(places, onlyBookmarkedItinerary, scheduledPlaceIds) {
        places.count { p ->
            PlaceTypeVisuals.isPitStop(p.category) &&
                (!onlyBookmarkedItinerary || p.isSaved || p.id in scheduledPlaceIds)
        }
    }
    val bookmarkedItineraryCount = remember(places, selectedCategories, scheduledPlaceIds) {
        places.count { p ->
            val catOk = selectedCategories.isEmpty() || p.category in selectedCategories ||
                ("PIT_STOPS" in selectedCategories && PlaceTypeVisuals.isPitStop(p.category))
            catOk && (p.isSaved || p.id in scheduledPlaceIds)
        }
    }

    val visiblePlaces = remember(places, selectedCategories, onlyBookmarkedItinerary, scheduledPlaceIds) {
        places.filter { p ->
            val catOk = selectedCategories.isEmpty() ||
                p.category in selectedCategories ||
                ("PIT_STOPS" in selectedCategories && PlaceTypeVisuals.isPitStop(p.category))
            val bookmarkOk = !onlyBookmarkedItinerary || p.isSaved || p.id in scheduledPlaceIds
            catOk && bookmarkOk
        }
    }

    LaunchedEffect(visiblePlaces) {
        val current = selectedPlace
        if (current != null && visiblePlaces.none { it.id == current.id }) {
            selectedPlace = null
        }
    }

    val estTiles = remember(prefs.centerLat, prefs.centerLon, radiusSlider, prefs.cacheMinZoom, prefs.cacheMaxZoom) {
        val box = OsmTileCacheHelper.boundingBoxForRadius(prefs.centerLat, prefs.centerLon, radiusSlider.toDouble())
        OsmTileCacheHelper.estimateTileCount(box, prefs.cacheMinZoom, prefs.cacheMaxZoom)
    }

    val mapView = remember {
        MapView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setTileSource(OsmTileCacheHelper.tileSourceFor(MapLayerType.STREET))
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            minZoomLevel = 3.0
            maxZoomLevel = 20.0
            setUseDataConnection(!networkStatus.effectiveOffline)
            controller.setZoom(14.5)
            controller.setCenter(GeoPoint(prefs.centerLat, prefs.centerLon))
            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean = false
                override fun onZoom(event: ZoomEvent?): Boolean {
                    event?.zoomLevel?.let { currentZoom = it }
                    return false
                }
            })
            onResume()
        }
    }

    LaunchedEffect(activeLayer) {
        if (activeLayer != MapLayerType.GOOGLE_LIVE) {
            val source = OsmTileCacheHelper.tileSourceFor(activeLayer)
            mapView.setTileSource(source)
            mapView.maxZoomLevel = source.maximumZoomLevel.toDouble()
            if (currentZoom > source.maximumZoomLevel) {
                mapView.controller.setZoom(source.maximumZoomLevel.toDouble())
                currentZoom = source.maximumZoomLevel.toDouble()
            }
            mapView.invalidate()
        }
    }

    LaunchedEffect(prefs.centerLat, prefs.centerLon) {
        mapView.controller.animateTo(GeoPoint(prefs.centerLat, prefs.centerLon))
    }

    LaunchedEffect(networkStatus.effectiveOffline) {
        if (networkStatus.effectiveOffline && activeLayer == MapLayerType.GOOGLE_LIVE) {
            activeLayer = MapLayerType.STREET
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    // Street View & Future Area Explorer Bottom Sheet
    streetViewTarget?.let { target ->
        val upcoming = remember(visiblePlaces, target.id) {
            visiblePlaces
                .sortedBy { it.distanceKm }
                .take(15)
                .map { StreetViewTarget.fromPlace(it) }
        }
        StreetViewExplorerSheet(
            initialTarget = target,
            upcomingTargets = upcoming,
            isOffline = networkStatus.effectiveOffline,
            onDismiss = { streetViewTarget = null }
        )
    }

    fun applyZoom(newZoom: Double) {
        val maxZ = if (useGoogleMaps) 20.0 else OsmTileCacheHelper.tileSourceFor(activeLayer).maximumZoomLevel.toDouble()
        val clamped = newZoom.coerceIn(3.0, maxZ)
        currentZoom = clamped
        if (!useGoogleMaps) {
            mapView.controller.animateTo(mapView.mapCenter, clamped, 220L)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (useGoogleMaps) {
            val focusLat = selectedPlace?.lat ?: prefs.centerLat
            val focusLon = selectedPlace?.lon ?: prefs.centerLon
            val focusLabel = selectedPlace?.name ?: prefs.centerLabel
            GoogleMapsEmbedView(
                centerLat = focusLat,
                centerLon = focusLon,
                queryLabel = focusLabel,
                zoom = currentZoom.roundToInt().coerceIn(4, 20),
                langCode = prefs.baseLanguageCode,
                onSwitchToNativeMap = { activeLayer = MapLayerType.STREET },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = { mapView },
                update = { mv ->
                    mv.setUseDataConnection(!networkStatus.effectiveOffline)
                    mv.overlays.clear()

                // Tap/long-press listener to reposition approximate area center
                mv.overlays.add(
                    MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                            selectedPlace = null
                            return false
                        }

                        override fun longPressHelper(p: GeoPoint?): Boolean {
                            if (p != null) {
                                onMoveCenter(p.latitude, p.longitude, String.format("%.3f, %.3f", p.latitude, p.longitude))
                                return true
                            }
                            return false
                        }
                    })
                )

                // Approximate area radius polygon
                val centerGeo = GeoPoint(prefs.centerLat, prefs.centerLon)
                val circlePoints = Polygon.pointsAsCircle(centerGeo, radiusSlider * 1000.0)
                val areaCircle = Polygon(mv).apply {
                    points = circlePoints
                    fillPaint.color = AndroidColor.argb(38, 0, 109, 119)
                    outlinePaint.color = AndroidColor.rgb(0, 109, 119)
                    outlinePaint.strokeWidth = 4f
                    outlinePaint.style = Paint.Style.STROKE
                    title = "Approx. Area (${prefs.centerLabel})"
                }
                mv.overlays.add(areaCircle)

                // Center pin
                val centerMarker = Marker(mv).apply {
                    position = centerGeo
                    title = prefs.centerLabel
                    snippet = "Long-press anywhere to move center"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createCircleDrawable(centerColorInt, AndroidColor.WHITE, 28, strokeWidth = 4)
                }
                mv.overlays.add(centerMarker)

                // Filtered place pins with unified color-coded place-type indicators
                visiblePlaces.forEach { place ->
                    val style = PlaceTypeVisuals.forPlace(place.category, place.subType)
                    val isBookmarkedOrPlanned = place.isSaved || place.id in scheduledPlaceIds
                    val pinColor = style.colorInt()
                    val strokeColor = if (isBookmarkedOrPlanned) bookmarkColorInt else AndroidColor.WHITE
                    val strokePx = if (isBookmarkedOrPlanned) 6 else 4
                    val sizePx = if (isBookmarkedOrPlanned) 40 else 34
                    val marker = Marker(mv).apply {
                        position = GeoPoint(place.lat, place.lon)
                        title = place.name
                        snippet = when {
                            place.id in scheduledPlaceIds -> "${place.subType} · In Itinerary"
                            place.isSaved -> "${place.subType} · Bookmarked"
                            else -> place.subType
                        }
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createCircleDrawable(pinColor, strokeColor, sizePx, strokeWidth = strokePx)
                        setOnMarkerClickListener { _, _ ->
                            selectedPlace = place
                            true
                        }
                    }
                    mv.overlays.add(marker)
                }

                mv.invalidate()
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("osmdroid_map_view")
            )
        }

        // Top Search Pill, Recenter & Advanced Filter Chips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenAreaPicker,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("map_area_search_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prefs.centerLabel,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isFilterActive) {
                                    "Showing ${visiblePlaces.size} of ${places.size} pins · Long-press to move"
                                } else {
                                    "Long-press map to move · ${places.size} pins"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                FilledTonalIconButton(
                    onClick = {
                        onUseRecentLocation()
                        mapView.controller.animateTo(GeoPoint(prefs.centerLat, prefs.centerLon))
                    },
                    modifier = Modifier.testTag("map_recenter_button")
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = "Center on recent location")
                }
            }

            // Map Layer Switcher (Street / Roads / Satellite / Topo / Google) + Advanced Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("map_layer_chips_row")
            ) {
                items(MapLayerType.entries.size) { idx ->
                    val layer = MapLayerType.entries[idx]
                    val isSelected = activeLayer == layer
                    val isEnabled = layer != MapLayerType.GOOGLE_LIVE || !networkStatus.effectiveOffline
                    FilterChip(
                        selected = isSelected,
                        enabled = isEnabled,
                        onClick = { activeLayer = layer },
                        label = { Text(layer.shortLabel) },
                        leadingIcon = if (idx == 0) {
                            {
                                Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        } else null,
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            selectedContainerColor = if (layer == MapLayerType.GOOGLE_LIVE) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_layer_${layer.name.lowercase()}")
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("map_filter_chips_row")
            ) {

                item {
                    FilterChip(
                        selected = !isFilterActive,
                        onClick = {
                            selectedCategories = emptySet()
                            onlyBookmarkedItinerary = false
                        },
                        label = { Text("All (${places.size})") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.FilterList,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = !isFilterActive,
                            borderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_filter_all")
                    )
                }

                item {
                    val isSelected = "TOURIST" in selectedCategories
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val next = if (isSelected) selectedCategories - "TOURIST" else selectedCategories + "TOURIST"
                            selectedCategories = if (next.size == 2) emptySet() else next
                        },
                        label = { Text("Sights ($touristCount)") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Place,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            iconColor = MaterialTheme.colorScheme.primary,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_filter_tourist")
                    )
                }

                item {
                    val isSelected = "FOOD" in selectedCategories
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val next = if (isSelected) selectedCategories - "FOOD" else selectedCategories + "FOOD"
                            selectedCategories = if (next.size == 2) emptySet() else next
                        },
                        label = { Text("Restaurants ($foodCount)") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Restaurant,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            iconColor = MaterialTheme.colorScheme.secondary,
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_filter_food")
                    )
                }

                item {
                    val isSelected = "PIT_STOPS" in selectedCategories
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedCategories = if (isSelected) selectedCategories - "PIT_STOPS" else selectedCategories + "PIT_STOPS"
                        },
                        label = { Text("Pit Stops ($pitStopsCount)") },
                        leadingIcon = {
                            Icon(
                                PlaceTypeVisuals.forPlace("WASHROOM").icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            selectedContainerColor = PlaceTypeVisuals.forPlace("WASHROOM").color,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_filter_pit_stops")
                    )
                }

                item {
                    FilterChip(
                        selected = onlyBookmarkedItinerary,
                        onClick = { onlyBookmarkedItinerary = !onlyBookmarkedItinerary },
                        label = { Text("Bookmarked ($bookmarkedItineraryCount)") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Bookmark,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            iconColor = PositiveEmerald,
                            selectedContainerColor = PositiveEmerald,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = onlyBookmarkedItinerary,
                            borderColor = PositiveEmerald.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_filter_bookmarked")
                    )
                }
            }
        }

        // Industrial Precision Zoom Rail + Live Street View Launcher (right side)
        val zoomInt = currentZoom.roundToInt()
        val zoomScaleLabel = when {
            zoomInt >= 19 -> "BLDG"
            zoomInt >= 17 -> "STREET"
            zoomInt >= 14 -> "AREA"
            zoomInt >= 11 -> "CITY"
            else -> "REGION"
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp, top = 70.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xE8101C22),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, Color(0x557BE3D9)),
                modifier = Modifier.testTag("industrial_zoom_rail")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    IconButton(
                        onClick = { applyZoom(currentZoom + 1.0) },
                        modifier = Modifier.testTag("map_zoom_in_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = Color.White)
                    }
                    Surface(
                        onClick = { showZoomPresets = !showZoomPresets },
                        color = Color(0xFF1B3A42),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .heightIn(min = 48.dp)
                            .testTag("map_zoom_level_badge")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Z$zoomInt",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF7BE3D9)
                            )
                            Text(
                                text = zoomScaleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD6E6E8)
                            )
                        }
                    }
                    IconButton(
                        onClick = { applyZoom(currentZoom - 1.0) },
                        modifier = Modifier.testTag("map_zoom_out_button")
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = Color.White)
                    }
                }
            }

            AnimatedVisibility(visible = showZoomPresets) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xE8101C22),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, Color(0x557BE3D9))
                ) {
                    Column(
                        modifier = Modifier.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            11.0 to "City",
                            14.0 to "Area",
                            17.0 to "Street",
                            19.0 to "Detail"
                        ).forEach { (presetZ, label) ->
                            val activePreset = zoomInt == presetZ.toInt()
                            Surface(
                                onClick = {
                                    applyZoom(presetZ)
                                    showZoomPresets = false
                                },
                                color = if (activePreset) Color(0xFF7BE3D9) else Color(0x33FFFFFF),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("zoom_preset_${label.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "$label Z${presetZ.toInt()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (activePreset) Color(0xFF0A1D24) else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Street View & Future Area Launcher
            Surface(
                onClick = {
                    val target = selectedPlace
                    streetViewTarget = if (target != null) {
                        StreetViewTarget.fromPlace(target)
                    } else {
                        StreetViewTarget(
                            id = "center_${prefs.centerLat}_${prefs.centerLon}",
                            name = prefs.centerLabel,
                            category = "TOURIST",
                            subType = "Area Focus",
                            lat = prefs.centerLat,
                            lon = prefs.centerLon,
                            distanceKm = 0.0
                        )
                    }
                },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("map_street_view_fab")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Streetview,
                        contentDescription = "Open live Street View & future area preview",
                        tint = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Bottom Area Control & Selected Place Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Empty Filter State Banner
            AnimatedVisibility(visible = isFilterActive && visiblePlaces.isEmpty() && places.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_empty_filter_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "No pins match active filters",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                selectedCategories = emptySet()
                                onlyBookmarkedItinerary = false
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Reset")
                        }
                    }
                }
            }

            // Selected Place preview card
            AnimatedVisibility(visible = selectedPlace != null) {
                selectedPlace?.let { place ->
                    val isFood = place.category == "FOOD"
                    val isScheduled = place.id in scheduledPlaceIds
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlace(place.id) }
                            .testTag("map_place_preview_card"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isScheduled || place.isSaved) PositiveEmerald.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val previewStyle = PlaceTypeVisuals.forPlace(place.category, place.subType)
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(previewStyle.containerColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = previewStyle.icon,
                                    contentDescription = previewStyle.label,
                                    tint = previewStyle.color
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                PlaceTypeBadge(category = place.category, subType = place.subType, compact = true)
                                Spacer(Modifier.height(2.dp))
                                Text(place.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${Formatters.distance(place.distanceKm, prefs.distanceUnit)} · ${place.reviewCount} sources",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isScheduled || place.isSaved) {
                                    Spacer(Modifier.height(4.dp))
                                    Surface(
                                        color = PositiveEmeraldContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isScheduled) Icons.Rounded.EventNote else Icons.Rounded.Bookmark,
                                                contentDescription = null,
                                                tint = PositiveEmerald,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = when {
                                                    isScheduled && place.isSaved -> "Bookmarked · In Itinerary"
                                                    isScheduled -> "In Itinerary"
                                                    else -> "Bookmarked"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PositiveEmerald
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = { streetViewTarget = StreetViewTarget.fromPlace(place) },
                                modifier = Modifier.testTag("map_preview_street_view")
                            ) {
                                Icon(Icons.Rounded.Streetview, contentDescription = "Live Street View", tint = MaterialTheme.colorScheme.secondary)
                            }
                            IconButton(
                                onClick = {
                                    GoogleMapsIntentHelper.openPlaceOrArea(
                                        context = context,
                                        name = place.name,
                                        address = place.address,
                                        lat = place.lat,
                                        lon = place.lon
                                    )
                                },
                                modifier = Modifier.testTag("map_preview_open_gmaps")
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = "Open in Google Maps app", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { selectedPlace = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                            }
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Open details", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // In Google Maps mode, show quick place jump chips so users can focus Google Maps on any discovered sight/restaurant
            if (useGoogleMaps && !networkStatus.effectiveOffline && visiblePlaces.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(visiblePlaces.take(12).size) { idx ->
                        val p = visiblePlaces[idx]
                        val isSel = selectedPlace?.id == p.id
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedPlace = if (isSel) null else p },
                            label = {
                                Text(
                                    p.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                selectedContainerColor = if (p.category == "FOOD") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            // Radius & Offline Tile Caching Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item { PlaceTypeDot("TOURIST", "Sight") }
                            item { PlaceTypeDot("FOOD", "Dining") }
                            item { PlaceTypeDot("WASHROOM", "WC") }
                            item { PlaceTypeDot("FUEL", "Fuel") }
                            item { PlaceTypeDot("REST_AREA", "Rest") }
                            item { PlaceTypeDot("SHOPPING", "Shop") }
                            item { LegendRingDot(PositiveEmerald, "Saved") }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Radius ${Formatters.distance(radiusSlider.toDouble(), prefs.distanceUnit)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = radiusSlider,
                        onValueChange = { radiusSlider = it },
                        onValueChangeFinished = { onRadiusChange(radiusSlider.toDouble()) },
                        valueRange = 0.5f..15f,
                        modifier = Modifier.testTag("map_radius_slider")
                    )

                    AnimatedVisibility(visible = tileCacheProgress.isDownloading) {
                        Column(modifier = Modifier.padding(bottom = 8.dp)) {
                            Text(
                                tileCacheProgress.statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = {
                                    if (tileCacheProgress.tilesTotal > 0) {
                                        (tileCacheProgress.tilesDone.toFloat() / tileCacheProgress.tilesTotal).coerceIn(0f, 1f)
                                    } else 0f
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onCacheAreaOffline,
                            enabled = !tileCacheProgress.isDownloading && !networkStatus.effectiveOffline,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("cache_area_offline_button")
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (networkStatus.effectiveOffline) "Offline — cached map"
                                else "Cache Offline (~$estTiles)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!networkStatus.effectiveOffline) {
                            FilledTonalIconButton(
                                onClick = {
                                    val target = selectedPlace
                                    GoogleMapsIntentHelper.openPlaceOrArea(
                                        context = context,
                                        name = target?.name ?: prefs.centerLabel,
                                        address = target?.address.orEmpty(),
                                        lat = target?.lat ?: prefs.centerLat,
                                        lon = target?.lon ?: prefs.centerLon
                                    )
                                },
                                modifier = Modifier.testTag("map_open_gmaps_app_button")
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = "Open in installed Google Maps app")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun LegendRingDot(ringColor: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(11.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surface)
                .padding(0.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ringColor.copy(alpha = 0.25f),
                border = BorderStroke(2.dp, ringColor),
                modifier = Modifier.size(11.dp)
            ) {}
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private fun createCircleDrawable(
    fillColor: Int,
    strokeColor: Int,
    sizePx: Int,
    strokeWidth: Int = 4
): GradientDrawable {
    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fillColor)
        setStroke(strokeWidth, strokeColor)
        setSize(sizePx, sizePx)
    }
}
