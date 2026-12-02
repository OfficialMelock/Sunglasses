// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Hardware-backed AES-256-GCM storage for silent Intruder Alert SMTP credentials.
 * Passwords and email addresses are never stored in plaintext.
 */
class SilentEmailConfigStore(context: Context) {

    companion object {
        private const val PREFS_NAME = "sunglasses_silent_email_vault"
        private const val KEY_CONFIG_ENC = "enc_smtp_config_v1"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<SilentEmailConfig> = _config.asStateFlow()

    fun getCurrent(): SilentEmailConfig = _config.value

    fun saveConfig(newConfig: SilentEmailConfig) {
        val json = JSONObject().apply {
            put("enabled", newConfig.enabled)
            put("host", newConfig.smtpHost.trim())
            put("port", newConfig.smtpPort)
            put("implicitTls", newConfig.useImplicitTls)
            put("username", newConfig.username.trim())
            put("password", newConfig.password)
            put("recipient", newConfig.recipientEmail.trim())
        }.toString()
        val encrypted = KeystoreCrypto.encrypt(json)
        prefs.edit().putString(KEY_CONFIG_ENC, encrypted).apply()
        _config.value = newConfig
    }

    fun clearConfig() {
        prefs.edit().remove(KEY_CONFIG_ENC).apply()
        _config.value = SilentEmailConfig()
    }

    private fun loadConfig(): SilentEmailConfig {
        val encrypted = prefs.getString(KEY_CONFIG_ENC, null) ?: return SilentEmailConfig()
        val json = KeystoreCrypto.decrypt(encrypted) ?: return SilentEmailConfig()
        return try {
            val obj = JSONObject(json)
            SilentEmailConfig(
                enabled = obj.optBoolean("enabled", false),
                smtpHost = obj.optString("host", SmtpProviderPreset.GMAIL.host),
                smtpPort = obj.optInt("port", SmtpProviderPreset.GMAIL.port),
                useImplicitTls = obj.optBoolean("implicitTls", true),
                username = obj.optString("username", ""),
                password = obj.optString("password", ""),
                recipientEmail = obj.optString("recipient", "")
            )
        } catch (_: Exception) {
            SilentEmailConfig()
        }
    }
}
