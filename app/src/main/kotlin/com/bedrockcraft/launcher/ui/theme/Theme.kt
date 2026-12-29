package com.bedrockcraft.launcher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bedrockcraft.launcher.core.model.AppThemeMode
import com.bedrockcraft.launcher.core.model.CustomThemeTokens

/**
 * Unified Corn Launcher ("Кукурузный Лаунчер") design tokens.
 * Single muted warm corn-amber accent on calm neutral charcoal surfaces (zero neon/teal/rainbow).
 */
object CornTokens {
    val Amber = Color(0xFFD4A03E)
    val AmberBright = Color(0xFFE2B355)
    val AmberDark = Color(0xFF9E731E)
    val AmberContainerDark = Color(0xFF2B2416)
    val AmberContainerLight = Color(0xFFF3E6CA)

    val NeutralDarkBg = Color(0xFF0E0F12)
    val NeutralDarkSidebar = Color(0xFF121418)
    val NeutralDarkSurface = Color(0xFF15171B)
    val NeutralDarkSurfaceHigh = Color(0xFF1C1F25)
    val NeutralDarkSurfaceElevated = Color(0xFF22262E)
    val NeutralDarkOutline = Color(0xFF262A32)
    val NeutralDarkText = Color(0xFFE8EAEE)
    val NeutralDarkMuted = Color(0xFF969CA8)

    val NeutralLightBg = Color(0xFFF4F5F7)
    val NeutralLightSidebar = Color(0xFFEBEDF1)
    val NeutralLightSurface = Color(0xFFFFFFFF)
    val NeutralLightSurfaceHigh = Color(0xFFECEEF2)
    val NeutralLightOutline = Color(0xFFD2D6DE)
    val NeutralLightText = Color(0xFF14161A)
    val NeutralLightMuted = Color(0xFF565E6B)
}

object BedrockColors {
    // Harmonized aliases pointing to CornTokens so every screen shares one cohesive accent
    val Emerald = CornTokens.Amber
    val EmeraldBright = CornTokens.AmberBright
    val EmeraldDark = CornTokens.AmberDark
    val Teal = Color(0xFF8C93A0)
    val TealGlow = Color(0xFFA7AEBA)
    val Danger = Color(0xFFC94A4A)
    val Warning = Color(0xFFD4A03E)
    val Info = Color(0xFF6B8FB8)

    // Neutral charcoal surfaces
    val DarkBg = CornTokens.NeutralDarkBg
    val DarkSidebar = CornTokens.NeutralDarkSidebar
    val DarkSurface = CornTokens.NeutralDarkSurface
    val DarkSurfaceHigh = CornTokens.NeutralDarkSurfaceHigh
    val DarkSurfaceElevated = CornTokens.NeutralDarkSurfaceElevated
    val DarkOutline = CornTokens.NeutralDarkOutline
    val DarkText = CornTokens.NeutralDarkText
    val DarkTextMuted = CornTokens.NeutralDarkMuted

    // Neutral clean light palette
    val LightBg = CornTokens.NeutralLightBg
    val LightSidebar = CornTokens.NeutralLightSidebar
    val LightSurface = CornTokens.NeutralLightSurface
    val LightSurfaceHigh = CornTokens.NeutralLightSurfaceHigh
    val LightOutline = CornTokens.NeutralLightOutline
    val LightText = CornTokens.NeutralLightText
    val LightTextMuted = CornTokens.NeutralLightMuted
}

private val DarkScheme = darkColorScheme(
    primary = CornTokens.Amber,
    onPrimary = Color(0xFF14110A),
    primaryContainer = CornTokens.AmberContainerDark,
    onPrimaryContainer = Color(0xFFF1E0B8),
    secondary = Color(0xFF8C93A0),
    onSecondary = Color(0xFF121418),
    secondaryContainer = Color(0xFF20232A),
    onSecondaryContainer = Color(0xFFD4D8DF),
    tertiary = Color(0xFFB5BDC9),
    background = CornTokens.NeutralDarkBg,
    onBackground = CornTokens.NeutralDarkText,
    surface = CornTokens.NeutralDarkSurface,
    onSurface = CornTokens.NeutralDarkText,
    surfaceVariant = CornTokens.NeutralDarkSurfaceHigh,
    onSurfaceVariant = CornTokens.NeutralDarkMuted,
    outline = CornTokens.NeutralDarkOutline,
    outlineVariant = Color(0xFF1E2128),
    error = BedrockColors.Danger
)

private val LightScheme = lightColorScheme(
    primary = CornTokens.AmberDark,
    onPrimary = Color.White,
    primaryContainer = CornTokens.AmberContainerLight,
    onPrimaryContainer = Color(0xFF332508),
    secondary = Color(0xFF565E6B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E7EC),
    onSecondaryContainer = Color(0xFF1A1D24),
    tertiary = Color(0xFF475569),
    background = CornTokens.NeutralLightBg,
    onBackground = CornTokens.NeutralLightText,
    surface = CornTokens.NeutralLightSurface,
    onSurface = CornTokens.NeutralLightText,
    surfaceVariant = CornTokens.NeutralLightSurfaceHigh,
    onSurfaceVariant = CornTokens.NeutralLightMuted,
    outline = CornTokens.NeutralLightOutline,
    outlineVariant = Color(0xFFE2E5EB),
    error = BedrockColors.Danger
)

// Crisp, disciplined desktop-client geometry (4dp standard, never puffy bubbles)
private val BedrockShapes = Shapes(
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp)
)

// Compact unified typography scale (zero oversized shouty headlines)
private val BedrockTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp
    ),
    titleLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Normal
    )
)

private fun parseHexColor(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)

private fun CustomThemeTokens.toColorScheme() = if (isDark) {
    darkColorScheme(
        primary = parseHexColor(primaryHex, BedrockColors.Emerald),
        onPrimary = Color.White,
        primaryContainer = parseHexColor(primaryHex, BedrockColors.Emerald).copy(alpha = 0.2f),
        onPrimaryContainer = parseHexColor(textHex, BedrockColors.DarkText),
        secondary = parseHexColor(secondaryHex, BedrockColors.Teal),
        onSecondary = Color.White,
        secondaryContainer = parseHexColor(secondaryHex, BedrockColors.Teal).copy(alpha = 0.2f),
        onSecondaryContainer = parseHexColor(textHex, BedrockColors.DarkText),
        background = parseHexColor(bgHex, BedrockColors.DarkBg),
        onBackground = parseHexColor(textHex, BedrockColors.DarkText),
        surface = parseHexColor(surfaceHex, BedrockColors.DarkSurface),
        onSurface = parseHexColor(textHex, BedrockColors.DarkText),
        surfaceVariant = parseHexColor(surfaceHighHex, BedrockColors.DarkSurfaceHigh),
        onSurfaceVariant = parseHexColor(mutedTextHex, BedrockColors.DarkTextMuted),
        outline = parseHexColor(outlineHex, BedrockColors.DarkOutline),
        outlineVariant = parseHexColor(outlineHex, BedrockColors.DarkOutline).copy(alpha = 0.6f),
        error = BedrockColors.Danger
    )
} else {
    lightColorScheme(
        primary = parseHexColor(primaryHex, BedrockColors.EmeraldDark),
        onPrimary = Color.White,
        primaryContainer = parseHexColor(primaryHex, BedrockColors.EmeraldDark).copy(alpha = 0.16f),
        onPrimaryContainer = parseHexColor(textHex, BedrockColors.LightText),
        secondary = parseHexColor(secondaryHex, Color(0xFF236E6C)),
        onSecondary = Color.White,
        secondaryContainer = parseHexColor(secondaryHex, Color(0xFF236E6C)).copy(alpha = 0.16f),
        onSecondaryContainer = parseHexColor(textHex, BedrockColors.LightText),
        background = parseHexColor(bgHex, BedrockColors.LightBg),
        onBackground = parseHexColor(textHex, BedrockColors.LightText),
        surface = parseHexColor(surfaceHex, BedrockColors.LightSurface),
        onSurface = parseHexColor(textHex, BedrockColors.LightText),
        surfaceVariant = parseHexColor(surfaceHighHex, BedrockColors.LightSurfaceHigh),
        onSurfaceVariant = parseHexColor(mutedTextHex, BedrockColors.LightTextMuted),
        outline = parseHexColor(outlineHex, BedrockColors.LightOutline),
        outlineVariant = parseHexColor(outlineHex, BedrockColors.LightOutline).copy(alpha = 0.6f),
        error = BedrockColors.Danger
    )
}

@Composable
fun BedrockCraftTheme(
    themeMode: AppThemeMode,
    customTheme: CustomThemeTokens? = null,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val shapes = if (customTheme != null) {
        val r = customTheme.cornerRadiusDp.coerceIn(2, 12)
        Shapes(
            small = RoundedCornerShape((r - 2).coerceAtLeast(2).dp),
            medium = RoundedCornerShape(r.dp),
            large = RoundedCornerShape((r + 2).coerceAtMost(12).dp),
            extraLarge = RoundedCornerShape((r + 4).coerceAtMost(14).dp)
        )
    } else BedrockShapes

    val scheme = customTheme?.toColorScheme() ?: if (dark) DarkScheme else LightScheme

    MaterialTheme(
        colorScheme = scheme,
        shapes = shapes,
        typography = BedrockTypography,
        content = content
    )
}
