package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RoamScoutApp
import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CachedAreaEntity
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ItineraryItemEntity
import com.example.data.local.MenuItemEntity
import com.example.data.local.PackingItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.ReviewSnippetEntity
import com.example.data.local.ScoutLogEntity
import com.example.data.local.SummaryEntity
import com.example.data.local.TravelNoteEntity
import com.example.data.local.TripEntity
import com.example.data.local.WeatherForecastEntity
import com.example.data.packing.PackingCatalog
import com.example.data.packing.PackingTemplate
import com.example.data.packing.SmartSuggestion
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.DistanceUnit
import com.example.data.model.LlmBackend
import com.example.data.model.ModelStatus
import com.example.data.model.NetworkStatus
import com.example.data.model.NominatimSuggestion
import com.example.data.model.ScoutProgress
import com.example.data.model.StealthProfile
import com.example.data.model.TileCacheProgress
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.remote.OsmTileCacheHelper
import com.example.data.remote.OverpassNominatimClient
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

enum class ExploreFilter(val label: String) {
    ALL("All"),
    TOURIST("Sights"),
    FOOD("Food"),
    SAVED("Saved")
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as RoamScoutApp).repository

    val preferences: StateFlow<AppPreferences> = repo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val networkStatus: StateFlow<NetworkStatus> = repo.networkStatus
    val modelStatus: StateFlow<ModelStatus> = repo.llmEngine.status
    val scoutProgress: StateFlow<ScoutProgress> = repo.scoutProgress
    val tileCacheProgress: StateFlow<TileCacheProgress> = repo.tileCacheProgress
    val allPlaces: StateFlow<List<PlaceEntity>> = repo.allPlaces
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cachedAreas: StateFlow<List<CachedAreaEntity>> = repo.cachedAreas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recentLogs: StateFlow<List<ScoutLogEntity>> = repo.recentLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val totalPlacesCount: StateFlow<Int> = repo.totalPlacesCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val totalMenusCount: StateFlow<Int> = repo.totalMenusCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val totalReviewsCount: StateFlow<Int> = repo.totalReviewsCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val allTrips: StateFlow<List<TripEntity>> = repo.allTrips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scheduledPlaceIds: StateFlow<Set<String>> = repo.scheduledPlaceIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _selectedTripId = MutableStateFlow<Long?>(null)
    val activeTrip: StateFlow<TripEntity?> = combine(allTrips, _selectedTripId) { trips, selectedId ->
        trips.firstOrNull { it.id == selectedId } ?: trips.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedDayIndex = MutableStateFlow(1)
    val selectedDayIndex: StateFlow<Int> = _selectedDayIndex.asStateFlow()

    val activeTripItems: StateFlow<List<ItineraryItemEntity>> = activeTrip
        .flatMapLatest { trip ->
            if (trip == null) kotlinx.coroutines.flow.flowOf(emptyList())
            else repo.observeItineraryForTrip(trip.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activePackingItems: StateFlow<List<PackingItemEntity>> = activeTrip
        .flatMapLatest { trip ->
            repo.observePackingItems(trip?.id ?: 0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeExpenses: StateFlow<List<ExpenseEntity>> = activeTrip
        .flatMapLatest { trip ->
            repo.observeExpenses(trip?.id ?: 0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currencyRates: StateFlow<List<CurrencyRateEntity>> = repo.currencyRates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExpenseCatalog.defaultCurrencies)

    val activeTravelNotes: StateFlow<List<TravelNoteEntity>> = activeTrip
        .flatMapLatest { trip ->
            repo.observeTravelNotes(trip?.id ?: 0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val weatherForecast: StateFlow<List<WeatherForecastEntity>> = preferences
        .flatMapLatest { p ->
            repo.observeWeatherForecast(p.centerLat, p.centerLon)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshingWeather = MutableStateFlow(false)
    val isRefreshingWeather: StateFlow<Boolean> = _isRefreshingWeather.asStateFlow()

    val packingSuggestions: StateFlow<List<SmartSuggestion>> = combine(
        activeTrip,
        activeTripItems,
        activePackingItems,
        cachedAreas
    ) { trip, stops, packing, areas ->
        PackingCatalog.generateSmartSuggestions(
            trip = trip,
            itineraryItems = stops,
            existingItems = packing,
            hasOfflineMapCached = areas.isNotEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val areaSummary: StateFlow<SummaryEntity?> = preferences
        .flatMapLatest { p ->
            val key = OverpassNominatimClient.makeAreaKey(p.centerLat, p.centerLon, p.radiusKm)
            repo.observeSummary("area:$key")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedFilter = MutableStateFlow(ExploreFilter.ALL)
    val selectedFilter: StateFlow<ExploreFilter> = _selectedFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _areaSuggestions = MutableStateFlow<List<NominatimSuggestion>>(emptyList())
    val areaSuggestions: StateFlow<List<NominatimSuggestion>> = _areaSuggestions.asStateFlow()

    private val _isSearchingArea = MutableStateFlow(false)
    val isSearchingArea: StateFlow<Boolean> = _isSearchingArea.asStateFlow()

    private val _tileCacheBytes = MutableStateFlow(0L)
    val tileCacheBytes: StateFlow<Long> = _tileCacheBytes.asStateFlow()

    private val _remoteProbeStatus = MutableStateFlow<String?>(null)
    val remoteProbeStatus: StateFlow<String?> = _remoteProbeStatus.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val activeAreaPlaces: StateFlow<List<PlaceEntity>> = combine(allPlaces, preferences) { places, prefs ->
        val generousRadius = maxOf(prefs.radiusKm * 1.5, prefs.radiusKm + 2.0)
        places.mapNotNull { p ->
            val dist = OverpassNominatimClient.distanceKm(prefs.centerLat, prefs.centerLon, p.lat, p.lon)
            if (dist <= generousRadius) p.copy(distanceKm = dist) else null
        }.sortedBy { it.distanceKm }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredPlaces: StateFlow<List<PlaceEntity>> = combine(
        allPlaces,
        selectedFilter,
        searchQuery,
        preferences
    ) { places, filter, query, prefs ->
        val specs = buildSet {
            addAll(prefs.activeFoodSpecs)
            if (prefs.customFoodKeyword.isNotBlank()) add(prefs.customFoodKeyword)
        }
        val generousRadius = maxOf(prefs.radiusKm * 1.5, prefs.radiusKm + 2.0)
        val scoped = places.mapNotNull { p ->
            val dist = OverpassNominatimClient.distanceKm(prefs.centerLat, prefs.centerLon, p.lat, p.lon)
            if (filter == ExploreFilter.SAVED || dist <= generousRadius) p.copy(distanceKm = dist) else null
        }
        scoped.filter { p ->
            val catOk = when (filter) {
                ExploreFilter.ALL -> true
                ExploreFilter.TOURIST -> p.category == "TOURIST"
                ExploreFilter.FOOD -> p.category == "FOOD"
                ExploreFilter.SAVED -> p.isSaved
            }
            val q = query.trim().lowercase(Locale.US)
            val queryOk = q.isEmpty() ||
                p.name.lowercase(Locale.US).contains(q) ||
                p.cuisine.lowercase(Locale.US).contains(q) ||
                p.subType.lowercase(Locale.US).contains(q) ||
                p.dietaryTags.lowercase(Locale.US).contains(q)
            val specOk = if (specs.isEmpty() || p.category == "TOURIST") true else {
                val hay = "${p.name} ${p.cuisine} ${p.dietaryTags} ${p.shortDescription}".lowercase(Locale.US)
                specs.any { hay.contains(it.lowercase(Locale.US)) }
            }
            catOk && queryOk && (filter == ExploreFilter.FOOD && specs.isNotEmpty()).let { strict ->
                if (strict) specOk else true
            }
        }.sortedWith(
            compareByDescending<PlaceEntity> { p ->
                if (specs.isEmpty() || p.category != "FOOD") false
                else specs.any { "${p.name} ${p.cuisine} ${p.dietaryTags}".contains(it, ignoreCase = true) }
            }.thenBy { it.distanceKm }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshStorageStats()
        viewModelScope.launch {
            val prefs = repo.preferencesFlow.first()
            if (prefs.llmModelPath.isNotBlank()) {
                repo.llmEngine.loadModelIfConfigured(prefs)
            }
            if (prefs.onboardingDone && prefs.autoDiscoverOnLaunch && !networkStatus.value.effectiveOffline) {
                val existing = repo.allPlaces.first()
                if (existing.isEmpty()) {
                    repo.discoverArea(deepScoutAfter = false)
                }
            }
        }
        viewModelScope.launch {
            repo.lastError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _snackbarEvents.tryEmit(err)
                    repo.clearError()
                }
            }
        }
        // Automatically ensure 5-day weather is cached when online & location changes
        viewModelScope.launch {
            preferences.collect {
                if (!networkStatus.value.effectiveOffline) {
                    repo.refreshWeatherForecast(force = false)
                }
            }
        }
    }

    fun refreshWeather(force: Boolean = true) {
        viewModelScope.launch {
            _isRefreshingWeather.value = true
            repo.refreshWeatherForecast(force = force)
                .onSuccess {
                    if (force && !networkStatus.value.effectiveOffline) {
                        _snackbarEvents.tryEmit("5-day weather forecast cached offline")
                    }
                }
                .onFailure {
                    if (force) _snackbarEvents.tryEmit(it.message ?: "Weather refresh unavailable")
                }
            _isRefreshingWeather.value = false
        }
    }

    fun observePlace(placeId: String): Flow<PlaceEntity?> = repo.observePlace(placeId)
    fun observeMenus(placeId: String): Flow<List<MenuItemEntity>> = repo.observeMenus(placeId)
    fun observeReviews(placeId: String): Flow<List<ReviewSnippetEntity>> = repo.observeReviews(placeId)
    fun observePlaceSummary(placeId: String): Flow<SummaryEntity?> = repo.observeSummary("place:$placeId")

    fun setFilter(filter: ExploreFilter) { _selectedFilter.value = filter }
    fun setSearchQuery(q: String) { _searchQuery.value = q }

    fun completeOnboardingAndDiscover(useLocation: Boolean) {
        viewModelScope.launch {
            repo.prefsRepo.setOnboardingDone(true)
            if (useLocation) {
                repo.fetchAndApplyRecentLocation()
                    .onFailure { _snackbarEvents.tryEmit(it.message ?: "Using default area center") }
            }
            repo.discoverArea(deepScoutAfter = false)
        }
    }

    fun isDeviceLocationEnabled(): Boolean = repo.isDeviceLocationEnabled()

    fun useRecentLocationAndScan() {
        viewModelScope.launch {
            repo.fetchAndApplyRecentLocation()
                .onSuccess { label ->
                    _snackbarEvents.tryEmit("Area set to $label")
                    repo.discoverArea(deepScoutAfter = false)
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Could not fetch recent location")
                }
        }
    }

    fun handleIncomingMapsIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_VIEW) return
        viewModelScope.launch {
            val shared = GoogleMapsIntentHelper.extractLocationFromIntent(intent) ?: return@launch
            repo.handleSharedGoogleMapsLocation(shared)
                .onSuccess { label ->
                    _snackbarEvents.tryEmit("Loaded from Google Maps: $label")
                    repo.discoverArea(deepScoutAfter = false)
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Could not parse shared Google Maps location")
                }
        }
    }

    fun searchAreaSuggestions(query: String) {
        if (query.trim().length < 2) {
            _areaSuggestions.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearchingArea.value = true
            repo.searchAreas(query)
                .onSuccess { _areaSuggestions.value = it }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Area search unavailable offline") }
            _isSearchingArea.value = false
        }
    }

    fun clearAreaSuggestions() { _areaSuggestions.value = emptyList() }

    fun applyAreaCenter(lat: Double, lon: Double, label: String, autoScan: Boolean = true) {
        viewModelScope.launch {
            val isRawCoords = label.isBlank() || label.trim().matches(Regex("-?\\d+(\\.\\d+)?,\\s*-?\\d+(\\.\\d+)?"))
            val resolvedLabel = if (isRawCoords) repo.reverseGeocodeLabel(lat, lon) else label.trim()
            repo.prefsRepo.setCenter(lat, lon, resolvedLabel)
            _areaSuggestions.value = emptyList()
            _snackbarEvents.tryEmit("Area set to $resolvedLabel")
            if (autoScan) {
                repo.discoverArea(deepScoutAfter = false)
            } else {
                repo.regenerateAreaSummary()
            }
        }
    }

    fun setRadiusKm(km: Double) {
        viewModelScope.launch {
            repo.prefsRepo.setRadiusKm(km)
            repo.regenerateAreaSummary()
        }
    }

    fun scanArea(deepScout: Boolean = false) {
        viewModelScope.launch {
            repo.discoverArea(deepScoutAfter = deepScout)
        }
    }

    fun runDeepScoutOnly() {
        viewModelScope.launch {
            repo.runDeepScout()
        }
    }

    fun scoutSinglePlace(placeId: String) {
        viewModelScope.launch {
            _snackbarEvents.tryEmit("Running Obscura sandbox check...")
            repo.scoutSinglePlace(placeId)
                .onSuccess { _snackbarEvents.tryEmit(it) }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Scan failed") }
        }
    }

    fun regeneratePlaceSummary(placeId: String) {
        viewModelScope.launch {
            repo.regeneratePlaceSummary(placeId)
            _snackbarEvents.tryEmit("Summary refreshed")
        }
    }

    fun toggleFoodSpec(spec: String) {
        viewModelScope.launch {
            repo.prefsRepo.toggleFoodSpec(spec)
            repo.regenerateAreaSummary()
        }
    }

    fun setCustomFoodKeyword(keyword: String) {
        viewModelScope.launch {
            repo.prefsRepo.setCustomFoodKeyword(keyword)
            repo.regenerateAreaSummary()
        }
    }

    fun toggleSaved(placeId: String, currentSaved: Boolean) {
        viewModelScope.launch {
            repo.toggleSaved(placeId, !currentSaved)
            _snackbarEvents.tryEmit(if (!currentSaved) "Saved for offline planning" else "Removed from saved")
        }
    }

    fun cacheCurrentAreaOffline() {
        viewModelScope.launch {
            repo.cacheCurrentAreaOffline()
                .onSuccess { _snackbarEvents.tryEmit("Downloading tiles for ${it.label}...") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Offline caching failed") }
            refreshStorageStats()
        }
    }

    fun deleteCachedArea(areaKey: String) {
        viewModelScope.launch {
            repo.deleteCachedArea(areaKey)
            refreshStorageStats()
        }
    }

    fun clearAllCache() {
        viewModelScope.launch {
            repo.clearAllCache()
            refreshStorageStats()
            _snackbarEvents.tryEmit("Cleared cached map tiles & places")
        }
    }

    fun clearLogs() {
        viewModelScope.launch { repo.clearLogs() }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _tileCacheBytes.value = OsmTileCacheHelper.currentTileCacheBytes()
            repo.llmEngine.refreshDeviceMetrics()
        }
    }

    suspend fun exportItineraryJson(): String = repo.exportItineraryJson()

    // --- Multi-Day Offline Itinerary Planner ---
    fun observeItineraryForPlace(placeId: String): Flow<List<ItineraryItemEntity>> =
        repo.observeItineraryForPlace(placeId)

    fun selectTrip(tripId: Long) {
        _selectedTripId.value = tripId
        _selectedDayIndex.value = 1
    }

    fun selectDayIndex(dayIndex: Int) {
        _selectedDayIndex.value = dayIndex.coerceAtLeast(1)
    }

    fun ensureDefaultTripAndSelect() {
        viewModelScope.launch {
            val id = repo.ensureDefaultTrip()
            if (_selectedTripId.value == null) _selectedTripId.value = id
        }
    }

    fun createTrip(title: String, areaLabel: String, startDateEpochDay: Long, dayCount: Int, notes: String = "") {
        viewModelScope.launch {
            val id = repo.createTrip(title, areaLabel, startDateEpochDay, dayCount, notes)
            _selectedTripId.value = id
            _selectedDayIndex.value = 1
            _snackbarEvents.tryEmit("Created \"$title\" ($dayCount days)")
        }
    }

    fun updateTrip(tripId: Long, title: String, areaLabel: String, startDateEpochDay: Long, dayCount: Int, notes: String = "") {
        viewModelScope.launch {
            repo.updateTrip(tripId, title, areaLabel, startDateEpochDay, dayCount, notes)
            if (_selectedDayIndex.value > dayCount) _selectedDayIndex.value = dayCount.coerceAtLeast(1)
            _snackbarEvents.tryEmit("Updated trip details")
        }
    }

    fun addDayToActiveTrip() {
        val trip = activeTrip.value ?: return
        viewModelScope.launch {
            val count = repo.addDayToTrip(trip.id)
            _selectedDayIndex.value = count
            _snackbarEvents.tryEmit("Added Day $count")
        }
    }

    fun deleteTrip(tripId: Long) {
        viewModelScope.launch {
            repo.deleteTrip(tripId)
            if (_selectedTripId.value == tripId) _selectedTripId.value = null
            _selectedDayIndex.value = 1
            _snackbarEvents.tryEmit("Deleted trip")
        }
    }

    fun scheduleStop(
        existingId: Long = 0L,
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
    ) {
        viewModelScope.launch {
            val targetTripId = tripId ?: repo.ensureDefaultTrip()
            val (_, alarmScheduled) = repo.scheduleItineraryItem(
                existingId = existingId,
                tripId = targetTripId,
                dayIndex = dayIndex,
                placeId = placeId,
                title = title,
                category = category,
                subType = subType,
                startMinuteOfDay = startMinuteOfDay,
                endMinuteOfDay = endMinuteOfDay,
                notes = notes,
                reminderEnabled = reminderEnabled,
                reminderMinutesBefore = reminderMinutesBefore
            )
            _selectedTripId.value = targetTripId
            _selectedDayIndex.value = dayIndex
            val msg = when {
                reminderEnabled && alarmScheduled -> "Scheduled with reminder"
                reminderEnabled -> "Saved (past time — reminder skipped)"
                else -> if (existingId == 0L) "Added to Day $dayIndex" else "Updated stop"
            }
            _snackbarEvents.tryEmit(msg)
        }
    }

    fun toggleItineraryCompleted(itemId: Long, currentCompleted: Boolean) {
        viewModelScope.launch { repo.toggleItineraryCompleted(itemId, !currentCompleted) }
    }

    fun moveItineraryItemToDay(itemId: Long, newDay: Int) {
        viewModelScope.launch {
            repo.moveItineraryItemToDay(itemId, newDay)
            _snackbarEvents.tryEmit("Moved to Day $newDay")
        }
    }

    fun shiftItineraryTime(itemId: Long, deltaMinutes: Int) {
        viewModelScope.launch { repo.shiftItineraryTime(itemId, deltaMinutes) }
    }

    fun deleteItineraryItem(itemId: Long) {
        viewModelScope.launch {
            repo.deleteItineraryItem(itemId)
            _snackbarEvents.tryEmit("Removed stop from itinerary")
        }
    }

    // --- Smart Packing List ---
    fun addPackingItem(
        category: String,
        name: String,
        quantity: Int = 1,
        isEssential: Boolean = false,
        notes: String = "",
        existingId: Long = 0L
    ) {
        if (name.isBlank()) return
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.addPackingItem(tripId, category, name, quantity, isEssential, notes, existingId)
            _snackbarEvents.tryEmit(if (existingId == 0L) "Added \"$name\"" else "Updated \"$name\"")
        }
    }

    fun togglePackingItem(id: Long, currentPacked: Boolean) {
        viewModelScope.launch { repo.togglePackingItem(id, !currentPacked) }
    }

    fun updatePackingQuantity(id: Long, quantity: Int) {
        viewModelScope.launch { repo.updatePackingQuantity(id, quantity) }
    }

    fun togglePackingEssential(id: Long, currentEssential: Boolean) {
        viewModelScope.launch { repo.togglePackingEssential(id, !currentEssential) }
    }

    fun deletePackingItem(id: Long) {
        viewModelScope.launch {
            repo.deletePackingItem(id)
            _snackbarEvents.tryEmit("Removed item")
        }
    }

    fun resetPackingList() {
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.resetPackingList(tripId)
            _snackbarEvents.tryEmit("All items marked unpacked")
        }
    }

    fun clearPackingCategory(category: String) {
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.clearPackingCategory(tripId, category)
            _snackbarEvents.tryEmit("Cleared $category")
        }
    }

    fun applyPackingTemplate(template: PackingTemplate, replaceExisting: Boolean) {
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            val count = repo.applyPackingTemplate(tripId, template, replaceExisting)
            _snackbarEvents.tryEmit("Added $count item(s) from ${template.title}")
        }
    }

    fun addSmartSuggestion(suggestion: SmartSuggestion) {
        addPackingItem(
            category = suggestion.category,
            name = suggestion.name,
            quantity = suggestion.quantity,
            isEssential = suggestion.isEssential,
            notes = suggestion.reason
        )
    }

    suspend fun exportPackingText(): String {
        return repo.formatPackingChecklistText(activeTrip.value?.id ?: 0L)
    }

    // --- Offline Trip Expense Tracker & Local Currency Rates ---
    fun addOrUpdateExpense(
        title: String,
        category: String,
        amount: Double,
        currencyCode: String,
        dayIndex: Int,
        notes: String,
        existingId: Long = 0L
    ) {
        if (title.isBlank() || amount <= 0.0) return
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.upsertExpense(
                tripId = tripId,
                title = title,
                category = category,
                amount = amount,
                currencyCode = currencyCode,
                dayIndex = dayIndex,
                notes = notes,
                existingId = existingId
            )
            _snackbarEvents.tryEmit(if (existingId == 0L) "Added expense" else "Updated expense")
        }
    }

    fun deleteExpense(id: Long) {
        viewModelScope.launch {
            repo.deleteExpense(id)
            _snackbarEvents.tryEmit("Removed expense")
        }
    }

    fun setHomeCurrency(code: String) {
        viewModelScope.launch {
            repo.prefsRepo.setHomeCurrencyCode(code)
            _snackbarEvents.tryEmit("Home currency set to ${code.uppercase(Locale.US)}")
        }
    }

    fun saveCurrencyRate(code: String, name: String, symbol: String, unitsPerUsd: Double) {
        viewModelScope.launch {
            repo.saveCurrencyRate(code, name, symbol, unitsPerUsd)
            _snackbarEvents.tryEmit("Saved offline rate for ${code.uppercase(Locale.US)}")
        }
    }

    fun deleteCurrencyRate(code: String) {
        viewModelScope.launch {
            repo.deleteCurrencyRate(code)
            _snackbarEvents.tryEmit("Removed $code")
        }
    }

    fun resetDefaultCurrencyRates() {
        viewModelScope.launch {
            repo.resetDefaultCurrencyRates()
            _snackbarEvents.tryEmit("Restored default reference rates")
        }
    }

    suspend fun exportExpensesText(): String {
        val home = preferences.value.homeCurrencyCode
        return repo.formatExpensesSummaryText(activeTrip.value?.id ?: 0L, home)
    }

    // --- Offline Quick Notes & Travel Tips ---
    fun saveTravelNote(
        category: String,
        title: String,
        content: String,
        referenceCode: String,
        isPinned: Boolean,
        existingId: Long = 0L
    ) {
        if (title.isBlank() && content.isBlank() && referenceCode.isBlank()) return
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.upsertTravelNote(
                tripId = tripId,
                category = category,
                title = title.ifBlank { category },
                content = content,
                referenceCode = referenceCode,
                isPinned = isPinned,
                existingId = existingId
            )
            _snackbarEvents.tryEmit(if (existingId == 0L) "Saved offline note" else "Updated note")
        }
    }

    fun toggleTravelNotePinned(id: Long, currentlyPinned: Boolean) {
        viewModelScope.launch {
            repo.toggleTravelNotePinned(id, !currentlyPinned)
        }
    }

    fun deleteTravelNote(id: Long) {
        viewModelScope.launch {
            repo.deleteTravelNote(id)
            _snackbarEvents.tryEmit("Removed note")
        }
    }

    suspend fun exportTravelNotesText(): String {
        return repo.formatTravelNotesText(activeTrip.value?.id ?: 0L)
    }

    // --- Settings Updates ---
    fun setOfflineMode(offline: Boolean) = viewModelScope.launch {
        repo.prefsRepo.setOfflineMode(offline)
        _snackbarEvents.tryEmit(if (offline) "Offline mode enabled" else "Online discovery enabled")
    }
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { repo.prefsRepo.setThemeMode(mode) }
    fun setDistanceUnit(unit: DistanceUnit) = viewModelScope.launch { repo.prefsRepo.setDistanceUnit(unit) }
    fun setApproximateOnly(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setApproximateOnly(enabled) }
    fun setAutoDiscover(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setAutoDiscover(enabled) }
    fun setAutoSummarize(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setAutoSummarize(enabled) }
    fun setBaseLanguageCode(code: String) = viewModelScope.launch {
        repo.prefsRepo.setBaseLanguageCode(code)
        val name = com.example.data.model.AppLanguageCatalog.displayNameFor(code)
        _snackbarEvents.tryEmit("Base language set to $name")
    }
    fun setAutoTranslateObscura(enabled: Boolean) = viewModelScope.launch {
        repo.prefsRepo.setAutoTranslateObscura(enabled)
        _snackbarEvents.tryEmit(if (enabled) "Auto-translation enabled for Obscura results" else "Auto-translation paused")
    }

    fun setStealthProfile(profile: StealthProfile) = viewModelScope.launch { repo.prefsRepo.setStealthProfile(profile) }
    fun setBlockImagesTrackers(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setBlockImagesAndTrackers(enabled) }
    fun setIsolateCookies(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setIsolateCookies(enabled) }
    fun setPerSiteTimeout(sec: Int) = viewModelScope.launch { repo.prefsRepo.setPerSiteTimeout(sec) }
    fun setMaxRetries(retries: Int) = viewModelScope.launch { repo.prefsRepo.setMaxRetries(retries) }
    fun setMaxConcurrentJobs(jobs: Int) = viewModelScope.launch { repo.prefsRepo.setMaxConcurrentJobs(jobs) }
    fun setRemoteObscuraEnabled(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setRemoteObscuraEnabled(enabled) }
    fun setRemoteObscuraEndpoint(endpoint: String) = viewModelScope.launch { repo.prefsRepo.setRemoteObscuraEndpoint(endpoint) }

    fun probeRemoteObscura(endpoint: String) {
        viewModelScope.launch {
            _remoteProbeStatus.value = "Checking..."
            repo.obscuraRunner.checkRemoteEndpoint(endpoint)
                .onSuccess { _remoteProbeStatus.value = it }
                .onFailure { _remoteProbeStatus.value = "Unreachable: ${it.message}" }
        }
    }

    fun resetCircuitBreakers() {
        repo.obscuraRunner.resetCircuitBreakers()
        _snackbarEvents.tryEmit("Host circuit breakers reset")
    }

    fun setLlmBackend(backend: LlmBackend) = viewModelScope.launch {
        repo.prefsRepo.setLlmBackend(backend)
        val p = repo.preferencesFlow.first()
        if (p.llmModelPath.isNotBlank()) repo.llmEngine.loadModelIfConfigured(p)
    }
    fun setLlmMaxTokens(tokens: Int) = viewModelScope.launch { repo.prefsRepo.setLlmMaxTokens(tokens) }
    fun setLlmTemperature(temp: Float) = viewModelScope.launch { repo.prefsRepo.setLlmTemperature(temp) }
    fun setTileCacheQuotaMb(mb: Int) = viewModelScope.launch {
        repo.prefsRepo.setTileCacheQuotaMb(mb)
        OsmTileCacheHelper.initialize(getApplication(), mb)
    }

    fun importLlmModel(uri: Uri) {
        viewModelScope.launch {
            repo.importModelUri(uri)
                .onSuccess { _snackbarEvents.tryEmit("Imported & loaded $it") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Model import failed") }
        }
    }

    fun downloadLlmModel(url: String) {
        viewModelScope.launch {
            repo.downloadModelUrl(url)
                .onSuccess { _snackbarEvents.tryEmit("Downloaded $it") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Model download failed") }
        }
    }

    fun reloadLlmModel() {
        viewModelScope.launch {
            val p = repo.preferencesFlow.first()
            repo.llmEngine.loadModelIfConfigured(p)
                .onSuccess { _snackbarEvents.tryEmit("Local LLM ready") }
                .onFailure { _snackbarEvents.tryEmit("Using extractive fallback: ${it.message}") }
        }
    }

    fun removeLlmModel() {
        viewModelScope.launch {
            repo.removeActiveModel()
            _snackbarEvents.tryEmit("Removed local model; extractive summarizer active")
        }
    }
}
