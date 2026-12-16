package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class GeoPointResult(
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val isGps: Boolean,
    val timeMillis: Long = System.currentTimeMillis()
)

data class WorldCityPreset(
    val city: String,
    val country: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String
)

object WorldCityPresets {
    val all = listOf(
        WorldCityPreset("Lahore", "Pakistan", "PK", 31.5204, 74.3587, "Asia/Karachi"),
        WorldCityPreset("Karachi", "Pakistan", "PK", 24.8607, 67.0011, "Asia/Karachi"),
        WorldCityPreset("Islamabad", "Pakistan", "PK", 33.6844, 73.0479, "Asia/Karachi"),
        WorldCityPreset("Makkah", "Saudi Arabia", "SA", 21.4225, 39.8262, "Asia/Riyadh"),
        WorldCityPreset("Madinah", "Saudi Arabia", "SA", 24.4672, 39.6112, "Asia/Riyadh"),
        WorldCityPreset("London", "United Kingdom", "GB", 51.5072, -0.1276, "Europe/London"),
        WorldCityPreset("Birmingham", "United Kingdom", "GB", 52.4862, -1.8904, "Europe/London"),
        WorldCityPreset("New York", "United States", "US", 40.7128, -74.0060, "America/New_York"),
        WorldCityPreset("Chicago", "United States", "US", 41.8781, -87.6298, "America/Chicago"),
        WorldCityPreset("Toronto", "Canada", "CA", 43.6532, -79.3832, "America/Toronto"),
        WorldCityPreset("Dubai", "United Arab Emirates", "AE", 25.2048, 55.2708, "Asia/Dubai"),
        WorldCityPreset("Istanbul", "Turkey", "TR", 41.0082, 28.9784, "Europe/Istanbul"),
        WorldCityPreset("Cairo", "Egypt", "EG", 30.0444, 31.2357, "Africa/Cairo"),
        WorldCityPreset("Kuala Lumpur", "Malaysia", "MY", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        WorldCityPreset("Jakarta", "Indonesia", "ID", -6.2088, 106.8456, "Asia/Jakarta"),
        WorldCityPreset("Sydney", "Australia", "AU", -33.8688, 151.2093, "Australia/Sydney")
    )
}

class LocationService(private val context: Context) {
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun getLastKnownLocation(maxAgeMillis: Long = DEFAULT_RECENT_AGE_MILLIS): GeoPointResult? {
        if (!hasLocationPermission()) return null
        return withTimeoutOrNull(1_000L) {
            suspendCancellableCoroutine { cont ->
                fusedClient.lastLocation
                    .addOnSuccessListener { last ->
                        if (last != null && (maxAgeMillis <= 0L || System.currentTimeMillis() - last.time <= maxAgeMillis)) {
                            cont.resume(last.toGeoPoint())
                        } else {
                            cont.resume(null)
                        }
                    }
                    .addOnFailureListener { cont.resume(null) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(timeoutMillis: Long = 4_500L): GeoPointResult? {
        if (!hasLocationPermission()) return null
        val fresh = withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine<GeoPointResult?> { cont ->
                val cts = CancellationTokenSource()
                fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                    .addOnSuccessListener { location ->
                        cont.resume(location?.toGeoPoint())
                    }
                    .addOnFailureListener { cont.resume(null) }
                cont.invokeOnCancellation { cts.cancel() }
            }
        }
        return fresh ?: getLastKnownLocation(maxAgeMillis = -1L)
    }

    private fun Location.toGeoPoint(): GeoPointResult = GeoPointResult(
        latitude = latitude,
        longitude = longitude,
        label = String.format(Locale.US, "%.4f, %.4f", latitude, longitude),
        isGps = true,
        timeMillis = time
    )

    companion object {
        const val DEFAULT_RECENT_AGE_MILLIS = 5 * 60 * 1000L
    }
}
