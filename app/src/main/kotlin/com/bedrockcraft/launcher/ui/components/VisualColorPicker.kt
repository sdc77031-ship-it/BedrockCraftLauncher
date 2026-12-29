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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Visual color picker with stable drag state (no HSV feedback loop or double-gamma jump):
 * - Separates local interactive HSV/gamma state from incoming `currentHex` round-trips
 * - Guarantees final commit via `onColorCommitted` / `onValueChangeFinished`
 * - Uses `rememberUpdatedState` inside gesture handlers so closures are never stale
 * - Zero `#` hex typing anywhere in the UI; emits `#RRGGBB` internally for storage
 */
object ColorPalettePresets {
    val NEON = listOf(
        Color(0xFF00FF87),
        Color(0xFF39FF14),
        Color(0xFF00F5FF),
        Color(0xFF00A3FF),
        Color(0xFFB517FF),
        Color(0xFFFF2EE6),
        Color(0xFFFF0055),
        Color(0xFFFF6B00),
        Color(0xFFFFEA00)
    )

    val PASTEL = listOf(
        Color(0xFFFFB3BA),
        Color(0xFFFFDFBA),
        Color(0xFFFFFFBA),
        Color(0xFFBAFFC9),
        Color(0xFFBAE1FF),
        Color(0xFFD9B8FF),
        Color(0xFFFFC8F0)
    )

    val CLASSIC = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFD0D5DD),
        Color(0xFF6B7280),
        Color(0xFFD4A03E), // Corn amber accent
        Color(0xFF3C8527),
        Color(0xFF4B8FBE),
        Color(0xFF8B5CF6),
        Color(0xFFC94A4A),
        Color(0xFF1C1F25),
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

fun hexToColorSafe(hex: String, fallback: Color = Color(0xFFD4A03E)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

@Composable
fun VisualColorPicker(
    title: String,
    currentHex: String,
    onColorChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
    showGammaSlider: Boolean = true,
    showRgbToggle: Boolean = true,
    defaultHex: String? = null,
    onColorCommitted: ((String) -> Unit)? = null
) {
    val initArr = remember {
        val c = hexToColorSafe(currentHex)
        FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(initArr[0]) }
    var sat by remember { mutableFloatStateOf(initArr[1]) }
    var value by remember { mutableFloatStateOf(initArr[2]) }
    var gamma by remember { mutableFloatStateOf(1.0f) }
    var showRgb by remember { mutableStateOf(false) }

    // Tracks the last hex we emitted ourselves so parent round-trips never reset HSV/gamma
    var lastEmittedHex by remember { mutableStateOf(currentHex.uppercase()) }

    LaunchedEffect(currentHex) {
        val normalized = currentHex.trim().uppercase()
        if (normalized != lastEmittedHex) {
            val c = hexToColorSafe(normalized)
            val arr = FloatArray(3)
            android.graphics.Color.colorToHSV(c.toArgb(), arr)
            hue = arr[0]
            sat = arr[1]
            value = arr[2]
            gamma = 1.0f
            lastEmittedHex = normalized
        }
    }

    val latestOnChanged by rememberUpdatedState(onColorChanged)
    val latestOnCommitted by rememberUpdatedState(onColorCommitted)

    fun computeOutput(h: Float, s: Float, v: Float, g: Float): Color {
        val base = Color(android.graphics.Color.HSVToColor(floatArrayOf(h.coerceIn(0f, 359.9f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))
        return if (showGammaSlider) applyGammaToColor(base, g) else base
    }

    fun emit(commit: Boolean = false) {
        val hex = colorToHexString(computeOutput(hue, sat, value, gamma))
        lastEmittedHex = hex.uppercase()
        latestOnChanged(hex)
        if (commit) latestOnCommitted?.invoke(hex)
    }

    fun setFromRgb(r: Float, g: Float, b: Float, commit: Boolean = false) {
        val c = Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), arr)
        hue = arr[0]
        sat = arr[1]
        value = arr[2]
        gamma = 1.0f
        val hex = colorToHexString(c)
        lastEmittedHex = hex.uppercase()
        latestOnChanged(hex)
        if (commit) latestOnCommitted?.invoke(hex)
    }

    fun pickColor(c: Color) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), arr)
        hue = arr[0]
        sat = arr[1]
        value = arr[2]
        gamma = 1.0f
        val hex = colorToHexString(c)
        lastEmittedHex = hex.uppercase()
        latestOnChanged(hex)
        latestOnCommitted?.invoke(hex)
    }

    val previewColor = remember(hue, sat, value, gamma, showGammaSlider) {
        computeOutput(hue, sat, value, gamma)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (defaultHex != null) {
                    Text(
                        text = "Reset",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .border(0.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                            .clickable { pickColor(hexToColorSafe(defaultHex)) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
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
                        .width(42.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(previewColor)
                        .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                )
            }
        }

        if (!showRgb) {
            val hueColor = remember(hue) { Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))) }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                    .pointerInput(showGammaSlider) {
                        detectTapGestures { pos ->
                            sat = (pos.x / size.width.toFloat()).coerceIn(0f, 1f)
                            value = (1f - (pos.y / size.height.toFloat())).coerceIn(0f, 1f)
                            emit(commit = true)
                        }
                    }
                    .pointerInput(showGammaSlider) {
                        detectDragGestures(
                            onDragEnd = { emit(commit = true) },
                            onDragCancel = { emit(commit = true) }
                        ) { change, _ ->
                            change.consume()
                            sat = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            value = (1f - (change.position.y / size.height.toFloat())).coerceIn(0f, 1f)
                            emit(commit = false)
                        }
                    }
            ) {
                drawRect(brush = Brush.horizontalGradient(listOf(Color.White, hueColor)))
                drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val cx = sat * size.width
                val cy = (1f - value) * size.height
                drawCircle(Color.White, radius = 7.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
                drawCircle(Color.Black, radius = 8.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 0.8.dp.toPx()))
            }

            val rainbow = remember {
                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                    .pointerInput(showGammaSlider) {
                        detectTapGestures { pos ->
                            hue = ((pos.x / size.width.toFloat()) * 360f).coerceIn(0f, 359.9f)
                            emit(commit = true)
                        }
                    }
                    .pointerInput(showGammaSlider) {
                        detectDragGestures(
                            onDragEnd = { emit(commit = true) },
                            onDragCancel = { emit(commit = true) }
                        ) { change, _ ->
                            change.consume()
                            hue = ((change.position.x / size.width.toFloat()) * 360f).coerceIn(0f, 359.9f)
                            emit(commit = false)
                        }
                    }
            ) {
                drawRect(brush = Brush.horizontalGradient(rainbow))
                val hx = (hue / 360f) * size.width
                drawLine(Color.White, Offset(hx, 0f), Offset(hx, size.height), strokeWidth = 2.5.dp.toPx())
                drawLine(Color.Black, Offset(hx, 0f), Offset(hx, size.height), strokeWidth = 0.8.dp.toPx())
            }

            ColorSliderRow("Saturation", "${(sat * 100).roundToInt()}%", sat, 0f..1f, onFinish = { emit(true) }) {
                sat = it; emit(false)
            }
            ColorSliderRow("Brightness", "${(value * 100).roundToInt()}%", value, 0f..1f, onFinish = { emit(true) }) {
                value = it; emit(false)
            }
            if (showGammaSlider) {
                ColorSliderRow("Gamma", String.format("%.1f", gamma), gamma, 0.4f..2.4f, onFinish = { emit(true) }) {
                    gamma = it; emit(false)
                }
            }
        } else {
            ColorSliderRow("Red", "${(previewColor.red * 255).roundToInt()}", previewColor.red, 0f..1f, onFinish = { emit(true) }) {
                setFromRgb(it, previewColor.green, previewColor.blue)
            }
            ColorSliderRow("Green", "${(previewColor.green * 255).roundToInt()}", previewColor.green, 0f..1f, onFinish = { emit(true) }) {
                setFromRgb(previewColor.red, it, previewColor.blue)
            }
            ColorSliderRow("Blue", "${(previewColor.blue * 255).roundToInt()}", previewColor.blue, 0f..1f, onFinish = { emit(true) }) {
                setFromRgb(previewColor.red, previewColor.green, it)
            }
            if (showGammaSlider) {
                ColorSliderRow("Gamma", String.format("%.1f", gamma), gamma, 0.4f..2.4f, onFinish = { emit(true) }) {
                    gamma = it; emit(false)
                }
            }
        }

        PaletteRow("CLASSIC", ColorPalettePresets.CLASSIC, ::pickColor)
        PaletteRow("PASTEL", ColorPalettePresets.PASTEL, ::pickColor)
        PaletteRow("NEON", ColorPalettePresets.NEON, ::pickColor)
    }
}

@Composable
private fun ColorSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onFinish: () -> Unit,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onFinish,
            valueRange = range,
            modifier = Modifier.weight(1f).height(20.dp)
        )
        Text(
            valueLabel,
            style = TextStyle(fontSize = 10.sp, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(34.dp)
        )
    }
}

@Composable
private fun PaletteRow(
    label: String,
    colors: List<Color>,
    onPick: (Color) -> Unit
) {
    Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
