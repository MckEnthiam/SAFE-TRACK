package com.safetrack.app

import com.safetrack.app.security.PasswordHasher
import com.safetrack.app.security.Totp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityTest {

    @Test
    fun passwordHashVerifiesAndRejects() {
        val salt = PasswordHasher.newSalt()
        val hash = PasswordHasher.hash("MotDePasse10!", salt)
        assertTrue(PasswordHasher.verify("MotDePasse10!", salt, hash))
        assertFalse(PasswordHasher.verify("motdepasse10!", salt, hash))
    }

    @Test
    fun samePasswordDifferentSaltGivesDifferentHash() {
        assertNotEquals(
            PasswordHasher.hash("secret123", PasswordHasher.newSalt()),
            PasswordHasher.hash("secret123", PasswordHasher.newSalt())
        )
    }

    @Test
    fun recoveryCodeFormatAndNormalization() {
        val code = PasswordHasher.newRecoveryCode()
        assertTrue(Regex("^[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$").matches(code))
        assertEquals(PasswordHasher.normalizeRecoveryCode(code), PasswordHasher.normalizeRecoveryCode(code.lowercase().replace("-", " ")))
    }

    @Test
    fun totpMatchesRfc6238TestVector() {
        // RFC 6238, secret ASCII "12345678901234567890", T = 59 s -> 94287082 (8 chiffres) => 287082 sur 6 chiffres
        val secret = Totp.base32Encode("12345678901234567890".toByteArray())
        assertEquals("287082", Totp.codeAt(secret, 59_000L))
        // T = 1111111109 s -> 07081804 => 081804
        assertEquals("081804", Totp.codeAt(secret, 1_111_111_109_000L))
    }

    @Test
    fun totpVerifyToleratesOneStepDrift() {
        val secret = Totp.base32Encode("12345678901234567890".toByteArray())
        val now = 1_700_000_000_000L
        assertTrue(Totp.verify(secret, Totp.codeAt(secret, now), now))
        assertTrue(Totp.verify(secret, Totp.codeAt(secret, now - 30_000L), now))
        // Un code vieux de 5 minutes est refusé
        val old = Totp.codeAt(secret, now - 300_000L)
        val window = (-1..1).map { Totp.codeAt(secret, now + it * 30_000L) }
        if (old !in window) assertFalse(Totp.verify(secret, old, now))
        assertFalse(Totp.verify(secret, "12345", now))
    }

    @Test
    fun base32RoundTrip() {
        val data = ByteArray(20) { it.toByte() }
        assertTrue(data.contentEquals(Totp.base32Decode(Totp.base32Encode(data))))
    }
}
