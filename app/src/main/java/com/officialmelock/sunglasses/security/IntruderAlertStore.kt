// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.FileProvider
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.vault.VaultRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class IntruderAlertEvent(
    val id: String,
    val timestampMs: Long,
    val failedAttempts: Int,
    val vaultItemId: String?,
    val emailStatus: String = ""
)

/**
 * Hardware-encrypted store for Intruder Alert events + WhatsApp emergency contact share helper.
 * Completely invisible when unlocked in Decoy Mode.
 */
class IntruderAlertStore(context: Context) {

    companion object {
        private const val PREFS_NAME = "sunglasses_intruder_alerts"
        private const val KEY_ALERTS = "enc_intruder_events_v1"

        /**
         * Normalizes a user-entered or contact-picked phone number into WhatsApp's JID format
         * (e.g. "+49 170 1234567" or "0170 1234567" -> "491701234567@s.whatsapp.net").
         */
        fun formatWhatsappJid(rawPhone: String, defaultCountryCode: String = "49"): String? {
            val cleaned = rawPhone.trim()
            if (cleaned.isEmpty()) return null
            val hadPlus = cleaned.startsWith("+")
            val digitsOnly = cleaned.filter { it.isDigit() }
            if (digitsOnly.length < 7) return null

            val normalized = when {
                hadPlus -> digitsOnly
                digitsOnly.startsWith("00") -> digitsOnly.drop(2)
                digitsOnly.startsWith("0") -> defaultCountryCode + digitsOnly.drop(1)
                else -> digitsOnly
            }
            return if (normalized.length >= 7) "$normalized@s.whatsapp.net" else null
        }

        /**
         * Launches WhatsApp directly to the configured emergency contact with the sanitized
         * intruder photo and timestamp warning text pre-attached (1-tap Send inside WhatsApp).
         */
        fun shareIntruderAlertViaWhatsApp(
            context: Context,
            vaultRepository: VaultRepository,
            event: IntruderAlertEvent,
            phoneNumber: String
        ): Result<Unit> {
            return try {
                val dateText = if (AppI18n.isGerman()) {
                    SimpleDateFormat("dd.MM.yyyy 'um' HH:mm 'Uhr'", Locale.GERMANY)
                        .format(Date(event.timestampMs))
                } else {
                    SimpleDateFormat("yyyy-MM-dd 'at' HH:mm", Locale.US)
                        .format(Date(event.timestampMs))
                }
                val caption = trNonCompose(
                    "⚠️ Sunglasses Einbrecher-Alarm ($dateText): ${event.failedAttempts} fehlgeschlagene Entsperrversuche auf meinem Gerät!",
                    "⚠️ Sunglasses Intruder Alert ($dateText): ${event.failedAttempts} failed unlock attempts on my device!"
                )

                val shareFile = event.vaultItemId?.let { id ->
                    vaultRepository.createSanitizedShareCopy(id).getOrNull()
                }
                val fileUri = shareFile?.let { file ->
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }

                val jid = formatWhatsappJid(phoneNumber)

                fun buildWhatsAppIntent(pkg: String?): Intent {
                    return Intent(Intent.ACTION_SEND).apply {
                        if (fileUri != null) {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, fileUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        } else {
                            type = "text/plain"
                        }
                        putExtra(Intent.EXTRA_TEXT, caption)
                        if (jid != null) {
                            putExtra("jid", jid)
                        }
                        if (pkg != null) {
                            setPackage(pkg)
                        }
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }

                val pm = context.packageManager
                val waIntent = buildWhatsAppIntent("com.whatsapp")
                val waBusinessIntent = buildWhatsAppIntent("com.whatsapp.w4b")

                when {
                    waIntent.resolveActivity(pm) != null -> context.startActivity(waIntent)
                    waBusinessIntent.resolveActivity(pm) != null -> context.startActivity(waBusinessIntent)
                    else -> {
                        val chooser = Intent.createChooser(
                            buildWhatsAppIntent(null),
                            trNonCompose("Einbrecher-Foto teilen", "Share intruder photo")
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        context.startActivity(chooser)
                    }
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private val _alerts = MutableStateFlow(loadAlerts())
    val alerts: StateFlow<List<IntruderAlertEvent>> = _alerts.asStateFlow()

    fun recordAlert(failedAttempts: Int, vaultItemId: String?, emailStatus: String = "") {
        synchronized(lock) {
            val event = IntruderAlertEvent(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                failedAttempts = failedAttempts,
                vaultItemId = vaultItemId,
                emailStatus = emailStatus
            )
            val updated = (listOf(event) + _alerts.value).take(20)
            persistLocked(updated)
        }
    }

    fun dismissAlert(id: String) {
        synchronized(lock) {
            persistLocked(_alerts.value.filterNot { it.id == id })
        }
    }

    fun dismissAll() {
        synchronized(lock) {
            persistLocked(emptyList())
        }
    }

    private fun loadAlerts(): List<IntruderAlertEvent> {
        val encrypted = prefs.getString(KEY_ALERTS, null) ?: return emptyList()
        val json = KeystoreCrypto.decrypt(encrypted) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<IntruderAlertEvent>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                list.add(
                    IntruderAlertEvent(
                        id = id,
                        timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                        failedAttempts = obj.optInt("failedAttempts", 2),
                        vaultItemId = obj.optString("vaultItemId").ifBlank { null },
                        emailStatus = obj.optString("emailStatus", "")
                    )
                )
            }
            list.sortedByDescending { it.timestampMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistLocked(list: List<IntruderAlertEvent>) {
        val arr = JSONArray()
        list.forEach { ev ->
            arr.put(
                JSONObject().apply {
                    put("id", ev.id)
                    put("timestampMs", ev.timestampMs)
                    put("failedAttempts", ev.failedAttempts)
                    put("vaultItemId", ev.vaultItemId ?: "")
                    put("emailStatus", ev.emailStatus)
                }
            )
        }
        val encrypted = KeystoreCrypto.encrypt(arr.toString())
        prefs.edit().putString(KEY_ALERTS, encrypted).apply()
        _alerts.value = list
    }
}
