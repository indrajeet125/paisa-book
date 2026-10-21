package com.example.expensetracker.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based crypto for the app lock and encrypted backups.
 * PBKDF2-HMAC-SHA1 is used because the SHA-256 variant needs API 26 and minSdk is 24; with a random
 * salt and a high iteration count it is still a sound key-derivation function.
 */
object Crypto {
    private const val KDF = "PBKDF2WithHmacSHA1"
    const val DEFAULT_ITERATIONS = 150_000
    private val random = SecureRandom()

    fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int = DEFAULT_ITERATIONS, bits: Int = 256): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, bits)
        try {
            return SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** AES-256-GCM. Returns ciphertext with the authentication tag appended. */
    fun encrypt(plain: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            doFinal(plain)
        }

    /** Throws [javax.crypto.AEADBadTagException] when the password is wrong or the data was changed. */
    fun decrypt(cipherText: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            doFinal(cipherText)
        }

    fun constantTimeEquals(a: ByteArray, b: ByteArray) = MessageDigest.isEqual(a, b)

    fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    fun unhex(text: String): ByteArray = ByteArray(text.length / 2) { i -> text.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}
