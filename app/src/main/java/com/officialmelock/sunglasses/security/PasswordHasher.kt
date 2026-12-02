// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import com.officialmelock.sunglasses.i18n.trNonCompose
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure JVM password hashing utility using PBKDF2WithHmacSHA256 with per-password random salt
 * and constant-time digest comparison to resist brute-force and timing attacks.
 */
object PasswordHasher {

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val DELIMITER = "$"

    const val MIN_PASSWORD_LENGTH = 4

    data class PasswordStrength(
        val score: Int, // 0..4
        val label: String
    )

    fun hashPassword(password: CharArray): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = deriveKey(password, salt, ITERATIONS, KEY_LENGTH_BITS)
        val encoder = Base64.getEncoder()
        return listOf(
            "v1",
            ITERATIONS.toString(),
            encoder.encodeToString(salt),
            encoder.encodeToString(hash)
        ).joinToString(DELIMITER)
    }

    fun verifyPassword(password: CharArray, storedRecord: String): Boolean {
        val parts = storedRecord.split(DELIMITER)
        if (parts.size != 4 || parts[0] != "v1") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations < 10_000) return false
        return try {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(parts[2])
            val expectedHash = decoder.decode(parts[3])
            val actualHash = deriveKey(password, salt, iterations, expectedHash.size * 8)
            MessageDigest.isEqual(actualHash, expectedHash)
        } catch (_: Exception) {
            false
        }
    }

    fun evaluateStrength(password: String): PasswordStrength {
        if (password.length < MIN_PASSWORD_LENGTH) {
            return PasswordStrength(
                0,
                trNonCompose(
                    "Zu kurz (mind. $MIN_PASSWORD_LENGTH Zeichen)",
                    "Too short (min. $MIN_PASSWORD_LENGTH chars)"
                )
            )
        }
        var score = 1
        if (password.length >= 8) score++
        if (password.any { it.isDigit() } && password.any { it.isLetter() }) score++
        if (password.any { it.isUpperCase() } && password.any { !it.isLetterOrDigit() }) score++
        val label = when (score) {
            1 -> trNonCompose("Basis", "Basic")
            2 -> trNonCompose("Gut", "Good")
            3 -> trNonCompose("Stark", "Strong")
            else -> trNonCompose("Sehr stark", "Very strong")
        }
        return PasswordStrength(score, label)
    }

    private fun deriveKey(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBits: Int
    ): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, keyLengthBits)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
