package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.MosqueRepository
import com.example.domain.model.Mosque
import com.example.domain.model.NextPrayerInfo
import com.example.domain.model.PrayerSchedule
import com.example.domain.model.ReportType
import com.example.domain.model.ResolvedDailySchedule
import com.example.notifications.JamaatReminderScheduler
import com.example.util.GeohashUtil
import com.example.util.MosqueTimeUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MosqueDetailUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val mosque: Mosque? = null,
    val allSchedules: List<PrayerSchedule> = emptyList(),
    val resolvedSchedule: ResolvedDailySchedule? = null,
    val nextPrayer: NextPrayerInfo? = null,
    val distanceKm: Double? = null,
    val isFavourite: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val reportMessage: String? = null,
    val isSubmittingReport: Boolean = false,
    val errorMessage: String? = null
)

class MosqueDetailViewModel(
    private val appContext: Context,
    private val mosqueId: String,
    private val userLat: Double,
    private val userLng: Double,
    private val mosqueRepository: MosqueRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MosqueDetailUiState())
    val uiState: StateFlow<MosqueDetailUiState> = _uiState.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            mosqueRepository.observeFavourites().collectLatest { favs ->
                val fav = favs.firstOrNull { it.mosqueId == mosqueId }
                _uiState.update {
                    it.copy(
                        isFavourite = fav != null,
                        notificationsEnabled = fav?.notificationsEnabled ?: false
                    )
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            // Instant Room/transient display first
            val (cachedMosque, cachedSchedules) = mosqueRepository.loadCachedMosqueDetails(mosqueId)
            if (cachedMosque != null) {
                emitMosque(
                    mosque = cachedMosque,
                    schedules = cachedSchedules,
                    isRefreshing = !cachedMosque.isGooglePlaceResult && !mosqueId.startsWith("gplace_")
                )
            } else {
                _uiState.update { it.copy(isLoading = true, isRefreshing = true, errorMessage = null) }
            }

            if (mosqueId.startsWith("gplace_") || cachedMosque?.isGooglePlaceResult == true) {
                if (cachedMosque == null) {
                    _uiState.update { it.copy(isLoading = false, isRefreshing = false, errorMessage = "Mosque not found") }
                }
                return@launch
            }

            val (freshMosque, freshSchedules) = mosqueRepository.loadMosqueDetails(mosqueId)
            if (freshMosque == null && cachedMosque == null) {
                _uiState.update { it.copy(isLoading = false, isRefreshing = false, errorMessage = "Mosque not found") }
                return@launch
            }
            val finalMosque = freshMosque ?: cachedMosque!!
            val finalSchedules = if (freshSchedules.isNotEmpty()) freshSchedules else cachedSchedules
            emitMosque(mosque = finalMosque, schedules = finalSchedules, isRefreshing = false)
        }
    }

    private fun emitMosque(
        mosque: Mosque,
        schedules: List<PrayerSchedule>,
        isRefreshing: Boolean
    ) {
        val now = System.currentTimeMillis()
        val active = MosqueTimeUtils.resolveScheduleForToday(schedules, mosque.timezone, now)
        val resolved = MosqueTimeUtils.resolveDailyTimes(active, mosque.timezone, now)
        val next = MosqueTimeUtils.computeNextJamaat(resolved, now)
        val dist = GeohashUtil.distanceKm(userLat, userLng, mosque.latitude, mosque.longitude)
        _uiState.update {
            it.copy(
                isLoading = false,
                isRefreshing = isRefreshing,
                mosque = mosque,
                allSchedules = schedules,
                resolvedSchedule = resolved,
                nextPrayer = next,
                distanceKm = dist,
                errorMessage = null
            )
        }
    }

    fun toggleFavourite() {
        viewModelScope.launch {
            mosqueRepository.toggleFavourite(mosqueId)
            JamaatReminderScheduler.rescheduleAll(appContext)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            mosqueRepository.setFavouriteNotifications(mosqueId, enabled)
            JamaatReminderScheduler.rescheduleAll(appContext)
        }
    }

    fun submitReport(type: ReportType, description: String) {
        val mosque = _uiState.value.mosque ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReport = true, reportMessage = null) }
            val res = mosqueRepository.submitReport(mosque, type, description)
            _uiState.update {
                it.copy(
                    isSubmittingReport = false,
                    reportMessage = res.fold(
                        onSuccess = { "OK" },
                        onFailure = { err -> err.localizedMessage ?: "Failed to submit report" }
                    )
                )
            }
        }
    }

    fun clearReportMessage() {
        _uiState.update { it.copy(reportMessage = null) }
    }
}
