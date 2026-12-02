// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM chunked authenticated file encryption engine ("SGV1" — Sunglasses Vault v1).
 *
 * Security design:
 * - Each vault file receives a unique, randomly generated 256-bit AES Data Encryption Key (DEK).
 * - The DEK itself is wrapped using Android Keystore hardware-backed AES-256-GCM (never stored plaintext).
 * - File payload is encrypted in 64 KB chunks using AES-256-GCM (128-bit auth tag per chunk).
 * - Nonce = 8-byte random per-file baseNonce || 4-byte big-endian chunkIndex (strictly unique per chunk).
 * - AAD = "SGV1" || chunkIndex || isFinalChunkFlag (prevents reordering, splicing, or truncation).
 * - Fixed chunk ciphertext layout enables O(1) random-access seeking for zero-plaintext video streaming!
 */
object VaultStreamCrypto {

    private val MAGIC = byteArrayOf('S'.code.toByte(), 'G'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte())
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = 16
    private const val BASE_NONCE_BYTES = 8
    const val HEADER_BYTES = 24 // 4 magic + 4 chunkSize + 8 plaintextLength + 8 baseNonce
    const val DEFAULT_CHUNK_SIZE = 65_536 // 64 KB

    data class VaultHeader(
        val chunkSize: Int,
        val plaintextLength: Long,
        val baseNonce: ByteArray
    ) {
        val encryptedChunkStride: Long
            get() = chunkSize.toLong() + GCM_TAG_BYTES

        val totalChunks: Int
            get() = if (plaintextLength <= 0L) 0 else (((plaintextLength - 1L) / chunkSize) + 1L).toInt()
    }

    fun generateFileKey(): ByteArray {
        val key = ByteArray(32) // 256-bit AES key
        SecureRandom().nextBytes(key)
        return key
    }

    /**
     * Streams plaintext from [input] into [outputFile] using chunked AES-256-GCM encryption.
     * Never holds more than one 64 KB chunk in memory, safe for multi-hundred-MB videos.
     * Returns the exact plaintext byte count written.
     */
    fun encryptStream(
        input: InputStream,
        outputFile: File,
        dek: ByteArray,
        chunkSize: Int = DEFAULT_CHUNK_SIZE,
        onProgressBytes: ((Long) -> Unit)? = null
    ): Long {
        require(dek.size == 32) { "DEK must be 256 bits (32 bytes)" }
        require(chunkSize >= 1024) { "Chunk size must be at least 1024 bytes" }

        val baseNonce = ByteArray(BASE_NONCE_BYTES)
        SecureRandom().nextBytes(baseNonce)
        val secretKey = SecretKeySpec(dek, "AES")

        outputFile.parentFile?.mkdirs()
        var totalPlaintextBytes = 0L

        RandomAccessFile(outputFile, "rw").use { raf ->
            raf.setLength(0L)
            // Write placeholder header (plaintextLength patched after streaming finishes)
            raf.write(encodeHeader(chunkSize, 0L, baseNonce))

            val currentBuf = ByteArray(chunkSize)
            val nextBuf = ByteArray(chunkSize)

            var currentLen = readFully(input, currentBuf)
            var chunkIndex = 0

            while (currentLen > 0) {
                val nextLen = readFully(input, nextBuf)
                val isFinal = nextLen <= 0

                val ciphertext = encryptChunk(
                    plaintext = currentBuf,
                    length = currentLen,
                    secretKey = secretKey,
                    baseNonce = baseNonce,
                    chunkIndex = chunkIndex,
                    isFinal = isFinal
                )
                raf.write(ciphertext)
                totalPlaintextBytes += currentLen
                onProgressBytes?.invoke(totalPlaintextBytes)

                if (isFinal) break
                System.arraycopy(nextBuf, 0, currentBuf, 0, nextLen)
                currentLen = nextLen
                chunkIndex++
            }

            // Patch exact plaintext length into header
            raf.seek(0L)
            raf.write(encodeHeader(chunkSize, totalPlaintextBytes, baseNonce))
            raf.fd.sync()
        }

        return totalPlaintextBytes
    }

    fun encryptBytes(plaintext: ByteArray, outputFile: File, dek: ByteArray): Long {
        return plaintext.inputStream().use { encryptStream(it, outputFile, dek) }
    }

    fun readHeader(file: File): VaultHeader {
        RandomAccessFile(file, "r").use { raf ->
            return readHeader(raf)
        }
    }

    fun readHeader(raf: RandomAccessFile): VaultHeader {
        val headerBytes = ByteArray(HEADER_BYTES)
        raf.seek(0L)
        val read = raf.read(headerBytes)
        if (read != HEADER_BYTES) {
            throw IllegalArgumentException("Invalid vault file: truncated header")
        }
        for (i in 0..3) {
            if (headerBytes[i] != MAGIC[i]) {
                throw IllegalArgumentException("Invalid vault file: bad magic bytes")
            }
        }
        val buf = ByteBuffer.wrap(headerBytes, 4, HEADER_BYTES - 4)
        val chunkSize = buf.int
        val plaintextLength = buf.long
        val baseNonce = ByteArray(BASE_NONCE_BYTES)
        buf.get(baseNonce)
        require(chunkSize >= 1024 && plaintextLength >= 0L) { "Corrupted vault header" }
        return VaultHeader(chunkSize, plaintextLength, baseNonce)
    }

    /**
     * Decrypts and authenticates a single chunk by index in O(1) seek time.
     */
    fun decryptChunkAt(
        raf: RandomAccessFile,
        header: VaultHeader,
        dek: ByteArray,
        chunkIndex: Int
    ): ByteArray {
        require(chunkIndex in 0 until header.totalChunks) { "Chunk index out of range" }
        val isFinal = chunkIndex == header.totalChunks - 1
        val expectedPlainLen = if (isFinal) {
            val rem = (header.plaintextLength % header.chunkSize).toInt()
            if (rem == 0) header.chunkSize else rem
        } else {
            header.chunkSize
        }
        val encryptedLen = expectedPlainLen + GCM_TAG_BYTES
        val fileOffset = HEADER_BYTES.toLong() + chunkIndex.toLong() * header.encryptedChunkStride

        val encryptedBytes = ByteArray(encryptedLen)
        raf.seek(fileOffset)
        raf.readFully(encryptedBytes)

        val secretKey = SecretKeySpec(dek, "AES")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = deriveChunkNonce(header.baseNonce, chunkIndex)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(buildChunkAad(chunkIndex, isFinal))
        return cipher.doFinal(encryptedBytes)
    }

    /**
     * Decrypts an entire encrypted file into memory (ideal for images & thumbnails).
     */
    fun decryptAllToBytes(file: File, dek: ByteArray): ByteArray {
        RandomAccessFile(file, "r").use { raf ->
            val header = readHeader(raf)
            if (header.plaintextLength == 0L) return ByteArray(0)
            require(header.plaintextLength <= Int.MAX_VALUE) { "File too large for in-memory buffer" }
            val result = ByteArray(header.plaintextLength.toInt())
            var destOffset = 0
            for (chunkIndex in 0 until header.totalChunks) {
                val plain = decryptChunkAt(raf, header, dek, chunkIndex)
                System.arraycopy(plain, 0, result, destOffset, plain.size)
                destOffset += plain.size
            }
            return result
        }
    }

    /**
     * Decrypts an encrypted vault file chunk-by-chunk (64 KB at a time) directly into [output],
     * ideal for streaming large videos into encrypted .sgbackup exports with zero OOM risk.
     */
    fun decryptToStream(file: File, dek: ByteArray, output: OutputStream) {
        RandomAccessFile(file, "r").use { raf ->
            val header = readHeader(raf)
            for (chunkIndex in 0 until header.totalChunks) {
                val plain = decryptChunkAt(raf, header, dek, chunkIndex)
                try {
                    output.write(plain)
                } finally {
                    plain.fill(0)
                }
            }
        }
    }

    /**
     * Reads an arbitrary byte range [position, position + size) from an encrypted vault file
     * without ever writing plaintext to disk.
     */
    fun readDecryptedRange(
        raf: RandomAccessFile,
        header: VaultHeader,
        dek: ByteArray,
        position: Long,
        outBuffer: ByteArray,
        outOffset: Int,
        requestedSize: Int
    ): Int {
        if (position >= header.plaintextLength || requestedSize <= 0) return -1
        val toRead = minOf(requestedSize.toLong(), header.plaintextLength - position).toInt()
        var remaining = toRead
        var currentPos = position
        var destPos = outOffset

        while (remaining > 0) {
            val chunkIndex = (currentPos / header.chunkSize).toInt()
            val offsetInChunk = (currentPos % header.chunkSize).toInt()
            val plainChunk = decryptChunkAt(raf, header, dek, chunkIndex)
            val copyCount = minOf(remaining, plainChunk.size - offsetInChunk)
            System.arraycopy(plainChunk, offsetInChunk, outBuffer, destPos, copyCount)
            currentPos += copyCount
            destPos += copyCount
            remaining -= copyCount
        }
        return toRead
    }

    /**
     * Best-effort header & initial block wipe before deleting a vault file (paired with DEK destruction).
     */
    fun secureDelete(file: File) {
        if (!file.exists()) return
        try {
            RandomAccessFile(file, "rw").use { raf ->
                val wipeLen = minOf(raf.length(), 65_536L).toInt()
                if (wipeLen > 0) {
                    raf.seek(0L)
                    raf.write(ByteArray(wipeLen))
                    raf.fd.sync()
                }
            }
        } catch (_: Exception) {
            // Fall through to delete
        }
        file.delete()
    }

    private fun encryptChunk(
        plaintext: ByteArray,
        length: Int,
        secretKey: SecretKeySpec,
        baseNonce: ByteArray,
        chunkIndex: Int,
        isFinal: Boolean
    ): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = deriveChunkNonce(baseNonce, chunkIndex)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(buildChunkAad(chunkIndex, isFinal))
        return cipher.doFinal(plaintext, 0, length)
    }

    private fun encodeHeader(chunkSize: Int, plaintextLength: Long, baseNonce: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(HEADER_BYTES)
        buf.put(MAGIC)
        buf.putInt(chunkSize)
        buf.putLong(plaintextLength)
        buf.put(baseNonce)
        return buf.array()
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

    private fun buildChunkAad(chunkIndex: Int, isFinal: Boolean): ByteArray {
        val buf = ByteBuffer.allocate(9)
        buf.put(MAGIC)
        buf.putInt(chunkIndex)
        buf.put(if (isFinal) 1.toByte() else 0.toByte())
        return buf.array()
    }

    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val n = input.read(buffer, total, buffer.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }
}
