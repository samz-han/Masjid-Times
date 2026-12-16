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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    val isLoadingMoreReports: Boolean = false,
    val hasMoreReports: Boolean = false,
    val isLoadingMoreHistory: Boolean = false,
    val hasMoreHistory: Boolean = false,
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

    private var reportsCursor: DocumentSnapshot? = null
    private var historyCursor: DocumentSnapshot? = null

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
            val (mosquesResult, reportsResult) = coroutineScope {
                val mosquesDef = async { imamRepository.loadMyMosques() }
                val reportsDef = async { imamRepository.loadMyMosqueReportsPaged(pageSize = 20L) }
                mosquesDef.await() to reportsDef.await()
            }
            val mosques = mosquesResult.getOrElse { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.localizedMessage)
                }
                return@launch
            }
            val currentSelected = _uiState.value.selectedMosque?.let { prev ->
                mosques.firstOrNull { it.id == prev.id }
            } ?: mosques.firstOrNull()

            val reportsPage = reportsResult.getOrNull()
            reportsCursor = reportsPage?.nextCursor

            _uiState.update {
                it.copy(
                    isLoading = false,
                    myMosques = mosques,
                    selectedMosque = currentSelected,
                    reports = reportsPage?.items.orEmpty(),
                    hasMoreReports = reportsPage?.hasMore == true
                )
            }
            if (currentSelected != null) {
                loadMosqueSubData(currentSelected)
            }
        }
    }

    fun selectMosque(mosque: Mosque) {
        _uiState.update { it.copy(selectedMosque = mosque) }
        viewModelScope.launch {
            loadMosqueSubData(mosque)
        }
    }

    private suspend fun loadMosqueSubData(mosque: Mosque) {
        val currentUid = Firebase.auth.currentUser?.uid
        val isOwner = currentUid != null && mosque.ownerUid == currentUid
        val (schedulesRes, historyPageRes) = coroutineScope {
            val sDef = async { imamRepository.loadSchedulesForMosque(mosque.id, isOwner = isOwner) }
            val hDef = async { imamRepository.loadScheduleHistoryPaged(mosque.id, isOwner = isOwner, pageSize = 20L) }
            sDef.await() to hDef.await()
        }
        val schedules = schedulesRes.getOrDefault(emptyList())
        val historyPage = historyPageRes.getOrNull()
        historyCursor = historyPage?.nextCursor
        _uiState.update {
            it.copy(
                schedules = schedules,
                history = historyPage?.items.orEmpty(),
                hasMoreHistory = historyPage?.hasMore == true
            )
        }
    }

    fun loadMoreReports() {
        val cursor = reportsCursor ?: return
        if (_uiState.value.isLoadingMoreReports) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreReports = true) }
            val res = imamRepository.loadMyMosqueReportsPaged(pageSize = 20L, cursor = cursor)
            res.fold(
                onSuccess = { page ->
                    reportsCursor = page.nextCursor
                    _uiState.update { state ->
                        val merged = (state.reports + page.items).distinctBy { it.id }
                        state.copy(
                            isLoadingMoreReports = false,
                            reports = merged,
                            hasMoreReports = page.hasMore
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isLoadingMoreReports = false, errorMessage = err.localizedMessage)
                    }
                }
            )
        }
    }

    fun loadMoreHistory() {
        val mosque = _uiState.value.selectedMosque ?: return
        val cursor = historyCursor ?: return
        if (_uiState.value.isLoadingMoreHistory) return
        val isOwner = Firebase.auth.currentUser?.uid == mosque.ownerUid
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreHistory = true) }
            val res = imamRepository.loadScheduleHistoryPaged(
                mosqueId = mosque.id,
                isOwner = isOwner,
                pageSize = 20L,
                cursor = cursor
            )
            res.fold(
                onSuccess = { page ->
                    historyCursor = page.nextCursor
                    _uiState.update { state ->
                        val merged = (state.history + page.items).distinctBy { it.id }
                        state.copy(
                            isLoadingMoreHistory = false,
                            history = merged,
                            hasMoreHistory = page.hasMore
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isLoadingMoreHistory = false, errorMessage = err.localizedMessage)
                    }
                }
            )
        }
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
                    loadMosqueSubData(mosque)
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
            loadMosqueSubData(mosque)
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
                    val updated = mosque.copy(
                        name = name,
                        nameLower = name.trim().lowercase(),
                        country = country,
                        countryCode = countryCode,
                        province = province,
                        city = city,
                        cityLower = city.trim().lowercase(),
                        locality = locality,
                        address = address,
                        latitude = latitude,
                        longitude = longitude,
                        imamName = imamName,
                        publicContactNumber = publicContactNumber,
                        additionalInfo = additionalInfo,
                        timezone = timezone
                    )
                    _uiState.update { state ->
                        state.copy(
                            isSaving = false,
                            statusMessage = "INFO_UPDATED",
                            selectedMosque = updated,
                            myMosques = state.myMosques.map { if (it.id == updated.id) updated else it }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSaving = false, errorMessage = err.localizedMessage) }
                }
            )
        }
    }

    fun resolveReport(reportId: String, resolution: String) {
        viewModelScope.launch {
            val res = imamRepository.resolveReportAsImam(reportId, resolution)
            res.onSuccess {
                _uiState.update { state ->
                    state.copy(
                        reports = state.reports.map {
                            if (it.id == reportId) it.copy(status = "RESOLVED", resolution = resolution) else it
                        }
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
