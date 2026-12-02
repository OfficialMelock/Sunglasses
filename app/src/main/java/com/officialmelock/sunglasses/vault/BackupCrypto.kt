// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import com.officialmelock.sunglasses.i18n.trNonCompose
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM password-based chunked AES-256-GCM streaming crypto for device-independent
 * Sunglasses offline backups (".sgbackup", format "SGBK1").
 *
 * Security properties:
 * - PBKDF2WithHmacSHA256 (120,000 iterations + 128-bit random salt) derives a 256-bit AES key.
 * - Independent of Android Keystore so backups restore cleanly onto a brand-new phone.
 * - Every 64 KB chunk is authenticated with a unique nonce and AAD ("SGBK1" || chunkIndex || isFinal)
 *   to prevent truncation, reordering, or tampering, while using constant ~64 KB RAM.
 */
object BackupCrypto {

    private val MAGIC = byteArrayOf('S'.code.toByte(), 'G'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte(), '1'.code.toByte())
    private const val SALT_BYTES = 16
    private const val BASE_NONCE_BYTES = 8
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = 16
    private const val CHUNK_SIZE = 65_536
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    const val MIN_BACKUP_PASSWORD_LENGTH = 6

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun deriveChunkNonce(baseNonce: ByteArray, chunkIndex: Int): ByteArray {
        val iv = ByteArray(12)
        System.arraycopy(baseNonce, 0, iv, 0, BASE_NONCE_BYTES)
        iv[8] = ((chunkIndex ushr 24) and 0xFF).toByte()
        iv[9] = ((chunkIndex ushr 16) and 0xFF).toByte()
        iv[10] = ((chunkIndex ushr 8) and 0xFF).toByte()
        iv[11] = (chunkIndex and 0xFF).toByte()
        return iv
    }

    private fun buildAad(chunkIndex: Int, isFinal: Boolean): ByteArray {
        val buf = ByteBuffer.allocate(MAGIC.size + 5)
        buf.put(MAGIC)
        buf.putInt(chunkIndex)
        buf.put(if (isFinal) 1.toByte() else 0.toByte())
        return buf.array()
    }

    /**
     * Streaming OutputStream encrypting written bytes directly into SGBK1 chunked AES-256-GCM format.
     */
    class BackupEncryptingOutputStream(
        delegate: OutputStream,
        password: CharArray
    ) : OutputStream() {

        private val out = DataOutputStream(delegate)
        private val baseNonce = ByteArray(BASE_NONCE_BYTES)
        private val keyBytes: ByteArray
        private val secretKey: SecretKeySpec
        private val buffer = ByteArray(CHUNK_SIZE)
        private var buffered = 0
        private var chunkIndex = 0
        private var closed = false

        init {
            val rng = SecureRandom()
            val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
            rng.nextBytes(baseNonce)
            keyBytes = deriveKey(password, salt, PBKDF2_ITERATIONS)
            secretKey = SecretKeySpec(keyBytes, "AES")

            // Write 33-byte SGBK1 header
            out.write(MAGIC)
            out.write(salt)
            out.writeInt(PBKDF2_ITERATIONS)
            out.write(baseNonce)
        }

        override fun write(b: Int) {
            if (closed) throw IOException("Stream closed")
            buffer[buffered++] = b.toByte()
            if (buffered == CHUNK_SIZE) {
                flushChunk(isFinal = false)
            }
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (closed) throw IOException("Stream closed")
            var offset = off
            var remaining = len
            while (remaining > 0) {
                val space = CHUNK_SIZE - buffered
                val toCopy = minOf(space, remaining)
                System.arraycopy(b, offset, buffer, buffered, toCopy)
                buffered += toCopy
                offset += toCopy
                remaining -= toCopy
                if (buffered == CHUNK_SIZE) {
                    flushChunk(isFinal = false)
                }
            }
        }

        private fun flushChunk(isFinal: Boolean) {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = deriveChunkNonce(baseNonce, chunkIndex)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildAad(chunkIndex, isFinal))
            val encrypted = cipher.doFinal(buffer, 0, buffered)

            out.writeInt(buffered)
            out.writeByte(if (isFinal) 1 else 0)
            out.write(encrypted)

            buffered = 0
            chunkIndex++
        }

        override fun close() {
            if (closed) return
            closed = true
            try {
                flushChunk(isFinal = true)
                out.flush()
            } finally {
                buffer.fill(0)
                keyBytes.fill(0)
                out.close()
            }
        }
    }

    /**
     * Streaming InputStream decrypting & authenticating an SGBK1 backup file chunk-by-chunk.
     */
    class BackupDecryptingInputStream(
        delegate: InputStream,
        password: CharArray
    ) : InputStream() {

        private val input = DataInputStream(delegate)
        private val baseNonce = ByteArray(BASE_NONCE_BYTES)
        private val keyBytes: ByteArray
        private val secretKey: SecretKeySpec
        private var currentPlain = ByteArray(0)
        private var currentOffset = 0
        private var chunkIndex = 0
        private var finished = false
        private var closed = false

        init {
            val magic = ByteArray(MAGIC.size)
            try {
                input.readFully(magic)
            } catch (e: EOFException) {
                throw SecurityException(
                    trNonCompose("Ungültige oder beschädigte Sunglasses-Backup-Datei.", "Invalid or corrupted Sunglasses backup file."),
                    e
                )
            }
            if (!magic.contentEquals(MAGIC)) {
                throw SecurityException(
                    trNonCompose("Keine gültige Sunglasses-Backup-Datei (.sgbackup).", "Not a valid Sunglasses backup file (.sgbackup).")
                )
            }
            val salt = ByteArray(SALT_BYTES)
            input.readFully(salt)
            val iterations = input.readInt()
            if (iterations !in 10_000..2_000_000) {
                throw SecurityException(
                    trNonCompose("Ungültige Backup-Header-Parameter.", "Invalid backup header parameters.")
                )
            }
            input.readFully(baseNonce)
            keyBytes = deriveKey(password, salt, iterations)
            secretKey = SecretKeySpec(keyBytes, "AES")
        }

        override fun read(): Int {
            val single = ByteArray(1)
            val n = read(single, 0, 1)
            return if (n <= 0) -1 else (single[0].toInt() and 0xFF)
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (closed || len <= 0) return if (len == 0) 0 else -1
            if (currentOffset >= currentPlain.size) {
                if (finished) return -1
                if (!readNextChunk()) return -1
            }
            val available = currentPlain.size - currentOffset
            val count = minOf(available, len)
            System.arraycopy(currentPlain, currentOffset, b, off, count)
            currentOffset += count
            return count
        }

        private fun readNextChunk(): Boolean {
            if (finished) return false
            val plainLen: Int
            val isFinalByte: Int
            try {
                plainLen = input.readInt()
                isFinalByte = input.readUnsignedByte()
            } catch (e: EOFException) {
                throw SecurityException(
                    trNonCompose("Backup-Datei ist unvollständig oder abgeschnitten.", "Backup file is incomplete or truncated."),
                    e
                )
            }

            if (plainLen < 0 || plainLen > CHUNK_SIZE * 2 || (isFinalByte != 0 && isFinalByte != 1)) {
                throw SecurityException(
                    trNonCompose("Beschädigter Backup-Chunk erkannt.", "Corrupted backup chunk detected.")
                )
            }
            val isFinal = isFinalByte == 1
            val encrypted = ByteArray(plainLen + GCM_TAG_BYTES)
            try {
                input.readFully(encrypted)
            } catch (e: EOFException) {
                throw SecurityException(
                    trNonCompose("Backup-Datei ist abgeschnitten.", "Backup file is truncated."),
                    e
                )
            }

            currentPlain.fill(0)
            currentPlain = try {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                val iv = deriveChunkNonce(baseNonce, chunkIndex)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                cipher.updateAAD(buildAad(chunkIndex, isFinal))
                cipher.doFinal(encrypted)
            } catch (e: AEADBadTagException) {
                throw SecurityException(
                    trNonCompose(
                        "Falsches Backup-Passwort oder manipulierte Backup-Datei!",
                        "Incorrect backup password or tampered backup file!"
                    ),
                    e
                )
            }

            currentOffset = 0
            chunkIndex++
            if (isFinal) {
                finished = true
            }
            return currentPlain.isNotEmpty() || (!finished && readNextChunk())
        }

        override fun close() {
            if (closed) return
            closed = true
            currentPlain.fill(0)
            keyBytes.fill(0)
            input.close()
        }
    }
}
