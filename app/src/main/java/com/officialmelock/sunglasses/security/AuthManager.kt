// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import android.content.Context
import android.content.SharedPreferences
import com.officialmelock.sunglasses.i18n.trNonCompose

/**
 * Manages master password AND optional Decoy (Köder) password creation, verification,
 * brute-force lockout protection, and password rotation.
 *
 * Entering the real password unlocks the full Vault, saved Links, and persisted Browser Tabs.
 * Entering the Decoy password unlocks Sunglasses seamlessly into an empty, harmless Decoy session!
 */
class AuthManager(context: Context) {

    companion object {
        private const val PREFS_NAME = "sunglasses_auth_vault"
        private const val KEY_ENCRYPTED_HASH = "enc_pw_hash"
        private const val KEY_ENCRYPTED_DECOY_HASH = "enc_decoy_pw_hash"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until_ms"
        private const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
        private const val LOCKOUT_DURATION_MS = 15_000L
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isPasswordConfigured(): Boolean {
        val encrypted = prefs.getString(KEY_ENCRYPTED_HASH, null) ?: return false
        return KeystoreCrypto.decrypt(encrypted) != null
    }

    fun isDecoyPasswordConfigured(): Boolean {
        val encrypted = prefs.getString(KEY_ENCRYPTED_DECOY_HASH, null) ?: return false
        return KeystoreCrypto.decrypt(encrypted) != null
    }

    fun remainingLockoutMillis(nowMs: Long = System.currentTimeMillis()): Long {
        val lockoutUntil = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        return (lockoutUntil - nowMs).coerceAtLeast(0L)
    }

    fun setupInitialPassword(password: String): Result<Unit> {
        if (password.length < PasswordHasher.MIN_PASSWORD_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    trNonCompose(
                        "Das Passwort muss mindestens ${PasswordHasher.MIN_PASSWORD_LENGTH} Zeichen lang sein.",
                        "Password must be at least ${PasswordHasher.MIN_PASSWORD_LENGTH} characters long."
                    )
                )
            )
        }
        val chars = password.toCharArray()
        return try {
            val hashed = PasswordHasher.hashPassword(chars)
            val encrypted = KeystoreCrypto.encrypt(hashed)
            prefs.edit()
                .putString(KEY_ENCRYPTED_HASH, encrypted)
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL, 0L)
                .apply()
            Result.success(Unit)
        } finally {
            chars.fill('\u0000')
        }
    }

    sealed class VerifyOutcome {
        data class Success(val isDecoyMode: Boolean) : VerifyOutcome()
        data class WrongPassword(val attemptsRemaining: Int) : VerifyOutcome()
        data class LockedOut(val remainingSeconds: Int) : VerifyOutcome()
        data object NotConfigured : VerifyOutcome()
    }

    fun verifyPassword(password: String): VerifyOutcome {
        val now = System.currentTimeMillis()
        val remainingMs = remainingLockoutMillis(now)
        if (remainingMs > 0L) {
            return VerifyOutcome.LockedOut(((remainingMs + 999L) / 1000L).toInt())
        }

        val encryptedReal = prefs.getString(KEY_ENCRYPTED_HASH, null)
            ?: return VerifyOutcome.NotConfigured
        val storedReal = KeystoreCrypto.decrypt(encryptedReal)
            ?: return VerifyOutcome.NotConfigured

        val storedDecoy = prefs.getString(KEY_ENCRYPTED_DECOY_HASH, null)
            ?.let { KeystoreCrypto.decrypt(it) }

        val chars = password.toCharArray()
        val matchedReal: Boolean
        val matchedDecoy: Boolean
        try {
            matchedReal = PasswordHasher.verifyPassword(chars, storedReal)
            matchedDecoy = !matchedReal && storedDecoy != null &&
                PasswordHasher.verifyPassword(chars, storedDecoy)
        } finally {
            chars.fill('\u0000')
        }

        return when {
            matchedReal -> {
                resetFailedAttempts()
                VerifyOutcome.Success(isDecoyMode = false)
            }
            matchedDecoy -> {
                resetFailedAttempts()
                VerifyOutcome.Success(isDecoyMode = true)
            }
            else -> {
                val failed = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
                if (failed >= MAX_ATTEMPTS_BEFORE_LOCKOUT) {
                    val lockoutUntil = now + LOCKOUT_DURATION_MS
                    prefs.edit()
                        .putInt(KEY_FAILED_ATTEMPTS, 0)
                        .putLong(KEY_LOCKOUT_UNTIL, lockoutUntil)
                        .apply()
                    VerifyOutcome.LockedOut((LOCKOUT_DURATION_MS / 1000L).toInt())
                } else {
                    prefs.edit()
                        .putInt(KEY_FAILED_ATTEMPTS, failed)
                        .apply()
                    VerifyOutcome.WrongPassword(MAX_ATTEMPTS_BEFORE_LOCKOUT - failed)
                }
            }
        }
    }

    fun changePassword(currentPassword: String, newPassword: String): Result<Unit> {
        if (newPassword.length < PasswordHasher.MIN_PASSWORD_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    trNonCompose(
                        "Das neue Passwort muss mindestens ${PasswordHasher.MIN_PASSWORD_LENGTH} Zeichen lang sein.",
                        "The new password must be at least ${PasswordHasher.MIN_PASSWORD_LENGTH} characters long."
                    )
                )
            )
        }
        return when (val verify = verifyPassword(currentPassword)) {
            is VerifyOutcome.Success -> {
                if (verify.isDecoyMode) {
                    return Result.failure(
                        IllegalArgumentException(
                            trNonCompose(
                                "Das aktuelle Master-Passwort ist nicht korrekt.",
                                "The current master password is incorrect."
                            )
                        )
                    )
                }
                // Ensure new real password doesn't collide with configured decoy password
                val decoyHash = prefs.getString(KEY_ENCRYPTED_DECOY_HASH, null)?.let { KeystoreCrypto.decrypt(it) }
                if (decoyHash != null) {
                    val c = newPassword.toCharArray()
                    val collides = try { PasswordHasher.verifyPassword(c, decoyHash) } finally { c.fill('\u0000') }
                    if (collides) {
                        return Result.failure(
                            IllegalArgumentException(
                                trNonCompose(
                                    "Das Master-Passwort darf nicht identisch mit dem Köder-Passwort sein.",
                                    "The master password cannot be identical to the decoy password."
                                )
                            )
                        )
                    }
                }
                setupInitialPassword(newPassword)
            }
            is VerifyOutcome.LockedOut -> Result.failure(
                IllegalStateException(
                    trNonCompose(
                        "Zu viele Fehlversuche. Bitte warte ${verify.remainingSeconds} Sekunden.",
                        "Too many failed attempts. Please wait ${verify.remainingSeconds} seconds."
                    )
                )
            )
            else -> Result.failure(
                IllegalArgumentException(
                    trNonCompose(
                        "Das aktuelle Passwort ist nicht korrekt.",
                        "The current password is incorrect."
                    )
                )
            )
        }
    }

    fun setupDecoyPassword(currentRealPassword: String, decoyPassword: String): Result<Unit> {
        if (decoyPassword.length < PasswordHasher.MIN_PASSWORD_LENGTH) {
            return Result.failure(
                IllegalArgumentException(
                    trNonCompose(
                        "Das Köder-Passwort muss mindestens ${PasswordHasher.MIN_PASSWORD_LENGTH} Zeichen lang sein.",
                        "The decoy password must be at least ${PasswordHasher.MIN_PASSWORD_LENGTH} characters long."
                    )
                )
            )
        }
        if (currentRealPassword == decoyPassword) {
            return Result.failure(
                IllegalArgumentException(
                    trNonCompose(
                        "Das Köder-Passwort muss sich vom echten Master-Passwort unterscheiden!",
                        "The decoy password must be different from your real master password!"
                    )
                )
            )
        }
        return when (val verify = verifyPassword(currentRealPassword)) {
            is VerifyOutcome.Success -> {
                if (verify.isDecoyMode) {
                    return Result.failure(
                        IllegalArgumentException(
                            trNonCompose(
                                "Bitte das echte Master-Passwort eingeben.",
                                "Please enter the real master password."
                            )
                        )
                    )
                }
                val chars = decoyPassword.toCharArray()
                try {
                    val hashed = PasswordHasher.hashPassword(chars)
                    val encrypted = KeystoreCrypto.encrypt(hashed)
                    prefs.edit().putString(KEY_ENCRYPTED_DECOY_HASH, encrypted).apply()
                    Result.success(Unit)
                } finally {
                    chars.fill('\u0000')
                }
            }
            is VerifyOutcome.LockedOut -> Result.failure(
                IllegalStateException(
                    trNonCompose(
                        "Gesperrt für ${verify.remainingSeconds} Sekunden.",
                        "Locked out for ${verify.remainingSeconds} seconds."
                    )
                )
            )
            else -> Result.failure(
                IllegalArgumentException(
                    trNonCompose(
                        "Das echte Master-Passwort ist nicht korrekt.",
                        "The real master password is incorrect."
                    )
                )
            )
        }
    }

    fun removeDecoyPassword(currentRealPassword: String): Result<Unit> {
        return when (val verify = verifyPassword(currentRealPassword)) {
            is VerifyOutcome.Success -> {
                if (verify.isDecoyMode) {
                    return Result.failure(
                        IllegalArgumentException(
                            trNonCompose(
                                "Bitte das echte Master-Passwort eingeben.",
                                "Please enter the real master password."
                            )
                        )
                    )
                }
                prefs.edit().remove(KEY_ENCRYPTED_DECOY_HASH).apply()
                Result.success(Unit)
            }
            else -> Result.failure(
                IllegalArgumentException(
                    trNonCompose(
                        "Das echte Master-Passwort ist nicht korrekt.",
                        "The real master password is incorrect."
                    )
                )
            )
        }
    }

    private fun resetFailedAttempts() {
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
    }
}
