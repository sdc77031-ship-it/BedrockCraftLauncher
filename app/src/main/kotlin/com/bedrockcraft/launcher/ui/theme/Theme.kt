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

object BedrockColors {
    // Restraint-first Minecraft green + subtle muted teal
    val Emerald = Color(0xFF22A959)
    val EmeraldBright = Color(0xFF2EC46A)
    val EmeraldDark = Color(0xFF198544)
    val Teal = Color(0xFF319795)
    val TealGlow = Color(0xFF4FB5A8)
    val Danger = Color(0xFFE05252)
    val Warning = Color(0xFFE0A43B)
    val Info = Color(0xFF5CA8DC)

    // Authentic deep matte obsidian gaming palette (Prism / Steam / LeviLauncher feel)
    val DarkBg = Color(0xFF0B0D10)
    val DarkSurface = Color(0xFF12151A)
    val DarkSurfaceHigh = Color(0xFF1A1E25)
    val DarkSurfaceElevated = Color(0xFF21262F)
    val DarkOutline = Color(0xFF232830)
    val DarkText = Color(0xFFECEFF4)
    val DarkTextMuted = Color(0xFF8B949E)

    // Clean light palette
    val LightBg = Color(0xFFF2F4F7)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceHigh = Color(0xFFE9ECEF)
    val LightOutline = Color(0xFFD0D7DE)
    val LightText = Color(0xFF14171A)
    val LightTextMuted = Color(0xFF57606A)
}

private val DarkScheme = darkColorScheme(
    primary = BedrockColors.EmeraldBright,
    onPrimary = Color(0xFF061B0E),
    primaryContainer = Color(0xFF14281D),
    onPrimaryContainer = Color(0xFFBFEFD1),
    secondary = BedrockColors.Teal,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF162426),
    onSecondaryContainer = Color(0xFFB2DFDB),
    tertiary = Color(0xFFCBD5DF),
    background = BedrockColors.DarkBg,
    onBackground = BedrockColors.DarkText,
    surface = BedrockColors.DarkSurface,
    onSurface = BedrockColors.DarkText,
    surfaceVariant = BedrockColors.DarkSurfaceHigh,
    onSurfaceVariant = BedrockColors.DarkTextMuted,
    outline = BedrockColors.DarkOutline,
    outlineVariant = Color(0xFF1B1F26),
    error = BedrockColors.Danger
)

private val LightScheme = lightColorScheme(
    primary = BedrockColors.EmeraldDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDF5E6),
    onPrimaryContainer = Color(0xFF0A331A),
    secondary = Color(0xFF23726E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6EEEC),
    onSecondaryContainer = Color(0xFF0B2F2D),
    tertiary = Color(0xFF475569),
    background = BedrockColors.LightBg,
    onBackground = BedrockColors.LightText,
    surface = BedrockColors.LightSurface,
    onSurface = BedrockColors.LightText,
    surfaceVariant = BedrockColors.LightSurfaceHigh,
    onSurfaceVariant = BedrockColors.LightTextMuted,
    outline = BedrockColors.LightOutline,
    outlineVariant = Color(0xFFE3E7EC),
    error = BedrockColors.Danger
)

private val BedrockShapes = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp)
)

private val BedrockTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 18.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelLarge = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Normal
    )
)

private fun parseHexColor(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)

private fun CustomThemeTokens.toColorScheme() = if (isDark) {
    darkColorScheme(
        primary = parseHexColor(primaryHex, BedrockColors.EmeraldBright),
        onPrimary = Color(0xFF071F10),
        primaryContainer = parseHexColor(primaryHex, BedrockColors.EmeraldBright).copy(alpha = 0.2f),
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
        secondary = parseHexColor(secondaryHex, Color(0xFF23726E)),
        onSecondary = Color.White,
        secondaryContainer = parseHexColor(secondaryHex, Color(0xFF23726E)).copy(alpha = 0.16f),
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
        val r = customTheme.cornerRadiusDp.coerceIn(4, 24)
        Shapes(
            small = RoundedCornerShape((r - 6).coerceAtLeast(2).dp),
            medium = RoundedCornerShape((r - 2).coerceAtLeast(4).dp),
            large = RoundedCornerShape(r.dp),
            extraLarge = RoundedCornerShape((r + 4).coerceAtMost(28).dp)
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
