package com.example.util

import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Password-based key derivation for the card lock.
 *
 * PBKDF2-SHA256 is used when the device has it (Android 8 and newer) and
 * PBKDF2-SHA1 otherwise, so a card still opens on an older phone. The algorithm
 * used is stored next to the data, so a card made on one phone opens on another.
 */
internal object Pbkdf2 {

    const val SHA256 = "sha256"
    const val SHA1 = "sha1"

    /** The strongest algorithm this device can derive with. */
    fun defaultAlgorithm(): String = if (available(SHA256)) SHA256 else SHA1

    /** Null when the device cannot derive with [algorithm]. */
    fun derive(password: String, salt: ByteArray, iterations: Int, algorithm: String, bits: Int): ByteArray? {
        if (iterations <= 0 || bits <= 0) return null
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, bits)
        return try {
            SecretKeyFactory.getInstance(jcaName(algorithm)).generateSecret(spec).encoded
        } catch (_: Exception) {
            null
        } finally {
            spec.clearPassword()
        }
    }

    private fun jcaName(algorithm: String): String = when (algorithm.lowercase()) {
        SHA1 -> "PBKDF2WithHmacSHA1"
        else -> "PBKDF2WithHmacSHA256"
    }

    private fun available(algorithm: String): Boolean = try {
        SecretKeyFactory.getInstance(jcaName(algorithm))
        true
    } catch (_: Exception) {
        false
    }
}
