package com.safetrack.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "pending_evidence")
data class PendingEvidenceEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val alertId: String,
    val filePath: String,
    val synced: Boolean = false
)
