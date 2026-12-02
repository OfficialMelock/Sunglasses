// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.health

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.health.AutoFixStep
import com.officialmelock.sunglasses.health.AutoFixStepType
import com.officialmelock.sunglasses.health.CheckSeverity
import com.officialmelock.sunglasses.health.RemediationAction
import com.officialmelock.sunglasses.i18n.tr
import com.officialmelock.sunglasses.ui.theme.AmberWarning
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ElectricBlue
import com.officialmelock.sunglasses.ui.theme.ObsidianBorder
import com.officialmelock.sunglasses.ui.theme.ObsidianCard
import com.officialmelock.sunglasses.ui.theme.ObsidianSurface
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoFixAssistantSheet(
    score: Int,
    steps: List<AutoFixStep>,
    autoHardeningDone: Boolean,
    isRescanning: Boolean,
    onRunAutoHardening: () -> Unit,
    onRequestUninstall: (packageName: String) -> Unit,
    onRunSystemRemediation: (action: RemediationAction, targetPackage: String?) -> Unit,
    onManualRescan: () -> Unit,
    onDismiss: () -> Unit
) {
    val manualSteps = steps.filter { !it.isAutomatic }
    val autoStep = steps.firstOrNull { it.isAutomatic }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoFixHigh,
                        contentDescription = null,
                        tint = CyberCyan,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = tr("Auto-Fix & Reparatur-Assistent", "Auto-Fix & Remediation Assistant"),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (manualSteps.isEmpty()) {
                                tr("Keine offenen System-Warnungen", "No open system warnings")
                            } else {
                                tr(
                                    "${manualSteps.size} offene(r) Punkt(e) · Auto-Re-Scan aktiv",
                                    "${manualSteps.size} open item(s) · Auto-Rescan active"
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (manualSteps.isEmpty()) ShieldEmerald else CyberCyan
                        )
                    }
                }

                Text(
                    text = "$score/100",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (score >= 90) ShieldEmerald else if (score >= 70) AmberWarning else PanicCrimson,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianCard)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            if (isRescanning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = CyberCyan
                    )
                    Text(
                        text = tr("Prüfe reparierte Punkte per Re-Scan...", "Verifying fixed items via rescan..."),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberCyan
                    )
                }
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = CyberCyan,
                    trackColor = ObsidianCard
                )
            }

            // Step 1: 100% Automatic In-App Hardening & Wipe
            if (autoStep != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianCard)
                        .border(
                            1.dp,
                            if (autoHardeningDone) ShieldEmerald else CyberCyan.copy(alpha = 0.55f),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (autoHardeningDone) Icons.Default.CheckCircle else Icons.Default.Shield,
                            contentDescription = null,
                            tint = if (autoHardeningDone) ShieldEmerald else CyberCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (autoHardeningDone) {
                                tr("Sofort-Härtung & Spuren-Wipe abgeschlossen", "Instant hardening & trace wipe complete")
                            } else {
                                tr("Schritt 1 · ${autoStep.title}", "Step 1 · ${autoStep.title}")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = autoStep.instruction,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    if (!autoHardeningDone) {
                        Button(
                            onClick = onRunAutoHardening,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberCyan,
                                contentColor = Color(0xFF041418)
                            )
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(autoStep.buttonLabel, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // All Clear Celebration
            if (manualSteps.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ShieldEmerald.copy(alpha = 0.14f))
                        .border(1.dp, ShieldEmerald.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ShieldEmerald)
                        Text(
                            text = tr("Alle offenen Probleme behoben!", "All Open Issues Resolved!"),
                            style = MaterialTheme.typography.titleMedium,
                            color = ShieldEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = tr(
                            "Es sind keine kritischen Apps oder ungelösten System-Warnungen mehr offen.",
                            "There are no critical apps or unresolved system warnings remaining."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            } else {
                Text(
                    text = tr(
                        "Geführte System- & App-Reparaturen (${manualSteps.size})",
                        "Guided System & App Remediations (${manualSteps.size})"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold
                )

                manualSteps.forEachIndexed { idx, step ->
                    val accent = when (step.severity) {
                        CheckSeverity.CRITICAL -> PanicCrimson
                        CheckSeverity.WARNING -> AmberWarning
                        else -> ElectricBlue
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ObsidianCard)
                            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tr("Schritt ${idx + 2} · ${step.title}", "Step ${idx + 2} · ${step.title}"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = step.instruction,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )

                        Button(
                            onClick = {
                                if (step.type == AutoFixStepType.UNINSTALL_SUSPICIOUS_APP && step.targetPackage != null) {
                                    onRequestUninstall(step.targetPackage)
                                } else {
                                    onRunSystemRemediation(step.remediationAction, step.targetPackage)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = if (accent == AmberWarning) Color(0xFF1A1200) else Color.White
                            )
                        ) {
                            Icon(
                                imageVector = if (step.type == AutoFixStepType.UNINSTALL_SUSPICIOUS_APP) {
                                    Icons.Default.DeleteForever
                                } else {
                                    Icons.AutoMirrored.Filled.OpenInNew
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(step.buttonLabel, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onManualRescan,
                enabled = !isRescanning,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(tr("Status jetzt neu prüfen (Re-Scan)", "Recheck Status Now (Rescan)"))
            }
        }
    }
}
