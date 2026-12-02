package com.safetrack.app.data.local

import com.safetrack.app.data.local.entity.*
import com.safetrack.app.domain.model.*

fun UserEntity.toDomain() = User(
    id = id,
    nom = nom,
    email = email,
    telephone = telephone,
    deuxFacteursActif = deuxFacteursActif,
    consentementLocalisation = consentementLocalisation,
    consentementMicro = consentementMicro
)

fun ContactEntity.toDomain() = Contact(
    id = id,
    nom = nom,
    telephone = telephone,
    statut = statut,
    droitAlertes = droitAlertes,
    droitPosition = droitPosition,
    droitPreuves = droitPreuves
)

fun AlertEntity.toDomain() = Alert(
    id = id,
    type = type,
    modeDeclenchement = modeDeclenchement,
    statut = statut,
    latitude = latitude,
    longitude = longitude,
    debuteLe = dateDebut,
    termineeLe = dateFin,
    trackerId = trackerId
)

fun PositionEntity.toDomain() = Position(
    id = id,
    alertId = alerteId,
    latitude = latitude,
    longitude = longitude,
    precision = precision,
    timestamp = horodatage
)

fun EvidenceEntity.toDomain() = Evidence(
    id = id,
    alertId = alerteId,
    type = type,
    cheminFichier = cheminFichier,
    taille = taille,
    hashIntegrite = hashIntegrite,
    estChiffree = estChiffree,
    algorithme = algorithme,
    vecteurInit = vecteurInit,
    creeLe = creeLe
)

fun NotificationEntity.toDomain() = AlertNotification(
    id = id,
    contactId = contactId,
    contactNom = contactNom,
    type = type,
    canal = canal,
    statut = statut,
    envoyeeLe = envoyeeLe
)

fun TrackerEntity.toDomain() = Tracker(
    id = id,
    nom = nom,
    type = typeSignal,
    statut = statut,
    arme = arme,
    ancreLatitude = ancreLatitude,
    ancreLongitude = ancreLongitude,
    rayon = rayon,
    dernierePosition = if (latitude != null && longitude != null) {
        Position(
            id = id,
            alertId = "",
            latitude = latitude,
            longitude = longitude,
            precision = null,
            timestamp = dernierePositionLe ?: ""
        )
    } else null,
    adresseBle = adresseBle
)

fun AuditEntity.toDomain() = AuditEntry(id = id, action = action, details = details, date = date)
