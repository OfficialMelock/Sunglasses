// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.browser

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ObsidianBackground
import com.officialmelock.sunglasses.ui.theme.ObsidianBorder
import com.officialmelock.sunglasses.ui.theme.ObsidianCard
import com.officialmelock.sunglasses.ui.theme.ObsidianSurface
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextMuted
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary
import com.officialmelock.sunglasses.ui.vault.formatFileSize
import com.officialmelock.sunglasses.vault.DetectedWebImage
import com.officialmelock.sunglasses.vault.DetectedWebVideo
import com.officialmelock.sunglasses.vault.VaultDownloadProgress
import com.officialmelock.sunglasses.vault.VaultMediaDownloader
import com.officialmelock.sunglasses.vault.VaultMediaPreviewLoader
import com.officialmelock.sunglasses.vault.VaultRepository
import com.officialmelock.sunglasses.vault.VaultVideoDetector
import com.officialmelock.sunglasses.vault.WebVideoPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultVideoCaptureSheet(
    detectedVideos: List<DetectedWebVideo>,
    detectedImages: List<DetectedWebImage>,
    pageTitle: String,
    currentPageUrl: String,
    pageFallbackFrameDataUrl: String?,
    pageFallbackPosterUrl: String?,
    vaultRepository: VaultRepository,
    isDecoyMode: Boolean,
    onRescanPage: () -> Unit,
    onOpenVault: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val lang = LocalAppLang.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val downloader = remember(vaultRepository) { VaultMediaDownloader(vaultRepository) }

    var selectedTab by remember(detectedVideos.isEmpty(), detectedImages.isNotEmpty()) {
        mutableIntStateOf(if (detectedVideos.isEmpty() && detectedImages.isNotEmpty()) 1 else 0)
    }

    var customTitle by remember(pageTitle) {
        mutableStateOf(pageTitle.ifBlank { trNonCompose("Sunglasses_Medium", "Sunglasses_Media") })
    }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<VaultDownloadProgress?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var savedSuccessName by remember { mutableStateOf<String?>(null) }
    var savedScanSummary by remember { mutableStateOf<String?>(null) }
    var zoomedImage by remember { mutableStateOf<Pair<DetectedWebImage, Int>?>(null) }

    fun startVideoDownload(video: DetectedWebVideo) {
        if (isDecoyMode) {
            errorMessage = trNonCompose(
                "Vault-Speicher steht in dieser Sitzung nicht zur Verfügung.",
                "Vault storage is not available in this session."
            )
            return
        }
        errorMessage = null
        savedSuccessName = null
        isDownloading = true
        val baseTitle = video.titleHint?.ifBlank { customTitle } ?: customTitle
        val finalName = VaultVideoDetector.buildSafeFileName(baseTitle, video.kind)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                downloader.downloadVideoToVault(
                    video = video,
                    displayName = finalName,
                    refererUrl = currentPageUrl,
                    onProgress = { p ->
                        scope.launch { downloadProgress = p }
                    }
                )
            }
            isDownloading = false
            downloadProgress = null
            result.onSuccess { item ->
                savedSuccessName = item.displayName
                savedScanSummary = item.securityScanSummary
            }.onFailure { err ->
                errorMessage = err.message ?: trNonCompose(
                    "Speichern fehlgeschlagen.",
                    "Save failed."
                )
            }
        }
    }

    fun startImageDownload(image: DetectedWebImage, indexHint: Int) {
        if (isDecoyMode) {
            errorMessage = trNonCompose(
                "Vault-Speicher steht in dieser Sitzung nicht zur Verfügung.",
                "Vault storage is not available in this session."
            )
            return
        }
        errorMessage = null
        savedSuccessName = null
        isDownloading = true
        val baseTitle = image.altText.ifBlank { customTitle }
        val finalName = VaultVideoDetector.buildSafeImageFileName(
            pageTitle = baseTitle,
            indexHint = indexHint
        )
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                downloader.downloadImageToVault(
                    image = image,
                    displayName = finalName,
                    refererUrl = currentPageUrl,
                    onProgress = { p ->
                        scope.launch { downloadProgress = p }
                    }
                )
            }
            isDownloading = false
            downloadProgress = null
            result.onSuccess { item ->
                savedSuccessName = item.displayName
                savedScanSummary = trNonCompose(
                    "EXIF/GPS entfernt · AES-256-GCM verschlüsselt",
                    "EXIF/GPS stripped · AES-256-GCM encrypted"
                )
            }.onFailure { err ->
                errorMessage = err.message ?: trNonCompose(
                    "Bild-Download fehlgeschlagen.",
                    "Image download failed."
                )
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.EnhancedEncryption,
                    contentDescription = null,
                    tint = CyberCyan,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Medien-Vorschau · In Vault speichern", "Media Preview · Save to Vault"),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr(
                            "Live-Vorschau im RAM · Videos: Malware-Scan · Bilder: EXIF-frei",
                            "Live RAM preview · Videos: Malware scan · Images: EXIF-free"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = ShieldEmerald
                    )
                }
                IconButton(
                    onClick = onRescanPage,
                    enabled = !isDownloading,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = tr("Seite erneut scannen", "Rescan page"),
                        tint = CyberCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Two-tab selector: Videos | Bilder / Images
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianCard)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CaptureTabChip(
                    label = "Videos (${detectedVideos.size})",
                    selected = selectedTab == 0,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTab = 0 }
                )
                CaptureTabChip(
                    label = tr("Bilder (${detectedImages.size})", "Images (${detectedImages.size})"),
                    selected = selectedTab == 1,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTab = 1 }
                )
            }

            if (savedSuccessName != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ShieldEmerald.copy(alpha = 0.14f))
                        .border(1.dp, ShieldEmerald.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ShieldEmerald)
                        Column {
                            Text(
                                text = tr("Gespeichert: $savedSuccessName", "Saved: $savedSuccessName"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            savedScanSummary?.let { summary ->
                                Text(
                                    text = AppI18n.translate(summary, lang),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ShieldEmerald
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenVault()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ShieldEmerald,
                            contentColor = Color(0xFF041B12)
                        )
                    ) {
                        Text(tr("Jetzt im Vault ansehen", "View in Vault Now"), fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (isDownloading) {
                val prog = downloadProgress
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianCard)
                        .border(1.dp, CyberCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = prog?.statusText ?: tr("Starte verschlüsselten Download...", "Starting encrypted download..."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyberCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (prog?.totalBytes != null && prog.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { (prog.downloadedBytes.toFloat() / prog.totalBytes.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = CyberCyan,
                            trackColor = ObsidianSurface
                        )
                        Text(
                            text = "${formatFileSize(prog.downloadedBytes)} / ${formatFileSize(prog.totalBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = CyberCyan,
                            trackColor = ObsidianSurface
                        )
                        if ((prog?.downloadedBytes ?: 0L) > 0L) {
                            Text(
                                text = tr(
                                    "${formatFileSize(prog!!.downloadedBytes)} verschlüsselt...",
                                    "${formatFileSize(prog!!.downloadedBytes)} encrypted..."
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PanicCrimson,
                    fontWeight = FontWeight.Medium
                )
            }

            if ((selectedTab == 0 && detectedVideos.isNotEmpty()) ||
                (selectedTab == 1 && detectedImages.isNotEmpty())
            ) {
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    enabled = !isDownloading,
                    singleLine = true,
                    label = { Text(tr("Dateiname-Vorlage im Vault", "Vault Filename Template")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (selectedTab == 0) {
                // ===============================================================
                // VIDEOS TAB: Rich 16:9 Live Frame / Poster Preview Cards
                // ===============================================================
                if (detectedVideos.isEmpty()) {
                    EmptyMediaScanCard(
                        title = tr(
                            "Noch kein direktes Video auf dieser Seite erkannt",
                            "No direct video detected on this page yet"
                        ),
                        description = tr(
                            "Tippe im Browser kurz auf 'Play', damit das Video geladen wird, und scanne danach erneut. Unterstützt werden MP4, WebM, MOV & unverschlüsselte HLS-Streams (.m3u8).",
                            "Tap 'Play' briefly in the browser so the stream loads, then rescan. Supports MP4, WebM, MOV & unencrypted HLS streams (.m3u8)."
                        ),
                        buttonLabel = tr(
                            "Seite erneut nach Videos & Bildern scannen",
                            "Rescan Page for Videos & Images"
                        ),
                        onRescan = onRescanPage
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        detectedVideos.take(10).forEachIndexed { idx, video ->
                            VideoPreviewCard(
                                index = idx + 1,
                                video = video,
                                refererUrl = currentPageUrl,
                                pageFallbackFrameDataUrl = pageFallbackFrameDataUrl,
                                pageFallbackPosterUrl = pageFallbackPosterUrl,
                                isDownloading = isDownloading,
                                onSaveClick = { startVideoDownload(video) }
                            )
                        }
                    }
                }
            } else {
                // ===============================================================
                // IMAGES TAB: 2-Column Visual Image Thumbnail Grid + Tap to Zoom
                // ===============================================================
                if (detectedImages.isEmpty()) {
                    EmptyMediaScanCard(
                        title = tr(
                            "Keine größeren Bilder auf dieser Seite gefunden",
                            "No larger images found on this page"
                        ),
                        description = tr(
                            "Kleine Icons und Tracking-Pixel werden automatisch ausgeblendet. Scrolle auf der Seite bis das Bild geladen ist und scanne dann erneut.",
                            "Small icons and tracking pixels are hidden automatically. Scroll the page until the image loads, then rescan."
                        ),
                        buttonLabel = tr(
                            "Seite erneut nach Bildern scannen",
                            "Rescan Page for Images"
                        ),
                        onRescan = onRescanPage
                    )
                } else {
                    Text(
                        text = tr(
                            "Tippe auf ein Vorschaubild zum Vergrößern oder direkt auf 'In Vault'",
                            "Tap a thumbnail to zoom in or tap 'To Vault' directly"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    val indexedImages = remember(detectedImages) {
                        detectedImages.take(24).mapIndexed { index, img -> img to (index + 1) }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 430.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        indexedImages.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { (image, number) ->
                                    ImagePreviewTile(
                                        image = image,
                                        refererUrl = currentPageUrl,
                                        isDownloading = isDownloading,
                                        modifier = Modifier.weight(1f),
                                        onZoomClick = { zoomedImage = image to number },
                                        onSaveClick = { startImageDownload(image, number) }
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-size RAM Image Zoom Preview Dialog so user can inspect details before saving
    zoomedImage?.let { (image, number) ->
        ImageZoomPreviewDialog(
            image = image,
            refererUrl = currentPageUrl,
            isDownloading = isDownloading,
            onDismiss = { zoomedImage = null },
            onSave = {
                zoomedImage = null
                startImageDownload(image, number)
            }
        )
    }
}

@Composable
private fun VideoPreviewCard(
    index: Int,
    video: DetectedWebVideo,
    refererUrl: String,
    pageFallbackFrameDataUrl: String?,
    pageFallbackPosterUrl: String?,
    isDownloading: Boolean,
    onSaveClick: () -> Unit
) {
    var preview by remember(video.url, video.inlineFrameDataUrl, video.posterUrl, pageFallbackFrameDataUrl) {
        mutableStateOf<WebVideoPreview?>(null)
    }
    var isLoadingPreview by remember(video.url) { mutableStateOf(true) }

    LaunchedEffect(video.url, video.inlineFrameDataUrl, video.posterUrl, pageFallbackFrameDataUrl, pageFallbackPosterUrl) {
        isLoadingPreview = true
        val loaded = withContext(Dispatchers.IO) {
            VaultMediaPreviewLoader.fetchVideoPreview(
                video = video,
                refererUrl = refererUrl,
                pageFallbackFrameDataUrl = pageFallbackFrameDataUrl,
                pageFallbackPosterUrl = pageFallbackPosterUrl
            )
        }
        preview = loaded
        isLoadingPreview = false
    }

    DisposableEffect(video.url) {
        onDispose {
            preview = null
        }
    }

    val effectiveDuration = preview?.durationMs?.takeIf { it > 0L } ?: video.durationMs
    val effectiveW = preview?.width?.takeIf { it > 0 } ?: video.width
    val effectiveH = preview?.height?.takeIf { it > 0 } ?: video.height
    val resLabel = when {
        effectiveH >= 2160 -> "4K"
        effectiveH >= 1080 -> "1080p"
        effectiveH >= 720 -> "720p"
        effectiveW > 0 && effectiveH > 0 -> "${effectiveW}×${effectiveH}"
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
    ) {
        // 16:9 Live Video Preview Frame / Poster
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .background(Color(0xFF0A101C)),
            contentAlignment = Alignment.Center
        ) {
            val bmp = preview?.bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = tr("Video-Vorschau #$index", "Video preview #$index"),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.22f))
                )
                Icon(
                    imageVector = Icons.Default.PlayCircleFilled,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(44.dp)
                )
            } else if (isLoadingPreview) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        color = CyberCyan,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = tr("Lade Video-Vorschau...", "Loading video preview..."),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = CyberCyan.copy(alpha = 0.7f),
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = tr(
                            "Vorschau vom Server geschützt (${video.kind.label})",
                            "Preview protected by server (${video.kind.label})"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                }
            }

            // Format + Index badge (top-left)
            Text(
                text = "#$index · ${video.kind.label}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            )

            // Resolution badge (top-right)
            if (resLabel != null) {
                Text(
                    text = resLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }

            // Duration badge (bottom-right)
            if (effectiveDuration > 0L) {
                Text(
                    text = formatPreviewDuration(effectiveDuration),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.titleHint?.ifBlank { null } ?: video.host,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = video.url,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onSaveClick,
                enabled = !isDownloading,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = Color(0xFF041418)
                )
            ) {
                Text(tr("In Vault", "To Vault"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ImagePreviewTile(
    image: DetectedWebImage,
    refererUrl: String,
    isDownloading: Boolean,
    modifier: Modifier = Modifier,
    onZoomClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    var thumb by remember(image.url) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(image.url) { mutableStateOf(true) }

    LaunchedEffect(image.url) {
        loading = true
        val bmp = withContext(Dispatchers.IO) {
            VaultMediaPreviewLoader.fetchImageThumbnail(
                imageUrl = image.url,
                refererUrl = refererUrl,
                maxDimensionPx = 380
            )
        }
        thumb = bmp
        loading = false
    }

    DisposableEffect(image.url) {
        onDispose {
            thumb = null
        }
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.15f)
                .background(Color(0xFF0A101C))
                .clickable { onZoomClick() },
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = image.altText.ifBlank { image.host },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (loading) {
                CircularProgressIndicator(
                    color = ShieldEmerald,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Image,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(32.dp)
                )
            }

            if (image.width > 0 && image.height > 0) {
                Text(
                    text = "${image.width}×${image.height}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ZoomIn,
                    contentDescription = tr("Vergrößern", "Zoom in"),
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = image.altText.ifBlank { image.host },
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Button(
                onClick = onSaveClick,
                enabled = !isDownloading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                shape = RoundedCornerShape(9.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShieldEmerald,
                    contentColor = Color(0xFF041B12)
                )
            ) {
                Text(tr("In Vault", "To Vault"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ImageZoomPreviewDialog(
    image: DetectedWebImage,
    refererUrl: String,
    isDownloading: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    var fullBitmap by remember(image.url) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(image.url) { mutableStateOf(true) }

    LaunchedEffect(image.url) {
        loading = true
        val bmp = withContext(Dispatchers.IO) {
            VaultMediaPreviewLoader.fetchImageThumbnail(
                imageUrl = image.url,
                refererUrl = refererUrl,
                maxDimensionPx = 1080
            )
        }
        fullBitmap = bmp
        loading = false
    }

    DisposableEffect(image.url) {
        onDispose {
            fullBitmap = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(18.dp))
                .background(ObsidianBackground)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = image.altText.ifBlank { tr("Bild-Vorschau", "Image Preview") },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (image.width > 0 && image.height > 0) {
                            "${image.width}×${image.height} px · ${image.host}"
                        } else {
                            image.host
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberCyan
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = tr("Schließen", "Close"), tint = TextSecondary)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 380.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val bmp = fullBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = tr("Große Bild-Vorschau", "Large image preview"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (loading) {
                    CircularProgressIndicator(color = ShieldEmerald)
                } else {
                    Text(tr("Vorschau konnte nicht geladen werden.", "Preview could not be loaded."), color = TextMuted)
                }
            }

            Button(
                onClick = onSave,
                enabled = !isDownloading,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShieldEmerald,
                    contentColor = Color(0xFF041B12)
                )
            ) {
                Icon(Icons.Default.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("EXIF-frei in den Vault speichern", "Save EXIF-Free to Vault"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CaptureTabChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) CyberCyan.copy(alpha = 0.2f) else Color.Transparent)
            .border(
                1.dp,
                if (selected) CyberCyan.copy(alpha = 0.65f) else Color.Transparent,
                RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) CyberCyan else TextSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun EmptyMediaScanCard(
    title: String,
    description: String,
    buttonLabel: String,
    onRescan: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = description,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )
        OutlinedButton(
            onClick = onRescan,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text(buttonLabel)
        }
    }
}

private fun formatPreviewDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}
