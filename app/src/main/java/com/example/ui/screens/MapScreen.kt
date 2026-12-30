package com.example.ui.screens

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.net.Uri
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
import androidx.compose.material.icons.rounded.Search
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
import com.example.data.remote.OsmTileCacheHelper
import com.example.ui.Formatters
import com.example.ui.components.GoogleMapsEmbedView
import com.example.ui.components.PlaceTypeBadge
import com.example.ui.components.PlaceTypeDot
import com.example.ui.components.PlaceTypeVisuals
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.util.Locale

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

    // Map engine toggle: live keyless Google Maps when online, CartoDB Voyager offline cache map when offline
    var useGoogleMaps by remember { mutableStateOf(!networkStatus.effectiveOffline) }

    // Advanced map filter state: empty categories = both Sights & Restaurants shown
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
            setTileSource(OsmTileCacheHelper.VOYAGER_TILE_SOURCE)
            setMultiTouchControls(true)
            setUseDataConnection(!networkStatus.effectiveOffline)
            controller.setZoom(13.8)
            controller.setCenter(GeoPoint(prefs.centerLat, prefs.centerLon))
        }
    }

    LaunchedEffect(prefs.centerLat, prefs.centerLon) {
        mapView.controller.animateTo(GeoPoint(prefs.centerLat, prefs.centerLon))
    }

    LaunchedEffect(networkStatus.effectiveOffline) {
        if (networkStatus.effectiveOffline && useGoogleMaps) {
            useGoogleMaps = false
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

    Box(modifier = modifier.fillMaxSize()) {
        if (useGoogleMaps && !networkStatus.effectiveOffline) {
            val focusLat = selectedPlace?.lat ?: prefs.centerLat
            val focusLon = selectedPlace?.lon ?: prefs.centerLon
            val focusLabel = selectedPlace?.name ?: prefs.centerLabel
            val zoomLevel = when {
                selectedPlace != null -> 16
                radiusSlider <= 1.5f -> 15
                radiusSlider <= 4f -> 14
                radiusSlider <= 8f -> 13
                else -> 12
            }
            GoogleMapsEmbedView(
                centerLat = focusLat,
                centerLon = focusLon,
                queryLabel = focusLabel,
                zoom = zoomLevel,
                langCode = prefs.baseLanguageCode,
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

            // Map Mode Switcher + Advanced Layer Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("map_filter_chips_row")
            ) {
                item {
                    FilterChip(
                        selected = useGoogleMaps && !networkStatus.effectiveOffline,
                        enabled = !networkStatus.effectiveOffline,
                        onClick = { useGoogleMaps = !useGoogleMaps },
                        label = { Text(if (useGoogleMaps && !networkStatus.effectiveOffline) "Google Maps" else "Switch to Google") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Map,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            selectedContainerColor = MaterialTheme.colorScheme.tertiary,
                            selectedLabelColor = MaterialTheme.colorScheme.onTertiary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = !networkStatus.effectiveOffline,
                            selected = useGoogleMaps && !networkStatus.effectiveOffline,
                            borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_mode_google_chip")
                    )
                }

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
