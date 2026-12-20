package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.RadioStationEntity
import com.example.data.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RadioStationDao {

    @Query("SELECT * FROM radio_stations ORDER BY sortOrder ASC, name ASC")
    fun observeAllStations(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllStationsOnce(): List<RadioStationEntity>

    @Query("SELECT * FROM radio_stations WHERE id = :id LIMIT 1")
    suspend fun getStationById(id: String): RadioStationEntity?

    @Query("SELECT COUNT(*) FROM radio_stations")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(stations: List<RadioStationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStation(station: RadioStationEntity)

    @Update
    suspend fun updateStation(station: RadioStationEntity)

    @Query("UPDATE radio_stations SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Query(
        """
        UPDATE radio_stations
        SET streamUrl = :streamUrl,
            syncStatus = :syncStatus,
            lastSyncedAt = :lastSyncedAt,
            sourceNote = :sourceNote
        WHERE id = :id
        """
    )
    suspend fun updateSyncResult(
        id: String,
        streamUrl: String,
        syncStatus: SyncStatus,
        lastSyncedAt: Long,
        sourceNote: String,
    )

    @Query(
        """
        UPDATE radio_stations
        SET streamUrl = :streamUrl,
            fallbackStreamUrl = :fallbackStreamUrl,
            streamFormat = :streamFormat,
            syncStatus = :syncStatus,
            lastSyncedAt = :lastSyncedAt,
            sourceNote = :sourceNote
        WHERE id = :id
        """
    )
    suspend fun updateManualStreams(
        id: String,
        streamUrl: String,
        fallbackStreamUrl: String,
        streamFormat: String,
        syncStatus: SyncStatus,
        lastSyncedAt: Long,
        sourceNote: String,
    )

    @Query("DELETE FROM radio_stations WHERE isCustom = 0 AND id NOT IN (:validIds)")
    suspend fun deleteRemovedBuiltInStations(validIds: List<String>)

    @Query("DELETE FROM radio_stations WHERE id = :id")
    suspend fun deleteStationById(id: String)

    @Query("DELETE FROM radio_stations WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustomStation(id: String)
}
