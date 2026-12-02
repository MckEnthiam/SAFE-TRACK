package com.safetrack.app.util

import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

fun Long.toHHMMSS(): String {
    val hours = TimeUnit.MILLISECONDS.toHours(this)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(this) % 60
    val seconds = TimeUnit.MILLISECONDS.toSeconds(this) % 60
    return if (hours > 0) {
        "%02d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

/** Horodatage ISO 8601 en UTC, ex : 2026-11-11T14:56:00.123Z (tri lexicographique = tri chronologique). */
fun nowIso(): String = isoFormat().format(Date())

fun Long.toIso(): String = isoFormat().format(Date(this))

private fun isoFormat() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}

fun String.isoToMillis(): Long? {
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
    for (p in patterns) {
        try {
            val sdf = SimpleDateFormat(p, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            return sdf.parse(this)?.time
        } catch (_: Exception) {}
    }
    return null
}

/** Affichage en heure locale du téléphone. */
fun String.toDisplayDate(): String {
    val millis = isoToMillis() ?: return this
    return SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE).format(Date(millis))
}

fun Long.toDisplayTime(): String = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(this))

fun alertTypeLabel(type: String): String = when (type) {
    Constants.TYPE_MANUEL -> "SOS manuel"
    Constants.TYPE_SECOUSSE -> "Secousse"
    Constants.TYPE_CHUTE -> "Chute"
    Constants.TYPE_DEPLACEMENT -> "Déplacement suspect"
    else -> type.replaceFirstChar { it.uppercase() }
}

fun alertStatusLabel(statut: String): String = when (statut) {
    "active" -> "En cours"
    "terminee" -> "Terminée"
    else -> statut
}

fun mapsLink(lat: Double, lon: Double): String =
    "https://maps.google.com/?q=%.6f,%.6f".format(Locale.US, lat, lon)
