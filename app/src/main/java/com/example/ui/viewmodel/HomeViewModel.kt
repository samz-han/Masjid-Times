package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.FavouriteMosqueEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.MosqueDiscoveryResult
import com.example.data.remote.MosqueRepository
import com.example.data.remote.PlacesDiscoveryDataSource
import com.example.domain.model.Mosque
import com.example.domain.model.MosqueWithSchedule
import com.example.notifications.JamaatReminderScheduler
import com.example.util.GeohashUtil
import com.example.util.LocationService
import com.example.util.MosqueMerger
import com.example.util.MosqueTimeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val items: List<MosqueWithSchedule> = emptyList(),
    val favouritesOnly: List<MosqueWithSchedule> = emptyList(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val isFromCache: Boolean = false,
    val lastSyncedMillis: Long = 0L,
    val canExpandRadius: Boolean = true,
    val currentPrecision: Int = 5,
    val searchRadiusKm: Double = 5.0,
    val lastSearchedLat: Double = 31.5204,
    val lastSearchedLng: Double = 74.3587,
    val mayHaveMoreInArea: Boolean = false,
    val errorMessage: String? = null,
    val placesWarningMessage: String? = null,
    val locationLabel: String = "Lahore, Pakistan",
    val currentLat: Double = 31.5204,
    val currentLng: Double = 74.3587,
    val hasLocationPermission: Boolean = false
)

class HomeViewModel(
    private val appContext: Context,
    private val mosqueRepository: MosqueRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val locationService: LocationService,
    private val placesDataSource: PlacesDiscoveryDataSource? = null,
    private val autoInitialize: Boolean = true
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var latestNearbyFirebase: MosqueDiscoveryResult? = null
    private var latestNearbyPlaces: List<Mosque> = emptyList()
    private var latestSearchFirebase: MosqueDiscoveryResult? = null
    private var latestSearchPlaces: List<Mosque> = emptyList()
    private var latestFavourites: List<FavouriteMosqueEntity> = emptyList()

    private var refreshJob: Job? = null
    private var searchJob: Job? = null
    private var gpsBackgroundJob: Job? = null

    init {
        viewModelScope.launch {
            mosqueRepository.observeFavourites().collectLatest { favs ->
                latestFavourites = favs
                rebuildItems()
            }
        }
        if (autoInitialize) {
            initializeStartup()
        }
    }

    fun initializeStartup() {
        viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            val hasPermission = locationService.hasLocationPermission()

            // Step 1: Load Room cache immediately so Home UI renders instantaneously with zero blank screen
            val cached = mosqueRepository.loadFromRoomCache(prefs.selectedLat, prefs.selectedLng)
            latestNearbyFirebase = cached
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = true,
                    isFromCache = cached.mosques.isNotEmpty(),
                    lastSyncedMillis = cached.lastSyncedMillis,
                    currentLat = prefs.selectedLat,
                    currentLng = prefs.selectedLng,
                    lastSearchedLat = prefs.selectedLat,
                    lastSearchedLng = prefs.selectedLng,
                    locationLabel = prefs.selectedCityLabel,
                    hasLocationPermission = hasPermission
                )
            }
            rebuildItems()

            // Step 2: Use fast last-known location immediately if permitted & no manual override
            var activeLat = prefs.selectedLat
            var activeLng = prefs.selectedLng
            if (hasPermission && !prefs.hasExplicitLocation) {
                val quickGps = locationService.getLastKnownLocation()
                if (quickGps != null) {
                    activeLat = quickGps.latitude
                    activeLng = quickGps.longitude
                    _uiState.update {
                        it.copy(
                            currentLat = activeLat,
                            currentLng = activeLng,
                            lastSearchedLat = activeLat,
                            lastSearchedLng = activeLng,
                            locationLabel = quickGps.label
                        )
                    }
                    rebuildItems()
                }
            }

            // Step 3: Start Firebase + Google Places 5km refresh immediately without waiting for slow GPS
            refreshNearby(minPrecision = 5, radiusKm = 5.0)

            // Step 4: Fetch fresh GPS fix quietly in background only if needed
            if (hasPermission && !prefs.hasExplicitLocation) {
                val searchedLat = activeLat
                val searchedLng = activeLng
                gpsBackgroundJob?.cancel()
                gpsBackgroundJob = viewModelScope.launch {
                    val fresh = locationService.getCurrentLocation()
                    if (fresh != null) {
                        val movedKm = GeohashUtil.distanceKm(searchedLat, searchedLng, fresh.latitude, fresh.longitude)
                        prefsRepo.setSelectedLocation(fresh.latitude, fresh.longitude, fresh.label)
                        _uiState.update {
                            it.copy(
                                currentLat = fresh.latitude,
                                currentLng = fresh.longitude,
                                locationLabel = fresh.label,
                                hasLocationPermission = true
                            )
                        }
                        if (movedKm > 0.5) {
                            refreshNearby(minPrecision = 5, radiusKm = 5.0)
                        } else {
                            rebuildItems()
                        }
                    }
                }
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            useCurrentGpsLocation()
        }
    }

    fun useCurrentGpsLocation() {
        gpsBackgroundJob?.cancel()
        gpsBackgroundJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val quick = locationService.getLastKnownLocation()
            if (quick != null) {
                _uiState.update {
                    it.copy(
                        currentLat = quick.latitude,
                        currentLng = quick.longitude,
                        lastSearchedLat = quick.latitude,
                        lastSearchedLng = quick.longitude,
                        locationLabel = quick.label,
                        hasLocationPermission = true
                    )
                }
                refreshNearby(minPrecision = 5, radiusKm = 5.0)
            }
            val fresh = locationService.getCurrentLocation()
            if (fresh != null) {
                val movedKm = quick?.let { GeohashUtil.distanceKm(it.latitude, it.longitude, fresh.latitude, fresh.longitude) } ?: 999.0
                prefsRepo.setSelectedLocation(fresh.latitude, fresh.longitude, fresh.label)
                _uiState.update {
                    it.copy(
                        currentLat = fresh.latitude,
                        currentLng = fresh.longitude,
                        lastSearchedLat = fresh.latitude,
                        lastSearchedLng = fresh.longitude,
                        locationLabel = fresh.label,
                        hasLocationPermission = true
                    )
                }
                if (movedKm > 0.35) {
                    refreshNearby(minPrecision = 5, radiusKm = 5.0)
                } else {
                    _uiState.update { it.copy(isRefreshing = false) }
                }
            } else if (quick == null) {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun selectManualLocation(lat: Double, lng: Double, label: String) {
        searchMapArea(lat = lat, lng = lng, radiusKm = 5.0, label = label)
    }

    fun searchMapArea(
        lat: Double,
        lng: Double,
        radiusKm: Double = 5.0,
        label: String? = null
    ) {
        val clampedKm = radiusKm.coerceIn(1.5, 50.0)
        val displayLabel = label ?: String.format(java.util.Locale.US, "%.3f, %.3f", lat, lng)
        viewModelScope.launch {
            prefsRepo.setSelectedLocation(lat, lng, displayLabel)
            _uiState.update {
                it.copy(
                    currentLat = lat,
                    currentLng = lng,
                    lastSearchedLat = lat,
                    lastSearchedLng = lng,
                    searchRadiusKm = clampedKm,
                    locationLabel = displayLabel,
                    searchQuery = "",
                    isSearchActive = false
                )
            }
            refreshNearby(minPrecision = precisionForRadius(clampedKm), radiusKm = clampedKm)
        }
    }

    fun refreshNearby(
        minPrecision: Int = 5,
        radiusKm: Double = _uiState.value.searchRadiusKm,
        allowAutoExpand: Boolean = false
    ) {
        refreshJob?.cancel()
        val lat = _uiState.value.currentLat
        val lng = _uiState.value.currentLng
        val clampedRadiusKm = radiusKm.coerceIn(1.0, 50.0)

        refreshJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.items.isEmpty() && latestNearbyFirebase == null,
                    isRefreshing = true,
                    errorMessage = null,
                    placesWarningMessage = null,
                    lastSearchedLat = lat,
                    lastSearchedLng = lng,
                    searchRadiusKm = clampedRadiusKm
                )
            }

            try {
                coroutineScope {
                    val fbJob = async {
                        val fbRes = mosqueRepository.discoverMosquesProgressive(
                            latitude = lat,
                            longitude = lng,
                            minPrecision = minPrecision,
                            radiusKm = clampedRadiusKm,
                            allowAutoExpand = allowAutoExpand
                        )
                        latestNearbyFirebase = fbRes
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isFromCache = fbRes.isFromCache,
                                lastSyncedMillis = fbRes.lastSyncedMillis,
                                currentPrecision = fbRes.precisionUsed,
                                canExpandRadius = fbRes.precisionUsed > 0 || clampedRadiusKm < 50.0
                            )
                        }
                        rebuildItems()
                        fbRes
                    }

                    val placesJob = async {
                        val source = placesDataSource ?: return@async null
                        val placesRes = source.searchNearbyMosques(
                            latitude = lat,
                            longitude = lng,
                            radiusMeters = clampedRadiusKm * 1000.0
                        )
                        placesRes.fold(
                            onSuccess = { found ->
                                latestNearbyPlaces = found.mosques
                                _uiState.update {
                                    it.copy(
                                        isLoading = false,
                                        mayHaveMoreInArea = found.mayHaveMoreInDenseArea,
                                        placesWarningMessage = null
                                    )
                                }
                                rebuildItems()
                            },
                            onFailure = { err ->
                                _uiState.update {
                                    it.copy(
                                        isLoading = false,
                                        placesWarningMessage = err.localizedMessage ?: "PLACES_UNAVAILABLE"
                                    )
                                }
                            }
                        )
                        placesRes
                    }

                    fbJob.await()
                    placesJob.await()
                }
                _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
                JamaatReminderScheduler.rescheduleAll(appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = e.localizedMessage
                    )
                }
            }
        }
    }

    fun expandSearchWorldwide() {
        val currentKm = _uiState.value.searchRadiusKm
        val nextKm = when {
            currentKm < 15.0 -> 15.0
            currentKm < 40.0 -> 40.0
            else -> 50.0
        }
        val nextPrecision = if (currentKm >= 40.0) {
            (_uiState.value.currentPrecision - 1).coerceAtLeast(0)
        } else {
            precisionForRadius(nextKm)
        }
        refreshNearby(minPrecision = nextPrecision, radiusKm = nextKm, allowAutoExpand = true)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            latestSearchFirebase = null
            latestSearchPlaces = emptyList()
            _uiState.update { it.copy(isSearchActive = false, isRefreshing = false) }
            rebuildItems()
            return
        }

        // Instant local filter feedback while typing (zero network hit)
        _uiState.update { it.copy(isSearchActive = true) }
        rebuildItems()

        if (trimmed.length >= 2) {
            searchJob = viewModelScope.launch {
                delay(350L)
                performRemoteSearch(trimmed)
            }
        }
    }

    fun executeSearch() {
        val query = _uiState.value.searchQuery.trim()
        searchJob?.cancel()
        if (query.isBlank()) {
            latestSearchFirebase = null
            latestSearchPlaces = emptyList()
            _uiState.update { it.copy(isSearchActive = false) }
            rebuildItems()
            return
        }
        searchJob = viewModelScope.launch {
            performRemoteSearch(query)
        }
    }

    private suspend fun performRemoteSearch(query: String) {
        val userLat = _uiState.value.currentLat
        val userLng = _uiState.value.currentLng
        _uiState.update { it.copy(isRefreshing = true, isSearchActive = true, errorMessage = null) }

        try {
            coroutineScope {
                val fbDeferred = async {
                    val res = mosqueRepository.searchMosques(
                        queryText = query,
                        userLat = userLat,
                        userLng = userLng
                    )
                    latestSearchFirebase = res
                    _uiState.update {
                        it.copy(
                            isFromCache = res.isFromCache,
                            lastSyncedMillis = res.lastSyncedMillis,
                            canExpandRadius = false
                        )
                    }
                    rebuildItems()
                }

                val placesDeferred = async {
                    val source = placesDataSource ?: return@async
                    val placesRes = source.searchMosquesByText(
                        query = query,
                        latitude = userLat,
                        longitude = userLng,
                        radiusMeters = 25_000.0
                    )
                    placesRes.fold(
                        onSuccess = { found ->
                            latestSearchPlaces = found.mosques
                            _uiState.update { it.copy(placesWarningMessage = null) }
                            rebuildItems()
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(placesWarningMessage = err.localizedMessage ?: "PLACES_UNAVAILABLE")
                            }
                        }
                    )
                }

                fbDeferred.await()
                placesDeferred.await()
            }
            _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = e.localizedMessage
                )
            }
        }
    }

    fun toggleFavourite(mosqueId: String) {
        viewModelScope.launch {
            mosqueRepository.toggleFavourite(mosqueId)
            JamaatReminderScheduler.rescheduleAll(appContext)
        }
    }

    fun setFavouriteNotifications(mosqueId: String, enabled: Boolean) {
        viewModelScope.launch {
            mosqueRepository.setFavouriteNotifications(mosqueId, enabled)
            JamaatReminderScheduler.rescheduleAll(appContext)
        }
    }

    private fun rebuildItems() {
        val state = _uiState.value
        val activeQuery = state.searchQuery.trim()
        val isSearching = state.isSearchActive && activeQuery.isNotBlank()

        val fbResult = if (isSearching && latestSearchFirebase != null) {
            latestSearchFirebase
        } else {
            latestNearbyFirebase
        }
        val fbMosques = fbResult?.mosques.orEmpty()
        val fbSchedules = fbResult?.schedulesByMosqueId.orEmpty()
        val placesMosques = if (isSearching && latestSearchPlaces.isNotEmpty()) {
            latestSearchPlaces
        } else {
            latestNearbyPlaces
        }

        val userLat = state.currentLat
        val userLng = state.currentLng

        var merged = MosqueMerger.mergeAndDeduplicate(
            firebaseMosques = fbMosques,
            googlePlaces = placesMosques,
            centerLat = userLat,
            centerLng = userLng
        )

        if (isSearching) {
            val q = activeQuery.lowercase()
            val locallyMatched = merged.filter { m ->
                m.name.lowercase().contains(q) ||
                    m.city.lowercase().contains(q) ||
                    m.locality.lowercase().contains(q) ||
                    m.province.lowercase().contains(q) ||
                    m.country.lowercase().contains(q) ||
                    m.address.lowercase().contains(q)
            }
            if (locallyMatched.isNotEmpty() || latestSearchFirebase == null) {
                merged = locallyMatched
            }
        }

        mosqueRepository.registerTransientMosques(merged)

        val favMap = latestFavourites.associateBy { it.mosqueId }
        val now = System.currentTimeMillis()

        val mapped = merged.map { mosque ->
            val schedules = if (mosque.isGooglePlaceResult) emptyList() else fbSchedules[mosque.id].orEmpty()
            val active = MosqueTimeUtils.resolveScheduleForToday(schedules, mosque.timezone, now)
            val resolved = MosqueTimeUtils.resolveDailyTimes(active, mosque.timezone, now)
            val next = MosqueTimeUtils.computeNextJamaat(resolved, now)
            val dist = GeohashUtil.distanceKm(userLat, userLng, mosque.latitude, mosque.longitude)
            val fav = favMap[mosque.id]
            MosqueWithSchedule(
                mosque = mosque,
                resolvedSchedule = resolved,
                nextPrayer = next,
                distanceKm = dist,
                isFavourite = fav != null,
                notificationsEnabled = fav?.notificationsEnabled ?: false,
                isFromCache = !mosque.isGooglePlaceResult && (fbResult?.isFromCache == true)
            )
        }

        val favItems = mapped.filter { it.isFavourite }
        _uiState.update {
            it.copy(
                items = mapped,
                favouritesOnly = favItems
            )
        }
    }

    private fun precisionForRadius(radiusKm: Double): Int = when {
        radiusKm <= 8.0 -> 5
        radiusKm <= 25.0 -> 4
        radiusKm <= 60.0 -> 3
        else -> 2
    }
}
