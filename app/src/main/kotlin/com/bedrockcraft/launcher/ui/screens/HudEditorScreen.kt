package com.bedrockcraft.launcher.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.core.common.AppearanceStore
import com.bedrockcraft.launcher.core.model.AppearanceProfile
import com.bedrockcraft.launcher.core.model.BackgroundScaleMode
import com.bedrockcraft.launcher.core.model.HudFontFamily
import com.bedrockcraft.launcher.core.model.HudShapeType
import com.bedrockcraft.launcher.core.model.HudWidgetConfig
import com.bedrockcraft.launcher.core.model.HudWidgetType
import com.bedrockcraft.launcher.ui.components.Media3VideoSurface
import com.bedrockcraft.launcher.ui.components.toContentScale
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val HUD_PALETTE = listOf(
    "#F1F5F9", "#2EC46A", "#319795", "#5CA8DC", "#E0A43B", "#E05252", "#A78BFA", "#10141A", "#000000"
)

@Composable
fun HudEditorScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val profiles by vm.appearanceProfiles.collectAsStateWithLifecycle()
    val activeProfile = remember(profiles) {
        profiles.firstOrNull { it.isActive } ?: profiles.firstOrNull() ?: AppearanceStore.presetMinimal()
    }

    var selectedId by remember(activeProfile.id) { mutableStateOf(activeProfile.hudWidgets.firstOrNull()?.id) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showGuideX by remember { mutableStateOf(false) }
    var showGuideY by remember { mutableStateOf(false) }

    val selectedWidget = activeProfile.hudWidgets.firstOrNull { it.id == selectedId }
    val density = LocalDensity.current

    fun saveProfile(transform: (AppearanceProfile) -> AppearanceProfile) {
        vm.saveAppearanceProfile(transform(activeProfile))
    }

    fun updateWidget(id: String, transform: (HudWidgetConfig) -> HudWidgetConfig) {
        saveProfile { p ->
            p.copy(hudWidgets = p.hudWidgets.map { if (it.id == id) transform(it) else it })
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = selectedId ?: return@rememberLauncherForActivityResult
        if (uri != null) vm.importHudWidgetMedia(id, uri, isVideo = false)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = selectedId ?: return@rememberLauncherForActivityResult
        if (uri != null) vm.importHudWidgetMedia(id, uri, isVideo = true)
    }
    val fileImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = selectedId ?: return@rememberLauncherForActivityResult
        if (uri != null) vm.importHudWidgetMedia(id, uri, isVideo = false)
    }
    val fileVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = selectedId ?: return@rememberLauncherForActivityResult
        if (uri != null) vm.importHudWidgetMedia(id, uri, isVideo = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
    ) {
        // Slim gaming top bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Custom HUD Editor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "${activeProfile.name} · In-window MinecraftHostActivity renderer",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { saveProfile { it.copy(showGrid = !it.showGrid) } }) {
                Icon(
                    Icons.Rounded.GridOn,
                    contentDescription = "Grid",
                    tint = if (activeProfile.showGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Widget", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

        // Compact live landscape HUD canvas (drag widgets anywhere!)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0A0D10))
                .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
        ) {
            val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val gridPx = with(density) { activeProfile.gridSizeDp.dp.toPx() }.coerceAtLeast(12f)

            // Grid & Center alignment guides
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (activeProfile.showGrid) {
                    var x = 0f
                    while (x <= size.width) {
                        drawLine(Color(0x18FFFFFF), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        x += gridPx
                    }
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(Color(0x18FFFFFF), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += gridPx
                    }
                }
                if (showGuideX) {
                    drawLine(BedrockColors.EmeraldBright, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = 1.6f)
                }
                if (showGuideY) {
                    drawLine(BedrockColors.EmeraldBright, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = 1.6f)
                }
            }

            // Preview watermark
            Text(
                "16:9 IN-GAME PREVIEW",
                fontSize = 9.sp,
                color = Color(0x33FFFFFF),
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
            )

            // Render every enabled widget with live drag
            activeProfile.hudWidgets.filter { it.enabled }.forEach { widget ->
                val isSelected = widget.id == selectedId
                val wPx = with(density) { (widget.widthDp * widget.scale).dp.toPx() }
                val hPx = with(density) { (widget.heightDp * widget.scale).dp.toPx() }
                val maxX = (canvasW - wPx).coerceAtLeast(1f)
                val maxY = (canvasH - hPx).coerceAtLeast(1f)
                val xPx = (widget.xFraction.coerceIn(0f, 1f) * maxX)
                val yPx = (widget.yFraction.coerceIn(0f, 1f) * maxY)

                Box(
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                        .width((widget.widthDp * widget.scale).dp)
                        .height((widget.heightDp * widget.scale).dp)
                        .graphicsLayer {
                            alpha = widget.opacity.coerceIn(0.1f, 1f)
                            rotationZ = widget.rotationDeg
                        }
                        .then(
                            if (isSelected) Modifier.border(1.5.dp, BedrockColors.EmeraldBright, RoundedCornerShape(widget.cornerRadiusDp.dp))
                            else Modifier
                        )
                        .clickable { selectedId = widget.id }
                        .pointerInput(widget.id, activeProfile.snapToGrid, activeProfile.gridSizeDp) {
                            detectDragGestures(
                                onDragStart = { selectedId = widget.id },
                                onDragEnd = {
                                    showGuideX = false
                                    showGuideY = false
                                },
                                onDragCancel = {
                                    showGuideX = false
                                    showGuideY = false
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val cur = activeProfile.hudWidgets.firstOrNull { it.id == widget.id } ?: return@detectDragGestures
                                    var nx = (cur.xFraction * maxX) + dragAmount.x
                                    var ny = (cur.yFraction * maxY) + dragAmount.y

                                    val centerX = nx + wPx / 2f
                                    val centerY = ny + hPx / 2f
                                    showGuideX = abs(centerX - canvasW / 2f) < 10f
                                    showGuideY = abs(centerY - canvasH / 2f) < 10f
                                    if (showGuideX) nx = canvasW / 2f - wPx / 2f
                                    if (showGuideY) ny = canvasH / 2f - hPx / 2f

                                    if (activeProfile.snapToGrid && !showGuideX && !showGuideY) {
                                        val step = gridPx
                                        nx = (nx / step).roundToInt() * step
                                        ny = (ny / step).roundToInt() * step
                                    }

                                    val newXf = (nx.coerceIn(0f, maxX) / maxX).coerceIn(0f, 1f)
                                    val newYf = (ny.coerceIn(0f, maxY) / maxY).coerceIn(0f, 1f)
                                    updateWidget(widget.id) { it.copy(xFraction = newXf, yFraction = newYf) }
                                }
                            )
                        }
                ) {
                    HudWidgetPreview(widget = widget)
                }
            }
        }

        // Toolbar: Profile switch, HUD toggle, Snap-to-grid, Widget pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MinimalChip(
                label = if (activeProfile.showInGameHud) "HUD: ON" else "HUD: OFF",
                selected = activeProfile.showInGameHud,
                onClick = { saveProfile { it.copy(showInGameHud = !it.showInGameHud) } }
            )
            MinimalChip(
                label = if (activeProfile.snapToGrid) "Snap: ON" else "Snap: OFF",
                selected = activeProfile.snapToGrid,
                onClick = { saveProfile { it.copy(snapToGrid = !it.snapToGrid) } }
            )
            profiles.forEach { prof ->
                MinimalChip(
                    label = prof.name,
                    selected = prof.id == activeProfile.id,
                    onClick = { vm.selectAppearanceProfile(prof.id) }
                )
            }
        }

        // Widget chips strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            activeProfile.hudWidgets.forEach { w ->
                MinimalChip(
                    label = if (w.enabled) w.type.shortTag else "${w.type.shortTag} (off)",
                    selected = w.id == selectedId,
                    onClick = { selectedId = w.id }
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

        // Inspector panel for selected widget
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    "Note: Preview matches the real in-window HUD drawn inside MinecraftHostActivity (no TYPE_APPLICATION_OVERLAY). FPS/CPS/Clock/Timer/Images/Videos are live; Coordinates require a BDS Script Bridge or native hook.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (selectedWidget == null) {
                item {
                    OutlinedButton(onClick = { showAddDialog = true }, shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add HUD Element")
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${selectedWidget.type.label} (${(selectedWidget.xFraction * 100).roundToInt()}%, ${(selectedWidget.yFraction * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = selectedWidget.enabled,
                                onCheckedChange = { en -> updateWidget(selectedWidget.id) { it.copy(enabled = en) } }
                            )
                            IconButton(onClick = {
                                saveProfile { p -> p.copy(hudWidgets = p.hudWidgets.filterNot { it.id == selectedWidget.id }) }
                                selectedId = activeProfile.hudWidgets.firstOrNull { it.id != selectedWidget.id }?.id
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = BedrockColors.Danger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Custom Text field
                if (selectedWidget.type == HudWidgetType.CUSTOM_TEXT) {
                    item {
                        OutlinedTextField(
                            value = selectedWidget.customText,
                            onValueChange = { txt -> updateWidget(selectedWidget.id) { it.copy(customText = txt.take(64)) } },
                            label = { Text("Text") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Shape picker
                if (selectedWidget.type == HudWidgetType.SHAPE) {
                    item {
                        Text("SHAPE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HudShapeType.entries.forEach { st ->
                                MinimalChip(
                                    label = st.label,
                                    selected = selectedWidget.shapeType == st,
                                    onClick = { updateWidget(selectedWidget.id) { it.copy(shapeType = st) } }
                                )
                            }
                        }
                    }
                }

                // Image / Video Widget Media Controls
                if (selectedWidget.type == HudWidgetType.IMAGE_WIDGET || selectedWidget.type == HudWidgetType.VIDEO_WIDGET) {
                    val isVideo = selectedWidget.type == HudWidgetType.VIDEO_WIDGET
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (isVideo) videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                    else imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(if (isVideo) Icons.Rounded.VideoLibrary else Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isVideo) "Pick Video" else "Pick Photo")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isVideo) fileVideoPicker.launch(arrayOf("video/*"))
                                    else fileImagePicker.launch(arrayOf("image/*"))
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("File") }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BackgroundScaleMode.entries.forEach { m ->
                                MinimalChip(
                                    label = m.name,
                                    selected = selectedWidget.mediaScaleMode == m,
                                    onClick = { updateWidget(selectedWidget.id) { it.copy(mediaScaleMode = m) } }
                                )
                            }
                            if (!selectedWidget.mediaPath.isNullOrBlank()) {
                                MinimalChip(
                                    label = "Clear",
                                    selected = false,
                                    onClick = { updateWidget(selectedWidget.id) { it.copy(mediaPath = null) } }
                                )
                            }
                        }
                        LabeledSlider("Media Zoom / Crop", "${(selectedWidget.mediaZoom * 100).roundToInt()}%", selectedWidget.mediaZoom, 1f..3f) { v ->
                            updateWidget(selectedWidget.id) { it.copy(mediaZoom = v) }
                        }
                        if (isVideo) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MinimalChip(
                                    label = if (selectedWidget.mediaPlaying) "Pause" else "Play",
                                    selected = selectedWidget.mediaPlaying,
                                    onClick = { updateWidget(selectedWidget.id) { it.copy(mediaPlaying = !it.mediaPlaying) } }
                                )
                                MinimalChip(
                                    label = if (selectedWidget.mediaLoop) "Loop ON" else "Loop OFF",
                                    selected = selectedWidget.mediaLoop,
                                    onClick = { updateWidget(selectedWidget.id) { it.copy(mediaLoop = !it.mediaLoop) } }
                                )
                                MinimalChip(
                                    label = if (selectedWidget.mediaMuted) "Muted" else "Sound ON",
                                    selected = selectedWidget.mediaMuted,
                                    onClick = { updateWidget(selectedWidget.id) { it.copy(mediaMuted = !it.mediaMuted) } }
                                )
                            }
                            if (selectedWidget.mediaDurationMs > 1500L) {
                                val dur = selectedWidget.mediaDurationMs / 1000f
                                val s = (selectedWidget.mediaStartMs / 1000f).coerceIn(0f, dur - 0.5f)
                                val e = if (selectedWidget.mediaEndMs > selectedWidget.mediaStartMs) {
                                    (selectedWidget.mediaEndMs / 1000f).coerceIn(s + 0.5f, dur)
                                } else dur
                                Text("Trim: ${s.roundToInt()}s – ${e.roundToInt()}s", style = MaterialTheme.typography.labelSmall)
                                RangeSlider(
                                    value = s..e,
                                    onValueChange = { r ->
                                        updateWidget(selectedWidget.id) {
                                            it.copy(
                                                mediaStartMs = (r.start * 1000f).toLong(),
                                                mediaEndMs = (r.endInclusive * 1000f).toLong()
                                            )
                                        }
                                    },
                                    valueRange = 0f..dur
                                )
                            }
                        }
                    }
                }

                // Size / Scale / Rotation / Opacity / Corners / Border / Padding
                item {
                    LabeledSlider("Width", "${selectedWidget.widthDp}dp", selectedWidget.widthDp.toFloat(), 24f..280f) { v ->
                        updateWidget(selectedWidget.id) { it.copy(widthDp = v.roundToInt()) }
                    }
                    LabeledSlider("Height", "${selectedWidget.heightDp}dp", selectedWidget.heightDp.toFloat(), 16f..220f) { v ->
                        updateWidget(selectedWidget.id) { it.copy(heightDp = v.roundToInt()) }
                    }
                    LabeledSlider("Scale", "${(selectedWidget.scale * 100).roundToInt()}%", selectedWidget.scale, 0.5f..2.2f) { v ->
                        updateWidget(selectedWidget.id) { it.copy(scale = v) }
                    }
                    LabeledSlider("Rotation", "${selectedWidget.rotationDeg.roundToInt()}°", selectedWidget.rotationDeg, -180f..180f) { v ->
                        updateWidget(selectedWidget.id) { it.copy(rotationDeg = v) }
                    }
                    LabeledSlider("Opacity", "${(selectedWidget.opacity * 100).roundToInt()}%", selectedWidget.opacity, 0.1f..1f) { v ->
                        updateWidget(selectedWidget.id) { it.copy(opacity = v) }
                    }
                    LabeledSlider("Corner Radius", "${selectedWidget.cornerRadiusDp}dp", selectedWidget.cornerRadiusDp.toFloat(), 0f..36f) { v ->
                        updateWidget(selectedWidget.id) { it.copy(cornerRadiusDp = v.roundToInt()) }
                    }
                    LabeledSlider("Border Width", "${"%.1f".format(selectedWidget.borderWidthDp)}dp", selectedWidget.borderWidthDp, 0f..4f) { v ->
                        updateWidget(selectedWidget.id) { it.copy(borderWidthDp = v) }
                    }
                    LabeledSlider("Background Alpha", "${(selectedWidget.bgAlpha * 100).roundToInt()}%", selectedWidget.bgAlpha, 0f..1f) { v ->
                        updateWidget(selectedWidget.id) { it.copy(bgAlpha = v) }
                    }
                    LabeledSlider("Padding", "${selectedWidget.paddingDp}dp", selectedWidget.paddingDp.toFloat(), 0f..16f) { v ->
                        updateWidget(selectedWidget.id) { it.copy(paddingDp = v.roundToInt()) }
                    }
                }

                // Font & text size
                if (selectedWidget.type != HudWidgetType.IMAGE_WIDGET &&
                    selectedWidget.type != HudWidgetType.VIDEO_WIDGET &&
                    selectedWidget.type != HudWidgetType.SHAPE
                ) {
                    item {
                        Text("FONT & SIZE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HudFontFamily.entries.forEach { ff ->
                                MinimalChip(
                                    label = ff.label,
                                    selected = selectedWidget.fontFamily == ff,
                                    onClick = { updateWidget(selectedWidget.id) { it.copy(fontFamily = ff) } }
                                )
                            }
                        }
                        LabeledSlider("Text Size", "${selectedWidget.textSizeSp.roundToInt()}sp", selectedWidget.textSizeSp, 8f..28f) { v ->
                            updateWidget(selectedWidget.id) { it.copy(textSizeSp = v) }
                        }
                        ColorSwatchRow("Text Color", selectedWidget.textColorHex) { hex ->
                            updateWidget(selectedWidget.id) { it.copy(textColorHex = hex) }
                        }
                    }
                }

                // Background & Border colors
                item {
                    ColorSwatchRow("Background Color", selectedWidget.bgColorHex) { hex ->
                        updateWidget(selectedWidget.id) { it.copy(bgColorHex = hex) }
                    }
                    ColorSwatchRow("Border Color", selectedWidget.borderColorHex) { hex ->
                        updateWidget(selectedWidget.id) { it.copy(borderColorHex = hex) }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add HUD Element") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudWidgetType.entries.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { type ->
                                OutlinedButton(
                                    onClick = {
                                        val w = AppearanceStore.createDefaultWidget(type)
                                        saveProfile { p -> p.copy(hudWidgets = p.hudWidgets + w) }
                                        selectedId = w.id
                                        showAddDialog = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(type.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ColorSwatchRow(label: String, selectedHex: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HUD_PALETTE.forEach { hex ->
                val c = parseHex(hex, Color.Gray)
                val selected = hex.equals(selectedHex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(if (selected) 2.dp else 0.75.dp, if (selected) BedrockColors.EmeraldBright else Color(0x55FFFFFF), CircleShape)
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}

@Composable
private fun HudWidgetPreview(widget: HudWidgetConfig) {
    val bgColor = parseHex(widget.bgColorHex, Color(0xFF10141A)).copy(alpha = widget.bgAlpha.coerceIn(0f, 1f))
    val borderColor = parseHex(widget.borderColorHex, BedrockColors.EmeraldBright)
    val textColor = parseHex(widget.textColorHex, Color.White)
    val shape = RoundedCornerShape(widget.cornerRadiusDp.dp)
    val fontFamily = when (widget.fontFamily) {
        HudFontFamily.DEFAULT -> FontFamily.Default
        HudFontFamily.SANS -> FontFamily.SansSerif
        HudFontFamily.MONOSPACE -> FontFamily.Monospace
        HudFontFamily.SERIF -> FontFamily.Serif
    }

    when (widget.type) {
        HudWidgetType.SHAPE -> {
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (widget.shapeType) {
                    HudShapeType.ROUNDED_RECT -> {
                        val r = widget.cornerRadiusDp.dp.toPx()
                        drawRoundRect(bgColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
                        if (widget.borderWidthDp > 0f) {
                            drawRoundRect(borderColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r), style = Stroke(widget.borderWidthDp.dp.toPx()))
                        }
                    }
                    HudShapeType.PILL -> {
                        val r = size.height / 2f
                        drawRoundRect(bgColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
                        if (widget.borderWidthDp > 0f) {
                            drawRoundRect(borderColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r), style = Stroke(widget.borderWidthDp.dp.toPx()))
                        }
                    }
                    HudShapeType.CIRCLE -> {
                        drawOval(bgColor)
                        if (widget.borderWidthDp > 0f) drawOval(borderColor, style = Stroke(widget.borderWidthDp.dp.toPx()))
                    }
                    HudShapeType.DIAMOND -> {
                        val path = Path().apply {
                            moveTo(size.width / 2f, 0f)
                            lineTo(size.width, size.height / 2f)
                            lineTo(size.width / 2f, size.height)
                            lineTo(0f, size.height / 2f)
                            close()
                        }
                        drawPath(path, bgColor)
                        if (widget.borderWidthDp > 0f) drawPath(path, borderColor, style = Stroke(widget.borderWidthDp.dp.toPx()))
                    }
                    HudShapeType.LINE -> {
                        drawLine(borderColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = widget.borderWidthDp.coerceAtLeast(1.5f).dp.toPx())
                    }
                }
            }
        }
        HudWidgetType.IMAGE_WIDGET -> {
            val file = widget.mediaPath?.let { File(it) }?.takeIf { it.exists() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(bgColor)
                    .then(if (widget.borderWidthDp > 0f) Modifier.border(widget.borderWidthDp.dp, borderColor, shape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                if (file != null) {
                    AsyncImage(
                        model = file,
                        contentDescription = widget.label,
                        contentScale = widget.mediaScaleMode.toContentScale(),
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = widget.mediaZoom.coerceIn(1f, 3f)
                            scaleY = widget.mediaZoom.coerceIn(1f, 3f)
                        }
                    )
                } else {
                    Text("IMG", color = textColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        HudWidgetType.VIDEO_WIDGET -> {
            val file = widget.mediaPath?.let { File(it) }?.takeIf { it.exists() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(bgColor)
                    .then(if (widget.borderWidthDp > 0f) Modifier.border(widget.borderWidthDp.dp, borderColor, shape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                if (file != null) {
                    Media3VideoSurface(
                        filePath = file.absolutePath,
                        scaleMode = widget.mediaScaleMode,
                        loop = widget.mediaLoop,
                        muted = widget.mediaMuted,
                        playing = widget.mediaPlaying,
                        startMs = widget.mediaStartMs,
                        endMs = widget.mediaEndMs,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = widget.mediaZoom.coerceIn(1f, 3f)
                            scaleY = widget.mediaZoom.coerceIn(1f, 3f)
                        }
                    )
                } else {
                    Text("VIDEO", color = textColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        else -> {
            val previewText = when (widget.type) {
                HudWidgetType.FPS -> "FPS 120"
                HudWidgetType.CPS -> "CPS 8 | 14"
                HudWidgetType.COORDS -> "XYZ: —"
                HudWidgetType.PING -> "PING 32ms"
                HudWidgetType.TIMER -> "00:12:45"
                HudWidgetType.CLOCK -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                HudWidgetType.CUSTOM_TEXT -> widget.customText.ifBlank { "Text" }
                HudWidgetType.VOICE_INDICATOR -> "● MIC"
                else -> widget.label
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(bgColor)
                    .then(if (widget.borderWidthDp > 0f) Modifier.border(widget.borderWidthDp.dp, borderColor, shape) else Modifier)
                    .padding(widget.paddingDp.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = previewText,
                    color = textColor,
                    fontSize = widget.textSizeSp.sp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun parseHex(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)
