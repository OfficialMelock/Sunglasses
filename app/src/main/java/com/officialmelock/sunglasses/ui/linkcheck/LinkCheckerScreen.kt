// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.linkcheck

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.browser.AdBlockerEngine
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.security.LinkAnalysisReport
import com.officialmelock.sunglasses.security.LinkRiskLevel
import com.officialmelock.sunglasses.security.PhishingLinkAnalyzer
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Modul 07: Phishing & Short-Link Safety Checker.
 * Safely resolves shortened URLs via HEAD requests (zero JS/download) and analyzes for
 * brand spoofing, homograph tricks, fake domains, and dangerous payloads before opening.
 */
@Composable
fun LinkCheckerScreen(
    adBlocker: AdBlockerEngine,
    onBack: () -> Unit,
    onOpenInSecureBrowser: (String) -> Unit,
    onQuickSwitchTriggered: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var inputText by remember { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<LinkAnalysisReport?>(null) }

    fun analyze() {
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) {
            onShowMessage(
                trNonCompose(
                    "Bitte füge zuerst einen Link oder eine verdächtige SMS ein.",
                    "Please paste a link or suspicious text message first."
                )
            )
            return
        }
        isAnalyzing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                PhishingLinkAnalyzer.resolveAndAnalyze(trimmed, adBlocker)
            }
            report = result
            isAnalyzing = false
        }
    }

    fun pasteFromClipboard() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
        if (!clipText.isNullOrBlank()) {
            inputText = clipText
            analyze()
        } else {
            onShowMessage(trNonCompose("Zwischenablage ist leer.", "Clipboard is empty."))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
    ) {
        // Header
        Surface(color = ObsidianSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Zurück zu Modulen", "Back to modules"),
                            tint = TextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = tr("Phishing- & Link-Checker", "Phishing & Link Checker"),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tr(
                                "Kurzlinks auflösen & Betrug vor dem Klick erkennen",
                                "Unshorten links & detect scams before you click"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan
                        )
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Input Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianCard)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Policy, contentDescription = null, tint = CyberCyan)
                    Text(
                        text = tr(
                            "Verdächtigen Link oder SMS-Text prüfen",
                            "Check Suspicious Link or SMS Text"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = tr(
                        "Kopiere einen Link (z. B. aus SMS, WhatsApp oder E-Mail, auch bit.ly / tinyurl). Sunglasses löst Weiterleitungen sicher per HEAD-Anfrage auf – ohne die Seite zu laden oder Skripte auszuführen.",
                        "Paste any link (e.g. from SMS, WhatsApp, or email, including bit.ly / tinyurl). Sunglasses safely follows redirects using HEAD requests without loading the page or executing scripts."
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    minLines = 2,
                    maxLines = 4,
                    placeholder = {
                        Text(
                            tr(
                                "z. B. https://bit.ly/... oder ganze SMS einfügen",
                                "e.g. https://bit.ly/... or paste entire SMS"
                            ),
                            color = TextMuted
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyberCyan,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { pasteFromClipboard() },
                        enabled = !isAnalyzing,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(tr("Einfügen", "Paste"), maxLines = 1)
                    }

                    Button(
                        onClick = { analyze() },
                        enabled = !isAnalyzing && inputText.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = Color(0xFF041418)
                        )
                    ) {
                        if (isAnalyzing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF041418)
                            )
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(tr("Prüfen", "Inspect"), fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            // Analysis Result Card
            report?.let { res ->
                val accent = when (res.riskLevel) {
                    LinkRiskLevel.SAFE -> ShieldEmerald
                    LinkRiskLevel.CAUTION -> AmberWarning
                    LinkRiskLevel.DANGEROUS -> PanicCrimson
                }
                val icon = when (res.riskLevel) {
                    LinkRiskLevel.SAFE -> Icons.Default.CheckCircle
                    LinkRiskLevel.CAUTION -> Icons.Default.Warning
                    LinkRiskLevel.DANGEROUS -> Icons.Default.Dangerous
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(ObsidianCard)
                        .border(1.5.dp, accent, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                            Column {
                                Text(
                                    text = res.riskLevel.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = accent,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = tr(
                                        "Risiko-Score: ${res.riskScore} / 100",
                                        "Risk Score: ${res.riskScore} / 100"
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = ObsidianBorder)

                    Text(
                        text = tr("Echtes Ziel (nach Weiterleitungen):", "Actual Destination (after redirects):"),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                    Text(
                        text = res.finalUrl,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyberCyan,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (res.redirectChain.size > 1) {
                        Text(
                            text = tr(
                                "Aufgelöste Weiterleitungskette (${res.redirectChain.size} Stationen):",
                                "Resolved Redirect Chain (${res.redirectChain.size} hops):"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                        res.redirectChain.forEachIndexed { idx, hopUrl ->
                            Text(
                                text = "${idx + 1}. $hopUrl",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (idx == res.redirectChain.lastIndex) TextPrimary else TextMuted
                            )
                        }
                    }

                    if (res.flags.isNotEmpty()) {
                        HorizontalDivider(color = ObsidianBorder)
                        Text(
                            text = tr("Erkannte Hinweise & Warnsignale:", "Detected Warnings & Signals:"),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        res.flags.forEach { flag ->
                            Text(
                                text = "• $flag",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (res.riskLevel == LinkRiskLevel.DANGEROUS) PanicCrimson else TextPrimary
                            )
                        }
                    } else {
                        Text(
                            text = tr(
                                "Keine Marken-Fälschung, kein Homograph-Trick, kein gefährlicher Download und kein Blocklist-Treffer erkannt.",
                                "No brand spoofing, homograph trick, dangerous download, or blocklist hit detected."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ShieldEmerald
                        )
                    }

                    if (res.canSafelyOpenInBrowser && res.riskLevel != LinkRiskLevel.DANGEROUS) {
                        Button(
                            onClick = { onOpenInSecureBrowser(res.finalUrl) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ShieldEmerald,
                                contentColor = Color(0xFF041B12)
                            )
                        ) {
                            Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(tr("Sicher im Sunglasses Browser öffnen", "Open Safely in Sunglasses Browser"), fontWeight = FontWeight.Bold)
                        }
                    } else if (res.riskLevel == LinkRiskLevel.DANGEROUS) {
                        Text(
                            text = tr(
                                "Empfehlung: Diesen Link NICHT öffnen und die Nachricht direkt löschen!",
                                "Recommendation: Do NOT open this link and delete the message immediately!"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = PanicCrimson,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(76.dp))
        }
    }
}
