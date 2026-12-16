package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.PrayerName
import com.example.i18n.AppLanguage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "masjid_times_prefs")

data class UserPreferences(
    val language: AppLanguage = AppLanguage.URDU,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val selectedLat: Double = 31.5204,
    val selectedLng: Double = 74.3587,
    val selectedCityLabel: String = "Lahore, Pakistan",
    val hasExplicitLocation: Boolean = false,
    val scheduleChangeAlerts: Boolean = true,
    val nearbyMosqueAlerts: Boolean = false,
    val jummahAlerts: Boolean = true,
    val jamaatRemindersEnabled: Boolean = true,
    val defaultReminderOffsetMin: Int = 15,
    val fajrOffsetMin: Int = 15,
    val dhuhrOffsetMin: Int = 15,
    val asrOffsetMin: Int = 15,
    val maghribOffsetMin: Int = 10,
    val ishaOffsetMin: Int = 15,
    val fcmToken: String = ""
) {
    fun offsetFor(prayer: PrayerName): Int = when (prayer) {
        PrayerName.FAJR -> fajrOffsetMin
        PrayerName.DHUHR -> dhuhrOffsetMin
        PrayerName.ASR -> asrOffsetMin
        PrayerName.MAGHRIB -> maghribOffsetMin
        PrayerName.ISHA -> ishaOffsetMin
    }
}

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAT = doublePreferencesKey("selected_lat")
        val LNG = doublePreferencesKey("selected_lng")
        val CITY_LABEL = stringPreferencesKey("selected_city_label")
        val HAS_LOCATION = booleanPreferencesKey("has_explicit_location")
        val SCHEDULE_ALERTS = booleanPreferencesKey("schedule_change_alerts")
        val NEARBY_ALERTS = booleanPreferencesKey("nearby_mosque_alerts")
        val JUMMAH_ALERTS = booleanPreferencesKey("jummah_alerts")
        val JAMAAT_REMINDERS = booleanPreferencesKey("jamaat_reminders_enabled")
        val DEFAULT_OFFSET = intPreferencesKey("default_reminder_offset")
        val FAJR_OFFSET = intPreferencesKey("fajr_offset")
        val DHUHR_OFFSET = intPreferencesKey("dhuhr_offset")
        val ASR_OFFSET = intPreferencesKey("asr_offset")
        val MAGHRIB_OFFSET = intPreferencesKey("maghrib_offset")
        val ISHA_OFFSET = intPreferencesKey("isha_offset")
        val FCM_TOKEN = stringPreferencesKey("fcm_token")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val defaultOff = prefs[Keys.DEFAULT_OFFSET] ?: 15
        UserPreferences(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.SYSTEM,
            selectedLat = prefs[Keys.LAT] ?: 31.5204,
            selectedLng = prefs[Keys.LNG] ?: 74.3587,
            selectedCityLabel = prefs[Keys.CITY_LABEL] ?: "Lahore, Pakistan",
            hasExplicitLocation = prefs[Keys.HAS_LOCATION] ?: false,
            scheduleChangeAlerts = prefs[Keys.SCHEDULE_ALERTS] ?: true,
            nearbyMosqueAlerts = prefs[Keys.NEARBY_ALERTS] ?: false,
            jummahAlerts = prefs[Keys.JUMMAH_ALERTS] ?: true,
            jamaatRemindersEnabled = prefs[Keys.JAMAAT_REMINDERS] ?: true,
            defaultReminderOffsetMin = defaultOff,
            fajrOffsetMin = prefs[Keys.FAJR_OFFSET] ?: defaultOff,
            dhuhrOffsetMin = prefs[Keys.DHUHR_OFFSET] ?: defaultOff,
            asrOffsetMin = prefs[Keys.ASR_OFFSET] ?: defaultOff,
            maghribOffsetMin = prefs[Keys.MAGHRIB_OFFSET] ?: 10,
            ishaOffsetMin = prefs[Keys.ISHA_OFFSET] ?: defaultOff,
            fcmToken = prefs[Keys.FCM_TOKEN] ?: ""
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSelectedLocation(lat: Double, lng: Double, label: String) {
        context.dataStore.edit {
            it[Keys.LAT] = lat
            it[Keys.LNG] = lng
            it[Keys.CITY_LABEL] = label
            it[Keys.HAS_LOCATION] = true
        }
    }

    suspend fun setNotificationToggles(
        scheduleChange: Boolean? = null,
        nearby: Boolean? = null,
        jummah: Boolean? = null,
        jamaatReminders: Boolean? = null
    ) {
        context.dataStore.edit { prefs ->
            scheduleChange?.let { prefs[Keys.SCHEDULE_ALERTS] = it }
            nearby?.let { prefs[Keys.NEARBY_ALERTS] = it }
            jummah?.let { prefs[Keys.JUMMAH_ALERTS] = it }
            jamaatReminders?.let { prefs[Keys.JAMAAT_REMINDERS] = it }
        }
    }

    suspend fun setDefaultReminderOffset(minutes: Int) {
        val safe = minutes.coerceIn(1, 120)
        context.dataStore.edit {
            it[Keys.DEFAULT_OFFSET] = safe
            it[Keys.FAJR_OFFSET] = safe
            it[Keys.DHUHR_OFFSET] = safe
            it[Keys.ASR_OFFSET] = safe
            it[Keys.MAGHRIB_OFFSET] = safe
            it[Keys.ISHA_OFFSET] = safe
        }
    }

    suspend fun setPrayerReminderOffset(prayer: PrayerName, minutes: Int) {
        val safe = minutes.coerceIn(1, 120)
        context.dataStore.edit {
            val key = when (prayer) {
                PrayerName.FAJR -> Keys.FAJR_OFFSET
                PrayerName.DHUHR -> Keys.DHUHR_OFFSET
                PrayerName.ASR -> Keys.ASR_OFFSET
                PrayerName.MAGHRIB -> Keys.MAGHRIB_OFFSET
                PrayerName.ISHA -> Keys.ISHA_OFFSET
            }
            it[key] = safe
        }
    }

    suspend fun saveFcmToken(token: String) {
        context.dataStore.edit { it[Keys.FCM_TOKEN] = token }
    }
}
