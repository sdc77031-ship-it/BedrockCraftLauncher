package com.bedrockcraft.launcher.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight 120Hz-friendly Liquid Glass visual treatment:
 * layered translucent frosting gradient, crisp specular rim highlight,
 * inner top glass reflection, and subtle soft elevation without costly
 * full-screen RenderEffect blurs on scrolling lists.
 */
fun Modifier.liquidGlass(
    shape: Shape,
    isDark: Boolean,
    accent: Color = BedrockColors.EmeraldBright,
    surfaceTint: Color = if (isDark) Color(0xFF14181E) else Color(0xFFFFFFFF),
    elevation: Dp = 14.dp,
    alphaBase: Float = if (isDark) 0.78f else 0.84f
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = Color.Black.copy(alpha = if (isDark) 0.50f else 0.16f),
        spotColor = accent.copy(alpha = if (isDark) 0.22f else 0.12f)
    )
    .clip(shape)
    .background(
        brush = Brush.verticalGradient(
            colors = listOf(
                surfaceTint.copy(alpha = (alphaBase + 0.08f).coerceAtMost(0.94f)),
                surfaceTint.copy(alpha = (alphaBase - 0.10f).coerceAtLeast(0.52f)),
                if (isDark) Color(0xFF0D1116).copy(alpha = (alphaBase + 0.04f).coerceAtMost(0.90f))
                else Color(0xFFEAF0F5).copy(alpha = (alphaBase - 0.04f).coerceAtLeast(0.68f))
            )
        )
    )
    .drawBehind {
        // Subtle top-half liquid sheen & accent caustic glow
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = if (isDark) 0.14f else 0.10f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.22f, 0f),
                radius = size.width * 0.65f
            ),
            size = size,
            cornerRadius = CornerRadius(size.height * 0.5f, size.height * 0.5f)
        )
        // Specular reflection streak along the upper glass edge
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = if (isDark) 0.30f else 0.65f),
                    Color.White.copy(alpha = if (isDark) 0.12f else 0.30f),
                    Color.Transparent
                )
            ),
            start = Offset(size.width * 0.10f, 1.5f),
            end = Offset(size.width * 0.90f, 1.5f),
            strokeWidth = 1.5f
        )
    }
    .border(
        width = 0.9.dp,
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isDark) 0.32f else 0.78f),
                Color.White.copy(alpha = if (isDark) 0.09f else 0.28f),
                accent.copy(alpha = if (isDark) 0.28f else 0.22f),
                Color.White.copy(alpha = if (isDark) 0.16f else 0.45f)
            ),
            start = Offset.Zero,
            end = Offset(800f, 200f)
        ),
        shape = shape
    )

/**
 * Translucent specular active-tab bubble sitting inside a Liquid Glass bar.
 */
fun Modifier.liquidGlassPill(
    shape: Shape,
    isDark: Boolean,
    accent: Color = BedrockColors.EmeraldBright
): Modifier = this
    .clip(shape)
    .background(
        brush = Brush.verticalGradient(
            colors = listOf(
                accent.copy(alpha = if (isDark) 0.32f else 0.22f),
                accent.copy(alpha = if (isDark) 0.16f else 0.12f)
            )
        )
    )
    .drawBehind {
        drawRoundRect(
            color = Color.White.copy(alpha = if (isDark) 0.18f else 0.42f),
            topLeft = Offset(1f, 1f),
            size = Size(size.width - 2f, size.height - 2f),
            cornerRadius = CornerRadius(size.height * 0.42f, size.height * 0.42f),
            style = Stroke(width = 1f)
        )
    }
    .border(
        width = 0.75.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isDark) 0.42f else 0.72f),
                accent.copy(alpha = if (isDark) 0.45f else 0.35f)
            )
        ),
        shape = shape
    )
