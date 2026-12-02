// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vault

import android.media.MediaDataSource
import java.io.File
import java.io.RandomAccessFile

/**
 * Zero-plaintext-on-disk [MediaDataSource] for playing back and extracting thumbnails from
 * encrypted SGV1 vault videos directly out of AES-256-GCM chunks in RAM.
 */
class EncryptedVaultMediaDataSource(
    file: File,
    dek: ByteArray
) : MediaDataSource() {

    private val dekCopy = dek.copyOf()
    private val raf = RandomAccessFile(file, "r")
    private val header = VaultStreamCrypto.readHeader(raf)

    // Small 2-chunk in-memory cache so sequential media playback reads never decrypt the same chunk twice
    private var cachedIndexA = -1
    private var cachedChunkA: ByteArray? = null
    private var cachedIndexB = -1
    private var cachedChunkB: ByteArray? = null
    private var closed = false

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || position < 0L || position >= header.plaintextLength) return -1
        if (size <= 0) return 0

        val toRead = minOf(size.toLong(), header.plaintextLength - position).toInt()
        var remaining = toRead
        var currentPos = position
        var destPos = offset

        while (remaining > 0) {
            val chunkIndex = (currentPos / header.chunkSize).toInt()
            val offsetInChunk = (currentPos % header.chunkSize).toInt()
            val plainChunk = getOrDecryptChunk(chunkIndex)
            val copyCount = minOf(remaining, plainChunk.size - offsetInChunk)
            System.arraycopy(plainChunk, offsetInChunk, buffer, destPos, copyCount)
            currentPos += copyCount
            destPos += copyCount
            remaining -= copyCount
        }
        return toRead
    }

    @Synchronized
    override fun getSize(): Long = header.plaintextLength

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        cachedChunkA?.fill(0)
        cachedChunkB?.fill(0)
        cachedChunkA = null
        cachedChunkB = null
        dekCopy.fill(0)
        try {
            raf.close()
        } catch (_: Exception) {
            // Ignore
        }
    }

    private fun getOrDecryptChunk(chunkIndex: Int): ByteArray {
        if (chunkIndex == cachedIndexA && cachedChunkA != null) {
            return cachedChunkA!!
        }
        if (chunkIndex == cachedIndexB && cachedChunkB != null) {
            return cachedChunkB!!
        }
        val decrypted = VaultStreamCrypto.decryptChunkAt(raf, header, dekCopy, chunkIndex)
        // Rotate 2-slot cache and wipe evicted plaintext bytes
        cachedChunkB?.fill(0)
        cachedIndexB = cachedIndexA
        cachedChunkB = cachedChunkA
        cachedIndexA = chunkIndex
        cachedChunkA = decrypted
        return decrypted
    }
}
