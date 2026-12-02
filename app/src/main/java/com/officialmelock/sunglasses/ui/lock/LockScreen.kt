// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.lock

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.officialmelock.sunglasses.BuildConfig
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.LocalAppLang
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.security.AuthManager
import com.officialmelock.sunglasses.security.IntruderAlertStore
import com.officialmelock.sunglasses.security.IntruderSelfieCapturer
import com.officialmelock.sunglasses.security.PasswordHasher
import com.officialmelock.sunglasses.security.SecurityPreferences
import com.officialmelock.sunglasses.security.SilentEmailConfigStore
import com.officialmelock.sunglasses.vault.VaultRepository
import com.officialmelock.sunglasses.ui.components.SunglassesBrandMark
import com.officialmelock.sunglasses.ui.theme.AmberWarning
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
import kotlinx.coroutines.delay

@Composable
fun LockScreen(
    authManager: AuthManager,
    securityPreferences: SecurityPreferences,
    vaultRepository: VaultRepository,
    intruderAlertStore: IntruderAlertStore,
    silentEmailConfigStore: SilentEmailConfigStore,
    onUnlocked: (isDecoyMode: Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lang = LocalAppLang.current
    var isFirstSetup by remember { mutableStateOf(!authManager.isPasswordConfigured()) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var consecutiveWrongAttempts by remember { mutableIntStateOf(0) }
    var capturedInCurrentBurst by remember { mutableStateOf(false) }
    var lockoutSeconds by remember {
        mutableIntStateOf(((authManager.remainingLockoutMillis() + 999L) / 1000L).toInt())
    }

    LaunchedEffect(lockoutSeconds) {
        if (lockoutSeconds > 0) {
            delay(1000L)
            val remaining = ((authManager.remainingLockoutMillis() + 999L) / 1000L).toInt()
            lockoutSeconds = remaining
            if (remaining == 0) {
                errorMessage = null
            }
        }
    }

    fun submit() {
        errorMessage = null
        if (isFirstSetup) {
            if (password.length < PasswordHasher.MIN_PASSWORD_LENGTH) {
                errorMessage = trNonCompose(
                    "Bitte mindestens ${PasswordHasher.MIN_PASSWORD_LENGTH} Zeichen wählen.",
                    "Please choose at least ${PasswordHasher.MIN_PASSWORD_LENGTH} characters."
                )
                return
            }
            if (password != confirmPassword) {
                errorMessage = trNonCompose(
                    "Die Passwörter stimmen nicht überein.",
                    "Passwords do not match."
                )
                return
            }
            authManager.setupInitialPassword(password)
                .onSuccess {
                    password = ""
                    confirmPassword = ""
                    isFirstSetup = false
                    onUnlocked(false)
                }
                .onFailure { err ->
                    errorMessage = err.message ?: trNonCompose(
                        "Passwort konnte nicht gespeichert werden.",
                        "Failed to save password."
                    )
                }
        } else {
            if (password.isEmpty()) {
                errorMessage = trNonCompose(
                    "Bitte Passwort eingeben.",
                    "Please enter your password."
                )
                return
            }
            when (val outcome = authManager.verifyPassword(password)) {
                is AuthManager.VerifyOutcome.Success -> {
                    password = ""
                    consecutiveWrongAttempts = 0
                    capturedInCurrentBurst = false
                    onUnlocked(outcome.isDecoyMode)
                }
                is AuthManager.VerifyOutcome.WrongPassword -> {
                    password = ""
                    consecutiveWrongAttempts++
                    val cfg = securityPreferences.settings.value
                    if (cfg.intruderSelfieEnabled &&
                        consecutiveWrongAttempts >= cfg.intruderTriggerAttempts &&
                        !capturedInCurrentBurst
                    ) {
                        capturedInCurrentBurst = true
                        IntruderSelfieCapturer.captureSilently(
                            context = context,
                            lifecycleOwner = lifecycleOwner,
                            failedAttempts = consecutiveWrongAttempts,
                            vaultRepository = vaultRepository,
                            intruderAlertStore = intruderAlertStore,
                            silentEmailConfigStore = silentEmailConfigStore
                        )
                    }
                    errorMessage = trNonCompose(
                        "Falsches Passwort. Noch ${outcome.attemptsRemaining} Versuche.",
                        "Incorrect password. ${outcome.attemptsRemaining} attempts remaining."
                    )
                }
                is AuthManager.VerifyOutcome.LockedOut -> {
                    password = ""
                    consecutiveWrongAttempts++
                    val cfg = securityPreferences.settings.value
                    if (cfg.intruderSelfieEnabled && !capturedInCurrentBurst) {
                        capturedInCurrentBurst = true
                        IntruderSelfieCapturer.captureSilently(
                            context = context,
                            lifecycleOwner = lifecycleOwner,
                            failedAttempts = consecutiveWrongAttempts,
                            vaultRepository = vaultRepository,
                            intruderAlertStore = intruderAlertStore,
                            silentEmailConfigStore = silentEmailConfigStore
                        )
                    }
                    lockoutSeconds = outcome.remainingSeconds
                    errorMessage = trNonCompose(
                        "Gesperrt für ${outcome.remainingSeconds} Sekunden.",
                        "Locked for ${outcome.remainingSeconds} seconds."
                    )
                }
                is AuthManager.VerifyOutcome.NotConfigured -> {
                    isFirstSetup = true
                    errorMessage = trNonCompose(
                        "Bitte neues Passwort festlegen.",
                        "Please set a new password."
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0D1628),
                        ObsidianBackground,
                        Color(0xFF04070D)
                    )
                )
            )
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(18.dp))

            // Branding Header
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SunglassesBrandMark(size = 92.dp)
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "SUNGLASSES",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isFirstSetup) {
                        tr("Erststart · Master-Passwort festlegen", "First Launch · Set Master Password")
                    } else {
                        tr("Privat-Tresor & Sicherer Browser", "Private Vault & Secure Browser")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = CyberCyan
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Auth Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                color = ObsidianCard
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isFirstSetup) Icons.Default.Shield else Icons.Default.Lock,
                            contentDescription = null,
                            tint = CyberCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isFirstSetup) {
                                tr("Zugriffsschutz einrichten", "Set Up Access Protection")
                            } else {
                                tr("App entsperren", "Unlock App")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    if (isFirstSetup) {
                        Text(
                            text = tr(
                                "Lege beim ersten Start dein persönliches Passwort fest. Es wird lokal mit PBKDF2 & Android Keystore (AES-256) verschlüsselt gespeichert.",
                                "Set your personal master password on first launch. It is stored locally using PBKDF2 & Android Keystore (AES-256) encryption."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = lockoutSeconds == 0,
                        singleLine = true,
                        label = {
                            Text(
                                if (isFirstSetup) {
                                    tr("Neues Passwort", "New Password")
                                } else {
                                    tr("Passwort", "Password")
                                }
                            )
                        },
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (isFirstSetup) ImeAction.Next else ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { if (!isFirstSetup) submit() }
                        ),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = tr("Passwort anzeigen", "Toggle password visibility"),
                                    tint = TextSecondary
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = ObsidianSurface,
                            unfocusedContainerColor = ObsidianSurface
                        ),
                        shape = RoundedCornerShape(14.dp)
                    )

                    if (isFirstSetup) {
                        val strength = remember(password, lang) { PasswordHasher.evaluateStrength(password) }
                        if (password.isNotEmpty()) {
                            val strengthColor = when (strength.score) {
                                0 -> PanicCrimson
                                1 -> AmberWarning
                                2 -> CyberCyan
                                else -> ShieldEmerald
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { (strength.score / 4f).coerceIn(0.1f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = strengthColor,
                                    trackColor = ObsidianBorder
                                )
                                Text(
                                    text = tr("Sicherheit: ${strength.label}", "Strength: ${strength.label}"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = strengthColor
                                )
                            }
                        }

                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                errorMessage = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(tr("Passwort bestätigen", "Confirm Password")) },
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyberCyan,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = ObsidianSurface,
                                unfocusedContainerColor = ObsidianSurface
                            ),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }

                    AnimatedVisibility(visible = errorMessage != null || lockoutSeconds > 0) {
                        Text(
                            text = if (lockoutSeconds > 0) {
                                tr(
                                    "Zu viele Fehlversuche. Entsperren in ${lockoutSeconds}s wieder möglich.",
                                    "Too many failed attempts. Unlock available in ${lockoutSeconds}s."
                                )
                            } else {
                                errorMessage.orEmpty()
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = PanicCrimson,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Button(
                        onClick = { submit() },
                        enabled = lockoutSeconds == 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = Color(0xFF041418)
                        )
                    ) {
                        Icon(
                            imageVector = if (isFirstSetup) Icons.Default.Shield else Icons.Default.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = if (isFirstSetup) {
                                tr("Passwort speichern & starten", "Save Password & Start")
                            } else {
                                tr("Entsperren", "Unlock")
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Footer with Publisher & Copyright
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = tr(
                        "Geschützt durch Zero-Trace Privacy · Keine Cloud-Synchronisation",
                        "Protected by Zero-Trace Privacy · No Cloud Sync"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${BuildConfig.COPYRIGHT_NOTICE}  ·  Publisher: ${BuildConfig.PUBLISHER_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Compact DE | EN language pill at top-right for instant switching on first launch / lock screen
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 16.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianCard.copy(alpha = 0.92f))
                .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            listOf(AppI18n.LANG_DE to "DE", AppI18n.LANG_EN to "EN").forEach { (code, label) ->
                val active = lang == code
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (active) Color(0xFF041418) else TextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) CyberCyan else Color.Transparent)
                        .clickable {
                            securityPreferences.update { it.copy(appLanguage = code) }
                            errorMessage = null
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}
