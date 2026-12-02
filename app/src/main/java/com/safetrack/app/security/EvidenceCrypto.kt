package com.safetrack.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.io.InputStream
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Chiffrement des preuves (audio) en AES-256-GCM.
 * La clé est générée et conservée dans l'Android Keystore : elle ne quitte jamais
 * le matériel sécurisé du téléphone et n'est pas extractible.
 */
@Singleton
class EvidenceCrypto @Inject constructor() {

    data class EncryptionResult(
        val encryptedFile: File,
        val ivBase64: String,
        val sha256: String,
        val originalSize: Long
    )

    companion object {
        const val ALGORITHM = "AES-256-GCM"
        const val KEY_LENGTH = 256
        private const val KEY_ALIAS = "safetrack_evidence_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_LENGTH_BITS = 128

        fun sha256(input: InputStream): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            input.use { stream ->
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().toHex()
        }

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_LENGTH)
                .build()
        )
        return generator.generateKey()
    }

    /** Chiffre [plainFile] vers [plainFile].enc puis efface le fichier en clair. */
    fun encryptAndReplace(plainFile: File): EncryptionResult {
        val plainBytes = plainFile.readBytes()
        val hash = sha256(plainBytes)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plainBytes)

        val out = File(plainFile.parentFile, plainFile.name + ".enc")
        out.writeBytes(encrypted)

        // Effacement du fichier en clair
        try {
            plainFile.writeBytes(ByteArray(plainBytes.size))
        } catch (_: Exception) {}
        plainFile.delete()

        return EncryptionResult(
            encryptedFile = out,
            ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
            sha256 = hash,
            originalSize = plainBytes.size.toLong()
        )
    }

    fun decrypt(encryptedFile: File, ivBase64: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(TAG_LENGTH_BITS, Base64.decode(ivBase64, Base64.NO_WRAP))
        )
        return cipher.doFinal(encryptedFile.readBytes())
    }

    /** Déchiffre vers [target] et vérifie l'empreinte SHA-256. Retourne true si l'intégrité est confirmée. */
    fun decryptTo(encryptedFile: File, ivBase64: String, expectedSha256: String, target: File): Boolean {
        val bytes = decrypt(encryptedFile, ivBase64)
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        return sha256(bytes).equals(expectedSha256, ignoreCase = true)
    }
}
