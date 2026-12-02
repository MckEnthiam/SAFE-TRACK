package com.safetrack.app.security

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Authentification à deux facteurs hors-ligne (TOTP, RFC 6238).
 * Compatible Google Authenticator, Microsoft Authenticator, Aegis, etc.
 * Aucun serveur n'est nécessaire : le secret est partagé une seule fois
 * entre SafeTrack et l'application d'authentification.
 */
object Totp {
    private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val PERIOD_SECONDS = 30L
    private const val DIGITS = 6

    fun newSecret(): String {
        val bytes = ByteArray(20)
        SecureRandom().nextBytes(bytes)
        return base32Encode(bytes)
    }

    fun otpAuthUri(secret: String, account: String): String =
        "otpauth://totp/SafeTrack:${account}?secret=$secret&issuer=SafeTrack&digits=$DIGITS&period=$PERIOD_SECONDS"

    fun codeAt(secret: String, timeMillis: Long): String {
        val counter = (timeMillis / 1000L) / PERIOD_SECONDS
        return generate(base32Decode(secret), counter)
    }

    /** Vérifie le code en tolérant un décalage d'horloge de ±1 période (30 s). */
    fun verify(secret: String, code: String, timeMillis: Long = System.currentTimeMillis()): Boolean {
        val clean = code.filter { it.isDigit() }
        if (clean.length != DIGITS) return false
        val key = base32Decode(secret)
        val counter = (timeMillis / 1000L) / PERIOD_SECONDS
        return (-1L..1L).any { generate(key, counter + it) == clean }
    }

    internal fun generate(key: ByteArray, counter: Long): String {
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array())
        val offset = hash[hash.size - 1].toInt() and 0x0f
        val binary = ((hash[offset].toInt() and 0x7f) shl 24) or
            ((hash[offset + 1].toInt() and 0xff) shl 16) or
            ((hash[offset + 2].toInt() and 0xff) shl 8) or
            (hash[offset + 3].toInt() and 0xff)
        var mod = 1
        repeat(DIGITS) { mod *= 10 }
        return (binary % mod).toString().padStart(DIGITS, '0')
    }

    fun base32Encode(data: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                sb.append(BASE32[(buffer shr (bits - 5)) and 0x1f])
                bits -= 5
            }
        }
        if (bits > 0) sb.append(BASE32[(buffer shl (5 - bits)) and 0x1f])
        return sb.toString()
    }

    fun base32Decode(input: String): ByteArray {
        val clean = input.uppercase().filter { it in BASE32 }
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (c in clean) {
            buffer = (buffer shl 5) or BASE32.indexOf(c)
            bits += 5
            if (bits >= 8) {
                out.write((buffer shr (bits - 8)) and 0xff)
                bits -= 8
            }
        }
        return out.toByteArray()
    }
}
