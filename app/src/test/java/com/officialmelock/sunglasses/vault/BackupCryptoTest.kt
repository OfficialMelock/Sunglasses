// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random

class BackupCryptoTest {

    @Test
    fun roundTripsMultiChunkStreamWithAes256Gcm() {
        val payload = ByteArray(210_000) // > 3 x 64 KB chunks
        Random(42L).nextBytes(payload)

        val encryptedOut = ByteArrayOutputStream()
        BackupCrypto.BackupEncryptingOutputStream(encryptedOut, "StrongBackupPw!2026".toCharArray()).use { enc ->
            enc.write(payload)
        }

        val decryptedOut = ByteArrayOutputStream()
        BackupCrypto.BackupDecryptingInputStream(
            ByteArrayInputStream(encryptedOut.toByteArray()),
            "StrongBackupPw!2026".toCharArray()
        ).use { dec ->
            dec.copyTo(decryptedOut)
        }

        assertArrayEquals(payload, decryptedOut.toByteArray())
    }

    @Test
    fun rejectsWrongPasswordAndTamperedCiphertext() {
        val payload = "Sunglasses Secret Vault Backup Content".toByteArray()
        val encryptedOut = ByteArrayOutputStream()
        BackupCrypto.BackupEncryptingOutputStream(encryptedOut, "CorrectPass123".toCharArray()).use { enc ->
            enc.write(payload)
        }
        val cipherBytes = encryptedOut.toByteArray()

        // 1. Wrong password must fail GCM authentication
        try {
            BackupCrypto.BackupDecryptingInputStream(
                ByteArrayInputStream(cipherBytes),
                "WrongPass123".toCharArray()
            ).use { it.readBytes() }
            fail("Expected SecurityException on wrong password")
        } catch (_: SecurityException) {
            // Expected
        }

        // 2. Flipping a single ciphertext byte must fail GCM authentication
        val tampered = cipherBytes.copyOf()
        tampered[tampered.size - 5] = (tampered[tampered.size - 5].toInt() xor 0xFF).toByte()
        try {
            BackupCrypto.BackupDecryptingInputStream(
                ByteArrayInputStream(tampered),
                "CorrectPass123".toCharArray()
            ).use { it.readBytes() }
            fail("Expected SecurityException on tampered ciphertext")
        } catch (_: SecurityException) {
            // Expected
        }
    }
}
