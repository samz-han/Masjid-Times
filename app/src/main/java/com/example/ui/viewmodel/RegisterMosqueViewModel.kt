package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.ImamRepository
import com.example.data.remote.MosqueRepository
import com.example.util.LocationService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.TimeZone

data class RegisterMosqueUiState(
    val isSubmitting: Boolean = false,
    val submittedId: String? = null,
    val errorMessage: String? = null,
    val detectedLat: Double? = null,
    val detectedLng: Double? = null,
    val detectedTimezone: String = TimeZone.getDefault().id
)

class RegisterMosqueViewModel(
    private val mosqueRepository: MosqueRepository,
    private val imamRepository: ImamRepository,
    private val locationService: LocationService
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterMosqueUiState())
    val uiState: StateFlow<RegisterMosqueUiState> = _uiState.asStateFlow()

    fun detectGps() {
        viewModelScope.launch {
            val geo = locationService.getCurrentLocation()
            if (geo != null) {
                _uiState.update {
                    it.copy(
                        detectedLat = geo.latitude,
                        detectedLng = geo.longitude,
                        errorMessage = null
                    )
                }
            } else {
                _uiState.update {
                    it.copy(errorMessage = "Could not detect GPS coordinates. Enter manually or adjust map pin.")
                }
            }
        }
    }

    fun submitAsImam(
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
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, submittedId = null) }
            val result = imamRepository.registerMosqueAsImam(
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
            _uiState.update {
                result.fold(
                    onSuccess = { id -> it.copy(isSubmitting = false, submittedId = id) },
                    onFailure = { err -> it.copy(isSubmitting = false, errorMessage = err.localizedMessage) }
                )
            }
        }
    }

    fun submitAsVisitorSuggestion(
        name: String,
        country: String,
        countryCode: String,
        province: String,
        city: String,
        locality: String,
        address: String,
        latitude: Double,
        longitude: Double,
        imamName: String?,
        publicContactNumber: String?,
        additionalInfo: String?,
        timezone: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, submittedId = null) }
            val result = mosqueRepository.submitVisitorSuggestion(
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
            _uiState.update {
                result.fold(
                    onSuccess = { id -> it.copy(isSubmitting = false, submittedId = id) },
                    onFailure = { err -> it.copy(isSubmitting = false, errorMessage = err.localizedMessage) }
                )
            }
        }
    }

    fun resetStatus() {
        _uiState.update { it.copy(submittedId = null, errorMessage = null) }
    }
}
