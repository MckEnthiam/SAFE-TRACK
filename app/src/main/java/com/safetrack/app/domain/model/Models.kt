package com.safetrack.app.domain.model

data class User(
    val id: String,
    val nom: String,
    val email: String,
    val telephone: String?,
    val deuxFacteursActif: Boolean,
    val consentementLocalisation: Boolean,
    val consentementMicro: Boolean
)

data class Contact(
    val id: String,
    val nom: String,
    val telephone: String,
    val statut: String,
    val droitAlertes: Boolean,
    val droitPosition: Boolean,
    val droitPreuves: Boolean
)

data class Alert(
    val id: String,
    val type: String,
    val modeDeclenchement: String,
    val statut: String,
    val latitude: Double?,
    val longitude: Double?,
    val debuteLe: String,
    val termineeLe: String?,
    val trackerId: String?
)

data class AlertDetail(
    val alert: Alert,
    val positions: List<Position>,
    val preuves: List<Evidence>,
    val notifications: List<AlertNotification>
)

data class Position(
    val id: String,
    val alertId: String,
    val latitude: Double,
    val longitude: Double,
    val precision: Double?,
    val timestamp: String
)

data class Evidence(
    val id: String,
    val alertId: String,
    val type: String,
    val cheminFichier: String,
    val taille: Long,
    val hashIntegrite: String,
    val estChiffree: Boolean,
    val algorithme: String,
    val vecteurInit: String,
    val creeLe: String
)

data class AlertNotification(
    val id: String,
    val contactId: String?,
    val contactNom: String,
    val type: String,
    val canal: String,
    val statut: String,
    val envoyeeLe: String
)

data class Tracker(
    val id: String,
    val nom: String,
    val type: String,
    val statut: String,
    val arme: Boolean,
    val ancreLatitude: Double?,
    val ancreLongitude: Double?,
    val rayon: Double?,
    val dernierePosition: Position?,
    val adresseBle: String? = null
) {
    val isBluetooth: Boolean get() = type.equals("Bluetooth", ignoreCase = true)
}

data class AuditEntry(
    val id: String,
    val action: String,
    val details: String,
    val date: String
)

sealed class LoginResult {
    data class Success(val userId: String) : LoginResult()
    data class Requires2FA(val email: String) : LoginResult()
}

data class TwoFactorSetup(val secret: String, val otpAuthUri: String)
