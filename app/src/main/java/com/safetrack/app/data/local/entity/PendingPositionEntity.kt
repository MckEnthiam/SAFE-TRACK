package com.safetrack.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "pending_positions")
data class PendingPositionEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val alertId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Double?,
    val timestamp: String,
    val synced: Boolean = false
)
