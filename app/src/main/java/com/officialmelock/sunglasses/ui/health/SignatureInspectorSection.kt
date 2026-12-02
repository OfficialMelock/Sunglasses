// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.health

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.officialmelock.sunglasses.health.ApkSignatureReport
import com.officialmelock.sunglasses.health.SignatureTrustLevel
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.i18n.trNonCompose
import com.officialmelock.sunglasses.ui.theme.AmberWarning
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ElectricBlue
import com.officialmelock.sunglasses.ui.theme.ObsidianBorder
import com.officialmelock.sunglasses.ui.theme.ObsidianCard
import com.officialmelock.sunglasses.ui.theme.ObsidianSurface
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextMuted
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary

private enum class SignatureFilter {
    ALL,
    RISKY,
    META_BLOAT,
    VERIFIED_OEM;

    @Composable
    fun localizedLabel(): String = when (this) {
        ALL -> tr("Alle", "All")
        RISKY -> "Sideload / Debug"
        META_BLOAT -> "Meta / Partner"
        VERIFIED_OEM -> "OEM / System"
    }
}

@Composable
fun SignatureInspectorSection(
    reports: List<ApkSignatureReport>,
    onOpenAppDetails: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SignatureFilter.ALL) }

    val filtered = remember(reports, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        reports.filter { report ->
            val matchesFilter = when (filter) {
                SignatureFilter.ALL -> true
                SignatureFilter.RISKY -> report.trustLevel == SignatureTrustLevel.DEBUG_KEY_DANGER ||
                    report.trustLevel == SignatureTrustLevel.UNVERIFIED_SIDELOAD
                SignatureFilter.META_BLOAT -> report.isPreinstalledMetaBloatware ||
                    report.trustLevel == SignatureTrustLevel.VERIFIED_VENDOR_PRELOAD
                SignatureFilter.VERIFIED_OEM -> report.trustLevel == SignatureTrustLevel.PLATFORM_SYSTEM ||
                    report.trustLevel == SignatureTrustLevel.VERIFIED_OEM
            }
            val matchesQuery = q.isEmpty() ||
                report.appName.lowercase().contains(q) ||
                report.packageName.lowercase().contains(q) ||
                report.signerSubject.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = tr(
                "Kryptografischer Signatur-Prüfer (checkSignatures + X.509)",
                "Cryptographic Signature Inspector (checkSignatures + X.509)"
            ),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = tr(
                "Prüfe für jede installierte App den echten checkSignatures-Abgleich, das X.509-Zertifikat und den SHA-256-Fingerabdruck (z. B. nach 'Meta' oder 'Samsung' suchen).",
                "Inspect each installed app's live checkSignatures result, X.509 certificate subject, and SHA-256 fingerprint (e.g. search for 'Meta' or 'Samsung')."
            ),
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            placeholder = {
                Text(
                    tr(
                        "App, Paketname oder Hersteller suchen (z. B. Meta)...",
                        "Search app, package name, or vendor (e.g. Meta)..."
                    ),
                    color = TextMuted
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyberCyan,
                unfocusedBorderColor = ObsidianBorder,
                focusedContainerColor = ObsidianCard,
                unfocusedContainerColor = ObsidianCard,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SignatureFilter.entries.forEach { candidate ->
                FilterChip(
                    selected = filter == candidate,
                    onClick = { filter = candidate },
                    label = { Text(candidate.localizedLabel()) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                        selectedLabelColor = CyberCyan,
                        containerColor = ObsidianCard,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        Text(
            text = tr(
                "${filtered.size} von ${reports.size} Paketen angezeigt (max. 40 gleichzeitig gerendert – nutze die Suche zum Filtern)",
                "Showing ${filtered.size} of ${reports.size} packages (max 40 rendered at once — use search to filter)"
            ),
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted
        )

        filtered.take(40).forEach { report ->
            SignatureReportCard(
                report = report,
                onCopyFingerprint = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", report.sha256Fingerprint))
                    onShowMessage(trNonCompose("SHA-256 Fingerabdruck kopiert.", "SHA-256 fingerprint copied."))
                },
                onOpenAppDetails = { onOpenAppDetails(report.packageName) }
            )
        }
    }
}

@Composable
private fun SignatureReportCard(
    report: ApkSignatureReport,
    onCopyFingerprint: () -> Unit,
    onOpenAppDetails: () -> Unit
) {
    val accent: Color = when (report.trustLevel) {
        SignatureTrustLevel.PLATFORM_SYSTEM,
        SignatureTrustLevel.VERIFIED_OEM,
        SignatureTrustLevel.OWN_DEVELOPER_KEY -> ShieldEmerald
        SignatureTrustLevel.TRUSTED_STORE_THIRD_PARTY -> ElectricBlue
        SignatureTrustLevel.VERIFIED_VENDOR_PRELOAD,
        SignatureTrustLevel.UNVERIFIED_SIDELOAD -> AmberWarning
        SignatureTrustLevel.DEBUG_KEY_DANGER -> PanicCrimson
    }

    val icon = when (report.trustLevel) {
        SignatureTrustLevel.PLATFORM_SYSTEM,
        SignatureTrustLevel.VERIFIED_OEM,
        SignatureTrustLevel.OWN_DEVELOPER_KEY -> Icons.Default.VerifiedUser
        SignatureTrustLevel.TRUSTED_STORE_THIRD_PARTY -> Icons.Default.Info
        SignatureTrustLevel.VERIFIED_VENDOR_PRELOAD,
        SignatureTrustLevel.UNVERIFIED_SIDELOAD -> Icons.Default.Warning
        SignatureTrustLevel.DEBUG_KEY_DANGER -> Icons.Default.Error
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = report.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = report.packageName,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = report.trustLevel.label,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = if (report.matchedAnchor != null) {
                tr(
                    "checkSignatures: ✓ Signatur stimmt überein mit '${report.matchedAnchor}'",
                    "checkSignatures: ✓ Signature matches '${report.matchedAnchor}'"
                )
            } else {
                tr(
                    "checkSignatures: Eigenes Zertifikat (kein System-/OEM-Schlüssel)",
                    "checkSignatures: Independent certificate (non-system / non-OEM key)"
                )
            },
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary
        )

        Text(
            text = tr("X.509 Inhaber: ${report.signerSubject}", "X.509 Subject: ${report.signerSubject}"),
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianSurface)
                .clickable { onCopyFingerprint() }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SHA-256: ${report.sha256Fingerprint}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = CyberCyan,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.size(6.dp))
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = tr("SHA-256 kopieren", "Copy SHA-256"),
                tint = CyberCyan,
                modifier = Modifier.size(16.dp)
            )
        }

        report.privacyHint?.let { hint ->
            Text(
                text = hint,
                style = MaterialTheme.typography.labelMedium,
                color = if (report.isPreinstalledMetaBloatware) AmberWarning else TextMuted
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        OutlinedButton(
            onClick = onOpenAppDetails,
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                if (report.isSystemApp) {
                    tr("App-Info öffnen (Deaktivieren / Prüfen)", "Open App Info (Disable / Inspect)")
                } else {
                    tr("App-Info öffnen (Prüfen / Deinstallieren)", "Open App Info (Inspect / Uninstall)")
                }
            )
        }
    }
}
