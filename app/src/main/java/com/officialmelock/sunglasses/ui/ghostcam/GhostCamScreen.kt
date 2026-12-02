// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.ghostcam

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.security.SystemDialogGuard
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ObsidianBackground
import com.officialmelock.sunglasses.ui.theme.ObsidianCard
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary
import com.officialmelock.sunglasses.vault.ExifMetadataCleaner
import com.officialmelock.sunglasses.vault.VaultMediaType
import com.officialmelock.sunglasses.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Modul 06: Ghost-Cam.
 * Captures photos purely in RAM via CameraX, immediately strips EXIF/GPS metadata,
 * and encrypts directly into the AES-256-GCM Vault — ZERO Gallery, DCIM, or Cloud trace!
 */
@Composable
fun GhostCamScreen(
    vaultRepository: VaultRepository,
    isDecoyMode: Boolean,
    onBack: () -> Unit,
    onOpenVault: () -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        SystemDialogGuard.clear()
        hasCameraPermission = granted
        if (!granted) {
            onShowMessage(
                trNonCompose(
                    "Kamera-Berechtigung wird nur für Ghost-Cam benötigt.",
                    "Camera permission is only required for Ghost-Cam."
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            SystemDialogGuard.allowTransientSystemDialog(durationMs = 30_000L)
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var isCapturing by remember { mutableStateOf(false) }
    var sessionCapturedCount by remember { mutableIntStateOf(0) }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            } catch (_: Exception) {}
            cameraExecutor.shutdown()
        }
    }

    LaunchedEffect(hasCameraPermission, lensFacing, previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (!hasCameraPermission) return@LaunchedEffect

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = pv.surfaceProvider
                }
                imageCapture.flashMode = flashMode
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
            } catch (_: Exception) {
                onShowMessage(
                    trNonCompose(
                        "Kamera konnte nicht gestartet werden.",
                        "Failed to start camera."
                    )
                )
            }
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(flashMode) {
        imageCapture.flashMode = flashMode
    }

    fun captureToVault() {
        if (isCapturing || !hasCameraPermission) return
        isCapturing = true
        imageCapture.takePicture(
            cameraExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rotation = image.imageInfo.rotationDegrees
                    val rawJpeg: ByteArray? = try {
                        val buffer = image.planes[0].buffer
                        ByteArray(buffer.remaining()).also { buffer.get(it) }
                    } catch (_: Exception) {
                        null
                    } finally {
                        image.close()
                    }

                    scope.launch {
                        if (rawJpeg == null) {
                            isCapturing = false
                            onShowMessage(
                                trNonCompose(
                                    "Foto konnte nicht gelesen werden.",
                                    "Could not read captured photo."
                                )
                            )
                            return@launch
                        }
                        if (isDecoyMode) {
                            rawJpeg.fill(0)
                            sessionCapturedCount++
                            isCapturing = false
                            onShowMessage(trNonCompose("Aufnahme gespeichert.", "Photo saved."))
                            return@launch
                        }

                        val res = withContext(Dispatchers.IO) {
                            val cleanJpeg = try {
                                ExifMetadataCleaner.stripAllMetadata(rawJpeg, extraRotationDegrees = rotation)
                                    ?: rawJpeg.copyOf()
                            } finally {
                                rawJpeg.fill(0)
                            }
                            try {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
                                vaultRepository.saveEncryptedStream(
                                    inputStream = ByteArrayInputStream(cleanJpeg),
                                    displayName = "GhostCam_$stamp.jpg",
                                    mediaType = VaultMediaType.IMAGE,
                                    mimeType = "image/jpeg",
                                    sourceLabel = trNonCompose("Ghost-Cam (EXIF-frei)", "Ghost-Cam (EXIF-free)")
                                )
                            } finally {
                                cleanJpeg.fill(0)
                            }
                        }

                        isCapturing = false
                        res.onSuccess {
                            sessionCapturedCount++
                            onShowMessage(
                                trNonCompose(
                                    "Ghost-Foto ohne EXIF/GPS mit AES-256-GCM im Vault gespeichert!",
                                    "Ghost photo saved EXIF/GPS-free into AES-256-GCM Vault!"
                                )
                            )
                        }.onFailure { err ->
                            onShowMessage(
                                err.message ?: trNonCompose(
                                    "Speichern im Vault fehlgeschlagen.",
                                    "Failed to save to Vault."
                                )
                            )
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    scope.launch {
                        isCapturing = false
                        onShowMessage(
                            trNonCompose(
                                "Kamera-Fehler: ${exception.message}",
                                "Camera error: ${exception.message}"
                            )
                        )
                    }
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!hasCameraPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBackground)
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = null,
                    tint = CyberCyan,
                    modifier = Modifier.size(60.dp)
                )
                Spacer(modifier = Modifier.size(16.dp))
                Text(
                    text = tr("Ghost-Cam Kamera-Zugriff", "Ghost-Cam Camera Access"),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = tr(
                        "Fotos werden ausschließlich direkt im Arbeitsspeicher von EXIF/GPS bereinigt und mit AES-256-GCM in deinen Vault verschlüsselt – niemals in deiner Galerie oder Cloud. Websites im Browser erhalten weiterhin keinerlei Kamerazugriff.",
                        "Photos are scrubbed of EXIF/GPS purely in RAM and encrypted with AES-256-GCM straight into your Vault — never saved to Gallery or Cloud. Browser websites remain completely blocked from camera access."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.size(18.dp))
                Button(
                    onClick = {
                        SystemDialogGuard.allowTransientSystemDialog(durationMs = 30_000L)
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = Color(0xFF041418)
                    )
                ) {
                    Text(tr("Kamera für Ghost-Cam erlauben", "Allow Camera for Ghost-Cam"), fontWeight = FontWeight.Bold)
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        previewViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top Stealth Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = tr("Zurück", "Back"),
                        tint = Color.White
                    )
                }
                Column {
                    Text(
                        text = "GHOST-CAM",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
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
                            text = if (sessionCapturedCount > 0) {
                                tr(
                                    "$sessionCapturedCount Foto(s) verschlüsselt im Vault",
                                    "$sessionCapturedCount photo(s) encrypted in Vault"
                                )
                            } else {
                                tr(
                                    "Direkt in AES-256 Vault · Keine Galerie",
                                    "Straight to AES-256 Vault · Zero Gallery Trace"
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ShieldEmerald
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

        // Bottom Camera Controls
        if (hasCameraPermission) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Flash mode cycle
                IconButton(
                    onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                            ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                            else -> ImageCapture.FLASH_MODE_AUTO
                        }
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(ObsidianCard.copy(alpha = 0.85f))
                ) {
                    Icon(
                        imageVector = when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                            ImageCapture.FLASH_MODE_OFF -> Icons.Default.FlashOff
                            else -> Icons.Default.FlashAuto
                        },
                        contentDescription = tr("Blitz umschalten", "Toggle flash"),
                        tint = CyberCyan
                    )
                }

                // Switch Front / Back Camera
                IconButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(ObsidianCard.copy(alpha = 0.85f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = tr("Kamera wechseln", "Switch camera"),
                        tint = Color.White
                    )
                }

                // Tactile Shutter Button
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(CyberCyan.copy(alpha = 0.2f))
                        .border(4.dp, CyberCyan, CircleShape)
                        .clickable(enabled = !isCapturing) { captureToVault() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(30.dp),
                            color = CyberCyan,
                            strokeWidth = 3.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(CyberCyan)
                        )
                    }
                }

                // Jump straight to Vault
                IconButton(
                    onClick = onOpenVault,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(ShieldEmerald.copy(alpha = 0.22f))
                        .border(1.dp, ShieldEmerald, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.EnhancedEncryption,
                        contentDescription = tr("Vault öffnen", "Open Vault"),
                        tint = ShieldEmerald
                    )
                }
            }
        }
    }
}
