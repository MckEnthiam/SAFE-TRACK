package com.safetrack.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.safetrack.app.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity)

    @Update
    suspend fun update(user: UserEntity)

    @Query("SELECT * FROM utilisateur WHERE id = :id")
    suspend fun getById(id: String): UserEntity?

    @Query("SELECT * FROM utilisateur WHERE id = :id")
    fun observeById(id: String): Flow<UserEntity?>

    @Query("SELECT * FROM utilisateur WHERE lower(email) = lower(:email) LIMIT 1")
    suspend fun getByEmail(email: String): UserEntity?

    @Query("DELETE FROM utilisateur WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ContactDao {
    // @Upsert met à jour la ligne en place : REPLACE la supprimerait et effacerait en cascade
    // les données liées (positions, preuves, notifications).
    @Upsert
    suspend fun upsert(contact: ContactEntity)

    @Query("SELECT * FROM contact_confiance WHERE utilisateurId = :userId ORDER BY nom COLLATE NOCASE")
    suspend fun getForUser(userId: String): List<ContactEntity>

    @Query("SELECT * FROM contact_confiance WHERE utilisateurId = :userId ORDER BY nom COLLATE NOCASE")
    fun observeForUser(userId: String): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contact_confiance WHERE id = :id")
    suspend fun getById(id: String): ContactEntity?

    @Query("DELETE FROM contact_confiance WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface TrackerDao {
    // @Upsert met à jour la ligne en place : REPLACE la supprimerait et effacerait en cascade
    // les données liées (positions, preuves, notifications).
    @Upsert
    suspend fun upsert(tracker: TrackerEntity)

    @Query("SELECT * FROM tracker_objet WHERE utilisateurId = :userId ORDER BY nom COLLATE NOCASE")
    suspend fun getForUser(userId: String): List<TrackerEntity>

    @Query("SELECT * FROM tracker_objet WHERE utilisateurId = :userId ORDER BY nom COLLATE NOCASE")
    fun observeForUser(userId: String): Flow<List<TrackerEntity>>

    @Query("SELECT * FROM tracker_objet WHERE id = :id")
    suspend fun getById(id: String): TrackerEntity?

    @Query("SELECT * FROM tracker_objet WHERE utilisateurId = :userId AND adresseBle IS NOT NULL")
    suspend fun getBleTrackers(userId: String): List<TrackerEntity>

    @Query("DELETE FROM tracker_objet WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface AlertDao {
    // @Upsert met à jour la ligne en place : REPLACE la supprimerait et effacerait en cascade
    // les données liées (positions, preuves, notifications).
    @Upsert
    suspend fun upsert(alert: AlertEntity)

    @Query("SELECT * FROM alerte WHERE id = :id")
    suspend fun getById(id: String): AlertEntity?

    @Query("SELECT * FROM alerte WHERE id = :id")
    fun observeById(id: String): Flow<AlertEntity?>

    @Query("SELECT * FROM alerte WHERE utilisateurId = :userId ORDER BY dateDebut DESC")
    suspend fun getForUser(userId: String): List<AlertEntity>

    @Query("SELECT * FROM alerte WHERE utilisateurId = :userId ORDER BY dateDebut DESC")
    fun observeForUser(userId: String): Flow<List<AlertEntity>>

    @Query("SELECT * FROM alerte WHERE statut = 'active' ORDER BY dateDebut DESC LIMIT 1")
    suspend fun getAnyActive(): AlertEntity?

    @Query("SELECT * FROM alerte WHERE utilisateurId = :userId AND statut = 'active' ORDER BY dateDebut DESC LIMIT 1")
    fun observeActive(userId: String): Flow<AlertEntity?>
}

@Dao
interface PositionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(position: PositionEntity)

    @Query("SELECT * FROM position_gps WHERE alerteId = :alertId ORDER BY horodatage ASC")
    suspend fun getForAlert(alertId: String): List<PositionEntity>

    @Query("SELECT * FROM position_gps WHERE alerteId = :alertId ORDER BY horodatage ASC")
    fun observeForAlert(alertId: String): Flow<List<PositionEntity>>
}

@Dao
interface EvidenceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(evidence: EvidenceEntity)

    @Query("SELECT * FROM preuve WHERE alerteId = :alertId ORDER BY creeLe ASC")
    suspend fun getForAlert(alertId: String): List<EvidenceEntity>

    @Query("SELECT * FROM preuve WHERE alerteId = :alertId ORDER BY creeLe ASC")
    fun observeForAlert(alertId: String): Flow<List<EvidenceEntity>>

    @Query("SELECT preuve.* FROM preuve INNER JOIN alerte ON alerte.id = preuve.alerteId WHERE alerte.utilisateurId = :userId")
    suspend fun getForUser(userId: String): List<EvidenceEntity>
}

@Dao
interface NotificationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: NotificationEntity)

    @Query("UPDATE notification SET statut = :statut WHERE id = :id")
    suspend fun updateStatus(id: String, statut: String)

    @Query("SELECT * FROM notification WHERE alerteId = :alertId ORDER BY envoyeeLe ASC")
    suspend fun getForAlert(alertId: String): List<NotificationEntity>

    @Query("SELECT * FROM notification WHERE alerteId = :alertId ORDER BY envoyeeLe ASC")
    fun observeForAlert(alertId: String): Flow<List<NotificationEntity>>
}

@Dao
interface AuditDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AuditEntity)

    @Query("SELECT * FROM journal_audit WHERE utilisateurId = :userId ORDER BY date DESC")
    fun observeForUser(userId: String): Flow<List<AuditEntity>>

    @Query("DELETE FROM journal_audit WHERE utilisateurId = :userId")
    suspend fun deleteForUser(userId: String)
}
