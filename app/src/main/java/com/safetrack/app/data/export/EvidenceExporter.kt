package com.safetrack.app.data.export

import android.content.Context
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.AppDatabase
import com.safetrack.app.data.local.entity.AuditEntity
import com.safetrack.app.security.EvidenceCrypto
import com.safetrack.app.util.alertTypeLabel
import com.safetrack.app.util.mapsLink
import com.safetrack.app.util.nowIso
import com.safetrack.app.util.toDisplayDate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Constitue un « dossier de preuves » pour une alerte, destiné aux autorités ou à un contact
 * disposant du droit « preuves » :
 *  - rapport.txt : informations de l'alerte, chronologie, notifications envoyées
 *  - positions.csv : trajet GPS horodaté
 *  - dossier audio (fichiers .m4a) : enregistrements déchiffrés, dont l'intégrité SHA-256 est vérifiée
 *  - empreintes.sha256 : empreintes permettant de contrôler que rien n'a été modifié
 * Chaque export est consigné dans le journal d'audit (cadre contrôlé).
 */
@Singleton
class EvidenceExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val crypto: EvidenceCrypto,
    private val sessionManager: SessionManager
) {
    data class ExportResult(val file: File, val audioCount: Int, val integrityOk: Boolean)

    suspend fun exportAlert(alertId: String, reason: String): Result<ExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val userId = sessionManager.getUserId() ?: throw IllegalStateException("Session expirée")
            val alert = db.alertDao().getById(alertId) ?: throw IllegalArgumentException("Alerte introuvable")
            require(alert.utilisateurId == userId) { "Accès refusé" }
            val user = db.userDao().getById(userId)
            val positions = db.positionDao().getForAlert(alertId)
            val evidence = db.evidenceDao().getForAlert(alertId)
            val notifications = db.notificationDao().getForAlert(alertId)
            val tracker = alert.trackerId?.let { db.trackerDao().getById(it) }

            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.filter { it.name.startsWith("dossier_") }?.forEach { it.delete() }
            val zipFile = File(dir, "dossier_preuves_${alert.dateDebut.take(10)}_${alertId.take(8)}.zip")

            val hashes = StringBuilder()
            val integrity = mutableListOf<String>()
            var allOk = true
            var audioCount = 0

            ZipOutputStream(zipFile.outputStream().buffered()).use { zip ->
                // Audio déchiffré + vérification d'intégrité
                evidence.forEachIndexed { index, e ->
                    val enc = File(e.cheminFichier)
                    val name = "audio/segment_%02d_%s.m4a".format(Locale.US, index + 1, e.creeLe.take(19).replace(":", "-"))
                    val status = try {
                        if (!enc.exists()) throw IllegalStateException("fichier manquant")
                        val bytes = if (e.estChiffree) crypto.decrypt(enc, e.vecteurInit) else enc.readBytes()
                        val ok = EvidenceCrypto.sha256(bytes).equals(e.hashIntegrite, ignoreCase = true)
                        zip.putNextEntry(ZipEntry(name))
                        zip.write(bytes)
                        zip.closeEntry()
                        hashes.append("${e.hashIntegrite}  $name\n")
                        audioCount++
                        if (ok) "INTEGRE" else "ALTERE"
                    } catch (ex: Exception) {
                        "ILLISIBLE (${ex.message})"
                    }
                    if (status != "INTEGRE") allOk = false
                    integrity.add("  - $name : $status (SHA-256 ${e.hashIntegrite}, enregistré le ${e.creeLe.toDisplayDate()})")
                }

                // Positions
                val csv = StringBuilder("horodatage_utc,latitude,longitude,precision_m,lien\n")
                positions.forEach { p ->
                    csv.append("${p.horodatage},${p.latitude},${p.longitude},${p.precision ?: ""},${mapsLink(p.latitude, p.longitude)}\n")
                }
                val csvBytes = csv.toString().toByteArray()
                zip.putNextEntry(ZipEntry("positions.csv")); zip.write(csvBytes); zip.closeEntry()
                hashes.append("${EvidenceCrypto.sha256(csvBytes)}  positions.csv\n")

                // Rapport
                val r = StringBuilder()
                r.append("DOSSIER DE PREUVES - SafeTrack\n")
                r.append("==============================\n\n")
                r.append("Généré le          : ${nowIso().toDisplayDate()} (heure du téléphone)\n")
                r.append("Motif de l'export  : ${reason.ifBlank { "non précisé" }}\n\n")
                r.append("PERSONNE CONCERNÉE\n")
                r.append("  Nom       : ${user?.nom ?: "-"}\n")
                r.append("  E-mail    : ${user?.email ?: "-"}\n")
                r.append("  Téléphone : ${user?.telephone ?: "-"}\n\n")
                r.append("ALERTE\n")
                r.append("  Identifiant    : ${alert.id}\n")
                r.append("  Type           : ${alertTypeLabel(alert.type)} (déclenchement ${alert.modeDeclenchement})\n")
                r.append("  Début          : ${alert.dateDebut.toDisplayDate()}  [${alert.dateDebut}]\n")
                r.append("  Fin            : ${alert.dateFin?.let { "${it.toDisplayDate()}  [$it]" } ?: "en cours"}\n")
                tracker?.let { r.append("  Objet concerné : ${it.nom} (${it.typeSignal})\n") }
                if (alert.latitude != null && alert.longitude != null) {
                    r.append("  Position initiale : ${mapsLink(alert.latitude, alert.longitude)}\n")
                }
                positions.lastOrNull()?.let {
                    r.append("  Dernière position : ${mapsLink(it.latitude, it.longitude)} à ${it.horodatage.toDisplayDate()}\n")
                }
                r.append("  Nombre de positions GPS : ${positions.size}\n\n")
                r.append("PREUVES AUDIO (${evidence.size})\n")
                r.append("  Stockage : chiffré sur le téléphone (${evidence.firstOrNull()?.algorithme ?: "AES-256-GCM"}, clé Android Keystore)\n")
                if (integrity.isEmpty()) r.append("  Aucun enregistrement.\n") else integrity.forEach { r.append(it).append('\n') }
                r.append("\nNOTIFICATIONS ENVOYÉES (${notifications.size})\n")
                notifications.forEach { n ->
                    r.append("  - ${n.envoyeeLe.toDisplayDate()} : ${n.type} -> ${n.contactNom} via ${n.canal} (${n.statut})\n")
                }
                r.append("\nVÉRIFICATION\n")
                r.append("  Les empreintes SHA-256 de chaque fichier figurent dans empreintes.sha256.\n")
                r.append("  Contrôle : sha256sum -c empreintes.sha256\n")
                r.append("  Résultat global de l'intégrité : ${if (allOk) "CONFORME" else "ANOMALIE DÉTECTÉE"}\n")
                val reportBytes = r.toString().toByteArray()
                zip.putNextEntry(ZipEntry("rapport.txt")); zip.write(reportBytes); zip.closeEntry()

                zip.putNextEntry(ZipEntry("empreintes.sha256"))
                zip.write(hashes.toString().toByteArray())
                zip.closeEntry()
            }

            db.auditDao().insert(
                AuditEntity(
                    id = UUID.randomUUID().toString(),
                    utilisateurId = userId,
                    action = "export_preuves",
                    details = "Alerte du ${alert.dateDebut.toDisplayDate()} (${alertTypeLabel(alert.type)}) - $audioCount audio - motif : ${reason.ifBlank { "non précisé" }}",
                    date = nowIso()
                )
            )
            ExportResult(zipFile, audioCount, allOk)
        }
    }

    /** Déchiffre un enregistrement dans le cache pour l'écoute. Retourne le fichier et l'état d'intégrité. */
    suspend fun decryptForPlayback(evidenceId: String, path: String, iv: String, sha: String, encrypted: Boolean): Pair<File, Boolean> =
        withContext(Dispatchers.IO) {
            val src = File(path)
            val out = File(context.cacheDir, "playback/$evidenceId.m4a")
            if (encrypted) {
                val ok = crypto.decryptTo(src, iv, sha, out)
                out to ok
            } else {
                out.parentFile?.mkdirs()
                src.copyTo(out, overwrite = true)
                out to EvidenceCrypto.sha256(out.inputStream()).equals(sha, ignoreCase = true)
            }
        }

    fun clearPlaybackCache() {
        File(context.cacheDir, "playback").deleteRecursively()
    }
}
