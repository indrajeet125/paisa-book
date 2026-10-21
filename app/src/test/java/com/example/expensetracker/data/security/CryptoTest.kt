package com.example.expensetracker.data.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import javax.crypto.AEADBadTagException

class CryptoTest {
    @Test
    fun encryptDecryptRoundTrip() {
        val salt = Crypto.randomBytes(16)
        val iv = Crypto.randomBytes(12)
        val key = Crypto.deriveKey("correct horse".toCharArray(), salt, iterations = 1_000)
        val plain = "₹ 1,000 dinner".toByteArray()
        val cipher = Crypto.encrypt(plain, key, iv)
        assertFalse(cipher.contentEquals(plain))
        assertArrayEquals(plain, Crypto.decrypt(cipher, key, iv))
    }

    @Test(expected = AEADBadTagException::class)
    fun wrongPasswordIsRejected() {
        val salt = Crypto.randomBytes(16)
        val iv = Crypto.randomBytes(12)
        val cipher = Crypto.encrypt("secret".toByteArray(), Crypto.deriveKey("right".toCharArray(), salt, 1_000), iv)
        Crypto.decrypt(cipher, Crypto.deriveKey("wrong".toCharArray(), salt, 1_000), iv)
    }

    @Test
    fun hexRoundTripAndDeterministicKeys() {
        val bytes = byteArrayOf(0, 15, -1, 127, -128)
        assertArrayEquals(bytes, Crypto.unhex(Crypto.hex(bytes)))
        val salt = Crypto.randomBytes(16)
        assertEquals(
            Crypto.hex(Crypto.deriveKey("1234".toCharArray(), salt, 1_000)),
            Crypto.hex(Crypto.deriveKey("1234".toCharArray(), salt, 1_000)),
        )
    }
}
