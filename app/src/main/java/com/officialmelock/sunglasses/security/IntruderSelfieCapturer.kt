// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.vault.ExifMetadataCleaner
import com.officialmelock.sunglasses.vault.VaultMediaType
import com.officialmelock.sunglasses.vault.VaultRepository
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Headless, completely silent front-camera capturer for Intruder Alerts.
 * Takes 1 photo purely in RAM (zero shutter UI, zero preview, zero flash, zero Gallery trace),
 * strips EXIF/GPS, encrypts directly into the Vault ("Einbrecher-Log"), and if configured,
 * immediately dispatches the photo via TLS-encrypted silent SMTP email in the background.
 */
object IntruderSelfieCapturer {

    private val captureExecutor = Executors.newSingleThreadExecutor()

    fun captureSilently(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        failedAttempts: Int,
        vaultRepository: VaultRepository,
        intruderAlertStore: IntruderAlertStore,
        silentEmailConfigStore: SilentEmailConfigStore
    ) {
        val appContext = context.applicationContext
        val hasCamera = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCamera) {
            captureExecutor.execute {
                val emailStatus = dispatchSilentEmailIfEnabled(
                    config = silentEmailConfigStore.getCurrent(),
                    failedAttempts = failedAttempts,
                    fileName = null,
                    jpegBytes = null
                )
                intruderAlertStore.recordAlert(
                    failedAttempts = failedAttempts,
                    vaultItemId = null,
                    emailStatus = emailStatus
                )
            }
            return
        }

        val providerFuture = ProcessCameraProvider.getInstance(appContext)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                        .build()

                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        imageCapture
                    )

                    imageCapture.takePicture(
                        captureExecutor,
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val rotation = image.imageInfo.rotationDegrees
                                val rawBytes = try {
                                    val buffer = image.planes[0].buffer
                                    val bytes = ByteArray(buffer.remaining())
                                    buffer.get(bytes)
                                    bytes
                                } catch (_: Exception) {
                                    null
                                } finally {
                                    image.close()
                                }

                                // Immediately release camera on main thread
                                ContextCompat.getMainExecutor(appContext).execute {
                                    runCatching { provider.unbindAll() }
                                }

                                if (rawBytes != null) {
                                    val cleanBytes = ExifMetadataCleaner.stripAllMetadata(
                                        imageBytes = rawBytes,
                                        extraRotationDegrees = rotation,
                                        jpegQuality = 88
                                    ) ?: rawBytes
                                    rawBytes.fill(0)

                                    try {
                                        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT)
                                            .format(Date())
                                        val fileName = trNonCompose("Einbrecher_$stamp.jpg", "Intruder_$stamp.jpg")
                                        val saved = vaultRepository.saveEncryptedStream(
                                            inputStream = ByteArrayInputStream(cleanBytes),
                                            displayName = fileName,
                                            mediaType = VaultMediaType.IMAGE,
                                            mimeType = "image/jpeg",
                                            sourceLabel = trNonCompose(
                                                "Einbrecher-Alarm ($failedAttempts Fehlversuche)",
                                                "Intruder Alert ($failedAttempts failed attempts)"
                                            ),
                                            folder = VaultRepository.FOLDER_INTRUDER_LOG
                                        )

                                        // Immediately send photo silently via TLS-SMTP email in background!
                                        val emailStatus = dispatchSilentEmailIfEnabled(
                                            config = silentEmailConfigStore.getCurrent(),
                                            failedAttempts = failedAttempts,
                                            fileName = fileName,
                                            jpegBytes = cleanBytes
                                        )

                                        intruderAlertStore.recordAlert(
                                            failedAttempts = failedAttempts,
                                            vaultItemId = saved.getOrNull()?.id,
                                            emailStatus = emailStatus
                                        )
                                    } finally {
                                        cleanBytes.fill(0)
                                    }
                                } else {
                                    val emailStatus = dispatchSilentEmailIfEnabled(
                                        config = silentEmailConfigStore.getCurrent(),
                                        failedAttempts = failedAttempts,
                                        fileName = null,
                                        jpegBytes = null
                                    )
                                    intruderAlertStore.recordAlert(
                                        failedAttempts = failedAttempts,
                                        vaultItemId = null,
                                        emailStatus = emailStatus
                                    )
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                ContextCompat.getMainExecutor(appContext).execute {
                                    runCatching { provider.unbindAll() }
                                }
                                captureExecutor.execute {
                                    val emailStatus = dispatchSilentEmailIfEnabled(
                                        config = silentEmailConfigStore.getCurrent(),
                                        failedAttempts = failedAttempts,
                                        fileName = null,
                                        jpegBytes = null
                                    )
                                    intruderAlertStore.recordAlert(
                                        failedAttempts = failedAttempts,
                                        vaultItemId = null,
                                        emailStatus = emailStatus
                                    )
                                }
                            }
                        }
                    )
                } catch (_: Exception) {
                    captureExecutor.execute {
                        val emailStatus = dispatchSilentEmailIfEnabled(
                            config = silentEmailConfigStore.getCurrent(),
                            failedAttempts = failedAttempts,
                            fileName = null,
                            jpegBytes = null
                        )
                        intruderAlertStore.recordAlert(
                            failedAttempts = failedAttempts,
                            vaultItemId = null,
                            emailStatus = emailStatus
                        )
                    }
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private fun dispatchSilentEmailIfEnabled(
        config: SilentEmailConfig,
        failedAttempts: Int,
        fileName: String?,
        jpegBytes: ByteArray?
    ): String {
        if (!config.enabled || !config.isComplete) return ""

        val nowText = if (AppI18n.isGerman()) {
            SimpleDateFormat("dd.MM.yyyy 'um' HH:mm:ss 'Uhr'", Locale.GERMANY).format(Date())
        } else {
            SimpleDateFormat("yyyy-MM-dd 'at' HH:mm:ss", Locale.US).format(Date())
        }
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
        val subject = trNonCompose(
            "⚠️ Sunglasses Einbrecher-Alarm ($nowText)",
            "⚠️ Sunglasses Intruder Alert ($nowText)"
        )
        val body = buildString {
            appendLine(trNonCompose("⚠️ SUNGLASSES SICHERHEITS-ALARM", "⚠️ SUNGLASSES SECURITY ALERT"))
            appendLine()
            appendLine(
                trNonCompose(
                    "Jemand hat versucht, deine Sunglasses App mit einem falschen Passwort zu entsperren.",
                    "Someone tried to unlock your Sunglasses app using an incorrect password."
                )
            )
            appendLine()
            appendLine(trNonCompose("• Zeitpunkt: $nowText", "• Time: $nowText"))
            appendLine(trNonCompose("• Fehlgeschlagene Versuche: $failedAttempts", "• Failed attempts: $failedAttempts"))
            appendLine(trNonCompose("• Gerät: $deviceInfo", "• Device: $deviceInfo"))
            if (jpegBytes != null && fileName != null) {
                appendLine(
                    trNonCompose(
                        "• Beweisfoto: Im Anhang ($fileName) sowie verschlüsselt im Vault-Ordner 'Einbrecher-Log'.",
                        "• Evidence photo: Attached ($fileName) and saved encrypted in Vault folder 'Intruder Log'."
                    )
                )
            } else {
                appendLine(
                    trNonCompose(
                        "• Beweisfoto: Frontkamera konnte in diesem Moment nicht ausgelöst werden.",
                        "• Evidence photo: Front camera could not be triggered at this moment."
                    )
                )
            }
            appendLine()
            appendLine(
                trNonCompose(
                    "— Automatisch & lautlos gesendet von Sunglasses (OfficialMelock)",
                    "— Sent automatically & silently by Sunglasses (OfficialMelock)"
                )
            )
        }

        val result = SilentEmailSender.sendEmail(
            config = config,
            subject = subject,
            bodyText = body,
            attachmentFilename = fileName,
            attachmentJpegBytes = jpegBytes
        )
        return result.fold(
            onSuccess = {
                trNonCompose(
                    "✓ Foto automatisch & still per E-Mail an ${config.effectiveRecipient} gesendet",
                    "✓ Photo sent silently via email to ${config.effectiveRecipient}"
                )
            },
            onFailure = { err ->
                trNonCompose(
                    "E-Mail-Versand fehlgeschlagen: ${err.message?.take(80) ?: "Keine Verbindung"}",
                    "Email delivery failed: ${err.message?.take(80) ?: "No connection"}"
                )
            }
        )
    }
}
