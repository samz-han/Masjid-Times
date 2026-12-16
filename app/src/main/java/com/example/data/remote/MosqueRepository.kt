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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class MosqueDiscoveryResult(
    val mosques: List<Mosque>,
    val schedulesByMosqueId: Map<String, List<PrayerSchedule>>,
    val isFromCache: Boolean,
    val lastSyncedMillis: Long,
    val precisionUsed: Int,
    val canExpandFurther: Boolean,
    val nextCursor: DocumentSnapshot? = null,
    val hasMore: Boolean = false
)

class MosqueRepository(
    private val db: FirebaseFirestore,
    private val dao: MasjidDao
) {
    private val transientMosquesById = ConcurrentHashMap<String, Mosque>()

    fun registerTransientMosques(mosques: List<Mosque>) {
        mosques.forEach { mosque ->
            transientMosquesById[mosque.id] = mosque
        }
    }

    fun getTransientMosque(mosqueId: String): Mosque? = transientMosquesById[mosqueId]

    fun observeFavourites(): Flow<List<FavouriteMosqueEntity>> = dao.observeFavourites()

    fun observeCachedMosques(): Flow<List<Mosque>> =
        dao.observeCachedMosques().map { list -> list.map { it.toDomain() } }

    fun observeCachedSchedules(mosqueId: String): Flow<List<PrayerSchedule>> =
        dao.observeSchedulesForMosque(mosqueId).map { list -> list.map { it.toDomain() } }

    /**
     * Concurrent geohash discovery: defaults to precision 5 (~5 km neighborhood + neighbors)
     * querying VERIFIED mosques only and skipping prayerSchedule reads for mosques whose
     * lastScheduleUpdatedAt has not changed since they were cached in Room.
     */
    suspend fun discoverMosquesProgressive(
        latitude: Double,
        longitude: Double,
        minPrecision: Int = 5,
        pageSize: Long = 20L,
        radiusKm: Double = 5.0,
        allowAutoExpand: Boolean = false
    ): MosqueDiscoveryResult {
        val targetPrecision = precisionForRadiusKm(radiusKm).coerceAtLeast(minPrecision)
        val precisionsToTry = if (allowAutoExpand) {
            (targetPrecision downTo 2).toList()
        } else {
            listOf(targetPrecision)
        }
        val collected = linkedMapOf<String, Mosque>()
        var precisionUsed = targetPrecision
        var globalCursor: DocumentSnapshot? = null
        var globalHasMore = false

        try {
            if (targetPrecision == 0) {
                precisionUsed = 0
                val globalSnap = db.collection("mosques")
                    .whereEqualTo("verificationStatus", "VERIFIED")
                    .orderBy("lastScheduleUpdatedAt", Query.Direction.DESCENDING)
                    .limit(pageSize)
                    .get()
                    .await()
                val list = globalSnap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                list.forEach { collected[it.id] = it }
                globalCursor = globalSnap.documents.lastOrNull()
                globalHasMore = globalSnap.size().toLong() >= pageSize
            } else {
                for (precision in precisionsToTry) {
                    precisionUsed = precision
                    val prefixes = GeohashUtil.boundsAndNeighbors(latitude, longitude, precision)
                    val batchResults = fetchGeohashPrefixesConcurrently(prefixes, pageSize)
                    batchResults.forEach { m -> collected[m.id] = m }
                    if (collected.isNotEmpty()) break
                }

                if (allowAutoExpand && collected.isEmpty()) {
                    precisionUsed = 0
                    val globalSnap = db.collection("mosques")
                        .whereEqualTo("verificationStatus", "VERIFIED")
                        .orderBy("lastScheduleUpdatedAt", Query.Direction.DESCENDING)
                        .limit(pageSize)
                        .get()
                        .await()
                    val list = globalSnap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    list.forEach { collected[it.id] = it }
                    globalCursor = globalSnap.documents.lastOrNull()
                    globalHasMore = globalSnap.size().toLong() >= pageSize
                }
            }

            val mosques = collected.values
                .map { it.copy(isGooglePlaceResult = false) }
                .filter { m ->
                    precisionUsed == 0 ||
                        GeohashUtil.distanceKm(latitude, longitude, m.latitude, m.longitude) <= (radiusKm * 2.2).coerceAtLeast(10.0)
                }
                .sortedBy {
                    GeohashUtil.distanceKm(latitude, longitude, it.latitude, it.longitude)
                }

            val cachedBeforeUpsert = loadCachedScheduleTimestamps(mosques.map { it.id })
            val now = System.currentTimeMillis()
            if (mosques.isNotEmpty()) {
                dao.upsertMosques(mosques.map { it.toEntity(now) })
                registerTransientMosques(mosques)
            }

            val schedulesMap = fetchAndCacheSchedulesForMosques(
                mosques = mosques,
                previousScheduleTimestampsById = cachedBeforeUpsert
            )
            return MosqueDiscoveryResult(
                mosques = mosques,
                schedulesByMosqueId = schedulesMap,
                isFromCache = false,
                lastSyncedMillis = now,
                precisionUsed = precisionUsed,
                canExpandFurther = precisionUsed > 0,
                nextCursor = globalCursor,
                hasMore = globalHasMore
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "mosques")
            return loadFromRoomCache(latitude, longitude)
        }
    }

    private suspend fun fetchGeohashPrefixesConcurrently(
        prefixes: List<String>,
        pageSize: Long
    ): List<Mosque> = coroutineScope {
        val perPrefixLimit = (pageSize / 2).coerceAtLeast(10L)
        var firstError: Exception? = null
        var anySuccess = false

        val results = prefixes.map { prefix ->
            async {
                try {
                    val end = prefix + "\uf8ff"
                    val snap = db.collection("mosques")
                        .whereEqualTo("verificationStatus", "VERIFIED")
                        .orderBy("geohash")
                        .startAt(prefix)
                        .endAt(end)
                        .limit(perPrefixLimit)
                        .get()
                        .await()
                    snap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (firstError == null) firstError = e
                    null
                }
            }
        }.awaitAll()

        val merged = linkedMapOf<String, Mosque>()
        results.forEach { list ->
            if (list != null) {
                anySuccess = true
                list.forEach { merged[it.id] = it }
            }
        }
        if (!anySuccess && firstError != null) {
            throw firstError!!
        }
        merged.values.toList()
    }

    /**
     * Server-side prefix search on normalized `nameLower` and `cityLower` with cursor
     * pagination and bounded fallback for legacy records that predate lowercase fields.
     */
    suspend fun searchMosques(
        queryText: String,
        userLat: Double,
        userLng: Double,
        limitCount: Long = 20L,
        cursor: DocumentSnapshot? = null
    ): MosqueDiscoveryResult {
        val trimmed = queryText.trim().lowercase()
        return try {
            val collected = linkedMapOf<String, Mosque>()
            var nextCursor: DocumentSnapshot? = null
            var hasMore = false

            if (trimmed.isBlank()) {
                var q = db.collection("mosques")
                    .whereEqualTo("verificationStatus", "VERIFIED")
                    .orderBy("lastScheduleUpdatedAt", Query.Direction.DESCENDING)
                    .limit(limitCount)
                if (cursor != null) {
                    q = q.startAfter(cursor)
                }
                val snap = q.get().await()
                snap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .forEach { collected[it.id] = it }
                nextCursor = snap.documents.lastOrNull()
                hasMore = snap.size().toLong() >= limitCount
            } else if (cursor == null) {
                val endPrefix = trimmed + "\uf8ff"
                val (byName, byCity) = coroutineScope {
                    val nameDeferred = async {
                        runCatching {
                            db.collection("mosques")
                                .whereEqualTo("verificationStatus", "VERIFIED")
                                .orderBy("nameLower")
                                .startAt(trimmed)
                                .endAt(endPrefix)
                                .limit(limitCount)
                                .get()
                                .await()
                        }.getOrNull()
                    }
                    val cityDeferred = async {
                        runCatching {
                            db.collection("mosques")
                                .whereEqualTo("verificationStatus", "VERIFIED")
                                .orderBy("cityLower")
                                .startAt(trimmed)
                                .endAt(endPrefix)
                                .limit(limitCount)
                                .get()
                                .await()
                        }.getOrNull()
                    }
                    nameDeferred.await() to cityDeferred.await()
                }
                byName?.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.forEach { collected[it.id] = it }
                byCity?.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.forEach { collected[it.id] = it }

                // Include matching locally cached mosques so zero extra reads are wasted on cached areas
                dao.getAllCachedMosquesOnce()
                    .map { it.toDomain() }
                    .filter { it.verificationStatus == "VERIFIED" && matchesQuery(it, trimmed) }
                    .forEach { collected.putIfAbsent(it.id, it) }

                // Bounded fallback page for legacy records missing nameLower/cityLower
                if (collected.isEmpty()) {
                    val fallbackSnap = db.collection("mosques")
                        .whereEqualTo("verificationStatus", "VERIFIED")
                        .orderBy("lastScheduleUpdatedAt", Query.Direction.DESCENDING)
                        .limit(limitCount)
                        .get()
                        .await()
                    fallbackSnap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { matchesQuery(it, trimmed) }
                        .forEach { collected[it.id] = it }
                    nextCursor = fallbackSnap.documents.lastOrNull()
                    hasMore = fallbackSnap.size().toLong() >= limitCount
                } else {
                    nextCursor = byName?.documents?.lastOrNull() ?: byCity?.documents?.lastOrNull()
                    hasMore = (byName?.size()?.toLong() ?: 0L) >= limitCount ||
                        (byCity?.size()?.toLong() ?: 0L) >= limitCount
                }
            } else {
                // Cursor load-more on VERIFIED mosques
                val nextSnap = db.collection("mosques")
                    .whereEqualTo("verificationStatus", "VERIFIED")
                    .orderBy("nameLower")
                    .startAt(trimmed)
                    .endAt(trimmed + "\uf8ff")
                    .startAfter(cursor)
                    .limit(limitCount)
                    .get()
                    .await()
                nextSnap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .forEach { collected[it.id] = it }
                nextCursor = nextSnap.documents.lastOrNull()
                hasMore = nextSnap.size().toLong() >= limitCount
            }

            val filtered = collected.values
                .map { it.copy(isGooglePlaceResult = false) }
                .sortedBy { GeohashUtil.distanceKm(userLat, userLng, it.latitude, it.longitude) }

            val cachedBeforeUpsert = loadCachedScheduleTimestamps(filtered.map { it.id })
            val now = System.currentTimeMillis()
            if (filtered.isNotEmpty()) {
                dao.upsertMosques(filtered.map { it.toEntity(now) })
                registerTransientMosques(filtered)
            }

            val schedulesMap = fetchAndCacheSchedulesForMosques(
                mosques = filtered,
                previousScheduleTimestampsById = cachedBeforeUpsert
            )
            MosqueDiscoveryResult(
                mosques = filtered,
                schedulesByMosqueId = schedulesMap,
                isFromCache = false,
                lastSyncedMillis = now,
                precisionUsed = 0,
                canExpandFurther = false,
                nextCursor = nextCursor,
                hasMore = hasMore
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "mosques")
            val cached = loadFromRoomCache(userLat, userLng)
            if (trimmed.isBlank()) cached else cached.copy(
                mosques = cached.mosques.filter { matchesQuery(it, trimmed) }
            )
        }
    }

    private fun matchesQuery(m: Mosque, trimmedLower: String): Boolean =
        m.name.lowercase().contains(trimmedLower) ||
            m.city.lowercase().contains(trimmedLower) ||
            m.locality.lowercase().contains(trimmedLower) ||
            m.province.lowercase().contains(trimmedLower) ||
            m.country.lowercase().contains(trimmedLower) ||
            m.address.lowercase().contains(trimmedLower)

    suspend fun loadCachedMosqueDetails(mosqueId: String): Pair<Mosque?, List<PrayerSchedule>> {
        val transient = transientMosquesById[mosqueId]
        if (transient != null && (transient.isGooglePlaceResult || mosqueId.startsWith("gplace_"))) {
            return transient to emptyList()
        }
        val cachedMosque = dao.getCachedMosque(mosqueId)?.toDomain() ?: transient
        val cachedSchedules = if (cachedMosque != null && !cachedMosque.isGooglePlaceResult) {
            dao.getSchedulesForMosqueOnce(mosqueId).map { it.toDomain() }
        } else {
            emptyList()
        }
        return cachedMosque to cachedSchedules
    }

    suspend fun loadMosqueDetails(mosqueId: String): Pair<Mosque?, List<PrayerSchedule>> {
        val transient = transientMosquesById[mosqueId]
        if (mosqueId.startsWith("gplace_") || transient?.isGooglePlaceResult == true) {
            return transient to emptyList()
        }

        return try {
            val (mosque, schedules) = coroutineScope {
                val mosqueDef = async {
                    db.collection("mosques").document(mosqueId).get().await()
                        .toObject(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                val schedDef = async {
                    db.collection("prayerSchedules")
                        .whereEqualTo("mosqueId", mosqueId)
                        .whereEqualTo("publicVisible", true)
                        .orderBy("updatedAt", Query.Direction.DESCENDING)
                        .limit(10L)
                        .get()
                        .await()
                        .toObjects(PrayerSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                mosqueDef.await() to schedDef.await()
            }
            val now = System.currentTimeMillis()
            if (mosque != null) {
                val domainMosque = mosque.copy(isGooglePlaceResult = false)
                dao.upsertMosque(domainMosque.toEntity(now))
                registerTransientMosques(listOf(domainMosque))
            }
            if (schedules.isNotEmpty()) {
                dao.deleteSchedulesForMosque(mosqueId)
                dao.upsertSchedules(schedules.map { it.toEntity(now) })
            }
            val finalMosque = mosque?.copy(isGooglePlaceResult = false)
                ?: dao.getCachedMosque(mosqueId)?.toDomain()
                ?: transient
            val finalSchedules = if (schedules.isNotEmpty()) {
                schedules
            } else {
                dao.getSchedulesForMosqueOnce(mosqueId).map { it.toDomain() }
            }
            finalMosque to finalSchedules
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "mosques/$mosqueId")
            loadCachedMosqueDetails(mosqueId)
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
        if (mosqueId.startsWith("gplace_")) return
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
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Please sign in with Google before submitting a mosque suggestion."))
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
                "submittedByUid" to uid,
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
        if (mosque.isGooglePlaceResult) {
            return Result.failure(IllegalStateException("Google Maps listings cannot be reported inside Masjid Times."))
        }
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Please sign in with Google before submitting a report."))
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
                "reporterUid" to uid,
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
        val uid = Firebase.auth.currentUser?.uid ?: return
        val tokenId = "tok_${uid.take(24)}_${fcmToken.hashCode().toUInt()}"
        val path = "notificationTokens/$tokenId"
        try {
            val payload = mapOf<String, Any>(
                "fcmToken" to fcmToken.take(512),
                "userId" to uid,
                "subscribedMosqueIds" to subscribedMosqueIds.filterNot { it.startsWith("gplace_") }.take(50),
                "nearbyAlertsEnabled" to nearbyAlertsEnabled,
                "scheduleChangeAlerts" to scheduleChangeAlerts,
                "jummahAlerts" to jummahAlerts,
                "geohashPrefix" to GeohashUtil.encode(latitude, longitude, 4),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("notificationTokens").document(tokenId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    private suspend fun loadCachedScheduleTimestamps(mosqueIds: List<String>): Map<String, Long> {
        val ids = mosqueIds.distinct().filterNot { it.startsWith("gplace_") }
        if (ids.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, Long>()
        ids.chunked(200).forEach { chunk ->
            dao.getCachedMosquesByIdsOnce(chunk).forEach { entity ->
                result[entity.id] = entity.lastScheduleUpdatedAtMillis
            }
        }
        return result
    }

    /**
     * Skips Firestore schedule reads for any mosque whose Room-cached schedules exist and whose
     * `lastScheduleUpdatedAt` has not advanced since the previous sync.
     */
    private suspend fun fetchAndCacheSchedulesForMosques(
        mosques: List<Mosque>,
        previousScheduleTimestampsById: Map<String, Long>
    ): Map<String, List<PrayerSchedule>> {
        val result = mutableMapOf<String, MutableList<PrayerSchedule>>()
        val eligibleMosques = mosques.distinctBy { it.id }.filterNot { it.isGooglePlaceResult || it.id.startsWith("gplace_") }
        if (eligibleMosques.isEmpty()) return result

        val cachedByMosqueId = mutableMapOf<String, List<PrayerSchedule>>()
        eligibleMosques.map { it.id }.chunked(200).forEach { idChunk ->
            dao.getSchedulesForMosquesOnce(idChunk).forEach { entity ->
                val list = cachedByMosqueId.getOrPut(entity.mosqueId) { mutableListOf() } as MutableList
                list.add(entity.toDomain())
            }
        }

        val idsToFetch = mutableListOf<String>()
        for (mosque in eligibleMosques) {
            val prevUpdatedAt = previousScheduleTimestampsById[mosque.id] ?: 0L
            val cachedSchedules = cachedByMosqueId[mosque.id].orEmpty()
            val isFreshInRoom = prevUpdatedAt > 0L &&
                mosque.lastScheduleUpdatedAtMillis > 0L &&
                mosque.lastScheduleUpdatedAtMillis <= prevUpdatedAt &&
                cachedSchedules.isNotEmpty()
            if (isFreshInRoom) {
                result.getOrPut(mosque.id) { mutableListOf() }.addAll(cachedSchedules)
            } else {
                idsToFetch.add(mosque.id)
            }
        }

        if (idsToFetch.isEmpty()) return result
        val now = System.currentTimeMillis()

        val chunkedSchedules = coroutineScope {
            idsToFetch.chunked(10).map { chunk ->
                async {
                    try {
                        val snap = db.collection("prayerSchedules")
                            .whereIn("mosqueId", chunk)
                            .whereEqualTo("publicVisible", true)
                            .limit(30L)
                            .get()
                            .await()
                        snap.toObjects(PrayerSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        handleFirestoreError(e, OperationType.LIST, "prayerSchedules")
                        emptyList()
                    }
                }
            }.awaitAll().flatten()
        }

        if (chunkedSchedules.isNotEmpty()) {
            dao.upsertSchedules(chunkedSchedules.map { it.toEntity(now) })
            chunkedSchedules.forEach { s ->
                result.getOrPut(s.mosqueId) { mutableListOf() }.add(s)
            }
        }

        val stillMissing = idsToFetch.filter { !result.containsKey(it) }
        stillMissing.forEach { id ->
            val fallback = cachedByMosqueId[id].orEmpty()
            if (fallback.isNotEmpty()) {
                result.getOrPut(id) { mutableListOf() }.addAll(fallback)
            }
        }
        return result
    }

    suspend fun loadFromRoomCache(latitude: Double, longitude: Double): MosqueDiscoveryResult {
        val cachedEntities = dao.getAllCachedMosquesOnce()
        val cachedMosques = cachedEntities
            .map { it.toDomain() }
            .filter { it.verificationStatus == "VERIFIED" }
            .sortedBy { GeohashUtil.distanceKm(latitude, longitude, it.latitude, it.longitude) }
        registerTransientMosques(cachedMosques)
        val allSchedules = dao.getAllCachedSchedulesOnce().map { it.toDomain() }
        val scheduleMap = allSchedules.groupBy { it.mosqueId }
        val newest = cachedEntities.maxOfOrNull { it.cachedAtMillis } ?: 0L
        return MosqueDiscoveryResult(
            mosques = cachedMosques,
            schedulesByMosqueId = scheduleMap,
            isFromCache = true,
            lastSyncedMillis = newest,
            precisionUsed = 5,
            canExpandFurther = true
        )
    }

    private fun precisionForRadiusKm(radiusKm: Double): Int = when {
        radiusKm <= 8.0 -> 5
        radiusKm <= 25.0 -> 4
        radiusKm <= 60.0 -> 3
        else -> 2
    }
}
