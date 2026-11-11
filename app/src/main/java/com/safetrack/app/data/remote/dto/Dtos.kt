package com.safetrack.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LoginRequest(val email: String, @SerialName("mot_de_passe") val motDePasse: String)

@Serializable
data class RegisterRequest(
    val nom: String,
    val email: String,
    val telephone: String,
    @SerialName("mot_de_passe") val motDePasse: String
)

@Serializable
data class OtpVerifyRequest(val email: String, val code: String, val type: String)

@Serializable
data class ForgotPasswordRequest(val email: String)

@Serializable
data class ResetPasswordRequest(
    val email: String,
    val code: String,
    @SerialName("nouveau_mdp") val nouveauMdp: String
)

@Serializable
data class AuthResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    val utilisateur: UserDto
)

@Serializable
data class UserDto(
    val id: String,
    val nom: String,
    val email: String,
    val telephone: String? = null,
    val role: String = "utilisateur",
    @SerialName("deux_facteurs_actif") val deuxFacteursActif: Boolean = false,
    @SerialName("email_verifie") val emailVerifie: Boolean = false,
    @SerialName("consentement_localisation") val consentementLocalisation: Boolean = false,
    @SerialName("consentement_micro") val consentementMicro: Boolean = false
)

@Serializable
data class ContactDto(
    val id: String,
    val nom: String,
    val telephone: String,
    val statut: String,
    @SerialName("droit_alertes") val droitAlertes: Boolean = true,
    @SerialName("droit_position") val droitPosition: Boolean = true,
    @SerialName("droit_preuves") val droitPreuves: Boolean = false
)

@Serializable
data class ContactRequest(
    val nom: String,
    val telephone: String,
    @SerialName("droit_alertes") val droitAlertes: Boolean,
    @SerialName("droit_position") val droitPosition: Boolean,
    @SerialName("droit_preuves") val droitPreuves: Boolean
)

@Serializable
data class AlertDto(
    val id: String,
    val type: String,
    val statut: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("debute_le") val debuteLe: String,
    @SerialName("terminee_le") val termineeLe: String? = null,
    @SerialName("declenche_par") val declenchePar: String? = null
)

@Serializable
data class AlertDetailDto(
    val alerte: AlertDto,
    val positions: List<PositionDto> = emptyList(),
    val preuves: List<EvidenceDto> = emptyList(),
    val notifications: List<AlertNotificationDto> = emptyList()
)

@Serializable
data class PositionDto(
    val id: String,
    @SerialName("alerte_id") val alerteId: String,
    val latitude: Double,
    val longitude: Double,
    val precision: Double? = null,
    val timestamp: String
)

@Serializable
data class EvidenceDto(
    val id: String,
    @SerialName("alerte_id") val alerteId: String,
    @SerialName("chemin_fichier") val cheminFichier: String,
    val taille: Long? = null,
    @SerialName("hash_integrite") val hashIntegrite: String? = null,
    val statut: String = "valide",
    @SerialName("cree_le") val creeLe: String
)

@Serializable
data class AlertNotificationDto(
    val id: String,
    @SerialName("contact_id") val contactId: String,
    @SerialName("contact_nom") val contactNom: String = "",
    val statut: String = "envoye",
    val envoye: Boolean = true
)

@Serializable
data class PositionRequest(
    val latitude: Double,
    val longitude: Double,
    val precision: Double? = null
)

@Serializable
data class TrackerDto(
    val id: String,
    val nom: String,
    val type: String,
    val statut: String,
    val arme: Boolean = false,
    @SerialName("ancre_latitude") val ancreLatitude: Double? = null,
    @SerialName("ancre_longitude") val ancreLongitude: Double? = null,
    val rayon: Double? = null,
    @SerialName("derniere_position") val dernierePosition: PositionDto? = null
)

@Serializable
data class TrackerRequest(val nom: String, val type: String)

@Serializable
data class ArmTrackerRequest(
    @SerialName("ancre_latitude") val ancreLatitude: Double,
    @SerialName("ancre_longitude") val ancreLongitude: Double,
    val rayon: Double
)

@Serializable
data class ApiError(
    val error: ErrorBody
)

@Serializable
data class ErrorBody(
    val code: String,
    val message: String
)

@Serializable
data class MessageResponse(val message: String)

@Serializable
data class ConsentRequest(
    @SerialName("consentement_localisation") val consentementLocalisation: Boolean,
    @SerialName("consentement_micro") val consentementMicro: Boolean
)

@Serializable
data class UpdateProfileRequest(
    val nom: String,
    val telephone: String? = null
)

@Serializable
data class AlertStartRequest(val type: String)
