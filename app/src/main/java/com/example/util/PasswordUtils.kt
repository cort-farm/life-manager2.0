package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Password hashing for protected cards.
 *
 * New hashes are PBKDF2, slow on purpose, because a fast hash would make the
 * encryption key guessable at the same speed. Hashes written by older versions
 * (salted SHA-256) still verify, and are replaced the next time the password is set.
 *
 * New format: `pbkdf2:<algorithm>:<iterations>:<salt>:<hash>`
 * Old format: `<salt>:<hash>` (SHA-256)
 */
object PasswordUtils {

    private const val ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val HASH_BITS = 256

    fun hashPassword(password: String): String {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val algorithm = Pbkdf2.defaultAlgorithm()
        val hash = Pbkdf2.derive(password, salt, ITERATIONS, algorithm, HASH_BITS) ?: ByteArray(0)
        return "pbkdf2:$algorithm:$ITERATIONS:${B64.encode(salt)}:${B64.encode(hash)}"
    }

    fun verifyPassword(password: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank()) return false
        val parts = storedHash.split(":")
        return try {
            when {
                parts.size == 5 && parts[0] == "pbkdf2" -> {
                    val iterations = parts[2].toIntOrNull() ?: return false
                    val salt = B64.decode(parts[3]) ?: return false
                    val expected = B64.decode(parts[4]) ?: return false
                    val computed = Pbkdf2.derive(password, salt, iterations, parts[1], expected.size * 8)
                        ?: return false
                    MessageDigest.isEqual(expected, computed)
                }
                parts.size == 2 -> {
                    val salt = B64.decode(parts[0]) ?: return false
                    val expected = B64.decode(parts[1]) ?: return false
                    MessageDigest.isEqual(expected, sha256(salt, password))
                }
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun sha256(salt: ByteArray, password: String): ByteArray =
        MessageDigest.getInstance("SHA-256")
            .apply { update(salt) }
            .digest(password.toByteArray(Charsets.UTF_8))
}
