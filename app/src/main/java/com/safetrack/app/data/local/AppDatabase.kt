package com.safetrack.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.safetrack.app.data.local.dao.PendingEvidenceDao
import com.safetrack.app.data.local.dao.PendingPositionDao
import com.safetrack.app.data.local.entity.PendingEvidenceEntity
import com.safetrack.app.data.local.entity.PendingPositionEntity

@Database(
    entities = [
        PendingPositionEntity::class,
        PendingEvidenceEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun pendingPositionDao(): PendingPositionDao
    abstract fun pendingEvidenceDao(): PendingEvidenceDao
}
