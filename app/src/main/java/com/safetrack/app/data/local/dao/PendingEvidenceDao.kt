package com.safetrack.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.safetrack.app.data.local.entity.PendingEvidenceEntity

@Dao
interface PendingEvidenceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(evidence: PendingEvidenceEntity)

    @Query("SELECT * FROM pending_evidence WHERE synced = 0")
    suspend fun getUnsyncedEvidence(): List<PendingEvidenceEntity>

    @Update
    suspend fun update(evidence: PendingEvidenceEntity)

    @Query("UPDATE pending_evidence SET synced = 1 WHERE id = :id")
    suspend fun markAsSynced(id: String)

    @Query("DELETE FROM pending_evidence WHERE synced = 1")
    suspend fun deleteSynced()
}
