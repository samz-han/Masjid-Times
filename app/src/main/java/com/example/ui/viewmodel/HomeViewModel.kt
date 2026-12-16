package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.FavouriteMosqueEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.MosqueDiscoveryResult
import com.example.data.remote.MosqueRepository
import com.example.domain.model.MosqueWithSchedule
import com.example.notifications.JamaatReminderScheduler
import com.example.util.GeohashUtil
import com.example.util.LocationService
import com.example.util.MosqueTimeUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val items: List<MosqueWithSchedule> = emptyList(),
    val favouritesOnly: List<MosqueWithSchedule> = emptyList(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val isFromCache: Boolean = false,
    val lastSyncedMillis: Long = 0L,
    val canExpandRadius: Boolean = false,
    val currentPrecision: Int = 5,
    val errorMessage: String? = null,
    val locationLabel: String = "Lahore, Pakistan",
    val currentLat: Double = 31.5204,
    val currentLng: Double = 74.3587,
    val hasLocationPermission: Boolean = false
)

class HomeViewModel(
    private val appContext: Context,
    private val mosqueRepository: MosqueRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val locationService: LocationService
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var latestDiscovery: MosqueDiscoveryResult? = null
    private var latestFavourites: List<FavouriteMosqueEntity> = emptyList()

    init {
        viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            _uiState.update {
                it.copy(
                    currentLat = prefs.selectedLat,
                    currentLng = prefs.selectedLng,
                    locationLabel = prefs.selectedCityLabel,
                    hasLocationPermission = locationService.hasLocationPermission()
                )
            }
            if (locationService.hasLocationPermission() && !prefs.hasExplicitLocation) {
                useCurrentGpsLocation()
            } else {
                refreshNearby(minPrecision = 5)
            }
        }

        viewModelScope.launch {
            mosqueRepository.observeFavourites().collectLatest { favs ->
                latestFavourites = favs
                rebuildItems()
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
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val geo = locationService.getCurrentLocation()
            if (geo != null) {
                prefsRepo.setSelectedLocation(geo.latitude, geo.longitude, geo.label)
                _uiState.update {
                    it.copy(
                        currentLat = geo.latitude,
                        currentLng = geo.longitude,
                        locationLabel = geo.label,
                        hasLocationPermission = true
                    )
                }
            }
            refreshNearby(minPrecision = 5)
        }
    }

    fun selectManualLocation(lat: Double, lng: Double, label: String) {
        viewModelScope.launch {
            prefsRepo.setSelectedLocation(lat, lng, label)
            _uiState.update {
                it.copy(
                    currentLat = lat,
                    currentLng = lng,
                    locationLabel = label,
                    searchQuery = "",
                    isSearchActive = false
                )
            }
            refreshNearby(minPrecision = 5)
        }
    }

    fun refreshNearby(minPrecision: Int = 5) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val lat = _uiState.value.currentLat
            val lng = _uiState.value.currentLng
            val res = mosqueRepository.discoverMosquesProgressive(lat, lng, minPrecision = minPrecision)
            latestDiscovery = res
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isFromCache = res.isFromCache,
                    lastSyncedMillis = res.lastSyncedMillis,
                    currentPrecision = res.precisionUsed,
                    canExpandRadius = res.canExpandFurther
                )
            }
            rebuildItems()
            JamaatReminderScheduler.rescheduleAll(appContext)
        }
    }

    fun expandSearchWorldwide() {
        val nextPrecision = (_uiState.value.currentPrecision - 1).coerceAtLeast(0)
        refreshNearby(minPrecision = nextPrecision)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        if (query.isBlank()) {
            refreshNearby(minPrecision = 5)
        }
    }

    fun executeSearch() {
        val query = _uiState.value.searchQuery.trim()
        if (query.isBlank()) {
            refreshNearby(minPrecision = 5)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isSearchActive = true, errorMessage = null) }
            val res = mosqueRepository.searchMosques(
                queryText = query,
                userLat = _uiState.value.currentLat,
                userLng = _uiState.value.currentLng
            )
            latestDiscovery = res
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isFromCache = res.isFromCache,
                    lastSyncedMillis = res.lastSyncedMillis,
                    canExpandRadius = false
                )
            }
            rebuildItems()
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
        val discovery = latestDiscovery ?: return
        val favMap = latestFavourites.associateBy { it.mosqueId }
        val userLat = _uiState.value.currentLat
        val userLng = _uiState.value.currentLng
        val now = System.currentTimeMillis()

        val mapped = discovery.mosques.map { mosque ->
            val schedules = discovery.schedulesByMosqueId[mosque.id].orEmpty()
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
                isFromCache = discovery.isFromCache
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
}
