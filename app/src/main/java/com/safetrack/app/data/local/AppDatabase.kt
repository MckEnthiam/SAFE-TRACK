package com.safetrack.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.safetrack.app.data.local.dao.*
import com.safetrack.app.data.local.entity.*

@Database(
    entities = [
        UserEntity::class,
        ContactEntity::class,
        TrackerEntity::class,
        AlertEntity::class,
        PositionEntity::class,
        EvidenceEntity::class,
        NotificationEntity::class,
        AuditEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun contactDao(): ContactDao
    abstract fun trackerDao(): TrackerDao
    abstract fun alertDao(): AlertDao
    abstract fun positionDao(): PositionDao
    abstract fun evidenceDao(): EvidenceDao
    abstract fun notificationDao(): NotificationDao
    abstract fun auditDao(): AuditDao
}
