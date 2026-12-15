package com.example.data.local

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object LocalSecurity {
    private val secureRandom = SecureRandom()
    private const val PBKDF2_ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256

    fun generateSixDigitOtp(): String {
        val value = 100_000 + secureRandom.nextInt(900_000)
        return value.toString()
    }

    fun hashPassword(password: String): String {
        val salt = ByteArray(16)
        secureRandom.nextBytes(salt)
        val derived = pbkdf2(password.toCharArray(), salt)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
        return "$PBKDF2_ITERATIONS:$saltB64:$hashB64"
    }

    fun verifyPassword(password: String, stored: String): Boolean {
        if (stored.isBlank()) return false
        val parts = stored.split(":")
        if (parts.size != 3) return false
        val iterations = parts[0].toIntOrNull() ?: return false
        val salt = runCatching { Base64.decode(parts[1], Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(parts[2], Base64.NO_WRAP) }.getOrNull() ?: return false
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, expected.size * 8)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val actual = factory.generateSecret(spec).encoded
        return MessageDigest.isEqual(actual, expected)
    }

    fun hashOtp(phone: String, otp: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$phone:$otp".toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    fun verifyOtpHash(phone: String, otp: String, expectedHash: String): Boolean {
        val actual = hashOtp(phone, otp).toByteArray(Charsets.UTF_8)
        val expected = expectedHash.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }
}
