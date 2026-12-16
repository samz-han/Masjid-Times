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

    fun setSearchQuery(q: String) {
        _uiState.update { it.copy(searchQuery = q) }
    }

    fun updateMosqueStatus(mosque: Mosque, status: VerificationStatus, reason: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.updateMosqueStatus(mosque, status, reason)
            _uiState.update { state ->
                res.fold(
                    onSuccess = { state.copy(isMutating = false, statusMessage = status.name) },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
            loadAll()
        }
    }

    fun deleteMosque(mosque: Mosque) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.deleteMosque(mosque)
            _uiState.update { state ->
                res.fold(
                    onSuccess = { state.copy(isMutating = false, statusMessage = "DELETED") },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
            loadAll()
        }
    }

    fun reviewSuggestion(suggestion: MosqueSuggestion, approve: Boolean, notes: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.reviewSuggestion(suggestion, approve, notes)
            _uiState.update { state ->
                res.fold(
                    onSuccess = { state.copy(isMutating = false, statusMessage = if (approve) "APPROVED" else "REJECTED") },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
            loadAll()
        }
    }

    fun assignAdmin(mosque: Mosque, user: UserProfile) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.assignMosqueAdministrator(mosque, user)
            _uiState.update { state ->
                res.fold(
                    onSuccess = { state.copy(isMutating = false, statusMessage = "ADMIN_ASSIGNED") },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
            loadAll()
        }
    }

    fun removeAdmin(assignment: MosqueAdminAssignment) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.removeMosqueAdministrator(assignment)
            _uiState.update { state ->
                res.fold(
                    onSuccess = { state.copy(isMutating = false, statusMessage = "ADMIN_REMOVED") },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
            loadAll()
        }
    }

    fun toggleSuperAdmin(user: UserProfile, grant: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.grantOrRevokeSuperAdmin(user, grant)
            _uiState.update { state ->
                res.fold(
                    onSuccess = { state.copy(isMutating = false, statusMessage = if (grant) "GRANTED" else "REVOKED") },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
            loadAll()
        }
    }

    fun resolveReport(report: MosqueReport, status: String, resolution: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            val res = superAdminRepository.resolveReport(report, status, resolution)
            _uiState.update { state ->
                res.fold(
                    onSuccess = { state.copy(isMutating = false, statusMessage = "REPORT_$status") },
                    onFailure = { e -> state.copy(isMutating = false, errorMessage = e.localizedMessage) }
                )
            }
            loadAll()
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
