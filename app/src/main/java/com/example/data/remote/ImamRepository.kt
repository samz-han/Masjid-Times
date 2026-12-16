package com.example.data.remote

import com.example.data.local.MasjidDao
import com.example.data.local.PendingScheduleSyncEntity
import com.example.data.local.RoomModelMapper.toEntity
import com.example.domain.model.EidSession
import com.example.domain.model.JummahSession
import com.example.domain.model.Mosque
import com.example.domain.model.MosqueReport
import com.example.domain.model.PrayerSchedule
import com.example.domain.model.PrayerTimePair
import com.example.domain.model.ScheduleHistoryEntry
import com.example.domain.model.ScheduleType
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PagedListResult<T>(
    val items: List<T>,
    val nextCursor: DocumentSnapshot? = null,
    val hasMore: Boolean = false
)

class ImamRepository(
    private val db: FirebaseFirestore,
    private val dao: MasjidDao
) {
    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("Imam must be signed in before modifying mosque data.")

    suspend fun loadMyMosques(limitPerQuery: Long = 20L): Result<List<Mosque>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val (ownedSnap, adminSnap) = coroutineScope {
                val ownedDef = async {
                    db.collection("mosques")
                        .whereEqualTo("ownerUid", uid)
                        .orderBy("updatedAt", Query.Direction.DESCENDING)
                        .limit(limitPerQuery)
                        .get()
                        .await()
                }
                val adminDef = async {
                    db.collection("mosques")
                        .whereArrayContains("adminUids", uid)
                        .orderBy("updatedAt", Query.Direction.DESCENDING)
                        .limit(limitPerQuery)
                        .get()
                        .await()
                }
                ownedDef.await() to adminDef.await()
            }
            val merged = linkedMapOf<String, Mosque>()
            ownedSnap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .forEach { merged[it.id] = it }
            adminSnap.toObjects(Mosque::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .forEach { merged[it.id] = it }
            val result = merged.values.toList()
            if (result.isNotEmpty()) {
                dao.upsertMosques(result.map { it.toEntity() })
            }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "mosques")
            Result.failure(e)
        }
    }

    suspend fun registerMosqueAsImam(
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
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val mosqueId = "msq_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "mosques/$mosqueId"
        return try {
            val trimmedName = name.trim().take(140)
            val trimmedCity = city.trim().take(80)
            val geohash = GeohashUtil.encode(latitude, longitude, 7)
            val payload = mutableMapOf<String, Any?>(
                "name" to trimmedName,
                "nameLower" to trimmedName.lowercase(),
                "country" to country.trim().take(80),
                "countryCode" to countryCode.trim().uppercase().take(4).ifBlank { "XX" },
                "province" to province.trim().take(80),
                "city" to trimmedCity,
                "cityLower" to trimmedCity.lowercase(),
                "locality" to locality.trim().take(100),
                "address" to address.trim().take(300),
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "geohash" to geohash,
                "imamName" to imamName.trim().take(100),
                "publicContactNumber" to publicContactNumber?.trim()?.take(30)?.takeIf { it.isNotBlank() },
                "additionalInfo" to additionalInfo?.trim()?.take(1000)?.takeIf { it.isNotBlank() },
                "verificationStatus" to "PENDING",
                "ownerUid" to uid,
                "adminUids" to emptyList<String>(),
                "timezone" to timezone.trim().take(64).ifBlank { "UTC" },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
                "lastScheduleUpdatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("mosques").document(mosqueId).set(payload).await()
            Result.success(mosqueId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMosqueInfo(
        mosqueId: String,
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
    ): Result<Unit> {
        val path = "mosques/$mosqueId"
        return try {
            requireUserId()
            val trimmedName = name.trim().take(140)
            val trimmedCity = city.trim().take(80)
            val geohash = GeohashUtil.encode(latitude, longitude, 7)
            val updates = mutableMapOf<String, Any?>(
                "name" to trimmedName,
                "nameLower" to trimmedName.lowercase(),
                "country" to country.trim().take(80),
                "countryCode" to countryCode.trim().uppercase().take(4).ifBlank { "XX" },
                "province" to province.trim().take(80),
                "city" to trimmedCity,
                "cityLower" to trimmedCity.lowercase(),
                "locality" to locality.trim().take(100),
                "address" to address.trim().take(300),
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "geohash" to geohash,
                "imamName" to imamName.trim().take(100),
                "publicContactNumber" to (publicContactNumber?.trim()?.take(30).orEmpty()),
                "additionalInfo" to (additionalInfo?.trim()?.take(1000).orEmpty()),
                "timezone" to timezone.trim().take(64).ifBlank { "UTC" },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("mosques").document(mosqueId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun loadSchedulesForMosque(
        mosqueId: String,
        isOwner: Boolean = true,
        limitCount: Long = 20L
    ): Result<List<PrayerSchedule>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val snap = if (isOwner) {
                db.collection("prayerSchedules")
                    .whereEqualTo("mosqueId", mosqueId)
                    .whereEqualTo("ownerUid", uid)
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(limitCount)
                    .get()
                    .await()
            } else {
                db.collection("prayerSchedules")
                    .whereEqualTo("mosqueId", mosqueId)
                    .whereArrayContains("adminUids", uid)
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(limitCount)
                    .get()
                    .await()
            }
            val list = snap.toObjects(PrayerSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (list.isNotEmpty()) {
                dao.upsertSchedules(list.map { it.toEntity() })
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            try {
                val publicSnap = db.collection("prayerSchedules")
                    .whereEqualTo("mosqueId", mosqueId)
                    .whereEqualTo("publicVisible", true)
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(limitCount)
                    .get()
                    .await()
                val list = publicSnap.toObjects(PrayerSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (list.isNotEmpty()) {
                    dao.upsertSchedules(list.map { it.toEntity() })
                }
                Result.success(list)
            } catch (e2: CancellationException) {
                throw e2
            } catch (e2: Exception) {
                handleFirestoreError(e2, OperationType.LIST, "prayerSchedules")
                Result.failure(e2)
            }
        }
    }

    /**
     * Atomically writes the prayerSchedule document, updates the parent mosque's
     * lastScheduleUpdatedAt timestamp, and appends an immutable scheduleHistory record
     * in a single Firestore WriteBatch.
     */
    suspend fun publishPrayerSchedule(
        mosque: Mosque,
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
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val targetId = scheduleId?.takeIf { it.isNotBlank() }
            ?: "sch_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "prayerSchedules/$targetId"

        val dailyMap = dailyPrayerTimes.mapValues { (_, pair) ->
            mapOf("azan" to pair.azan, "jamaat" to pair.jamaat)
        }
        val monthlyMap = monthlyOverrides.mapValues { (_, dayMap) ->
            dayMap.mapValues { (_, pair) ->
                mapOf("azan" to pair.azan, "jamaat" to pair.jamaat)
            }
        }
        val jummahList = jummahSessions.take(10).map {
            mapOf(
                "sessionName" to it.sessionName,
                "azanTime" to it.azanTime,
                "khutbahTime" to it.khutbahTime,
                "jamaatTime" to it.jamaatTime,
                "notes" to it.notes
            )
        }
        val eidList = eidSessions.take(10).map {
            mapOf(
                "eidType" to it.eidType,
                "date" to it.date,
                "time" to it.time,
                "notes" to it.notes
            )
        }

        return try {
            val docRef = db.collection("prayerSchedules").document(targetId)
            val existingSnap = docRef.get().await()
            val newVersion = if (existingSnap.exists()) {
                val remoteVersion = existingSnap.getLong("version") ?: 1L
                if (baseVersion > 0L && remoteVersion > baseVersion) {
                    return Result.failure(IllegalStateException("Schedule was updated elsewhere (version $remoteVersion > $baseVersion). Please refresh before publishing."))
                }
                remoteVersion + 1L
            } else {
                1L
            }

            val mosqueRef = db.collection("mosques").document(mosque.id)
            val historyId = "hist_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val historyRef = db.collection("scheduleHistory").document(historyId)
            val newSummary = buildScheduleSummary(scheduleType, label, dailyPrayerTimes, sunriseTime)

            val batch = db.batch()
            if (existingSnap.exists()) {
                val updatePayload = mutableMapOf<String, Any>(
                    "scheduleType" to scheduleType.name,
                    "label" to label.trim().take(100),
                    "effectiveStartDate" to effectiveStartDate.trim(),
                    "effectiveEndDate" to effectiveEndDate.trim(),
                    "timezone" to mosque.timezone,
                    "dailyPrayerTimes" to dailyMap,
                    "sunriseTime" to sunriseTime.trim().take(10),
                    "jummahSessions" to jummahList,
                    "eidSessions" to eidList,
                    "publicVisible" to true,
                    "adminUids" to mosque.adminUids,
                    "version" to newVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (monthlyMap.isNotEmpty()) {
                    updatePayload["monthlyOverrides"] = monthlyMap
                }
                batch.update(docRef, updatePayload)
            } else {
                val createPayload = mutableMapOf<String, Any>(
                    "mosqueId" to mosque.id,
                    "ownerUid" to mosque.ownerUid,
                    "adminUids" to mosque.adminUids,
                    "publicVisible" to true,
                    "scheduleType" to scheduleType.name,
                    "label" to label.trim().take(100),
                    "effectiveStartDate" to effectiveStartDate.trim(),
                    "effectiveEndDate" to effectiveEndDate.trim(),
                    "timezone" to mosque.timezone,
                    "dailyPrayerTimes" to dailyMap,
                    "sunriseTime" to sunriseTime.trim().take(10),
                    "jummahSessions" to jummahList,
                    "eidSessions" to eidList,
                    "createdByUid" to uid,
                    "version" to newVersion,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (monthlyMap.isNotEmpty()) {
                    createPayload["monthlyOverrides"] = monthlyMap
                }
                batch.set(docRef, createPayload)
            }

            batch.update(
                mosqueRef,
                mapOf(
                    "lastScheduleUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                historyRef,
                mapOf(
                    "mosqueId" to mosque.id,
                    "scheduleId" to targetId,
                    "ownerUid" to mosque.ownerUid,
                    "adminUids" to mosque.adminUids,
                    "previousSummary" to previousSummary.take(2000),
                    "newSummary" to newSummary.take(2000),
                    "updatedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()

            dao.upsertSchedules(
                listOf(
                    PrayerSchedule(
                        id = targetId,
                        mosqueId = mosque.id,
                        ownerUid = mosque.ownerUid,
                        adminUids = mosque.adminUids,
                        publicVisible = true,
                        scheduleType = scheduleType.name,
                        label = label.trim().take(100),
                        effectiveStartDate = effectiveStartDate.trim(),
                        effectiveEndDate = effectiveEndDate.trim(),
                        timezone = mosque.timezone,
                        dailyPrayerTimes = dailyPrayerTimes,
                        monthlyOverrides = monthlyOverrides,
                        sunriseTime = sunriseTime.trim().take(10),
                        jummahSessions = jummahSessions.take(10),
                        eidSessions = eidSessions.take(10),
                        createdByUid = uid,
                        version = newVersion
                    ).toEntity()
                )
            )
            dao.deletePendingSync(targetId)
            Result.success(targetId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            queueOfflineScheduleEdit(
                targetId = targetId,
                mosqueId = mosque.id,
                scheduleType = scheduleType,
                label = label,
                effectiveStartDate = effectiveStartDate,
                effectiveEndDate = effectiveEndDate,
                dailyPrayerTimes = dailyPrayerTimes,
                sunriseTime = sunriseTime,
                jummahSessions = jummahSessions,
                eidSessions = eidSessions,
                baseVersion = baseVersion
            )
            Result.failure(e)
        }
    }

    private suspend fun queueOfflineScheduleEdit(
        targetId: String,
        mosqueId: String,
        scheduleType: ScheduleType,
        label: String,
        effectiveStartDate: String,
        effectiveEndDate: String,
        dailyPrayerTimes: Map<String, PrayerTimePair>,
        sunriseTime: String,
        jummahSessions: List<JummahSession>,
        eidSessions: List<EidSession>,
        baseVersion: Long
    ) {
        val json = JSONObject().apply {
            put("scheduleType", scheduleType.name)
            put("label", label)
            put("effectiveStartDate", effectiveStartDate)
            put("effectiveEndDate", effectiveEndDate)
            put("sunriseTime", sunriseTime)
            val dailyObj = JSONObject()
            dailyPrayerTimes.forEach { (k, v) ->
                dailyObj.put(k, JSONObject().put("azan", v.azan).put("jamaat", v.jamaat))
            }
            put("dailyPrayerTimes", dailyObj)
            val jArr = JSONArray()
            jummahSessions.forEach {
                jArr.put(
                    JSONObject()
                        .put("sessionName", it.sessionName)
                        .put("azanTime", it.azanTime)
                        .put("khutbahTime", it.khutbahTime)
                        .put("jamaatTime", it.jamaatTime)
                        .put("notes", it.notes)
                )
            }
            put("jummahSessions", jArr)
            val eArr = JSONArray()
            eidSessions.forEach {
                eArr.put(
                    JSONObject()
                        .put("eidType", it.eidType)
                        .put("date", it.date)
                        .put("time", it.time)
                        .put("notes", it.notes)
                )
            }
            put("eidSessions", eArr)
        }.toString()

        dao.upsertPendingSync(
            PendingScheduleSyncEntity(
                scheduleId = targetId,
                mosqueId = mosqueId,
                payloadJson = json,
                baseVersion = baseVersion,
                syncStatus = "PENDING_SYNC",
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun loadMyMosqueReportsPaged(
        pageSize: Long = 20L,
        cursor: DocumentSnapshot? = null
    ): Result<PagedListResult<MosqueReport>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            var q = db.collection("mosqueReports")
                .whereEqualTo("mosqueOwnerUid", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(pageSize)
            if (cursor != null) {
                q = q.startAfter(cursor)
            }
            val snap = q.get().await()
            val list = snap.toObjects(MosqueReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(
                PagedListResult(
                    items = list,
                    nextCursor = snap.documents.lastOrNull(),
                    hasMore = snap.size().toLong() >= pageSize
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "mosqueReports")
            Result.failure(e)
        }
    }

    suspend fun loadMyMosqueReports(): Result<List<MosqueReport>> =
        loadMyMosqueReportsPaged().map { it.items }

    suspend fun loadScheduleHistoryPaged(
        mosqueId: String,
        isOwner: Boolean = true,
        pageSize: Long = 20L,
        cursor: DocumentSnapshot? = null
    ): Result<PagedListResult<ScheduleHistoryEntry>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            var q = if (isOwner) {
                db.collection("scheduleHistory")
                    .whereEqualTo("mosqueId", mosqueId)
                    .whereEqualTo("ownerUid", uid)
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(pageSize)
            } else {
                db.collection("scheduleHistory")
                    .whereEqualTo("mosqueId", mosqueId)
                    .whereArrayContains("adminUids", uid)
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(pageSize)
            }
            if (cursor != null) {
                q = q.startAfter(cursor)
            }
            val snap = q.get().await()
            val list = snap.toObjects(ScheduleHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(
                PagedListResult(
                    items = list,
                    nextCursor = snap.documents.lastOrNull(),
                    hasMore = snap.size().toLong() >= pageSize
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "scheduleHistory")
            Result.failure(e)
        }
    }

    suspend fun loadScheduleHistory(mosqueId: String): Result<List<ScheduleHistoryEntry>> =
        loadScheduleHistoryPaged(mosqueId).map { it.items }

    suspend fun resolveReportAsImam(reportId: String, resolution: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("mosqueReports").document(reportId).update(
                mapOf(
                    "status" to "RESOLVED",
                    "reviewedByUid" to uid,
                    "resolution" to resolution.trim().take(500)
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "mosqueReports/$reportId")
            Result.failure(e)
        }
    }

    private fun buildScheduleSummary(
        type: ScheduleType,
        label: String,
        daily: Map<String, PrayerTimePair>,
        sunrise: String
    ): String {
        val f = daily["fajr"]?.jamaat.orEmpty()
        val d = daily["dhuhr"]?.jamaat.orEmpty()
        val a = daily["asr"]?.jamaat.orEmpty()
        val m = daily["maghrib"]?.jamaat.orEmpty()
        val i = daily["isha"]?.jamaat.orEmpty()
        return "${type.name} ($label): F=$f, D=$d, A=$a, M=$m, I=$i, Sunrise=$sunrise"
    }
}
