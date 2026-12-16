package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MasjidDao {
    @Query("SELECT * FROM cached_mosques ORDER BY lastScheduleUpdatedAtMillis DESC")
    fun observeCachedMosques(): Flow<List<CachedMosqueEntity>>

    @Query("SELECT * FROM cached_mosques WHERE id = :mosqueId")
    suspend fun getCachedMosque(mosqueId: String): CachedMosqueEntity?

    @Query("SELECT * FROM cached_mosques WHERE id IN (:ids)")
    suspend fun getCachedMosquesByIdsOnce(ids: List<String>): List<CachedMosqueEntity>

    @Query("SELECT * FROM cached_mosques")
    suspend fun getAllCachedMosquesOnce(): List<CachedMosqueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMosques(mosques: List<CachedMosqueEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMosque(mosque: CachedMosqueEntity)

    @Query("SELECT * FROM cached_schedules WHERE mosqueId = :mosqueId")
    fun observeSchedulesForMosque(mosqueId: String): Flow<List<CachedScheduleEntity>>

    @Query("SELECT * FROM cached_schedules WHERE mosqueId = :mosqueId")
    suspend fun getSchedulesForMosqueOnce(mosqueId: String): List<CachedScheduleEntity>

    @Query("SELECT * FROM cached_schedules WHERE mosqueId IN (:mosqueIds)")
    suspend fun getSchedulesForMosquesOnce(mosqueIds: List<String>): List<CachedScheduleEntity>

    @Query("SELECT * FROM cached_schedules")
    suspend fun getAllCachedSchedulesOnce(): List<CachedScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedules(schedules: List<CachedScheduleEntity>)

    @Query("DELETE FROM cached_schedules WHERE mosqueId = :mosqueId")
    suspend fun deleteSchedulesForMosque(mosqueId: String)

    @Query("SELECT * FROM favourite_mosques ORDER BY addedAtMillis DESC")
    fun observeFavourites(): Flow<List<FavouriteMosqueEntity>>

    @Query("SELECT * FROM favourite_mosques")
    suspend fun getFavouritesOnce(): List<FavouriteMosqueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavourite(fav: FavouriteMosqueEntity)

    @Query("DELETE FROM favourite_mosques WHERE mosqueId = :mosqueId")
    suspend fun removeFavourite(mosqueId: String)

    @Query("SELECT * FROM pending_schedule_sync ORDER BY createdAtMillis ASC")
    fun observePendingSyncs(): Flow<List<PendingScheduleSyncEntity>>

    @Query("SELECT * FROM pending_schedule_sync WHERE syncStatus = 'PENDING_SYNC'")
    suspend fun getPendingSyncsOnce(): List<PendingScheduleSyncEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingSync(item: PendingScheduleSyncEntity)

    @Query("DELETE FROM pending_schedule_sync WHERE scheduleId = :scheduleId")
    suspend fun deletePendingSync(scheduleId: String)
}
