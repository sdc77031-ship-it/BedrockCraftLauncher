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
    // Restrained Minecraft client palette (Prism / Modrinth / LeviLauncher)
    val Emerald = Color(0xFF1F9D55)
    val EmeraldBright = Color(0xFF23AE5F)
    val EmeraldDark = Color(0xFF187C43)
    val Teal = Color(0xFF2D8482)
    val TealGlow = Color(0xFF3E9C9A)
    val Danger = Color(0xFFC94A4A)
    val Warning = Color(0xFFC78D2E)
    val Info = Color(0xFF4B8FBE)

    // Neutral slate-charcoal desktop client surfaces (zero neon / zero pure black glare)
    val DarkBg = Color(0xFF0F1013)
    val DarkSidebar = Color(0xFF14161A)
    val DarkSurface = Color(0xFF15171C)
    val DarkSurfaceHigh = Color(0xFF1C1F26)
    val DarkSurfaceElevated = Color(0xFF232730)
    val DarkOutline = Color(0xFF242830)
    val DarkText = Color(0xFFE6E8EC)
    val DarkTextMuted = Color(0xFF8F96A3)

    // Neutral clean light palette
    val LightBg = Color(0xFFF3F4F6)
    val LightSidebar = Color(0xFFEAECEF)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceHigh = Color(0xFFECEEF1)
    val LightOutline = Color(0xFFD0D5DD)
    val LightText = Color(0xFF14171A)
    val LightTextMuted = Color(0xFF5A6270)
}

private val DarkScheme = darkColorScheme(
    primary = BedrockColors.Emerald,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF162A1F),
    onPrimaryContainer = Color(0xFFC8EBD5),
    secondary = BedrockColors.Teal,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF172526),
    onSecondaryContainer = Color(0xFFBBDEDE),
    tertiary = Color(0xFFB5BDC9),
    background = BedrockColors.DarkBg,
    onBackground = BedrockColors.DarkText,
    surface = BedrockColors.DarkSurface,
    onSurface = BedrockColors.DarkText,
    surfaceVariant = BedrockColors.DarkSurfaceHigh,
    onSurfaceVariant = BedrockColors.DarkTextMuted,
    outline = BedrockColors.DarkOutline,
    outlineVariant = Color(0xFF1C1F26),
    error = BedrockColors.Danger
)

private val LightScheme = lightColorScheme(
    primary = BedrockColors.EmeraldDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCF2E5),
    onPrimaryContainer = Color(0xFF0A331A),
    secondary = Color(0xFF236E6C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8ECEB),
    onSecondaryContainer = Color(0xFF0B2F2D),
    tertiary = Color(0xFF475569),
    background = BedrockColors.LightBg,
    onBackground = BedrockColors.LightText,
    surface = BedrockColors.LightSurface,
    onSurface = BedrockColors.LightText,
    surfaceVariant = BedrockColors.LightSurfaceHigh,
    onSurfaceVariant = BedrockColors.LightTextMuted,
    outline = BedrockColors.LightOutline,
    outlineVariant = Color(0xFFE3E6EA),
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
