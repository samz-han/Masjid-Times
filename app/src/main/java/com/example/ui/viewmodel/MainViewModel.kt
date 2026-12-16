package com.example.ui.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.MasjidDao
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.AuthRepository
import com.example.data.remote.AuthenticatedSession
import com.example.data.remote.MosqueRepository
import com.example.domain.model.PrayerName
import com.example.i18n.AppLanguage
import com.example.notifications.JamaatReminderScheduler
import com.example.notifications.NotificationHelper
import com.example.ui.theme.ThemeMode
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class MainViewModel(
    private val appContext: Context,
    private val prefsRepo: UserPreferencesRepository,
    private val authRepository: AuthRepository,
    private val mosqueRepository: MosqueRepository,
    private val dao: MasjidDao
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _session = MutableStateFlow<AuthenticatedSession?>(null)
    val session: StateFlow<AuthenticatedSession?> = _session.asStateFlow()

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = true
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentConnectivity()
        }
    }

    init {
        NotificationHelper.ensureChannels(appContext)
        try {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(req, networkCallback)
        } catch (_: Exception) { }

        viewModelScope.launch {
            authRepository.observeAuthUser().collectLatest { user ->
                _session.value = if (user != null) {
                    authRepository.loadAuthenticatedSession(user)
                } else {
                    null
                }
                if (user != null) {
                    syncNotificationTokenRemote()
                }
            }
        }
    }

    private fun checkCurrentConnectivity(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            NotificationHelper.ensureChannels(appContext, isUrdu = language == AppLanguage.URDU)
            if (_session.value != null) {
                authRepository.updateOwnProfile(
                    displayName = _session.value?.profile?.displayName
                        ?: _session.value?.user?.displayName ?: "Imam",
                    phoneNumber = _session.value?.profile?.phoneNumber,
                    preferredLanguage = language.code
                )
            }
            JamaatReminderScheduler.rescheduleAll(appContext)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setNotificationToggles(
        scheduleChange: Boolean? = null,
        nearby: Boolean? = null,
        jummah: Boolean? = null,
        jamaatReminders: Boolean? = null
    ) {
        viewModelScope.launch {
            prefsRepo.setNotificationToggles(scheduleChange, nearby, jummah, jamaatReminders)
            JamaatReminderScheduler.rescheduleAll(appContext)
            syncNotificationTokenRemote()
        }
    }

    fun setDefaultReminderOffset(minutes: Int) {
        viewModelScope.launch {
            prefsRepo.setDefaultReminderOffset(minutes)
            JamaatReminderScheduler.rescheduleAll(appContext)
        }
    }

    fun setPrayerReminderOffset(prayer: PrayerName, minutes: Int) {
        viewModelScope.launch {
            prefsRepo.setPrayerReminderOffset(prayer, minutes)
            JamaatReminderScheduler.rescheduleAll(appContext)
        }
    }

    fun refreshSession() {
        viewModelScope.launch {
            val user = _session.value?.user ?: return@launch
            _session.value = authRepository.loadAuthenticatedSession(user)
        }
    }

    fun signOut(credentialManager: CredentialManager) {
        viewModelScope.launch {
            authRepository.signOut(credentialManager)
            _session.value = null
        }
    }

    fun syncNotificationTokenRemote() {
        viewModelScope.launch {
            try {
                val token = FirebaseMessaging.getInstance().token.await()
                if (!token.isNullOrBlank()) {
                    prefsRepo.saveFcmToken(token)
                    val prefs = preferences.value
                    val favIds = dao.getFavouritesOnce().filter { it.notificationsEnabled }.map { it.mosqueId }
                    mosqueRepository.updateNotificationToken(
                        fcmToken = token,
                        subscribedMosqueIds = favIds,
                        nearbyAlertsEnabled = prefs.nearbyMosqueAlerts,
                        scheduleChangeAlerts = prefs.scheduleChangeAlerts,
                        jummahAlerts = prefs.jummahAlerts,
                        latitude = prefs.selectedLat,
                        longitude = prefs.selectedLng
                    )
                }
            } catch (_: Exception) { }
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) { }
    }
}
