package com.safetrack.app.domain.model

data class User(
    val id: String,
    val nom: String,
    val email: String,
    val telephone: String?,
    val role: String,
    val deuxFacteursActif: Boolean,
    val emailVerifie: Boolean,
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
    val statut: String,
    val latitude: Double?,
    val longitude: Double?,
    val debuteLe: String,
    val termineeLe: String?,
    val declenchePar: String?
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
    val cheminFichier: String,
    val taille: Long?,
    val hashIntegrite: String?,
    val statut: String,
    val creeLe: String
)

data class AlertNotification(
    val id: String,
    val contactId: String,
    val contactNom: String,
    val statut: String,
    val envoye: Boolean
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
    val dernierePosition: Position?
)

data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
    val userId: String
)
