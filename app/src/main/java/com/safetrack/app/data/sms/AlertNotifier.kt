package com.safetrack.app.data.sms

import com.safetrack.app.data.local.dao.ContactDao
import com.safetrack.app.data.local.dao.NotificationDao
import com.safetrack.app.data.local.dao.UserDao
import com.safetrack.app.data.local.entity.AlertEntity
import com.safetrack.app.data.local.entity.ContactEntity
import com.safetrack.app.data.local.entity.NotificationEntity
import com.safetrack.app.util.alertTypeLabel
import com.safetrack.app.util.mapsLink
import com.safetrack.app.util.nowIso
import com.safetrack.app.util.toDisplayTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Compose et envoie les SMS d'alerte aux contacts de confiance, en respectant
 * les droits choisis par l'utilisateur pour chaque contact :
 *  - droitAlertes  : reçoit le début et la fin de l'alerte
 *  - droitPosition : reçoit le lien de localisation et ses mises à jour
 *  - droitPreuves  : est informé que des preuves ont été enregistrées
 * Chaque envoi est tracé dans la table notification (historique).
 */
@Singleton
class AlertNotifier @Inject constructor(
    private val smsSender: SmsSender,
    private val contactDao: ContactDao,
    private val notificationDao: NotificationDao,
    private val userDao: UserDao
) {
    private suspend fun activeContacts(userId: String): List<ContactEntity> =
        contactDao.getForUser(userId).filter { it.statut != "revoque" }

    private suspend fun userName(userId: String): String =
        userDao.getById(userId)?.nom?.ifBlank { null } ?: "Un utilisateur SafeTrack"

    private fun locationText(lat: Double?, lon: Double?, accuracy: Double?): String =
        if (lat != null && lon != null) {
            val acc = accuracy?.let { " (precision ~${it.toInt()} m)" } ?: ""
            "Position a ${System.currentTimeMillis().toDisplayTime()} : ${mapsLink(lat, lon)}$acc"
        } else {
            "Position GPS en cours d'acquisition, elle vous sera envoyee des que possible."
        }

    suspend fun notifyStart(alert: AlertEntity, lat: Double?, lon: Double?, accuracy: Double?): Int {
        val name = userName(alert.utilisateurId)
        var sent = 0
        for (c in activeContacts(alert.utilisateurId)) {
            if (!c.droitAlertes && !c.droitPosition) continue
            val sb = StringBuilder()
            sb.append("ALERTE SafeTrack : $name a declenche une alerte (${alertTypeLabel(alert.type)}) et a peut-etre besoin d'aide. ")
            if (c.droitPosition) {
                sb.append(locationText(lat, lon, accuracy))
                sb.append(" Vous recevrez sa position reguliere tant que l'alerte est active.")
            } else {
                sb.append("Essayez de le/la joindre immediatement.")
            }
            if (record(alert.id, c, "debut", sb.toString())) sent++
        }
        return sent
    }

    suspend fun notifyPosition(alert: AlertEntity, lat: Double, lon: Double, accuracy: Double?): Int {
        val name = userName(alert.utilisateurId)
        var sent = 0
        for (c in activeContacts(alert.utilisateurId)) {
            if (!c.droitPosition) continue
            val msg = "SafeTrack - mise a jour, alerte de $name toujours active. ${locationText(lat, lon, accuracy)}"
            if (record(alert.id, c, "position", msg)) sent++
        }
        return sent
    }

    suspend fun notifyEnd(alert: AlertEntity, evidenceCount: Int, lastLat: Double?, lastLon: Double?): Int {
        val name = userName(alert.utilisateurId)
        var sent = 0
        for (c in activeContacts(alert.utilisateurId)) {
            if (!c.droitAlertes && !c.droitPosition) continue
            val sb = StringBuilder("SafeTrack : $name a mis fin a l'alerte et se declare en securite.")
            if (c.droitPosition && lastLat != null && lastLon != null) {
                sb.append(" Derniere position : ${mapsLink(lastLat, lastLon)}")
            }
            if (c.droitPreuves && evidenceCount > 0) {
                sb.append(" $evidenceCount enregistrement(s) audio ont ete conserves comme preuves, chiffres sur son telephone.")
            }
            if (record(alert.id, c, "fin", sb.toString())) sent++
        }
        return sent
    }

    /** Trace une notification locale (sans SMS), ex : alerte tracker destinée à l'utilisateur. */
    suspend fun recordLocal(alertId: String, type: String, label: String) {
        notificationDao.insert(
            NotificationEntity(
                id = UUID.randomUUID().toString(),
                alerteId = alertId,
                contactId = null,
                contactNom = label,
                type = type,
                canal = "locale",
                statut = "envoyee",
                envoyeeLe = nowIso()
            )
        )
    }

    /** SMS de test pour vérifier que les contacts reçoivent bien les messages. */
    suspend fun sendTest(userId: String): Pair<Int, Int> {
        val name = userName(userId)
        val contacts = activeContacts(userId).filter { it.droitAlertes || it.droitPosition }
        var ok = 0
        for (c in contacts) {
            val msg = "SafeTrack (TEST) : $name vous a designe comme contact de confiance. " +
                "Ceci est un message de test, aucune action n'est requise."
            if (smsSender.send(c.telephone, msg)) ok++
        }
        return ok to contacts.size
    }

    private suspend fun record(alertId: String, contact: ContactEntity, type: String, message: String): Boolean {
        // La ligne est créée « en cours » ; SmsStatusReceiver la passera à « envoyée » ou « échouée »
        // selon la réponse réelle du réseau.
        val id = UUID.randomUUID().toString()
        notificationDao.insert(
            NotificationEntity(
                id = id,
                alerteId = alertId,
                contactId = contact.id,
                contactNom = contact.nom,
                type = type,
                canal = "sms",
                statut = "en_cours",
                envoyeeLe = nowIso()
            )
        )
        val ok = smsSender.send(contact.telephone, message, id)
        if (!ok) notificationDao.updateStatus(id, "echouee")
        return ok
    }
}
