package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.MasjidDao
import com.example.data.local.PendingScheduleSyncEntity
import com.example.data.remote.ImamRepository
import com.example.domain.model.EidSession
import com.example.domain.model.JummahSession
import com.example.domain.model.Mosque
import com.example.domain.model.MosqueReport
import com.example.domain.model.PrayerSchedule
import com.example.domain.model.PrayerTimePair
import com.example.domain.model.ScheduleHistoryEntry
import com.example.domain.model.ScheduleType
import com.example.notifications.JamaatReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class ImamDashboardUiState(
    val isLoading: Boolean = true,
    val myMosques: List<Mosque> = emptyList(),
    val selectedMosque: Mosque? = null,
    val schedules: List<PrayerSchedule> = emptyList(),
    val history: List<ScheduleHistoryEntry> = emptyList(),
    val reports: List<MosqueReport> = emptyList(),
    val pendingSyncs: List<PendingScheduleSyncEntity> = emptyList(),
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class ImamDashboardViewModel(
    private val appContext: Context,
    private val imamRepository: ImamRepository,
    private val dao: MasjidDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImamDashboardUiState())
    val uiState: StateFlow<ImamDashboardUiState> = _uiState.asStateFlow()

    init {
        loadDashboard()
        viewModelScope.launch {
            dao.observePendingSyncs().collectLatest { list ->
                _uiState.update { it.copy(pendingSyncs = list) }
            }
        }
    }

    fun loadDashboard() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val mosquesResult = imamRepository.loadMyMosques()
            val mosques = mosquesResult.getOrElse { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.localizedMessage)
                }
                return@launch
            }
            val currentSelected = _uiState.value.selectedMosque?.let { prev ->
                mosques.firstOrNull { it.id == prev.id }
            } ?: mosques.firstOrNull()

            val reports = imamRepository.loadMyMosqueReports().getOrDefault(emptyList())

            _uiState.update {
                it.copy(
                    isLoading = false,
                    myMosques = mosques,
                    selectedMosque = currentSelected,
                    reports = reports
                )
            }
            if (currentSelected != null) {
                loadMosqueSubData(currentSelected.id)
            }
        }
    }

    fun selectMosque(mosque: Mosque) {
        _uiState.update { it.copy(selectedMosque = mosque) }
        viewModelScope.launch {
            loadMosqueSubData(mosque.id)
        }
    }

    private suspend fun loadMosqueSubData(mosqueId: String) {
        val schedules = imamRepository.loadSchedulesForMosque(mosqueId).getOrDefault(emptyList())
        val history = imamRepository.loadScheduleHistory(mosqueId).getOrDefault(emptyList())
        _uiState.update { it.copy(schedules = schedules, history = history) }
    }

    fun publishSchedule(
        scheduleId: String?,
        scheduleType: ScheduleType,
        label: String,
        effectiveStartDate: String,
        effectiveEndDate: String,
        dailyPrayerTimes: Map<String, PrayerTimePair>,
        monthlyOverrides: Map<String, Map<String, PrayerTimePair>>,
        sunriseTime: String,
        jummahSessions: List<JummahSession>,
        eidSessions: List<EidSession>,
        previousSummary: String,
        baseVersion: Long
    ) {
        val mosque = _uiState.value.selectedMosque ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, statusMessage = null) }
            val result = imamRepository.publishPrayerSchedule(
                mosque = mosque,
                scheduleId = scheduleId,
                scheduleType = scheduleType,
                label = label,
                effectiveStartDate = effectiveStartDate,
                effectiveEndDate = effectiveEndDate,
                dailyPrayerTimes = dailyPrayerTimes,
                monthlyOverrides = monthlyOverrides,
                sunriseTime = sunriseTime,
                jummahSessions = jummahSessions,
                eidSessions = eidSessions,
                previousSummary = previousSummary,
                baseVersion = baseVersion
            )
            result.fold(
                onSuccess = {
                    loadMosqueSubData(mosque.id)
                    JamaatReminderScheduler.rescheduleAll(appContext)
                    _uiState.update { it.copy(isSaving = false, statusMessage = "PUBLISHED") }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSaving = false, errorMessage = err.localizedMessage) }
                }
            )
        }
    }

    fun syncPendingEdits() {
        val mosque = _uiState.value.selectedMosque ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val pending = dao.getPendingSyncsOnce().filter { it.mosqueId == mosque.id }
            for (item in pending) {
                try {
                    val obj = JSONObject(item.payloadJson)
                    val dailyObj = obj.getJSONObject("dailyPrayerTimes")
                    val dailyMap = mutableMapOf<String, PrayerTimePair>()
                    dailyObj.keys().forEach { k ->
                        val p = dailyObj.getJSONObject(k)
                        dailyMap[k] = PrayerTimePair(p.optString("azan"), p.optString("jamaat"))
                    }
                    val jArr = obj.optJSONArray("jummahSessions")
                    val jummahs = mutableListOf<JummahSession>()
                    if (jArr != null) {
                        for (i in 0 until jArr.length()) {
                            val o = jArr.getJSONObject(i)
                            jummahs.add(
                                JummahSession(
                                    o.optString("sessionName"),
                                    o.optString("azanTime"),
                                    o.optString("khutbahTime"),
                                    o.optString("jamaatTime"),
                                    o.optString("notes")
                                )
                            )
                        }
                    }
                    val eArr = obj.optJSONArray("eidSessions")
                    val eids = mutableListOf<EidSession>()
                    if (eArr != null) {
                        for (i in 0 until eArr.length()) {
                            val o = eArr.getJSONObject(i)
                            eids.add(
                                EidSession(
                                    o.optString("eidType"),
                                    o.optString("date"),
                                    o.optString("time"),
                                    o.optString("notes")
                                )
                            )
                        }
                    }
                    imamRepository.publishPrayerSchedule(
                        mosque = mosque,
                        scheduleId = item.scheduleId,
                        scheduleType = ScheduleType.fromRaw(obj.optString("scheduleType")),
                        label = obj.optString("label"),
                        effectiveStartDate = obj.optString("effectiveStartDate"),
                        effectiveEndDate = obj.optString("effectiveEndDate"),
                        dailyPrayerTimes = dailyMap,
                        monthlyOverrides = emptyMap(),
                        sunriseTime = obj.optString("sunriseTime"),
                        jummahSessions = jummahs,
                        eidSessions = eids,
                        previousSummary = "Offline sync",
                        baseVersion = item.baseVersion
                    )
                } catch (_: Exception) { }
            }
            loadMosqueSubData(mosque.id)
            _uiState.update { it.copy(isSaving = false, statusMessage = "SYNCED") }
        }
    }

    fun updateMosqueInfo(
        name: String,
        country: String,
        countryCode: String,
        province: String,
        city: String,
        locality: String,
        address: String,
        latitude: Double,
        longitude: Double,
        imamName: String,
        publicContactNumber: String?,
        additionalInfo: String?,
        timezone: String
    ) {
        val mosque = _uiState.value.selectedMosque ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val res = imamRepository.updateMosqueInfo(
                mosqueId = mosque.id,
                name = name,
                country = country,
                countryCode = countryCode,
                province = province,
                city = city,
                locality = locality,
                address = address,
                latitude = latitude,
                longitude = longitude,
                imamName = imamName,
                publicContactNumber = publicContactNumber,
                additionalInfo = additionalInfo,
                timezone = timezone
            )
            res.fold(
                onSuccess = {
                    loadDashboard()
                    _uiState.update { it.copy(isSaving = false, statusMessage = "INFO_UPDATED") }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSaving = false, errorMessage = err.localizedMessage) }
                }
            )
        }
    }

    fun resolveReport(reportId: String, resolution: String) {
        viewModelScope.launch {
            imamRepository.resolveReportAsImam(reportId, resolution)
            loadDashboard()
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
