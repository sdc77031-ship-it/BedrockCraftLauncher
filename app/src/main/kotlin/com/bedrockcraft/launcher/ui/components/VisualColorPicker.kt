package com.bedrockcraft.launcher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure visual color picker — ZERO `#` hex text or typing anywhere in the UI.
 * Features:
 * - 2D Saturation / Brightness touch pad
 * - Rainbow Hue bar
 * - Manual sliders: Saturation, Brightness (Value), Gamma curve (0.4..2.4), and RGB (0..255)
 * - Curated palettes: NEON, PASTEL, CLASSIC
 * - Emits `#RRGGBB` strictly internally for storage compatibility
 */
object ColorPalettePresets {
    val NEON = listOf(
        Color(0xFF00FF87), // Neon Mint
        Color(0xFF39FF14), // Electric Lime
        Color(0xFF00F5FF), // Neon Cyan
        Color(0xFF00A3FF), // Neon Blue
        Color(0xFFB517FF), // Neon Violet
        Color(0xFFFF2EE6), // Hot Pink
        Color(0xFFFF0055), // Neon Crimson
        Color(0xFFFF6B00), // Neon Orange
        Color(0xFFFFEA00)  // Neon Yellow
    )

    val PASTEL = listOf(
        Color(0xFFFFB3BA), // Soft Rose
        Color(0xFFFFDFBA), // Peach
        Color(0xFFFFFFBA), // Soft Butter
        Color(0xFFBAFFC9), // Pastel Mint
        Color(0xFFBAE1FF), // Sky Blue
        Color(0xFFD9B8FF), // Lavender
        Color(0xFFFFC8F0)  // Lilac Pink
    )

    val CLASSIC = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFD0D5DD),
        Color(0xFF6B7280),
        Color(0xFF1F9D55),
        Color(0xFF2D8482),
        Color(0xFF3B82F6),
        Color(0xFF8B5CF6),
        Color(0xFFE11D48),
        Color(0xFFF59E0B),
        Color(0xFF14161A),
        Color(0xFF000000)
    )
}

fun applyGammaToColor(color: Color, gamma: Float): Color {
    val g = gamma.coerceIn(0.4f, 2.4f)
    val inv = 1f / g
    return Color(
        red = color.red.coerceIn(0f, 1f).pow(inv),
        green = color.green.coerceIn(0f, 1f).pow(inv),
        blue = color.blue.coerceIn(0f, 1f).pow(inv),
        alpha = color.alpha
    )
}

fun colorToHexString(color: Color): String {
    val argb = color.toArgb() and 0xFFFFFF
    return String.format("#%06X", argb)
}

fun hexToColorSafe(hex: String, fallback: Color = Color(0xFF1F9D55)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

@Composable
fun VisualColorPicker(
    title: String,
    currentHex: String,
    onColorChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
    showGammaSlider: Boolean = true,
    showRgbToggle: Boolean = true
) {
    val initialColor = remember(currentHex) { hexToColorSafe(currentHex) }

    var hue by remember(currentHex.lowercase()) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(initialColor.toArgb(), arr)
        mutableFloatStateOf(arr[0])
    }
    var sat by remember(currentHex.lowercase()) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(initialColor.toArgb(), arr)
        mutableFloatStateOf(arr[1])
    }
    var value by remember(currentHex.lowercase()) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(initialColor.toArgb(), arr)
        mutableFloatStateOf(arr[2])
    }
    var gamma by remember { mutableFloatStateOf(1.0f) }
    var showRgb by remember { mutableStateOf(false) }

    fun currentOutputColor(): Color {
        val base = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
        return if (showGammaSlider) applyGammaToColor(base, gamma) else base
    }

    fun emit() {
        onColorChanged(colorToHexString(currentOutputColor()))
    }

    fun setFromRgb(r: Float, g: Float, b: Float) {
        val c = Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), arr)
        hue = arr[0]
        sat = arr[1]
        value = arr[2]
        gamma = 1.0f
        onColorChanged(colorToHexString(c))
    }

    fun pickColor(c: Color) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), arr)
        hue = arr[0]
        sat = arr[1]
        value = arr[2]
        gamma = 1.0f
        onColorChanged(colorToHexString(c))
    }

    val previewColor = remember(hue, sat, value, gamma, showGammaSlider) { currentOutputColor() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header + live swatch + optional RGB mode toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (showRgbToggle) {
                    Text(
                        text = if (showRgb) "HSV" else "RGB",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .border(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                            .clickable { showRgb = !showRgb }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(previewColor)
                        .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                )
            }
        }

        if (!showRgb) {
            // 2D Saturation x Brightness touch box
            val hueColor = remember(hue) { Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))) }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            sat = (pos.x / size.width.toFloat()).coerceIn(0f, 1f)
                            value = (1f - (pos.y / size.height.toFloat())).coerceIn(0f, 1f)
                            emit()
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            sat = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            value = (1f - (change.position.y / size.height.toFloat())).coerceIn(0f, 1f)
                            emit()
                        }
                    }
            ) {
                drawRect(brush = Brush.horizontalGradient(listOf(Color.White, hueColor)))
                drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val cx = sat * size.width
                val cy = (1f - value) * size.height
                drawCircle(Color.White, radius = 7.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
                drawCircle(Color.Black, radius = 8.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
            }

            // Rainbow Hue bar
            val rainbow = remember {
                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            hue = ((pos.x / size.width.toFloat()) * 360f).coerceIn(0f, 359.9f)
                            emit()
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            hue = ((change.position.x / size.width.toFloat()) * 360f).coerceIn(0f, 359.9f)
                            emit()
                        }
                    }
            ) {
                drawRect(brush = Brush.horizontalGradient(rainbow))
                val hx = (hue / 360f) * size.width
                drawLine(Color.White, Offset(hx, 0f), Offset(hx, size.height), strokeWidth = 2.5.dp.toPx())
                drawLine(Color.Black, Offset(hx, 0f), Offset(hx, size.height), strokeWidth = 0.8.dp.toPx())
            }

            // Manual Saturation slider
            ColorSliderRow("Saturation", "${(sat * 100).roundToInt()}%", sat, 0f..1f) { sat = it; emit() }

            // Manual Brightness slider
            ColorSliderRow("Brightness", "${(value * 100).roundToInt()}%", value, 0f..1f) { value = it; emit() }

            // Manual Gamma curve slider
            if (showGammaSlider) {
                ColorSliderRow("Gamma", String.format("%.1f", gamma), gamma, 0.4f..2.4f) { gamma = it; emit() }
            }
        } else {
            // Manual RGB sliders (0..255, zero hex)
            ColorSliderRow("Red", "${(previewColor.red * 255).roundToInt()}", previewColor.red, 0f..1f) {
                setFromRgb(it, previewColor.green, previewColor.blue)
            }
            ColorSliderRow("Green", "${(previewColor.green * 255).roundToInt()}", previewColor.green, 0f..1f) {
                setFromRgb(previewColor.red, it, previewColor.blue)
            }
            ColorSliderRow("Blue", "${(previewColor.blue * 255).roundToInt()}", previewColor.blue, 0f..1f) {
                setFromRgb(previewColor.red, previewColor.green, it)
            }
            if (showGammaSlider) {
                ColorSliderRow("Gamma", String.format("%.1f", gamma), gamma, 0.4f..2.4f) { gamma = it; emit() }
            }
        }

        // Neon palette row
        PaletteRow("NEON", ColorPalettePresets.NEON, ::pickColor)
        // Pastel palette row
        PaletteRow("PASTEL", ColorPalettePresets.PASTEL, ::pickColor)
        // Classic palette row
        PaletteRow("CLASSIC", ColorPalettePresets.CLASSIC, ::pickColor)
    }
}

@Composable
private fun ColorSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f).height(20.dp)
        )
        Text(valueLabel, fontSize = 10.sp, modifier = Modifier.width(34.dp))
    }
}

@Composable
private fun PaletteRow(
    label: String,
    colors: List<Color>,
    onPick: (Color) -> Unit
) {
    Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        colors.forEach { c ->
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(c)
                    .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                    .clickable { onPick(c) }
            )
        }
    }
}
