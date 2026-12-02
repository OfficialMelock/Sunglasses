// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.security.SunglassesSettings
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ObsidianBorder
import com.officialmelock.sunglasses.ui.theme.ObsidianCard
import com.officialmelock.sunglasses.ui.theme.ObsidianSurface
import com.officialmelock.sunglasses.ui.theme.PanicCrimson
import com.officialmelock.sunglasses.ui.theme.ShieldEmerald
import com.officialmelock.sunglasses.ui.theme.TextPrimary
import com.officialmelock.sunglasses.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityShieldSheet(
    currentHost: String,
    blockedCount: Int,
    blocklistDomainCount: Int,
    settings: SunglassesSettings,
    onToggleAdBlock: (Boolean) -> Unit,
    onToggleJavaScript: (Boolean) -> Unit,
    onToggleBlockAllCookies: (Boolean) -> Unit,
    onWipeNow: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = ShieldEmerald,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = "Sunglasses Schutzschild",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = currentHost.ifBlank { "Anonyme Sitzung aktiv" },
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .background(ShieldEmerald.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .border(1.dp, ShieldEmerald.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "$blockedCount",
                        style = MaterialTheme.typography.titleMedium,
                        color = ShieldEmerald,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Blockiert",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }

            // Always-on Hardening Badges
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianCard, RoundedCornerShape(14.dp))
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AlwaysOnRow(
                    icon = Icons.Default.Block,
                    title = "Download- & Backdoor-Sperre aktiv",
                    subtitle = "Alle Downloads (APK, EXE, ZIP, PDF) & Intent-Umleitungen blockiert"
                )
                AlwaysOnRow(
                    icon = Icons.Default.Lock,
                    title = "HTTPS-Only & Safe Browsing",
                    subtitle = "Kein Klartext-HTTP, ungültige SSL-Zertifikate werden abgebrochen"
                )
                AlwaysOnRow(
                    icon = Icons.Default.Security,
                    title = "Zero-Access Sandbox",
                    subtitle = "Kein Datei-, Kamera-, Mikrofon- oder Standortzugriff für Websites"
                )
            }

            HorizontalDivider(color = ObsidianBorder)

            // Interactive Toggles
            ShieldToggleRow(
                icon = Icons.Default.Shield,
                title = "Werbeblocker & Tracker-Schutz",
                subtitle = "$blocklistDomainCount+ Domains + Popup- & Kosmetik-Filter",
                checked = settings.adBlockEnabled,
                onCheckedChange = onToggleAdBlock
            )

            ShieldToggleRow(
                icon = Icons.Default.Code,
                title = "JavaScript zulassen",
                subtitle = "Erforderlich für Online-Videos; für Maximalschutz deaktivierbar",
                checked = settings.javaScriptEnabled,
                onCheckedChange = onToggleJavaScript
            )

            ShieldToggleRow(
                icon = Icons.Default.Cookie,
                title = "Alle Cookies strikt blockieren",
                subtitle = "Drittanbieter-Cookies sind immer aus; Sitzungs-Cookies werden beim Verlassen gelöscht",
                checked = settings.blockAllCookies,
                onCheckedChange = onToggleBlockAllCookies
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    onWipeNow()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PanicCrimson.copy(alpha = 0.18f),
                    contentColor = PanicCrimson
                )
            ) {
                Icon(
                    imageVector = Icons.Default.CleaningServices,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "Alle Browser-Spuren sofort löschen",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AlwaysOnRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ShieldEmerald,
            modifier = Modifier.size(18.dp)
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun ShieldToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CyberCyan,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF041418),
                checkedTrackColor = CyberCyan
            )
        )
    }
}
