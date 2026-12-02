// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.officialmelock.sunglasses.ui.theme.CyberCyan
import com.officialmelock.sunglasses.ui.theme.ElectricBlue
import com.officialmelock.sunglasses.ui.theme.ObsidianBorder

/**
 * Renders the signature Sunglasses emblem directly in Compose for Lock Screen,
 * About screen, and headers, matching the adaptive launcher icon.
 */
@Composable
fun SunglassesBrandMark(
    size: Dp = 84.dp,
    modifier: Modifier = Modifier
) {
    val cornerRadius = size * 0.26f
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1A2B4A),
                        Color(0xFF0E1729),
                        Color(0xFF060A12)
                    )
                )
            )
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        CyberCyan.copy(alpha = 0.55f),
                        ObsidianBorder,
                        ElectricBlue.copy(alpha = 0.45f)
                    )
                ),
                shape = RoundedCornerShape(cornerRadius)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.78f)) {
            val w = this.size.width
            val h = this.size.height

            // Outer frame
            val framePath = Path().apply {
                moveTo(w * 0.06f, h * 0.36f)
                quadraticTo(w * 0.28f, h * 0.32f, w * 0.45f, h * 0.36f)
                lineTo(w * 0.55f, h * 0.36f)
                quadraticTo(w * 0.72f, h * 0.32f, w * 0.94f, h * 0.36f)
                lineTo(w * 0.90f, h * 0.62f)
                quadraticTo(w * 0.85f, h * 0.72f, w * 0.72f, h * 0.72f)
                lineTo(w * 0.64f, h * 0.72f)
                quadraticTo(w * 0.54f, h * 0.72f, w * 0.52f, h * 0.56f)
                lineTo(w * 0.50f, h * 0.50f)
                lineTo(w * 0.48f, h * 0.56f)
                quadraticTo(w * 0.46f, h * 0.72f, w * 0.36f, h * 0.72f)
                lineTo(w * 0.28f, h * 0.72f)
                quadraticTo(w * 0.15f, h * 0.72f, w * 0.10f, h * 0.62f)
                close()
            }
            drawPath(
                path = framePath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFF1F5F9), Color(0xFFCBD5E1), Color(0xFF64748B))
                )
            )

            // Cyan top brow bar
            val browPath = Path().apply {
                moveTo(w * 0.08f, h * 0.36f)
                quadraticTo(w * 0.50f, h * 0.34f, w * 0.92f, h * 0.36f)
                lineTo(w * 0.91f, h * 0.39f)
                quadraticTo(w * 0.50f, h * 0.37f, w * 0.09f, h * 0.39f)
                close()
            }
            drawPath(path = browPath, color = CyberCyan)

            // Left lens
            val leftLens = Path().apply {
                moveTo(w * 0.11f, h * 0.41f)
                lineTo(w * 0.45f, h * 0.42f)
                lineTo(w * 0.43f, h * 0.61f)
                quadraticTo(w * 0.41f, h * 0.67f, w * 0.34f, h * 0.67f)
                lineTo(w * 0.27f, h * 0.67f)
                quadraticTo(w * 0.17f, h * 0.67f, w * 0.14f, h * 0.59f)
                close()
            }
            drawPath(
                path = leftLens,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF0E2942), Color(0xFF050A14))
                )
            )

            // Right lens
            val rightLens = Path().apply {
                moveTo(w * 0.89f, h * 0.41f)
                lineTo(w * 0.55f, h * 0.42f)
                lineTo(w * 0.57f, h * 0.61f)
                quadraticTo(w * 0.59f, h * 0.67f, w * 0.66f, h * 0.67f)
                lineTo(w * 0.73f, h * 0.67f)
                quadraticTo(w * 0.83f, h * 0.67f, w * 0.86f, h * 0.59f)
                close()
            }
            drawPath(
                path = rightLens,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF0E2942), Color(0xFF050A14))
                )
            )

            // Glint streaks on lenses
            val leftGlint = Path().apply {
                moveTo(w * 0.22f, h * 0.415f)
                lineTo(w * 0.30f, h * 0.417f)
                lineTo(w * 0.18f, h * 0.63f)
                lineTo(w * 0.14f, h * 0.59f)
                close()
            }
            drawPath(
                path = leftGlint,
                brush = Brush.linearGradient(
                    colors = listOf(CyberCyan.copy(alpha = 0.85f), ElectricBlue.copy(alpha = 0.15f)),
                    start = Offset(w * 0.28f, h * 0.41f),
                    end = Offset(w * 0.15f, h * 0.63f)
                )
            )

            val rightGlint = Path().apply {
                moveTo(w * 0.68f, h * 0.417f)
                lineTo(w * 0.76f, h * 0.415f)
                lineTo(w * 0.62f, h * 0.64f)
                lineTo(w * 0.58f, h * 0.60f)
                close()
            }
            drawPath(
                path = rightGlint,
                brush = Brush.linearGradient(
                    colors = listOf(CyberCyan.copy(alpha = 0.85f), ElectricBlue.copy(alpha = 0.15f)),
                    start = Offset(w * 0.74f, h * 0.41f),
                    end = Offset(w * 0.60f, h * 0.64f)
                )
            )

            // Center diamond lock accent
            val bridgeDiamond = Path().apply {
                moveTo(w * 0.50f, h * 0.42f)
                lineTo(w * 0.525f, h * 0.455f)
                lineTo(w * 0.50f, h * 0.49f)
                lineTo(w * 0.475f, h * 0.455f)
                close()
            }
            drawPath(path = bridgeDiamond, color = CyberCyan)
        }
    }
}
