package com.safetrack.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.safetrack.app.data.local.entity.PendingPositionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingPositionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(position: PendingPositionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(positions: List<PendingPositionEntity>)

    @Query("SELECT * FROM pending_positions WHERE synced = 0 ORDER BY timestamp ASC")
    suspend fun getUnsyncedPositions(): List<PendingPositionEntity>

    @Query("SELECT * FROM pending_positions WHERE alertId = :alertId ORDER BY timestamp ASC")
    fun getPositionsForAlert(alertId: String): Flow<List<PendingPositionEntity>>

    @Update
    suspend fun update(position: PendingPositionEntity)

    @Query("UPDATE pending_positions SET synced = 1 WHERE id IN (:ids)")
    suspend fun markAsSynced(ids: List<String>)

    @Query("DELETE FROM pending_positions WHERE synced = 1")
    suspend fun deleteSynced()
}
