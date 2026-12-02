package com.safetrack.app.di

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.AppDatabase
import com.safetrack.app.data.local.dao.*
import com.safetrack.app.util.Constants
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import javax.inject.Singleton

/**
 * Base de données locale chiffrée (SQLCipher, AES-256).
 * La phrase de passe est aléatoire et conservée dans les préférences chiffrées par l'Android Keystore.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /** v2 -> v3 : association d'un détecteur Bluetooth aux trackers. */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tracker_objet ADD COLUMN adresseBle TEXT")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        sessionManager: SessionManager
    ): AppDatabase {
        System.loadLibrary("sqlcipher")
        val passphrase = sessionManager.getOrCreateDatabaseKey()

        fun build(): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, Constants.DATABASE_NAME)
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .addMigrations(MIGRATION_2_3)
            // Seule la toute première version (dépendante du serveur) est abandonnée ;
            // les évolutions suivantes passent par des migrations qui conservent les données.
            .fallbackToDestructiveMigrationFrom(true, 1)
            .build()

        var db = build()
        repeat(2) { attempt ->
            try {
                db.openHelper.writableDatabase // ouverture immédiate pour vérifier la clé
                return db
            } catch (e: Exception) {
                Log.e("SafeTrack", "Ouverture de la base impossible (essai ${attempt + 1})", e)
                try { db.close() } catch (_: Exception) {}
                db = build()
            }
        }
        // Base illisible (clé perdue après réinitialisation du Keystore) : elle est mise de côté,
        // jamais effacée, puis une base neuve est créée pour que l'application reste utilisable.
        try { db.close() } catch (_: Exception) {}
        val file = context.getDatabasePath(Constants.DATABASE_NAME)
        if (file.exists()) {
            val backup = File(file.parentFile, "${Constants.DATABASE_NAME}.illisible-${System.currentTimeMillis()}")
            file.renameTo(backup)
            File(file.path + "-wal").delete()
            File(file.path + "-shm").delete()
        }
        return build()
    }

    @Provides fun provideUserDao(db: AppDatabase): UserDao = db.userDao()
    @Provides fun provideContactDao(db: AppDatabase): ContactDao = db.contactDao()
    @Provides fun provideTrackerDao(db: AppDatabase): TrackerDao = db.trackerDao()
    @Provides fun provideAlertDao(db: AppDatabase): AlertDao = db.alertDao()
    @Provides fun providePositionDao(db: AppDatabase): PositionDao = db.positionDao()
    @Provides fun provideEvidenceDao(db: AppDatabase): EvidenceDao = db.evidenceDao()
    @Provides fun provideNotificationDao(db: AppDatabase): NotificationDao = db.notificationDao()
    @Provides fun provideAuditDao(db: AppDatabase): AuditDao = db.auditDao()
}
