package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.AdminDashboardData
import com.example.data.remote.SuperAdminRepository
import com.example.domain.model.Mosque
import com.example.domain.model.MosqueAdminAssignment
import com.example.domain.model.MosqueReport
import com.example.domain.model.MosqueSuggestion
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.model.VerificationStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SuperAdminUiState(
    val isLoading: Boolean = true,
    val data: AdminDashboardData = AdminDashboardData(
        mosques = emptyList(),
        suggestions = emptyList(),
        reports = emptyList(),
        users = emptyList(),
        adminAssignments = emptyList(),
        auditLogs = emptyList()
    ),
    val searchQuery: String = "",
    val isMutating: Boolean = false,
    val isLoadingMore: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class SuperAdminViewModel(
    private val superAdminRepository: SuperAdminRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SuperAdminUiState())
    val uiState: StateFlow<SuperAdminUiState> = _uiState.asStateFlow()

    init {
        loadAll()
    }

    fun loadAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = superAdminRepository.loadDashboardData()
            _uiState.update {
                result.fold(
                    onSuccess = { d -> it.copy(isLoading = false, data = d) },
                    onFailure = { err -> it.copy(isLoading = false, errorMessage = err.localizedMessage) }
                )
            }
        }
    }

    fun loadMoreMosques() {
        val cursor = _uiState.value.data.mosquesCursor ?: return
        if (_uiState.value.isLoadingMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            superAdminRepository.loadMoreMosques(cursor).fold(
                onSuccess = { page ->
                    _uiState.update { s ->
                        s.copy(
                            isLoadingMore = false,
                            data = s.data.copy(
                                mosques = (s.data.mosques + page.items).distinctBy { it.id },
                                mosquesCursor = page.nextCursor,
                                hasMoreMosques = page.hasMore
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoadingMore = false, errorMessage = err.localizedMessage) }
                }
            )
        }
    }

    fun loadMoreSuggestions() {
        val cursor = _uiState.value.data.suggestionsCursor ?: return
        if (_uiState.value.isLoadingMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            superAdminRepository.loadMoreSuggestions(cursor).fold(
                onSuccess = { page ->
                    _uiState.update { s ->
                        s.copy(
                            isLoadingMore = false,
                            data = s.data.copy(
                                suggestions = (s.data.suggestions + page.items).distinctBy { it.id },
                                suggestionsCursor = page.nextCursor,
                                hasMoreSuggestions = page.hasMore
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoadingMore = false, errorMessage = err.localizedMessage) }
                }
            )
        }
    }

    fun loadMoreReports() {
        val cursor = _uiState.value.data.reportsCursor ?: return
        if (_uiState.value.isLoadingMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            superAdminRepository.loadMoreReports(cursor).fold(
                onSuccess = { page ->
                    _uiState.update { s ->
                        s.copy(
                            isLoadingMore = false,
                            data = s.data.copy(
                                reports = (s.data.reports + page.items).distinctBy { it.id },
                                reportsCursor = page.nextCursor,
                                hasMoreReports = page.hasMore
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoadingMore = false, errorMessage = err.localizedMessage) }
                }
            )
        }
    }

    fun loadMoreUsersAndAssignments() {
        val data = _uiState.value.data
        if (_uiState.value.isLoadingMore) return
        val uCursor = data.usersCursor
        val aCursor = data.assignmentsCursor
        if (uCursor == null && aCursor == null) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            var nextData = _uiState.value.data
            if (data.hasMoreUsers && uCursor != null) {
                superAdminRepository.loadMoreUsers(uCursor).onSuccess { page ->
                    nextData = nextData.copy(
                        users = (nextData.users + page.items).distinctBy { it.uid },
                        usersCursor = page.nextCursor,
                        hasMoreUsers = page.hasMore
                    )
                }
            }
            if (data.hasMoreAssignments && aCursor != null) {
                superAdminRepository.loadMoreAdminAssignments(aCursor).onSuccess { page ->
                    nextData = nextData.copy(
                        adminAssignments = (nextData.adminAssignments + page.items).distinctBy { it.id },
                        assignmentsCursor = page.nextCursor,
                        hasMoreAssignments = page.hasMore
                    )
                }
            }
            _uiState.update { it.copy(isLoadingMore = false, data = nextData) }
        }
    }

    fun loadMoreAuditLogs() {
        val cursor = _uiState.value.data.auditLogsCursor ?: return
        if (_uiState.value.isLoadingMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            superAdminRepository.loadMoreAuditLogs(cursor).fold(
                onSuccess = { page ->
                    _uiState.update { s ->
                        s.copy(
                            isLoadingMore = false,
                            data = s.data.copy(
                                auditLogs = (s.data.auditLogs + page.items).distinctBy { it.id },
                                auditLogsCursor = page.nextCursor,
                                hasMoreAuditLogs = page.hasMore
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoadingMore = false, errorMessage = err.localizedMessage) }
                }
            )
        }
    }

    fun setSearchQuery(q: String) {
        _uiState.update { it.copy(searchQuery = q) }
    }

    fun updateMosqueStatus(mosque: Mosque, status: VerificationStatus, reason: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.updateMosqueStatus(mosque, status, reason)
            _uiState.update { state ->
                res.fold(
                    onSuccess = {
                        state.copy(
                            isMutating = false,
                            statusMessage = status.name,
                            data = state.data.copy(
                                mosques = state.data.mosques.map {
                                    if (it.id == mosque.id) {
                                        it.copy(
                                            verificationStatus = status.name,
                                            rejectionReason = reason ?: it.rejectionReason
                                        )
                                    } else it
                                }
                            )
                        )
                    },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
        }
    }

    fun deleteMosque(mosque: Mosque) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.deleteMosque(mosque)
            _uiState.update { state ->
                res.fold(
                    onSuccess = {
                        state.copy(
                            isMutating = false,
                            statusMessage = "DELETED",
                            data = state.data.copy(
                                mosques = state.data.mosques.filterNot { it.id == mosque.id }
                            )
                        )
                    },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
        }
    }

    fun reviewSuggestion(suggestion: MosqueSuggestion, approve: Boolean, notes: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.reviewSuggestion(suggestion, approve, notes)
            _uiState.update { state ->
                res.fold(
                    onSuccess = {
                        state.copy(
                            isMutating = false,
                            statusMessage = if (approve) "APPROVED" else "REJECTED",
                            data = state.data.copy(
                                suggestions = state.data.suggestions.map {
                                    if (it.id == suggestion.id) {
                                        it.copy(
                                            status = if (approve) "APPROVED" else "REJECTED",
                                            reviewNotes = notes
                                        )
                                    } else it
                                }
                            )
                        )
                    },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
            if (approve && res.isSuccess) {
                loadAll()
            }
        }
    }

    fun assignAdmin(mosque: Mosque, user: UserProfile) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.assignMosqueAdministrator(mosque, user)
            _uiState.update { state ->
                res.fold(
                    onSuccess = {
                        val assignmentId = "adm_${mosque.id.take(12)}_${user.uid.take(12)}"
                        val newAsg = MosqueAdminAssignment(
                            id = assignmentId,
                            mosqueId = mosque.id,
                            mosqueName = mosque.name,
                            mosqueOwnerUid = mosque.ownerUid,
                            userUid = user.uid,
                            userDisplayName = user.displayName
                        )
                        state.copy(
                            isMutating = false,
                            statusMessage = "ADMIN_ASSIGNED",
                            data = state.data.copy(
                                mosques = state.data.mosques.map {
                                    if (it.id == mosque.id) it.copy(adminUids = (it.adminUids + user.uid).distinct()) else it
                                },
                                adminAssignments = (listOf(newAsg) + state.data.adminAssignments).distinctBy { it.id },
                                users = state.data.users.map {
                                    if (it.uid == user.uid && it.roleEnum != UserRole.SUPER_ADMIN) {
                                        it.copy(role = UserRole.MOSQUE_ADMIN.name)
                                    } else it
                                }
                            )
                        )
                    },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
        }
    }

    fun removeAdmin(assignment: MosqueAdminAssignment) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.removeMosqueAdministrator(assignment)
            _uiState.update { state ->
                res.fold(
                    onSuccess = {
                        state.copy(
                            isMutating = false,
                            statusMessage = "ADMIN_REMOVED",
                            data = state.data.copy(
                                adminAssignments = state.data.adminAssignments.filterNot { it.id == assignment.id },
                                mosques = state.data.mosques.map { m ->
                                    if (m.id == assignment.mosqueId) {
                                        m.copy(adminUids = m.adminUids.filter { it != assignment.userUid })
                                    } else m
                                }
                            )
                        )
                    },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
        }
    }

    fun toggleSuperAdmin(user: UserProfile, grant: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.grantOrRevokeSuperAdmin(user, grant)
            _uiState.update { state ->
                res.fold(
                    onSuccess = {
                        state.copy(
                            isMutating = false,
                            statusMessage = if (grant) "GRANTED" else "REVOKED",
                            data = state.data.copy(
                                users = state.data.users.map {
                                    if (it.uid == user.uid) {
                                        it.copy(role = if (grant) UserRole.SUPER_ADMIN.name else UserRole.IMAM.name)
                                    } else it
                                }
                            )
                        )
                    },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
        }
    }

    fun resolveReport(report: MosqueReport, status: String, resolution: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.resolveReport(report, status, resolution)
            _uiState.update { state ->
                res.fold(
                    onSuccess = {
                        state.copy(
                            isMutating = false,
                            statusMessage = "REPORT_$status",
                            data = state.data.copy(
                                reports = state.data.reports.map {
                                    if (it.id == report.id) it.copy(status = status, resolution = resolution) else it
                                }
                            )
                        )
                    },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
