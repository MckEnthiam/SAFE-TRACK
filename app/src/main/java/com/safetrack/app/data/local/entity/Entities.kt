package com.safetrack.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Tables locales (stockées sur le téléphone, base chiffrée SQLCipher).
 * Elles reprennent le dictionnaire de données de l'analyse fonctionnelle :
 * Concerne (utilisateur), ContactConfiance, TrackerObjet, Alerte, Notification,
 * Position, Preuve (+ informations de Chiffrement) et un journal d'audit.
 */

@Entity(tableName = "utilisateur", indices = [Index(value = ["email"], unique = true)])
data class UserEntity(
    @PrimaryKey val id: String,
    val nom: String,
    val email: String,
    val telephone: String?,
    val motDePasseHash: String,
    val sel: String,
    val deuxFacteursActif: Boolean = false,
    val secretTotp: String? = null,
    val codeRecuperationHash: String,
    val consentementLocalisation: Boolean = false,
    val consentementMicro: Boolean = false,
    val creeLe: String
)

@Entity(
    tableName = "contact_confiance",
    foreignKeys = [ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["utilisateurId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("utilisateurId")]
)
data class ContactEntity(
    @PrimaryKey val id: String,
    val utilisateurId: String,
    val nom: String,
    val telephone: String,
    /** actif, en_attente ou revoque */
    val statut: String,
    val droitAlertes: Boolean,
    val droitPosition: Boolean,
    val droitPreuves: Boolean
)

@Entity(
    tableName = "tracker_objet",
    foreignKeys = [ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["utilisateurId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("utilisateurId")]
)
data class TrackerEntity(
    @PrimaryKey val id: String,
    val utilisateurId: String,
    val nom: String,
    /** GPS, Bluetooth, ... */
    val typeSignal: String,
    /** actif, inactif, hors_zone */
    val statut: String,
    val arme: Boolean = false,
    val ancreLatitude: Double? = null,
    val ancreLongitude: Double? = null,
    val rayon: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val dernierePositionLe: String? = null,
    /** Adresse du détecteur Bluetooth associé (trackers de type Bluetooth). */
    val adresseBle: String? = null
)

@Entity(
    tableName = "alerte",
    foreignKeys = [ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["utilisateurId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("utilisateurId"), Index("trackerId")]
)
data class AlertEntity(
    @PrimaryKey val id: String,
    val utilisateurId: String,
    /** manuel, secousse, chute, deplacement_suspect */
    val type: String,
    /** manuel ou automatique */
    val modeDeclenchement: String,
    /** active ou terminee */
    val statut: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val dateDebut: String,
    val dateFin: String? = null,
    val trackerId: String? = null
)

@Entity(
    tableName = "position_gps",
    foreignKeys = [ForeignKey(
        entity = AlertEntity::class,
        parentColumns = ["id"],
        childColumns = ["alerteId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("alerteId")]
)
data class PositionEntity(
    @PrimaryKey val id: String,
    val alerteId: String,
    val latitude: Double,
    val longitude: Double,
    val precision: Double?,
    val horodatage: String
)

@Entity(
    tableName = "preuve",
    foreignKeys = [ForeignKey(
        entity = AlertEntity::class,
        parentColumns = ["id"],
        childColumns = ["alerteId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("alerteId")]
)
data class EvidenceEntity(
    @PrimaryKey val id: String,
    val alerteId: String,
    /** audio */
    val type: String,
    val cheminFichier: String,
    val taille: Long,
    /** SHA-256 du contenu original (avant chiffrement) */
    val hashIntegrite: String,
    val estChiffree: Boolean,
    /** Chiffrement : algorithme, longueur de clé et vecteur d'initialisation */
    val algorithme: String,
    val longueurCle: Int,
    val vecteurInit: String,
    val creeLe: String
)

@Entity(
    tableName = "notification",
    foreignKeys = [ForeignKey(
        entity = AlertEntity::class,
        parentColumns = ["id"],
        childColumns = ["alerteId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("alerteId")]
)
data class NotificationEntity(
    @PrimaryKey val id: String,
    val alerteId: String,
    val contactId: String?,
    val contactNom: String,
    /** debut, position, fin, tracker */
    val type: String,
    /** sms, locale */
    val canal: String,
    /** en_cours, envoyee, echouee */
    val statut: String,
    val envoyeeLe: String
)

@Entity(tableName = "journal_audit", indices = [Index("utilisateurId")])
data class AuditEntity(
    @PrimaryKey val id: String,
    val utilisateurId: String,
    val action: String,
    val details: String,
    val date: String
)
