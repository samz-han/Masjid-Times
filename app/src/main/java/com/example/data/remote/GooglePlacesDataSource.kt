package com.example.data.remote

import android.content.Context
import com.example.BuildConfig
import com.example.domain.model.Mosque
import com.example.domain.model.VerificationStatus
import com.example.util.GeohashUtil
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.CircularBounds
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.libraries.places.api.net.SearchByTextRequest
import com.google.android.libraries.places.api.net.SearchNearbyRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class PlacesSearchResult(
    val mosques: List<Mosque>,
    val mayHaveMoreInDenseArea: Boolean = false
)

interface PlacesDiscoveryDataSource {
    fun isConfigured(): Boolean

    suspend fun searchNearbyMosques(
        latitude: Double,
        longitude: Double,
        radiusMeters: Double = DEFAULT_RADIUS_METERS,
        maxResults: Int = DEFAULT_MAX_RESULTS
    ): Result<PlacesSearchResult>

    suspend fun searchMosquesByText(
        query: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double = 15_000.0,
        maxResults: Int = DEFAULT_MAX_RESULTS
    ): Result<PlacesSearchResult>

    companion object {
        const val DEFAULT_RADIUS_METERS = 5_000.0
        const val MIN_RADIUS_METERS = 500.0
        const val MAX_RADIUS_METERS = 50_000.0
        const val DEFAULT_MAX_RESULTS = 20
    }
}

class GooglePlacesDiscoveryDataSource(
    context: Context
) : PlacesDiscoveryDataSource {

    private val appContext: Context = context.applicationContext

    private data class SessionCacheEntry(
        val timestampMillis: Long,
        val result: PlacesSearchResult
    )

    // Ephemeral in-memory session cache only (never persisted to Room or Firestore).
    private val sessionCache = ConcurrentHashMap<String, SessionCacheEntry>()

    @Volatile
    private var placesClient: PlacesClient? = null

    private val minimalFields = listOf(
        Place.Field.ID,
        Place.Field.DISPLAY_NAME,
        Place.Field.FORMATTED_ADDRESS,
        Place.Field.LOCATION,
        Place.Field.PRIMARY_TYPE
    )

    override fun isConfigured(): Boolean {
        val key = BuildConfig.MAPS_API_KEY.trim()
        return key.isNotBlank() && key != "YOUR_GOOGLE_MAPS_API_KEY"
    }

    private fun getOrCreateClient(): PlacesClient {
        placesClient?.let { return it }
        synchronized(this) {
            placesClient?.let { return it }
            if (!Places.isInitialized()) {
                Places.initializeWithNewPlacesApiEnabled(appContext, BuildConfig.MAPS_API_KEY.trim())
            }
            return Places.createClient(appContext).also { placesClient = it }
        }
    }

    override suspend fun searchNearbyMosques(
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        maxResults: Int
    ): Result<PlacesSearchResult> {
        if (!isConfigured()) {
            return Result.success(PlacesSearchResult(emptyList(), mayHaveMoreInDenseArea = false))
        }

        val clampedRadius = radiusMeters.coerceIn(
            PlacesDiscoveryDataSource.MIN_RADIUS_METERS,
            PlacesDiscoveryDataSource.MAX_RADIUS_METERS
        )
        val clampedCount = maxResults.coerceIn(1, 20)
        val cacheKey = buildCacheKey("nearby", "", latitude, longitude, clampedRadius)
        readFreshCache(cacheKey)?.let { return Result.success(it) }

        return try {
            val client = getOrCreateClient()
            val bounds = CircularBounds.newInstance(LatLng(latitude, longitude), clampedRadius)
            val request = SearchNearbyRequest.builder(bounds, minimalFields)
                .setIncludedTypes(listOf("mosque"))
                .setRankPreference(SearchNearbyRequest.RankPreference.DISTANCE)
                .setMaxResultCount(clampedCount)
                .build()

            val response = client.searchNearby(request).await()
            val mosques = response.places.mapNotNull { mapPlaceToMosque(it) }
                .sortedBy { GeohashUtil.distanceKm(latitude, longitude, it.latitude, it.longitude) }
            val result = PlacesSearchResult(
                mosques = mosques,
                mayHaveMoreInDenseArea = mosques.size >= clampedCount
            )
            putCache(cacheKey, result)
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun searchMosquesByText(
        query: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        maxResults: Int
    ): Result<PlacesSearchResult> {
        val trimmed = query.trim()
        if (!isConfigured() || trimmed.length < 2) {
            return Result.success(PlacesSearchResult(emptyList(), mayHaveMoreInDenseArea = false))
        }

        val clampedRadius = radiusMeters.coerceIn(
            PlacesDiscoveryDataSource.MIN_RADIUS_METERS,
            PlacesDiscoveryDataSource.MAX_RADIUS_METERS
        )
        val clampedCount = maxResults.coerceIn(1, 20)
        val cacheKey = buildCacheKey("text", trimmed.lowercase(Locale.US), latitude, longitude, clampedRadius)
        readFreshCache(cacheKey)?.let { return Result.success(it) }

        return try {
            val client = getOrCreateClient()
            val locationBias = CircularBounds.newInstance(LatLng(latitude, longitude), clampedRadius)
            val request = SearchByTextRequest.builder(trimmed, minimalFields)
                .setIncludedType("mosque")
                .setLocationBias(locationBias)
                .setRankPreference(SearchByTextRequest.RankPreference.DISTANCE)
                .setMaxResultCount(clampedCount)
                .build()

            val response = client.searchByText(request).await()
            val mosques = response.places.mapNotNull { mapPlaceToMosque(it) }
                .sortedBy { GeohashUtil.distanceKm(latitude, longitude, it.latitude, it.longitude) }
            val result = PlacesSearchResult(
                mosques = mosques,
                mayHaveMoreInDenseArea = mosques.size >= clampedCount
            )
            putCache(cacheKey, result)
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapPlaceToMosque(place: Place): Mosque? {
        val placeId = place.id?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val displayName = place.displayName?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val coords = place.location ?: return null
        val formattedAddress = place.formattedAddress?.trim().orEmpty()
        val addressParts = formattedAddress.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val guessedCountry = addressParts.lastOrNull().orEmpty()
        val guessedCity = if (addressParts.size >= 2) addressParts[addressParts.size - 2] else ""

        return Mosque(
            id = "gplace_$placeId",
            name = displayName,
            country = guessedCountry,
            countryCode = "",
            province = "",
            city = guessedCity,
            locality = "",
            address = formattedAddress,
            latitude = coords.latitude,
            longitude = coords.longitude,
            geohash = GeohashUtil.encode(coords.latitude, coords.longitude, 7),
            imamName = "",
            publicContactNumber = null,
            imageUrl = null,
            additionalInfo = place.primaryType,
            verificationStatus = VerificationStatus.PENDING.name,
            ownerUid = "",
            adminUids = emptyList(),
            timezone = TimeZone.getDefault().id,
            googlePlaceId = placeId,
            isGooglePlaceResult = true
        )
    }

    private fun buildCacheKey(
        mode: String,
        query: String,
        lat: Double,
        lng: Double,
        radiusMeters: Double
    ): String {
        val qLat = (lat * 200.0).roundToInt() // ~550m grid buckets
        val qLng = (lng * 200.0).roundToInt()
        val qRadius = (radiusMeters / 500.0).roundToInt() * 500
        return "$mode|$query|$qLat|$qLng|$qRadius"
    }

    private fun readFreshCache(key: String): PlacesSearchResult? {
        val entry = sessionCache[key] ?: return null
        if (System.currentTimeMillis() - entry.timestampMillis > CACHE_TTL_MILLIS) {
            sessionCache.remove(key)
            return null
        }
        return entry.result
    }

    private fun putCache(key: String, result: PlacesSearchResult) {
        if (sessionCache.size >= MAX_CACHE_ENTRIES) {
            val oldestKey = sessionCache.entries.minByOrNull { it.value.timestampMillis }?.key
            if (oldestKey != null) sessionCache.remove(oldestKey)
        }
        sessionCache[key] = SessionCacheEntry(System.currentTimeMillis(), result)
    }

    companion object {
        private const val CACHE_TTL_MILLIS = 5 * 60 * 1000L
        private const val MAX_CACHE_ENTRIES = 24
    }
}
