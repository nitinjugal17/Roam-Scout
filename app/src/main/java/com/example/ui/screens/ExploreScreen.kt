package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PlaceEntity
import com.example.data.local.SummaryEntity
import com.example.data.model.AppPreferences
import com.example.data.model.FoodSpecsCatalog
import com.example.data.model.NetworkStatus
import com.example.data.model.ScoutProgress
import com.example.ui.ExploreFilter
import com.example.ui.Formatters
import com.example.ui.components.AutoSummaryHeroCard
import com.example.ui.components.CustomFoodSpecDialog
import com.example.ui.components.GuardedDrawableImage
import com.example.ui.components.PlaceCard
import com.example.ui.components.StatusPill

@Composable
fun ExploreScreen(
    prefs: AppPreferences,
    networkStatus: NetworkStatus,
    places: List<PlaceEntity>,
    totalPlaces: Int,
    summary: SummaryEntity?,
    selectedFilter: ExploreFilter,
    searchQuery: String,
    scoutProgress: ScoutProgress,
    onSelectFilter: (ExploreFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenAreaPicker: () -> Unit,
    onToggleOffline: () -> Unit,
    onScanArea: () -> Unit,
    onDeepScout: () -> Unit,
    onToggleFoodSpec: (String) -> Unit,
    onSaveCustomFoodKeyword: (String) -> Unit,
    onPlaceClick: (String) -> Unit,
    onToggleSave: (String, Boolean) -> Unit,
    tourModeActive: Boolean = false,
    onOpenTourMode: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showCustomFoodDialog by remember { mutableStateOf(false) }

    if (showCustomFoodDialog) {
        CustomFoodSpecDialog(
            currentKeyword = prefs.customFoodKeyword,
            onSave = onSaveCustomFoodKeyword,
            onDismiss = { showCustomFoodDialog = false }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Hero Editorial Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
            ) {
                GuardedDrawableImage(
                    drawableRes = R.drawable.img_hero_atlas,
                    contentDescription = "Roam Scout scenic coastal atlas banner",
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x66062B2F),
                                    Color(0xCC062B2F)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Roam Scout",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Obscura sandbox · local LLM digest",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = onOpenTourMode,
                                shape = RoundedCornerShape(999.dp),
                                color = if (tourModeActive) MaterialTheme.colorScheme.error else Color.White.copy(alpha = 0.22f),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("explore_tour_mode_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Route,
                                        contentDescription = "Open Tour Mode",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (tourModeActive) "Live Tour" else "Tour",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                }
                            }
                            StatusPill(
                                isOffline = networkStatus.effectiveOffline,
                                forcedOffline = prefs.offlineMode,
                                onClick = onToggleOffline
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onOpenAreaPicker,
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("area_picker_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EditLocationAlt,
                                    contentDescription = "Change approximate area",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = prefs.centerLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFF102022),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Approx. ${Formatters.distance(prefs.radiusKm, prefs.distanceUnit)} radius",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF3F5254)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onDeepScout,
                            enabled = !scoutProgress.isScanning,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("deep_scout_button")
                        ) {
                            if (scoutProgress.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSecondary
                                )
                            } else {
                                Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Scout")
                        }
                    }
                }
            }
        }

        // Offline notice banner
        item {
            AnimatedVisibility(visible = networkStatus.effectiveOffline) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Offline mode — showing $totalPlaces cached place(s) and local summaries.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiary
                        )
                    }
                }
            }
        }

        // Active scan progress bar
        item {
            AnimatedVisibility(visible = scoutProgress.isScanning) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = scoutProgress.activeTask.ifBlank { "Scanning area..." },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (scoutProgress.totalJobs > 0) {
                            Text(
                                text = "${scoutProgress.completedJobs}/${scoutProgress.totalJobs}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (scoutProgress.totalJobs > 0) {
                        LinearProgressIndicator(
                            progress = {
                                (scoutProgress.completedJobs.toFloat() / scoutProgress.totalJobs.toFloat()).coerceIn(0f, 1f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        // Auto-Summary Hero Card (ALWAYS shown!)
        item {
            AutoSummaryHeroCard(
                summary = summary,
                areaLabel = prefs.centerLabel,
                activeSpecs = prefs.activeFoodSpecs,
                customKeyword = prefs.customFoodKeyword,
                isOffline = networkStatus.effectiveOffline,
                isScanning = scoutProgress.isScanning,
                onRefreshClick = onDeepScout,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Filter sights, cuisines, or dishes…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear filter")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("explore_search_input")
            )
            Spacer(Modifier.height(10.dp))
        }

        // Category Filter Row
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ExploreFilter.entries) { filter ->
                    val selected = filter == selectedFilter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("filter_chip_${filter.name.lowercase()}")
                    )
                }
            }
        }

        // Food Specification Chips Row
        item {
            Column(modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Food specifications (checks menus & reviews automatically)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = prefs.customFoodKeyword.isNotBlank(),
                            onClick = { showCustomFoodDialog = true },
                            label = {
                                Text(prefs.customFoodKeyword.ifBlank { "Custom dish" })
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("custom_food_spec_chip")
                        )
                    }
                    items(FoodSpecsCatalog.presets) { spec ->
                        val active = spec in prefs.activeFoodSpecs
                        FilterChip(
                            selected = active,
                            onClick = { onToggleFoodSpec(spec) },
                            label = { Text(spec) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        // Section Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${places.size} Nearby ${selectedFilter.label}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!networkStatus.effectiveOffline) {
                    OutlinedButton(
                        onClick = onScanArea,
                        enabled = !scoutProgress.isScanning,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("scan_area_button")
                    ) {
                        Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
            }
        }

        if (places.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.TravelExplore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (selectedFilter == ExploreFilter.SAVED) "No saved places yet" else "No matching places cached",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (selectedFilter == ExploreFilter.SAVED) {
                            "Bookmark landmarks or restaurants to keep them pinned for offline travel."
                        } else {
                            "Tap Scan Area while online or adjust your approximate area radius and food filters."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (!networkStatus.effectiveOffline && selectedFilter != ExploreFilter.SAVED) {
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onScanArea,
                            enabled = !scoutProgress.isScanning,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Scan ${prefs.centerLabel}")
                        }
                    }
                }
            }
        } else {
            items(places, key = { it.id }) { place ->
                PlaceCard(
                    place = place,
                    unit = prefs.distanceUnit,
                    activeSpecs = prefs.activeFoodSpecs,
                    onClick = { onPlaceClick(place.id) },
                    onToggleSave = { onToggleSave(place.id, place.isSaved) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                )
            }
        }
    }
}
