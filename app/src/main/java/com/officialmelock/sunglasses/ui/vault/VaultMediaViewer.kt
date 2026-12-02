// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.vault

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary
import com.officialmelock.sunglasses.vault.EncryptedVaultMediaDataSource
import com.officialmelock.sunglasses.vault.VaultItem
import com.officialmelock.sunglasses.vault.VaultMediaType
import com.officialmelock.sunglasses.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Zero-plaintext-on-disk viewer for Vault images (pinch-to-zoom in RAM) and videos
 * (streamed directly from AES-256-GCM chunks via [EncryptedVaultMediaDataSource]).
 */
@Composable
fun VaultMediaViewer(
    item: VaultItem,
    vaultRepository: VaultRepository,
    onClose: () -> Unit,
    onQuickSwitchTriggered: () -> Unit
) {
    val lang = LocalAppLang.current
    BackHandler { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when (item.mediaType) {
            VaultMediaType.IMAGE -> EncryptedImageViewer(
                item = item,
                vaultRepository = vaultRepository
            )
            VaultMediaType.VIDEO -> EncryptedVideoPlayer(
                item = item,
                vaultRepository = vaultRepository
            )
        }

        // Top overlay header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = tr("Schließen", "Close"),
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = ShieldEmerald,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = AppI18n.translate(item.securityScanSummary, lang),
                            color = ShieldEmerald,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(PanicCrimson)
                    .clickable { onQuickSwitchTriggered() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.FlashOn,
                    contentDescription = tr("Sofort-Wechsel", "Instant Quick-Switch"),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EncryptedImageViewer(
    item: VaultItem,
    vaultRepository: VaultRepository
) {
    var bitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(item.id) {
        val decoded = withContext(Dispatchers.IO) {
            vaultRepository.loadDecryptedBitmap(item.id, maxDimensionPx = 2048)
        }
        if (decoded != null) {
            bitmap = decoded
        } else {
            failed = true
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            bitmap?.recycle()
            bitmap = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = 1f
                        offset = Offset.Zero
                    }
                )
            }
            .pointerInput(item.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    offset = if (newScale > 1f) {
                        Offset(offset.x + pan.x, offset.y + pan.y)
                    } else {
                        Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            failed -> Text(
                text = tr("Bild konnte nicht entschlüsselt werden.", "Failed to decrypt image."),
                color = PanicCrimson,
                style = MaterialTheme.typography.bodyMedium
            )
            bitmap == null -> CircularProgressIndicator(color = CyberCyan)
            else -> Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        }
    }
}

@Composable
private fun EncryptedVideoPlayer(
    item: VaultItem,
    vaultRepository: VaultRepository
) {
    var mediaPlayer by remember(item.id) { mutableStateOf<MediaPlayer?>(null) }
    var dataSource by remember(item.id) { mutableStateOf<EncryptedVaultMediaDataSource?>(null) }
    var isPrepared by remember(item.id) { mutableStateOf(false) }
    var isPlaying by remember(item.id) { mutableStateOf(false) }
    var isMuted by remember(item.id) { mutableStateOf(false) }
    var currentPositionMs by remember(item.id) { mutableIntStateOf(0) }
    var durationMs by remember(item.id) { mutableIntStateOf(item.durationMs.toInt().coerceAtLeast(1)) }
    var videoAspectRatio by remember(item.id) { mutableFloatStateOf(16f / 9f) }
    var errorText by remember(item.id) { mutableStateOf<String?>(null) }

    // Poll playback position while playing
    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            try {
                mediaPlayer?.let { mp ->
                    if (mp.isPlaying) {
                        currentPositionMs = mp.currentPosition
                    }
                }
            } catch (_: Exception) {
                break
            }
            delay(300L)
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            try {
                mediaPlayer?.stop()
            } catch (_: Exception) {}
            try {
                mediaPlayer?.release()
            } catch (_: Exception) {}
            mediaPlayer = null
            dataSource?.close()
            dataSource = null
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (errorText != null) {
            Text(
                text = errorText.orEmpty(),
                color = PanicCrimson,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp)
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                val ds = vaultRepository.openVideoDataSource(item.id)
                                if (ds == null) {
                                    errorText = trNonCompose(
                                        "Verschlüsseltes Video konnte nicht geöffnet werden.",
                                        "Could not open encrypted video."
                                    )
                                    return
                                }
                                dataSource = ds
                                val surface = Surface(surfaceTexture)
                                val mp = MediaPlayer()
                                mediaPlayer = mp
                                try {
                                    mp.setSurface(surface)
                                    mp.setDataSource(ds)
                                    mp.setOnVideoSizeChangedListener { _, w, h ->
                                        if (w > 0 && h > 0) {
                                            videoAspectRatio = (w.toFloat() / h.toFloat()).coerceIn(0.4f, 3.0f)
                                        }
                                    }
                                    mp.setOnPreparedListener { preparedPlayer ->
                                        isPrepared = true
                                        durationMs = preparedPlayer.duration.coerceAtLeast(1)
                                        preparedPlayer.start()
                                        isPlaying = true
                                    }
                                    mp.setOnCompletionListener {
                                        isPlaying = false
                                        currentPositionMs = durationMs
                                    }
                                    mp.setOnErrorListener { _, _, _ ->
                                        errorText = trNonCompose(
                                            "Videoformat wird vom Android-Player nicht unterstützt.",
                                            "Video format is not supported by the Android player."
                                        )
                                        true
                                    }
                                    mp.prepareAsync()
                                } catch (e: Exception) {
                                    errorText = trNonCompose(
                                        "Wiedergabefehler: ${e.message}",
                                        "Playback error: ${e.message}"
                                    )
                                }
                            }

                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit

                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                try {
                                    mediaPlayer?.release()
                                } catch (_: Exception) {}
                                mediaPlayer = null
                                dataSource?.close()
                                dataSource = null
                                return true
                            }

                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(videoAspectRatio)
            )

            if (!isPrepared && errorText == null) {
                CircularProgressIndicator(color = CyberCyan)
            }
        }

        // Bottom video playback controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Slider(
                value = currentPositionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { newPos ->
                    currentPositionMs = newPos.toInt()
                    try {
                        mediaPlayer?.seekTo(newPos.toInt())
                    } catch (_: Exception) {}
                },
                valueRange = 0f..durationMs.toFloat(),
                enabled = isPrepared,
                colors = SliderDefaults.colors(
                    thumbColor = CyberCyan,
                    activeTrackColor = CyberCyan,
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDurationMs(currentPositionMs.toLong()),
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelMedium
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = {
                            val mp = mediaPlayer ?: return@IconButton
                            if (!isPrepared) return@IconButton
                            if (isPlaying) {
                                mp.pause()
                                isPlaying = false
                            } else {
                                if (currentPositionMs >= durationMs - 200) {
                                    mp.seekTo(0)
                                }
                                mp.start()
                                isPlaying = true
                            }
                        },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(CyberCyan)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) tr("Pause", "Pause") else tr("Abspielen", "Play"),
                            tint = Color(0xFF041418),
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val mp = mediaPlayer ?: return@IconButton
                            isMuted = !isMuted
                            val vol = if (isMuted) 0f else 1f
                            mp.setVolume(vol, vol)
                        }
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = tr("Ton an/aus", "Toggle mute"),
                            tint = Color.White
                        )
                    }
                }

                Text(
                    text = formatDurationMs(durationMs.toLong()),
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Spacer(modifier = Modifier.size(4.dp))
        }
    }
}

internal fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.ROOT, "%02d:%02d", mins, secs)
}
