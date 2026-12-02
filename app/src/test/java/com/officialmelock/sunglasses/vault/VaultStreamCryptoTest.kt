// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.security.GeneralSecurityException
import java.security.SecureRandom

class VaultStreamCryptoTest {

    @Test
    fun encryptsAndDecryptsMultiChunkPayloadIdentically() {
        val tempFile = File.createTempFile("sgv_multi_", ".sgv")
        try {
            val dek = VaultStreamCrypto.generateFileKey()
            // 200 KB random binary data spanning 4 chunks (64 KB each)
            val plaintext = ByteArray(200_123).also { SecureRandom().nextBytes(it) }

            val written = VaultStreamCrypto.encryptBytes(plaintext, tempFile, dek)
            assertEquals(plaintext.size.toLong(), written)

            val header = VaultStreamCrypto.readHeader(tempFile)
            assertEquals(plaintext.size.toLong(), header.plaintextLength)
            assertEquals(4, header.totalChunks)

            val decrypted = VaultStreamCrypto.decryptAllToBytes(tempFile, dek)
            assertArrayEquals(plaintext, decrypted)
        } finally {
            VaultStreamCrypto.secureDelete(tempFile)
        }
    }

    @Test
    fun randomAccessRangeReadWorksAcrossChunkBoundaries() {
        val tempFile = File.createTempFile("sgv_seek_", ".sgv")
        try {
            val dek = VaultStreamCrypto.generateFileKey()
            // Exact boundary + extra bytes (chunk size 4096 for fast boundary test)
            val plaintext = ByteArray(12_500).also { SecureRandom().nextBytes(it) }
            plaintext.inputStream().use {
                VaultStreamCrypto.encryptStream(it, tempFile, dek, chunkSize = 4096)
            }

            RandomAccessFile(tempFile, "r").use { raf ->
                val header = VaultStreamCrypto.readHeader(raf)
                val readBuf = ByteArray(3000)
                // Cross chunk 0 -> chunk 1 -> chunk 2 boundary
                val count = VaultStreamCrypto.readDecryptedRange(
                    raf = raf,
                    header = header,
                    dek = dek,
                    position = 3000L,
                    outBuffer = readBuf,
                    outOffset = 0,
                    requestedSize = 3000
                )
                assertEquals(3000, count)
                assertArrayEquals(plaintext.copyOfRange(3000, 6000), readBuf)
            }
        } finally {
            VaultStreamCrypto.secureDelete(tempFile)
        }
    }

    @Test
    fun rejectsTamperedCiphertextAndWrongKey() {
        val tempFile = File.createTempFile("sgv_tamper_", ".sgv")
        try {
            val dek = VaultStreamCrypto.generateFileKey()
            val wrongDek = VaultStreamCrypto.generateFileKey()
            val plaintext = "Super geheimer Inhalt im Sunglasses Vault!".toByteArray()

            VaultStreamCrypto.encryptBytes(plaintext, tempFile, dek)

            // Wrong key must fail GCM authentication
            assertThrows(GeneralSecurityException::class.java) {
                VaultStreamCrypto.decryptAllToBytes(tempFile, wrongDek)
            }

            // Flip 1 bit in ciphertext payload -> must fail GCM authentication
            RandomAccessFile(tempFile, "rw").use { raf ->
                raf.seek(VaultStreamCrypto.HEADER_BYTES.toLong() + 5)
                val b = raf.read()
                raf.seek(VaultStreamCrypto.HEADER_BYTES.toLong() + 5)
                raf.write(b xor 0x01)
            }

            assertThrows(GeneralSecurityException::class.java) {
                VaultStreamCrypto.decryptAllToBytes(tempFile, dek)
            }
        } finally {
            VaultStreamCrypto.secureDelete(tempFile)
            assertFalse(tempFile.exists())
        }
    }
}
