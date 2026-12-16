package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.model.EidSession
import com.example.domain.model.JummahSession
import com.example.domain.model.Mosque
import com.example.domain.model.PrayerSchedule
import com.example.domain.model.PrayerTimePair
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

@Database(
    entities = [
        CachedMosqueEntity::class,
        CachedScheduleEntity::class,
        FavouriteMosqueEntity::class,
        PendingScheduleSyncEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class MasjidDatabase : RoomDatabase() {
    abstract fun masjidDao(): MasjidDao

    companion object {
        @Volatile
        private var INSTANCE: MasjidDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_mosques ADD COLUMN googlePlaceId TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_mosques ADD COLUMN nameLower TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_mosques ADD COLUMN cityLower TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): MasjidDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MasjidDatabase::class.java,
                    "masjid_times_cache.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}

object RoomModelMapper {
    fun Mosque.toEntity(cachedAtMillis: Long = System.currentTimeMillis()): CachedMosqueEntity {
        val adminsJson = JSONArray(adminUids).toString()
        return CachedMosqueEntity(
            id = id,
            name = name,
            country = country,
            countryCode = countryCode,
            province = province,
            city = city,
            locality = locality,
            address = address,
            latitude = latitude,
            longitude = longitude,
            geohash = geohash,
            imamName = imamName,
            publicContactNumber = publicContactNumber,
            imageUrl = imageUrl,
            additionalInfo = additionalInfo,
            verificationStatus = verificationStatus,
            ownerUid = ownerUid,
            adminUidsJson = adminsJson,
            timezone = timezone,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
            lastScheduleUpdatedAtMillis = lastScheduleUpdatedAtMillis,
            cachedAtMillis = cachedAtMillis,
            googlePlaceId = googlePlaceId,
            nameLower = nameLower ?: name.trim().lowercase(),
            cityLower = cityLower ?: city.trim().lowercase()
        )
    }

    fun CachedMosqueEntity.toDomain(): Mosque {
        val adminList = mutableListOf<String>()
        try {
            val arr = JSONArray(adminUidsJson)
            for (i in 0 until arr.length()) {
                adminList.add(arr.optString(i))
            }
        } catch (_: Exception) { }
        return Mosque(
            id = id,
            name = name,
            country = country,
            countryCode = countryCode,
            province = province,
            city = city,
            locality = locality,
            address = address,
            latitude = latitude,
            longitude = longitude,
            geohash = geohash,
            imamName = imamName,
            publicContactNumber = publicContactNumber,
            imageUrl = imageUrl,
            additionalInfo = additionalInfo,
            verificationStatus = verificationStatus,
            ownerUid = ownerUid,
            adminUids = adminList,
            timezone = timezone,
            googlePlaceId = googlePlaceId,
            nameLower = nameLower.ifBlank { name.trim().lowercase() },
            cityLower = cityLower.ifBlank { city.trim().lowercase() },
            isGooglePlaceResult = false,
            createdAt = if (createdAtMillis > 0) Timestamp(Date(createdAtMillis)) else null,
            updatedAt = if (updatedAtMillis > 0) Timestamp(Date(updatedAtMillis)) else null,
            lastScheduleUpdatedAt = if (lastScheduleUpdatedAtMillis > 0) Timestamp(Date(lastScheduleUpdatedAtMillis)) else null
        )
    }

    fun PrayerSchedule.toEntity(cachedAtMillis: Long = System.currentTimeMillis()): CachedScheduleEntity {
        val dailyObj = JSONObject().apply {
            dailyPrayerTimes.forEach { (k, v) ->
                put(k, JSONObject().put("azan", v.azan).put("jamaat", v.jamaat))
            }
        }
        val monthlyObj = JSONObject().apply {
            monthlyOverrides.forEach { (day, map) ->
                val dayJson = JSONObject()
                map.forEach { (p, v) ->
                    dayJson.put(p, JSONObject().put("azan", v.azan).put("jamaat", v.jamaat))
                }
                put(day, dayJson)
            }
        }
        val jummahArr = JSONArray().apply {
            jummahSessions.forEach { s ->
                put(
                    JSONObject()
                        .put("sessionName", s.sessionName)
                        .put("azanTime", s.azanTime)
                        .put("khutbahTime", s.khutbahTime)
                        .put("jamaatTime", s.jamaatTime)
                        .put("notes", s.notes)
                )
            }
        }
        val eidArr = JSONArray().apply {
            eidSessions.forEach { e ->
                put(
                    JSONObject()
                        .put("eidType", e.eidType)
                        .put("date", e.date)
                        .put("time", e.time)
                        .put("notes", e.notes)
                )
            }
        }
        return CachedScheduleEntity(
            id = id,
            mosqueId = mosqueId,
            ownerUid = ownerUid,
            scheduleType = scheduleType,
            label = label,
            effectiveStartDate = effectiveStartDate,
            effectiveEndDate = effectiveEndDate,
            timezone = timezone,
            dailyPrayerTimesJson = dailyObj.toString(),
            monthlyOverridesJson = monthlyObj.toString(),
            sunriseTime = sunriseTime,
            jummahSessionsJson = jummahArr.toString(),
            eidSessionsJson = eidArr.toString(),
            createdByUid = createdByUid,
            version = version,
            updatedAtMillis = updatedAtMillis,
            cachedAtMillis = cachedAtMillis
        )
    }

    fun CachedScheduleEntity.toDomain(): PrayerSchedule {
        val dailyMap = mutableMapOf<String, PrayerTimePair>()
        try {
            val obj = JSONObject(dailyPrayerTimesJson)
            obj.keys().forEach { key ->
                val p = obj.optJSONObject(key)
                if (p != null) {
                    dailyMap[key] = PrayerTimePair(
                        azan = p.optString("azan"),
                        jamaat = p.optString("jamaat")
                    )
                }
            }
        } catch (_: Exception) { }

        val monthlyMap = mutableMapOf<String, Map<String, PrayerTimePair>>()
        try {
            val mObj = JSONObject(monthlyOverridesJson)
            mObj.keys().forEach { day ->
                val dayObj = mObj.optJSONObject(day)
                if (dayObj != null) {
                    val pMap = mutableMapOf<String, PrayerTimePair>()
                    dayObj.keys().forEach { pKey ->
                        val p = dayObj.optJSONObject(pKey)
                        if (p != null) {
                            pMap[pKey] = PrayerTimePair(p.optString("azan"), p.optString("jamaat"))
                        }
                    }
                    monthlyMap[day] = pMap
                }
            }
        } catch (_: Exception) { }

        val jummahs = mutableListOf<JummahSession>()
        try {
            val arr = JSONArray(jummahSessionsJson)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                jummahs.add(
                    JummahSession(
                        sessionName = o.optString("sessionName"),
                        azanTime = o.optString("azanTime"),
                        khutbahTime = o.optString("khutbahTime"),
                        jamaatTime = o.optString("jamaatTime"),
                        notes = o.optString("notes")
                    )
                )
            }
        } catch (_: Exception) { }

        val eids = mutableListOf<EidSession>()
        try {
            val arr = JSONArray(eidSessionsJson)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                eids.add(
                    EidSession(
                        eidType = o.optString("eidType"),
                        date = o.optString("date"),
                        time = o.optString("time"),
                        notes = o.optString("notes")
                    )
                )
            }
        } catch (_: Exception) { }

        return PrayerSchedule(
            id = id,
            mosqueId = mosqueId,
            ownerUid = ownerUid,
            scheduleType = scheduleType,
            label = label,
            effectiveStartDate = effectiveStartDate,
            effectiveEndDate = effectiveEndDate,
            timezone = timezone,
            dailyPrayerTimes = dailyMap,
            monthlyOverrides = monthlyMap,
            sunriseTime = sunriseTime,
            jummahSessions = jummahs,
            eidSessions = eids,
            createdByUid = createdByUid,
            version = version,
            updatedAt = if (updatedAtMillis > 0) Timestamp(Date(updatedAtMillis)) else null
        )
    }
}
