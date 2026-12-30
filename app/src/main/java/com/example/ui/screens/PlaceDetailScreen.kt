package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Streetview
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ItineraryItemEntity
import com.example.data.local.MenuItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.ReviewSnippetEntity
import com.example.data.local.SummaryEntity
import com.example.data.local.TripEntity
import com.example.data.model.AppPreferences
import com.example.data.model.NetworkStatus
import com.example.data.model.SummaryEngine
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.ui.Formatters
import com.example.ui.components.GuardedDrawableImage
import com.example.ui.components.PlaceTypeBadge
import com.example.ui.components.SandboxBrowserDialog
import com.example.ui.components.ScheduleStopBottomSheet
import com.example.ui.components.StreetViewExplorerSheet
import com.example.ui.components.StreetViewTarget
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import com.example.ui.theme.WarningGold
import com.example.ui.theme.WarningGoldContainer
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceDetailScreen(
    place: PlaceEntity?,
    menus: List<MenuItemEntity>,
    reviews: List<ReviewSnippetEntity>,
    summary: SummaryEntity?,
    prefs: AppPreferences,
    networkStatus: NetworkStatus,
    trips: List<TripEntity> = emptyList(),
    activeTrip: TripEntity? = null,
    selectedDayIndex: Int = 1,
    scheduledSlots: List<ItineraryItemEntity> = emptyList(),
    onBack: () -> Unit,
    onToggleSave: (String, Boolean) -> Unit,
    onRunObscuraCheck: (String) -> Unit,
    onRegenerateSummary: (String) -> Unit,
    onScheduleStop: (
        existingId: Long,
        tripId: Long?,
        dayIndex: Int,
        placeId: String?,
        title: String,
        category: String,
        subType: String,
        startMinuteOfDay: Int,
        endMinuteOfDay: Int,
        notes: String,
        reminderEnabled: Boolean,
        reminderMinutesBefore: Int
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var sandboxUrl by remember { mutableStateOf<String?>(null) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var showStreetView by remember { mutableStateOf(false) }

    if (place == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Place not found in cache.")
        }
        return
    }

    if (sandboxUrl != null) {
        SandboxBrowserDialog(
            url = sandboxUrl!!,
            title = place.name,
            stealthProfile = prefs.stealthProfile,
            isolateCookies = prefs.isolateCookiesPerRun,
            onDismiss = { sandboxUrl = null }
        )
    }

    if (showScheduleSheet) {
        ScheduleStopBottomSheet(
            trips = trips,
            initialTrip = activeTrip,
            initialDayIndex = selectedDayIndex,
            places = listOf(place),
            preselectedPlace = place,
            onSave = onScheduleStop,
            onDismiss = { showScheduleSheet = false }
        )
    }

    if (showStreetView) {
        StreetViewExplorerSheet(
            initialTarget = StreetViewTarget.fromPlace(place),
            upcomingTargets = emptyList(),
            isOffline = networkStatus.effectiveOffline,
            onDismiss = { showStreetView = false }
        )
    }

    val isFood = place.category == "FOOD"
    val bannerRes = if (isFood) R.drawable.img_food_banner else R.drawable.img_landmark_banner

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 36.dp)
    ) {
        // Banner Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                GuardedDrawableImage(
                    drawableRes = bannerRes,
                    contentDescription = place.name,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x55000000), Color.Transparent, Color(0xCC0C2023))
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("detail_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f)
                    ) {
                        IconButton(
                            onClick = { onToggleSave(place.id, place.isSaved) },
                            modifier = Modifier.testTag("detail_save_button")
                        ) {
                            Icon(
                                imageVector = if (place.isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = "Save place",
                                tint = if (place.isSaved) Color(0xFFF6B26B) else Color.White
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    PlaceTypeBadge(
                        category = place.category,
                        subType = if (place.cuisine.isNotBlank()) "${place.subType} · ${place.cuisine}" else place.subType
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "${Formatters.distance(place.distanceKm, prefs.distanceUnit)} · Signal ${String.format(Locale.US, "%.1f", place.ratingSignal)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }

        // Action Bar
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showScheduleSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("detail_schedule_button")
                    ) {
                        Icon(Icons.Rounded.EventNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (scheduledSlots.isEmpty()) "Add to Itinerary" else "Schedule Again")
                    }

                    if (place.website.isNotBlank()) {
                        OutlinedButton(
                            onClick = { sandboxUrl = place.website },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("detail_open_sandbox_button")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = "Open in sandbox browser", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Inspect")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onRunObscuraCheck(place.id) },
                        enabled = !networkStatus.effectiveOffline,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("detail_run_obscura_button")
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFood) "Menu & Reviews" else "Obscura Check")
                    }

                    OutlinedButton(
                        onClick = {
                            GoogleMapsIntentHelper.openPlaceOrArea(
                                context = context,
                                name = place.name,
                                address = place.address,
                                lat = place.lat,
                                lon = place.lon
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("detail_open_gmaps_button")
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = "Open in installed Google Maps app", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Maps")
                    }

                    androidx.compose.material3.FilledTonalIconButton(
                        onClick = { showStreetView = true },
                        modifier = Modifier.testTag("detail_street_view_button")
                    ) {
                        Icon(Icons.Rounded.Streetview, contentDescription = "Live Street View & Aerial Z18")
                    }

                    androidx.compose.material3.FilledTonalIconButton(
                        onClick = {
                            GoogleMapsIntentHelper.openDirections(
                                context = context,
                                name = place.name,
                                lat = place.lat,
                                lon = place.lon
                            )
                        },
                        modifier = Modifier.testTag("detail_directions_button")
                    ) {
                        Icon(Icons.Rounded.Directions, contentDescription = "Directions in Google Maps")
                    }
                }

                if (scheduledSlots.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            scheduledSlots.forEach { slot ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Day ${slot.dayIndex} · ${Formatters.formatMinuteOfDay(slot.startMinuteOfDay)} – ${Formatters.formatMinuteOfDay(slot.endMinuteOfDay)}${if (slot.reminderEnabled) " (${Formatters.reminderLabel(slot.reminderMinutesBefore)})" else ""}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Metadata card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (place.address.isNotBlank()) {
                        MetaRow(Icons.Rounded.Language, place.address)
                    }
                    if (place.openingHours.isNotBlank()) {
                        MetaRow(Icons.Rounded.Schedule, place.openingHours)
                    }
                    if (place.phone.isNotBlank()) {
                        MetaRow(Icons.Rounded.Phone, place.phone)
                    }
                    MetaRow(
                        Icons.Rounded.Star,
                        String.format(Locale.US, "Coords: %.5f, %.5f · Cached %s", place.lat, place.lon, Formatters.relativeTime(place.lastSyncedAt))
                    )
                    if (place.dietaryTags.isNotBlank()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            place.dietaryTags.split(",").filter { it.isNotBlank() }.forEach { tag ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = tag.trim(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // Automatic Summary Digest Card
        item {
            val isLlm = summary?.engineUsed == SummaryEngine.MEDIAPIPE_LLM.name
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("place_summary_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Automatic Summary", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isLlm) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = if (isLlm) "MediaPipe LLM" else "On-Device",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = summary?.overview ?: place.shortDescription,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    val pros = summary?.pros?.lines()?.filter { it.isNotBlank() }.orEmpty()
                    if (pros.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        pros.forEach { p ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = PositiveEmerald, modifier = Modifier.size(16.dp))
                                Text(p, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    val cons = summary?.cons?.lines()?.filter { it.isNotBlank() }.orEmpty()
                    if (cons.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        cons.forEach { c ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                                Icon(Icons.Rounded.ThumbDown, contentDescription = null, tint = WarningGold, modifier = Modifier.size(16.dp))
                                Text(c, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (!summary?.foodSpecMatch.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = summary?.foodSpecMatch.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onRegenerateSummary(place.id) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("regenerate_place_summary_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Re-summarize Locally")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Recent Menus Section
        if (isFood || menus.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.RestaurantMenu, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text("Recent Menu (${menus.size})", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            if (menus.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = if (place.website.isBlank()) {
                                "No menu URL is listed on OpenStreetMap for this venue yet. Run Obscura Check to search public web references."
                            } else {
                                "No menu items extracted yet. Tap 'Check Menu & Reviews' while online to scan the venue website inside the sandbox."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(menus, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    buildString {
                                        append(item.section)
                                        if (item.dietaryTags.isNotBlank()) append(" · ${item.dietaryTags.replace(",", ", ")}")
                                        append(" · ${Formatters.relativeTime(item.extractedAt)}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (item.priceText.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = item.priceText,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
        }

        // Collated Reviews & Web Context
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.RateReview, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Collated Reviews & Web Sources (${reviews.size})", style = MaterialTheme.typography.titleMedium)
            }
        }

        if (reviews.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "No web or community reviews cached yet. Tap Run Obscura Check to pull Wikipedia, Wikivoyage, official site snippets, and community posts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(reviews, key = { it.id }) { rev ->
                val isPositive = rev.sentiment >= 0.1f
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isGoogleSource = rev.sourceName.contains("Google", ignoreCase = true)
                            Surface(
                                color = if (isGoogleSource) PositiveEmeraldContainer else MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = rev.sourceName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isGoogleSource) PositiveEmerald else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                color = if (isPositive) PositiveEmeraldContainer else WarningGoldContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPositive) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbDown,
                                        contentDescription = null,
                                        tint = if (isPositive) PositiveEmerald else WarningGold,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = rev.rating?.let { String.format(Locale.US, "%.1f/5", it) }
                                            ?: if (isPositive) "Positive" else "Mixed/Note",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isPositive) PositiveEmerald else WarningGold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = rev.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (rev.sourceUrl.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = { sandboxUrl = rev.sourceUrl },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open source in sandbox")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
