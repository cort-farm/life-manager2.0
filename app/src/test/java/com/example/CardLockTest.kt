package com.example

import com.example.util.B64
import com.example.util.CardCrypto
import com.example.util.PasswordUtils
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lock on a protected card: what is stored, what opens it, and what must not. */
class CardLockTest {

    private val text = "بطاقة بنك: 4111 1111 1111 1111\nPIN 4821"

    @Test
    fun base64RoundTrip() {
        for (size in 0..40) {
            val bytes = ByteArray(size) { (it * 7 + 3).toByte() }
            assertArrayEquals(bytes, B64.decode(B64.encode(bytes)))
        }
        assertEquals("aGVsbG8=", B64.encode("hello".toByteArray()))
        assertEquals("hello", String(B64.decode("aGVsbG8=")!!))
    }

    @Test
    fun encryptedTextHidesTheContent() {
        val stored = CardCrypto.encrypt(text, CardCrypto.newKey("1234")!!)!!
        assertTrue(CardCrypto.isEncrypted(stored))
        assertFalse(stored.contains("4821"))
        assertFalse(stored.contains("بطاقة"))
        assertNull(CardCrypto.open(stored, "9999"))
    }

    @Test
    fun theSamePasswordOpensTheCardAnywhere() {
        val stored = CardCrypto.encrypt(text, CardCrypto.newKey("1234")!!)!!
        // Another device has nothing but the stored text and the password.
        assertEquals(text, CardCrypto.open(stored, "1234")?.second)
    }

    @Test
    fun damagedTextDoesNotOpen() {
        val stored = CardCrypto.encrypt(text, CardCrypto.newKey("1234")!!)!!
        val damaged = stored.dropLast(4) + "AAAA"
        assertNull(CardCrypto.open(damaged, "1234"))
    }

    @Test
    fun twoSavesOfTheSameTextDiffer() {
        val key = CardCrypto.newKey("1234")!!
        assertNotEquals(CardCrypto.encrypt(text, key), CardCrypto.encrypt(text, key))
    }

    @Test
    fun emptyTextIsStoredEmpty() {
        assertEquals("", CardCrypto.encrypt("", CardCrypto.newKey("1234")!!))
    }

    @Test
    fun plainTextIsNotMistakenForCiphertext() {
        assertFalse(CardCrypto.isEncrypted(text))
        assertNull(CardCrypto.open(text, "1234"))
    }

    @Test
    fun newPasswordHashVerifies() {
        val hash = PasswordUtils.hashPassword("s3cret")
        assertTrue(hash.startsWith("pbkdf2:"))
        assertTrue(PasswordUtils.verifyPassword("s3cret", hash))
        assertFalse(PasswordUtils.verifyPassword("s3cre", hash))
    }

    @Test
    fun hashesWrittenByTheOldVersionStillVerify() {
        val salt = ByteArray(16) { (it + 1).toByte() }
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val hash = digest.digest("1234".toByteArray())
        val stored = B64.encode(salt) + ":" + B64.encode(hash)
        assertTrue(PasswordUtils.verifyPassword("1234", stored))
        assertFalse(PasswordUtils.verifyPassword("12345", stored))
    }

    @Test
    fun missingOrBrokenHashNeverMatches() {
        assertFalse(PasswordUtils.verifyPassword("1234", null))
        assertFalse(PasswordUtils.verifyPassword("1234", ""))
        assertFalse(PasswordUtils.verifyPassword("1234", "nonsense"))
    }
}
