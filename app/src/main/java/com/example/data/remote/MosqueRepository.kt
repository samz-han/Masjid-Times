package com.example.data.remote

import com.example.data.local.FavouriteMosqueEntity
import com.example.data.local.MasjidDao
import com.example.data.local.RoomModelMapper.toDomain
import com.example.data.local.RoomModelMapper.toEntity
import com.example.domain.model.Mosque
import com.example.domain.model.PrayerSchedule
import com.example.domain.model.ReportType
import com.example.util.GeohashUtil
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class MosqueDiscoveryResult(
    val mosques: List<Mosque>,
    val schedulesByMosqueId: Map<String, List<PrayerSchedule>>,
    val isFromCache: Boolean,
    val lastSyncedMillis: Long,
    val precisionUsed: Int,
    val canExpandFurther: Boolean
)

class MosqueRepository(
    private val db: FirebaseFirestore,
    private val dao: MasjidDao
) {
    fun observeFavourites(): Flow<List<FavouriteMosqueEntity>> = dao.observeFavourites()

    fun observeCachedMosques(): Flow<List<Mosque>> =
        dao.observeCachedMosques().map { list -> list.map { it.toDomain() } }

    fun observeCachedSchedules(mosqueId: String): Flow<List<PrayerSchedule>> =
        dao.observeSchedulesForMosque(mosqueId).map { list -> list.map { it.toDomain() } }

    /**
     * Progressive geohash discovery: starts tight (precision 5 -> ~5km) and widens automatically
     * until results are found or worldwide paginated query is reached. Caches all retrieved records in Room.
     */
    suspend fun discoverMosquesProgressive(
        latitude: Double,
        longitude: Double,
        minPrecision: Int = 5,
        pageSize: Long = 25L
    ): MosqueDiscoveryResult {
        val precisions = (minPrecision downTo 2).toList()
        val collected = linkedMapOf<String, Mosque>()
        var precisionUsed = minPrecision

        try {
            for (precision in precisions) {
                precisionUsed = precision
                val prefixes = GeohashUtil.boundsAndNeighbors(latitude, longitude, precision)
                for (prefix in prefixes) {
                    val end = prefix + "\uf8ff"
                    val snap = db.collection("mosques")
                        .whereIn("verificationStatus", listOf("VERIFIED", "PENDING"))
                        .orderBy("geohash")
                        .startAt(prefix)
                        .endAt(end)
                        .limit(pageSize)
                        .get()
                        .await()
                    val list = snap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    list.forEach { collected[it.id] = it }
                    if (collected.size >= pageSize.toInt()) break
                }
                if (collected.isNotEmpty()) break
            }

            if (collected.isEmpty()) {
                precisionUsed = 0
                val globalSnap = db.collection("mosques")
                    .whereIn("verificationStatus", listOf("VERIFIED", "PENDING"))
                    .orderBy("lastScheduleUpdatedAt", Query.Direction.DESCENDING)
                    .limit(pageSize)
                    .get()
                    .await()
                val list = globalSnap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                list.forEach { collected[it.id] = it }
            }

            val mosques = collected.values.sortedBy {
                GeohashUtil.distanceKm(latitude, longitude, it.latitude, it.longitude)
            }
            val now = System.currentTimeMillis()
            if (mosques.isNotEmpty()) {
                dao.upsertMosques(mosques.map { it.toEntity(now) })
            }

            val schedulesMap = fetchAndCacheSchedulesForMosques(mosques.map { it.id })
            return MosqueDiscoveryResult(
                mosques = mosques,
                schedulesByMosqueId = schedulesMap,
                isFromCache = false,
                lastSyncedMillis = now,
                precisionUsed = precisionUsed,
                canExpandFurther = precisionUsed > 0
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "mosques")
            return loadFromRoomCache(latitude, longitude)
        }
    }

    suspend fun searchMosques(
        queryText: String,
        userLat: Double,
        userLng: Double,
        limitCount: Long = 40L
    ): MosqueDiscoveryResult {
        val trimmed = queryText.trim().lowercase()
        return try {
            val snap = db.collection("mosques")
                .whereIn("verificationStatus", listOf("VERIFIED", "PENDING"))
                .orderBy("lastScheduleUpdatedAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .get()
                .await()
            val all = snap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val now = System.currentTimeMillis()
            if (all.isNotEmpty()) {
                dao.upsertMosques(all.map { it.toEntity(now) })
            }
            val filtered = if (trimmed.isBlank()) {
                all
            } else {
                all.filter { m ->
                    m.name.lowercase().contains(trimmed) ||
                        m.city.lowercase().contains(trimmed) ||
                        m.locality.lowercase().contains(trimmed) ||
                        m.province.lowercase().contains(trimmed) ||
                        m.country.lowercase().contains(trimmed) ||
                        m.address.lowercase().contains(trimmed)
                }
            }.sortedBy { GeohashUtil.distanceKm(userLat, userLng, it.latitude, it.longitude) }

            val schedulesMap = fetchAndCacheSchedulesForMosques(filtered.map { it.id })
            MosqueDiscoveryResult(
                mosques = filtered,
                schedulesByMosqueId = schedulesMap,
                isFromCache = false,
                lastSyncedMillis = now,
                precisionUsed = 0,
                canExpandFurther = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "mosques")
            val cached = loadFromRoomCache(userLat, userLng)
            if (trimmed.isBlank()) cached else cached.copy(
                mosques = cached.mosques.filter { m ->
                    m.name.lowercase().contains(trimmed) ||
                        m.city.lowercase().contains(trimmed) ||
                        m.locality.lowercase().contains(trimmed) ||
                        m.country.lowercase().contains(trimmed)
                }
            )
        }
    }

    suspend fun loadMosqueDetails(mosqueId: String): Pair<Mosque?, List<PrayerSchedule>> {
        return try {
            val mosqueSnap = db.collection("mosques").document(mosqueId).get().await()
            val mosque = mosqueSnap.toObject(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val now = System.currentTimeMillis()
            if (mosque != null) {
                dao.upsertMosque(mosque.toEntity(now))
            }
            val schedSnap = db.collection("prayerSchedules")
                .whereEqualTo("mosqueId", mosqueId)
                .whereEqualTo("publicVisible", true)
                .get()
                .await()
            val schedules = schedSnap.toObjects(PrayerSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (schedules.isNotEmpty()) {
                dao.deleteSchedulesForMosque(mosqueId)
                dao.upsertSchedules(schedules.map { it.toEntity(now) })
            }
            val finalMosque = mosque ?: dao.getCachedMosque(mosqueId)?.toDomain()
            val finalSchedules = if (schedules.isNotEmpty()) schedules else dao.getSchedulesForMosqueOnce(mosqueId).map { it.toDomain() }
            finalMosque to finalSchedules
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "mosques/$mosqueId")
            val cachedMosque = dao.getCachedMosque(mosqueId)?.toDomain()
            val cachedSchedules = dao.getSchedulesForMosqueOnce(mosqueId).map { it.toDomain() }
            cachedMosque to cachedSchedules
        }
    }

    suspend fun toggleFavourite(mosqueId: String, notificationsEnabled: Boolean = true): Boolean {
        val current = dao.getFavouritesOnce().firstOrNull { it.mosqueId == mosqueId }
        return if (current != null) {
            dao.removeFavourite(mosqueId)
            syncFavouriteRemote(mosqueId, remove = true, notificationsEnabled = false)
            false
        } else {
            dao.upsertFavourite(
                FavouriteMosqueEntity(
                    mosqueId = mosqueId,
                    notificationsEnabled = notificationsEnabled,
                    addedAtMillis = System.currentTimeMillis()
                )
            )
            syncFavouriteRemote(mosqueId, remove = false, notificationsEnabled = notificationsEnabled)
            true
        }
    }

    suspend fun setFavouriteNotifications(mosqueId: String, enabled: Boolean) {
        val existing = dao.getFavouritesOnce().firstOrNull { it.mosqueId == mosqueId }
        dao.upsertFavourite(
            FavouriteMosqueEntity(
                mosqueId = mosqueId,
                notificationsEnabled = enabled,
                addedAtMillis = existing?.addedAtMillis ?: System.currentTimeMillis()
            )
        )
        syncFavouriteRemote(mosqueId, remove = false, notificationsEnabled = enabled)
    }

    private suspend fun syncFavouriteRemote(mosqueId: String, remove: Boolean, notificationsEnabled: Boolean) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val path = "userFavourites/$uid/mosques/$mosqueId"
        try {
            val docRef = db.collection("userFavourites").document(uid).collection("mosques").document(mosqueId)
            if (remove) {
                docRef.delete().await()
            } else {
                docRef.set(
                    mapOf(
                        "mosqueId" to mosqueId,
                        "notificationsEnabled" to notificationsEnabled,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun submitVisitorSuggestion(
        name: String,
        country: String,
        countryCode: String?,
        province: String?,
        city: String,
        locality: String?,
        address: String,
        latitude: Double,
        longitude: Double,
        imamName: String?,
        publicContactNumber: String?,
        additionalInfo: String?,
        timezone: String
    ): Result<String> {
        val suggestionId = "sug_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "mosqueSuggestions/$suggestionId"
        return try {
            val geohash = GeohashUtil.encode(latitude, longitude, 7)
            val payload = mutableMapOf<String, Any?>(
                "name" to name.trim().take(140),
                "country" to country.trim().take(80),
                "countryCode" to countryCode?.trim()?.uppercase()?.take(4)?.takeIf { it.isNotBlank() },
                "province" to province?.trim()?.take(80)?.takeIf { it.isNotBlank() },
                "city" to city.trim().take(80),
                "locality" to locality?.trim()?.take(100)?.takeIf { it.isNotBlank() },
                "address" to address.trim().take(300),
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "geohash" to geohash,
                "imamName" to imamName?.trim()?.take(100)?.takeIf { it.isNotBlank() },
                "publicContactNumber" to publicContactNumber?.trim()?.take(30)?.takeIf { it.isNotBlank() },
                "additionalInfo" to additionalInfo?.trim()?.take(1000)?.takeIf { it.isNotBlank() },
                "timezone" to timezone.trim().take(64).ifBlank { "UTC" },
                "status" to "PENDING",
                "submittedByUid" to Firebase.auth.currentUser?.uid,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("mosqueSuggestions").document(suggestionId).set(payload).await()
            Result.success(suggestionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        mosque: Mosque,
        reportType: ReportType,
        description: String
    ): Result<Unit> {
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "mosqueReports/$reportId"
        return try {
            require(description.trim().length >= 3) { "Description must be at least 3 characters" }
            val payload = mutableMapOf<String, Any?>(
                "mosqueId" to mosque.id,
                "mosqueName" to mosque.name.take(140),
                "mosqueOwnerUid" to mosque.ownerUid,
                "reportType" to reportType.name,
                "description" to description.trim().take(1000),
                "reporterUid" to Firebase.auth.currentUser?.uid,
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("mosqueReports").document(reportId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateNotificationToken(
        fcmToken: String,
        subscribedMosqueIds: List<String>,
        nearbyAlertsEnabled: Boolean,
        scheduleChangeAlerts: Boolean,
        jummahAlerts: Boolean,
        latitude: Double,
        longitude: Double
    ) {
        if (fcmToken.length < 10) return
        val tokenId = "tok_${fcmToken.hashCode().toUInt()}"
        val path = "notificationTokens/$tokenId"
        try {
            val payload = mutableMapOf<String, Any?>(
                "fcmToken" to fcmToken.take(512),
                "userId" to Firebase.auth.currentUser?.uid,
                "subscribedMosqueIds" to subscribedMosqueIds.take(50),
                "nearbyAlertsEnabled" to nearbyAlertsEnabled,
                "scheduleChangeAlerts" to scheduleChangeAlerts,
                "jummahAlerts" to jummahAlerts,
                "geohashPrefix" to GeohashUtil.encode(latitude, longitude, 4),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.collection("notificationTokens").document(tokenId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    private suspend fun fetchAndCacheSchedulesForMosques(mosqueIds: List<String>): Map<String, List<PrayerSchedule>> {
        val result = mutableMapOf<String, MutableList<PrayerSchedule>>()
        if (mosqueIds.isEmpty()) return result
        val now = System.currentTimeMillis()
        for (chunk in mosqueIds.chunked(10)) {
            try {
                val snap = db.collection("prayerSchedules")
                    .whereIn("mosqueId", chunk)
                    .whereEqualTo("publicVisible", true)
                    .get()
                    .await()
                val schedules = snap.toObjects(PrayerSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (schedules.isNotEmpty()) {
                    dao.upsertSchedules(schedules.map { it.toEntity(now) })
                }
                schedules.forEach { s ->
                    result.getOrPut(s.mosqueId) { mutableListOf() }.add(s)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.LIST, "prayerSchedules")
            }
        }
        for (id in mosqueIds) {
            if (!result.containsKey(id)) {
                val cached = dao.getSchedulesForMosqueOnce(id).map { it.toDomain() }
                if (cached.isNotEmpty()) result[id] = cached.toMutableList()
            }
        }
        return result
    }

    suspend fun loadFromRoomCache(latitude: Double, longitude: Double): MosqueDiscoveryResult {
        val cachedEntities = dao.getAllCachedMosquesOnce()
        val cachedMosques = cachedEntities
            .map { it.toDomain() }
            .filter { it.verificationStatus == "VERIFIED" || it.verificationStatus == "PENDING" }
            .sortedBy { GeohashUtil.distanceKm(latitude, longitude, it.latitude, it.longitude) }
        val allSchedules = dao.getAllCachedSchedulesOnce().map { it.toDomain() }
        val scheduleMap = allSchedules.groupBy { it.mosqueId }
        val newest = cachedEntities.maxOfOrNull { it.cachedAtMillis } ?: 0L
        return MosqueDiscoveryResult(
            mosques = cachedMosques,
            schedulesByMosqueId = scheduleMap,
            isFromCache = true,
            lastSyncedMillis = newest,
            precisionUsed = 0,
            canExpandFurther = false
        )
    }
}
