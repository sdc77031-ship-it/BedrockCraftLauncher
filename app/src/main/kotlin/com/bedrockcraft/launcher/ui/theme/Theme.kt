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
 * Strict 4dp spacing grid, flat neutral dark palette, single muted amber accent (#C9943A).
 */
object CornSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
}

object CornRadii {
    val badge = 6.dp
    val control = 8.dp
    val container = 10.dp
}

object CornTokens {
    val BorderWidth = 1.dp
    val RowHeight = 52.dp

    val Amber = Color(0xFFC9943A)
    val AmberBright = Color(0xFFC9943A)
    val AmberPressed = Color(0xFFAD7E2F)
    val AmberDark = Color(0xFF9E7326)
    val OnAccent = Color(0xFF12100A)
    val AmberContainerDark = Color(0xFF282115)
    val AmberContainerLight = Color(0xFFF3E6CA)

    val NeutralDarkBg = Color(0xFF0E0F11)
    val NeutralDarkSidebar = Color(0xFF0E0F11)
    val NeutralDarkSurface = Color(0xFF16181B)
    val NeutralDarkSurfaceHigh = Color(0xFF1F2227)
    val NeutralDarkSurfaceElevated = Color(0xFF1F2227)
    val NeutralDarkDivider = Color(0xFF23262C)
    val NeutralDarkOutline = Color(0xFF2C3037)
    val NeutralDarkText = Color(0xFFE6E8EC)
    val NeutralDarkSecondary = Color(0xFF949AA6)
    val NeutralDarkMuted = Color(0xFF606672)

    val StatusSuccess = Color(0xFF4E9A68)
    val StatusWarning = Color(0xFFC48F3B)
    val StatusError = Color(0xFFC25959)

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
    val EmeraldBright = CornTokens.Amber
    val EmeraldDark = CornTokens.AmberDark
    val Teal = CornTokens.NeutralDarkSecondary
    val TealGlow = CornTokens.NeutralDarkSecondary
    val Success = CornTokens.StatusSuccess
    val Danger = CornTokens.StatusError
    val Warning = CornTokens.StatusWarning
    val Info = CornTokens.NeutralDarkMuted

    // Neutral charcoal surfaces
    val DarkBg = CornTokens.NeutralDarkBg
    val DarkSidebar = CornTokens.NeutralDarkSidebar
    val DarkSurface = CornTokens.NeutralDarkSurface
    val DarkSurfaceHigh = CornTokens.NeutralDarkSurfaceHigh
    val DarkSurfaceElevated = CornTokens.NeutralDarkSurfaceElevated
    val DarkOutline = CornTokens.NeutralDarkOutline
    val DarkDivider = CornTokens.NeutralDarkDivider
    val DarkText = CornTokens.NeutralDarkText
    val DarkTextMuted = CornTokens.NeutralDarkSecondary
    val DarkTextDim = CornTokens.NeutralDarkMuted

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
    onPrimary = CornTokens.OnAccent,
    primaryContainer = CornTokens.AmberContainerDark,
    onPrimaryContainer = CornTokens.NeutralDarkText,
    secondary = CornTokens.NeutralDarkSecondary,
    onSecondary = CornTokens.NeutralDarkBg,
    secondaryContainer = CornTokens.NeutralDarkSurfaceHigh,
    onSecondaryContainer = CornTokens.NeutralDarkText,
    tertiary = CornTokens.NeutralDarkMuted,
    background = CornTokens.NeutralDarkBg,
    onBackground = CornTokens.NeutralDarkText,
    surface = CornTokens.NeutralDarkSurface,
    onSurface = CornTokens.NeutralDarkText,
    surfaceVariant = CornTokens.NeutralDarkSurfaceHigh,
    onSurfaceVariant = CornTokens.NeutralDarkSecondary,
    outline = CornTokens.NeutralDarkOutline,
    outlineVariant = CornTokens.NeutralDarkDivider,
    error = CornTokens.StatusError
)

private val LightScheme = lightColorScheme(
    primary = CornTokens.AmberDark,
    onPrimary = Color.White,
    primaryContainer = CornTokens.AmberContainerLight,
    onPrimaryContainer = CornTokens.NeutralLightText,
    secondary = CornTokens.NeutralLightMuted,
    onSecondary = Color.White,
    secondaryContainer = CornTokens.NeutralLightSurfaceHigh,
    onSecondaryContainer = CornTokens.NeutralLightText,
    tertiary = CornTokens.NeutralLightMuted,
    background = CornTokens.NeutralLightBg,
    onBackground = CornTokens.NeutralLightText,
    surface = CornTokens.NeutralLightSurface,
    onSurface = CornTokens.NeutralLightText,
    surfaceVariant = CornTokens.NeutralLightSurfaceHigh,
    onSurfaceVariant = CornTokens.NeutralLightMuted,
    outline = CornTokens.NeutralLightOutline,
    outlineVariant = CornTokens.NeutralLightOutline,
    error = CornTokens.StatusError
)

// Unified flat geometry: 6dp badges, 8dp controls/buttons/inputs, 10dp containers/dialogs (ceiling)
private val BedrockShapes = Shapes(
    small = RoundedCornerShape(CornRadii.badge),
    medium = RoundedCornerShape(CornRadii.control),
    large = RoundedCornerShape(CornRadii.container),
    extraLarge = RoundedCornerShape(CornRadii.container)
)

// Single system sans-serif scale: 18-20sp screen, 12-13sp section, 14-15sp row, 12sp meta
private val BedrockTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    )
)

private fun parseHexColor(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)

private fun CustomThemeTokens.toColorScheme() = if (isDark) {
    darkColorScheme(
        primary = parseHexColor(primaryHex, CornTokens.Amber),
        onPrimary = CornTokens.OnAccent,
        primaryContainer = CornTokens.NeutralDarkSurfaceHigh,
        onPrimaryContainer = parseHexColor(textHex, CornTokens.NeutralDarkText),
        secondary = parseHexColor(secondaryHex, CornTokens.NeutralDarkSecondary),
        onSecondary = CornTokens.NeutralDarkBg,
        secondaryContainer = CornTokens.NeutralDarkSurfaceHigh,
        onSecondaryContainer = parseHexColor(textHex, CornTokens.NeutralDarkText),
        background = parseHexColor(bgHex, CornTokens.NeutralDarkBg),
        onBackground = parseHexColor(textHex, CornTokens.NeutralDarkText),
        surface = parseHexColor(surfaceHex, CornTokens.NeutralDarkSurface),
        onSurface = parseHexColor(textHex, CornTokens.NeutralDarkText),
        surfaceVariant = parseHexColor(surfaceHighHex, CornTokens.NeutralDarkSurfaceHigh),
        onSurfaceVariant = parseHexColor(mutedTextHex, CornTokens.NeutralDarkSecondary),
        outline = parseHexColor(outlineHex, CornTokens.NeutralDarkOutline),
        outlineVariant = CornTokens.NeutralDarkDivider,
        error = CornTokens.StatusError
    )
} else {
    lightColorScheme(
        primary = parseHexColor(primaryHex, CornTokens.AmberDark),
        onPrimary = Color.White,
        primaryContainer = CornTokens.NeutralLightSurfaceHigh,
        onPrimaryContainer = parseHexColor(textHex, CornTokens.NeutralLightText),
        secondary = parseHexColor(secondaryHex, CornTokens.NeutralLightMuted),
        onSecondary = Color.White,
        secondaryContainer = CornTokens.NeutralLightSurfaceHigh,
        onSecondaryContainer = parseHexColor(textHex, CornTokens.NeutralLightText),
        background = parseHexColor(bgHex, CornTokens.NeutralLightBg),
        onBackground = parseHexColor(textHex, CornTokens.NeutralLightText),
        surface = parseHexColor(surfaceHex, CornTokens.NeutralLightSurface),
        onSurface = parseHexColor(textHex, CornTokens.NeutralLightText),
        surfaceVariant = parseHexColor(surfaceHighHex, CornTokens.NeutralLightSurfaceHigh),
        onSurfaceVariant = parseHexColor(mutedTextHex, CornTokens.NeutralLightMuted),
        outline = parseHexColor(outlineHex, CornTokens.NeutralLightOutline),
        outlineVariant = CornTokens.NeutralLightOutline,
        error = CornTokens.StatusError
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
        val r = customTheme.cornerRadiusDp.coerceIn(4, 10)
        Shapes(
            small = RoundedCornerShape((r - 2).coerceAtLeast(4).dp),
            medium = RoundedCornerShape(r.coerceAtMost(8).dp),
            large = RoundedCornerShape(r.dp),
            extraLarge = RoundedCornerShape(r.dp)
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
