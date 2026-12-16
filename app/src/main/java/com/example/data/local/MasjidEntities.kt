package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_mosques")
data class CachedMosqueEntity(
    @PrimaryKey val id: String,
    val name: String,
    val country: String,
    val countryCode: String,
    val province: String,
    val city: String,
    val locality: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val geohash: String,
    val imamName: String,
    val publicContactNumber: String?,
    val imageUrl: String?,
    val additionalInfo: String?,
    val verificationStatus: String,
    val ownerUid: String,
    val adminUidsJson: String,
    val timezone: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val lastScheduleUpdatedAtMillis: Long,
    val cachedAtMillis: Long,
    val googlePlaceId: String? = null,
    val nameLower: String = "",
    val cityLower: String = ""
)

@Entity(tableName = "cached_schedules")
data class CachedScheduleEntity(
    @PrimaryKey val id: String,
    val mosqueId: String,
    val ownerUid: String,
    val scheduleType: String,
    val label: String,
    val effectiveStartDate: String,
    val effectiveEndDate: String,
    val timezone: String,
    val dailyPrayerTimesJson: String,
    val monthlyOverridesJson: String,
    val sunriseTime: String,
    val jummahSessionsJson: String,
    val eidSessionsJson: String,
    val createdByUid: String,
    val version: Long,
    val updatedAtMillis: Long,
    val cachedAtMillis: Long
)

@Entity(tableName = "favourite_mosques")
data class FavouriteMosqueEntity(
    @PrimaryKey val mosqueId: String,
    val notificationsEnabled: Boolean,
    val addedAtMillis: Long
)

@Entity(tableName = "pending_schedule_sync")
data class PendingScheduleSyncEntity(
    @PrimaryKey val scheduleId: String,
    val mosqueId: String,
    val payloadJson: String,
    val baseVersion: Long,
    val syncStatus: String, // PENDING_SYNC, CONFLICT
    val createdAtMillis: Long
)
