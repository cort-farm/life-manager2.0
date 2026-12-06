package com.example.util

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locks the text of a password-protected card before it is stored.
 *
 * The database row and the Firestore copy only ever hold ciphertext: AES-GCM
 * with a key derived from the card password. The salt, the work factor and the
 * algorithm travel inside the stored text, so the same password opens the card
 * on another device after a restore, and nothing secret has to be synced.
 *
 * Stored form: `lm2enc1:` + base64("<algorithm>:<iterations>:<salt>:<iv>:<cipher>")
 */
object CardCrypto {

    private const val PREFIX = "lm2enc1:"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** A card password turned into a key, with the salt and work factor that go with it. */
    class CardKey internal constructor(
        internal val key: SecretKey,
        internal val algorithm: String,
        internal val iterations: Int,
        internal val salt: ByteArray
    )

    /** True when [text] is a card text this app encrypted. */
    fun isEncrypted(text: String): Boolean = text.startsWith(PREFIX)

    /** A fresh key for a card that is being protected. Null when the device cannot derive one. */
    fun newKey(password: String): CardKey? =
        key(password, randomBytes(SALT_BYTES), Pbkdf2.defaultAlgorithm(), ITERATIONS)

    /** Rebuilds the key of an already encrypted text; null when the text is not ours. */
    fun keyFor(stored: String, password: String): CardKey? {
        val parts = payload(stored) ?: return null
        if (parts.size != 5) return null
        val iterations = parts[1].toIntOrNull() ?: return null
        val salt = B64.decode(parts[2]) ?: return null
        return key(password, salt, parts[0], iterations)
    }

    /** The text to store. An empty text stays empty: there is nothing to hide. */
    fun encrypt(plainText: String, cardKey: CardKey): String? {
        if (plainText.isEmpty()) return ""
        return try {
            val iv = randomBytes(IV_BYTES)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, cardKey.key, GCMParameterSpec(TAG_BITS, iv))
            val body = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val payload = listOf(
                cardKey.algorithm,
                cardKey.iterations.toString(),
                B64.encode(cardKey.salt),
                B64.encode(iv),
                B64.encode(body)
            ).joinToString(":")
            PREFIX + B64.encode(payload.toByteArray(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    /** The readable text, or null when the key does not fit or the stored text was damaged. */
    fun decrypt(stored: String, cardKey: CardKey): String? {
        val parts = payload(stored) ?: return null
        if (parts.size != 5) return null
        return try {
            val iv = B64.decode(parts[3]) ?: return null
            val body = B64.decode(parts[4]) ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, cardKey.key, GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(body), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    /** Opens an encrypted text with a password; null when the password does not fit. */
    fun open(stored: String, password: String): Pair<CardKey, String>? {
        val cardKey = keyFor(stored, password) ?: return null
        val plain = decrypt(stored, cardKey) ?: return null
        return cardKey to plain
    }

    private fun payload(stored: String): List<String>? {
        if (!isEncrypted(stored)) return null
        val decoded = B64.decode(stored.removePrefix(PREFIX)) ?: return null
        return String(decoded, Charsets.UTF_8).split(":")
    }

    private fun key(password: String, salt: ByteArray, algorithm: String, iterations: Int): CardKey? {
        val raw = Pbkdf2.derive(password, salt, iterations, algorithm, KEY_BITS) ?: return null
        return CardKey(SecretKeySpec(raw, "AES"), algorithm, iterations, salt)
    }

    private fun randomBytes(size: Int): ByteArray = ByteArray(size).also { SecureRandom().nextBytes(it) }
}
