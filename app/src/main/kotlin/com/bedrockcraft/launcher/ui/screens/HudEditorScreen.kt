package com.bedrockcraft.launcher.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalConfiguration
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
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientIconButton
import com.bedrockcraft.launcher.ui.components.ClientTabItem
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
    "#E6E8EC", "#1F9D55", "#2D8482", "#4B8FBE", "#C78D2E", "#C94A4A", "#8B7EC8", "#111317", "#000000"
)

/**
 * Desktop-style Custom HUD Workbench:
 * - Wide/landscape: Left Layers panel | Center 16:9 canvas (grid/snap/guides) | Right Inspector
 * - Portrait: Top toolbar | 16:9 canvas | Tabbed Layers / Transform / Style workbench
 */
@Composable
fun HudEditorScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val profiles by vm.appearanceProfiles.collectAsStateWithLifecycle()
    val activeProfile = remember(profiles) {
        profiles.firstOrNull { it.isActive } ?: profiles.firstOrNull() ?: AppearanceStore.presetMinimal()
    }
    val config = LocalConfiguration.current
    val isWide = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 640

    var selectedId by remember(activeProfile.id) { mutableStateOf(activeProfile.hudWidgets.firstOrNull()?.id) }
    var mobileTab by remember { mutableIntStateOf(0) } // Layers | Transform | Style
    var showAddDialog by remember { mutableStateOf(false) }
    var showGuideX by remember { mutableStateOf(false) }
    var showGuideY by remember { mutableStateOf(false) }

    val selectedWidget = activeProfile.hudWidgets.firstOrNull { it.id == selectedId }
    val density = LocalDensity.current

    fun saveProfile(transform: (AppearanceProfile) -> AppearanceProfile) {
        vm.saveAppearanceProfile(transform(activeProfile))
    }

    fun updateWidget(id: String, transform: (HudWidgetConfig) -> HudWidgetConfig) {
        saveProfile { p -> p.copy(hudWidgets = p.hudWidgets.map { if (it.id == id) transform(it) else it }) }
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

    val canvasView: @Composable (Modifier) -> Unit = { mod ->
        BoxWithConstraints(
            modifier = mod
                .background(Color(0xFF0A0C0F))
                .border(0.75.dp, MaterialTheme.colorScheme.outline)
        ) {
            val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val gridPx = with(density) { activeProfile.gridSizeDp.dp.toPx() }.coerceAtLeast(12f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                if (activeProfile.showGrid) {
                    var x = 0f
                    while (x <= size.width) {
                        drawLine(Color(0x16FFFFFF), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        x += gridPx
                    }
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(Color(0x16FFFFFF), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += gridPx
                    }
                }
                if (showGuideX) drawLine(BedrockColors.Emerald, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = 1.5f)
                if (showGuideY) drawLine(BedrockColors.Emerald, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = 1.5f)
            }

            activeProfile.hudWidgets.filter { it.enabled }.forEach { widget ->
                val isSelected = widget.id == selectedId
                val wPx = with(density) { (widget.widthDp * widget.scale).dp.toPx() }
                val hPx = with(density) { (widget.heightDp * widget.scale).dp.toPx() }
                val maxX = (canvasW - wPx).coerceAtLeast(1f)
                val maxY = (canvasH - hPx).coerceAtLeast(1f)
                val xPx = widget.xFraction.coerceIn(0f, 1f) * maxX
                val yPx = widget.yFraction.coerceIn(0f, 1f) * maxY

                Box(
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                        .width((widget.widthDp * widget.scale).dp)
                        .height((widget.heightDp * widget.scale).dp)
                        .graphicsLayer {
                            alpha = widget.opacity.coerceIn(0.1f, 1f)
                            rotationZ = widget.rotationDeg
                        }
                        .then(if (isSelected) Modifier.border(1.dp, BedrockColors.Emerald, RoundedCornerShape(widget.cornerRadiusDp.dp)) else Modifier)
                        .clickable { selectedId = widget.id }
                        .pointerInput(widget.id, activeProfile.snapToGrid, activeProfile.gridSizeDp) {
                            detectDragGestures(
                                onDragStart = { selectedId = widget.id },
                                onDragEnd = { showGuideX = false; showGuideY = false },
                                onDragCancel = { showGuideX = false; showGuideY = false },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val cur = activeProfile.hudWidgets.firstOrNull { it.id == widget.id } ?: return@detectDragGestures
                                    var nx = (cur.xFraction * maxX) + dragAmount.x
                                    var ny = (cur.yFraction * maxY) + dragAmount.y
                                    val cx = nx + wPx / 2f
                                    val cy = ny + hPx / 2f
                                    showGuideX = abs(cx - canvasW / 2f) < 10f
                                    showGuideY = abs(cy - canvasH / 2f) < 10f
                                    if (showGuideX) nx = canvasW / 2f - wPx / 2f
                                    if (showGuideY) ny = canvasH / 2f - hPx / 2f
                                    if (activeProfile.snapToGrid && !showGuideX && !showGuideY) {
                                        nx = (nx / gridPx).roundToInt() * gridPx
                                        ny = (ny / gridPx).roundToInt() * gridPx
                                    }
                                    updateWidget(widget.id) {
                                        it.copy(
                                            xFraction = (nx.coerceIn(0f, maxX) / maxX).coerceIn(0f, 1f),
                                            yFraction = (ny.coerceIn(0f, maxY) / maxY).coerceIn(0f, 1f)
                                        )
                                    }
                                }
                            )
                        }
                ) {
                    HudWidgetPreview(widget = widget)
                }
            }
        }
    }

    val layersPane: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("LAYERS (${activeProfile.hudWidgets.size})", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ClientIconButton(Icons.Rounded.Add, "Add layer", { showAddDialog = true }, sizeDp = 24)
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            activeProfile.hudWidgets.forEach { w ->
                val selected = w.id == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { selectedId = w.id }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClientIconButton(
                        icon = if (w.enabled) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = "Toggle visibility",
                        tint = if (w.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { updateWidget(w.id) { it.copy(enabled = !it.enabled) } },
                        sizeDp = 24
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(w.type.label, fontSize = 11.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${(w.xFraction * 100).roundToInt()}%, ${(w.yFraction * 100).roundToInt()}%", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ClientIconButton(
                        icon = Icons.Rounded.Delete,
                        contentDescription = "Delete",
                        tint = BedrockColors.Danger,
                        onClick = {
                            saveProfile { p -> p.copy(hudWidgets = p.hudWidgets.filterNot { it.id == w.id }) }
                            if (selectedId == w.id) selectedId = activeProfile.hudWidgets.firstOrNull { it.id != w.id }?.id
                        },
                        sizeDp = 24
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }

    val transformPane: @Composable () -> Unit = {
        val w = selectedWidget
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (w == null) {
                Text("Select or add a layer.", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("${w.type.label.uppercase()} · POSITION", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LabeledSlider("Width", "${w.widthDp}dp", w.widthDp.toFloat(), 24f..280f) { v -> updateWidget(w.id) { it.copy(widthDp = v.roundToInt()) } }
                LabeledSlider("Height", "${w.heightDp}dp", w.heightDp.toFloat(), 16f..220f) { v -> updateWidget(w.id) { it.copy(heightDp = v.roundToInt()) } }
                LabeledSlider("Scale", "${(w.scale * 100).roundToInt()}%", w.scale, 0.5f..2.2f) { v -> updateWidget(w.id) { it.copy(scale = v) } }
                LabeledSlider("Rotation", "${w.rotationDeg.roundToInt()}deg", w.rotationDeg, -180f..180f) { v -> updateWidget(w.id) { it.copy(rotationDeg = v) } }
                LabeledSlider("Opacity", "${(w.opacity * 100).roundToInt()}%", w.opacity, 0.1f..1f) { v -> updateWidget(w.id) { it.copy(opacity = v) } }
                if (w.type == HudWidgetType.IMAGE_WIDGET || w.type == HudWidgetType.VIDEO_WIDGET) {
                    val isVideo = w.type == HudWidgetType.VIDEO_WIDGET
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ClientButton(
                            text = if (isVideo) "Video" else "Photo",
                            icon = if (isVideo) Icons.Rounded.VideoLibrary else Icons.Rounded.Image,
                            style = ClientButtonStyle.PRIMARY,
                            onClick = {
                                if (isVideo) videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                else imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f),
                            heightDp = 28
                        )
                        ClientButton("File", {
                            if (isVideo) fileVideoPicker.launch(arrayOf("video/*")) else fileImagePicker.launch(arrayOf("image/*"))
                        }, style = ClientButtonStyle.SECONDARY, heightDp = 28)
                    }
                    LabeledSlider("Crop Zoom", "${(w.mediaZoom * 100).roundToInt()}%", w.mediaZoom, 1f..3f) { v -> updateWidget(w.id) { it.copy(mediaZoom = v) } }
                    if (isVideo) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ClientButton(if (w.mediaPlaying) "Pause" else "Play", { updateWidget(w.id) { it.copy(mediaPlaying = !it.mediaPlaying) } }, style = if (w.mediaPlaying) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                            ClientButton(if (w.mediaLoop) "Loop" else "Once", { updateWidget(w.id) { it.copy(mediaLoop = !it.mediaLoop) } }, style = if (w.mediaLoop) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                            ClientButton(if (w.mediaMuted) "Muted" else "Audio", { updateWidget(w.id) { it.copy(mediaMuted = !it.mediaMuted) } }, style = if (w.mediaMuted) ClientButtonStyle.SECONDARY else ClientButtonStyle.PRIMARY, heightDp = 24)
                        }
                        if (w.mediaDurationMs > 1500L) {
                            val dur = w.mediaDurationMs / 1000f
                            val s = (w.mediaStartMs / 1000f).coerceIn(0f, dur - 0.5f)
                            val e = if (w.mediaEndMs > w.mediaStartMs) (w.mediaEndMs / 1000f).coerceIn(s + 0.5f, dur) else dur
                            Text("Trim ${s.roundToInt()}s-${e.roundToInt()}s", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            RangeSlider(
                                value = s..e,
                                onValueChange = { r -> updateWidget(w.id) { it.copy(mediaStartMs = (r.start * 1000f).toLong(), mediaEndMs = (r.endInclusive * 1000f).toLong()) } },
                                valueRange = 0f..dur
                            )
                        }
                    }
                }
            }
        }
    }

    val stylePane: @Composable () -> Unit = {
        val w = selectedWidget
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (w == null) {
                Text("Select a layer to style.", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                if (w.type == HudWidgetType.CUSTOM_TEXT) {
                    OutlinedTextField(value = w.customText, onValueChange = { txt -> updateWidget(w.id) { it.copy(customText = txt.take(64)) } }, label = { Text("Text", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (w.type == HudWidgetType.SHAPE) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HudShapeType.entries.forEach { st ->
                            ClientButton(st.label, { updateWidget(w.id) { it.copy(shapeType = st) } }, style = if (w.shapeType == st) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                        }
                    }
                }
                LabeledSlider("Corner", "${w.cornerRadiusDp}dp", w.cornerRadiusDp.toFloat(), 0f..36f) { v -> updateWidget(w.id) { it.copy(cornerRadiusDp = v.roundToInt()) } }
                LabeledSlider("Border", "${"%.1f".format(w.borderWidthDp)}dp", w.borderWidthDp, 0f..4f) { v -> updateWidget(w.id) { it.copy(borderWidthDp = v) } }
                LabeledSlider("BG Alpha", "${(w.bgAlpha * 100).roundToInt()}%", w.bgAlpha, 0f..1f) { v -> updateWidget(w.id) { it.copy(bgAlpha = v) } }
                LabeledSlider("Padding", "${w.paddingDp}dp", w.paddingDp.toFloat(), 0f..16f) { v -> updateWidget(w.id) { it.copy(paddingDp = v.roundToInt()) } }
                if (w.type != HudWidgetType.IMAGE_WIDGET && w.type != HudWidgetType.VIDEO_WIDGET && w.type != HudWidgetType.SHAPE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HudFontFamily.entries.forEach { ff ->
                            ClientButton(ff.label, { updateWidget(w.id) { it.copy(fontFamily = ff) } }, style = if (w.fontFamily == ff) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                        }
                    }
                    LabeledSlider("Font Size", "${w.textSizeSp.roundToInt()}sp", w.textSizeSp, 8f..28f) { v -> updateWidget(w.id) { it.copy(textSizeSp = v) } }
                    com.bedrockcraft.launcher.ui.components.VisualColorPicker("Text Color", w.textColorHex, { hex -> updateWidget(w.id) { it.copy(textColorHex = hex) } })
                }
                com.bedrockcraft.launcher.ui.components.VisualColorPicker("Background Color", w.bgColorHex, { hex -> updateWidget(w.id) { it.copy(bgColorHex = hex) } })
                com.bedrockcraft.launcher.ui.components.VisualColorPicker("Border Color", w.borderColorHex, { hex -> updateWidget(w.id) { it.copy(borderColorHex = hex) } })
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Slim editor toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ClientButton(if (activeProfile.showInGameHud) "HUD ON" else "HUD OFF", { saveProfile { it.copy(showInGameHud = !it.showInGameHud) } }, style = if (activeProfile.showInGameHud) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 26)
            ClientButton(if (activeProfile.snapToGrid) "Snap" else "Free", { saveProfile { it.copy(snapToGrid = !it.snapToGrid) } }, style = if (activeProfile.snapToGrid) ClientButtonStyle.PRIMARY else ClientButtonStyle.GHOST, heightDp = 26)
            ClientIconButton(Icons.Rounded.GridOn, "Grid", { saveProfile { it.copy(showGrid = !it.showGrid) } }, selected = activeProfile.showGrid, sizeDp = 26)
            ClientIconButton(Icons.Rounded.Add, "Add widget", { showAddDialog = true }, sizeDp = 26)
            Spacer(Modifier.width(6.dp))
            profiles.forEach { prof ->
                ClientButton(prof.name, { vm.selectAppearanceProfile(prof.id) }, style = if (prof.id == activeProfile.id) ClientButtonStyle.SECONDARY else ClientButtonStyle.GHOST, heightDp = 26)
            }
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        if (isWide) {
            // 3-pane desktop HUD workbench
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Box(modifier = Modifier.width(156.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))) {
                    layersPane()
                }
                VerticalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(10.dp), contentAlignment = Alignment.Center) {
                    canvasView(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                }
                VerticalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                LazyColumn(modifier = Modifier.width(220.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))) {
                    item { transformPane() }
                    item { HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline) }
                    item { stylePane() }
                }
            }
        } else {
            // Portrait workbench
            canvasView(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
            Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                listOf("Layers", "Transform", "Style").forEachIndexed { idx, lbl ->
                    ClientTabItem(lbl, mobileTab == idx, { mobileTab = idx }, modifier = Modifier.weight(1f))
                }
            }
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (mobileTab) {
                    0 -> layersPane()
                    1 -> Column(Modifier.verticalScroll(rememberScrollState())) { transformPane() }
                    else -> Column(Modifier.verticalScroll(rememberScrollState())) { stylePane() }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add HUD Element", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HudWidgetType.entries.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { type ->
                                ClientButton(
                                    text = type.label,
                                    style = ClientButtonStyle.SECONDARY,
                                    onClick = {
                                        val w = AppearanceStore.createDefaultWidget(type)
                                        saveProfile { p -> p.copy(hudWidgets = p.hudWidgets + w) }
                                        selectedId = w.id
                                        showAddDialog = false
                                    },
                                    modifier = Modifier.weight(1f),
                                    heightDp = 30
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAddDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun ColorSwatchRow(label: String, selectedHex: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HUD_PALETTE.forEach { hex ->
                val c = parseHex(hex, Color.Gray)
                val selected = hex.equals(selectedHex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(if (selected) 2.dp else 0.75.dp, if (selected) BedrockColors.Emerald else Color(0x55FFFFFF), CircleShape)
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}

@Composable
private fun HudWidgetPreview(widget: HudWidgetConfig) {
    val bgColor = parseHex(widget.bgColorHex, Color(0xFF111317)).copy(alpha = widget.bgAlpha.coerceIn(0f, 1f))
    val borderColor = parseHex(widget.borderColorHex, BedrockColors.Emerald)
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
                        if (widget.borderWidthDp > 0f) drawRoundRect(borderColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r), style = Stroke(widget.borderWidthDp.dp.toPx()))
                    }
                    HudShapeType.PILL -> {
                        val r = size.height / 2f
                        drawRoundRect(bgColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
                        if (widget.borderWidthDp > 0f) drawRoundRect(borderColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r), style = Stroke(widget.borderWidthDp.dp.toPx()))
                    }
                    HudShapeType.CIRCLE -> {
                        drawOval(bgColor)
                        if (widget.borderWidthDp > 0f) drawOval(borderColor, style = Stroke(widget.borderWidthDp.dp.toPx()))
                    }
                    HudShapeType.DIAMOND -> {
                        val path = Path().apply {
                            moveTo(size.width / 2f, 0f); lineTo(size.width, size.height / 2f); lineTo(size.width / 2f, size.height); lineTo(0f, size.height / 2f); close()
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
                modifier = Modifier.fillMaxSize().clip(shape).background(bgColor).then(if (widget.borderWidthDp > 0f) Modifier.border(widget.borderWidthDp.dp, borderColor, shape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                if (file != null) {
                    AsyncImage(model = file, contentDescription = widget.label, contentScale = widget.mediaScaleMode.toContentScale(), modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = widget.mediaZoom.coerceIn(1f, 3f); scaleY = widget.mediaZoom.coerceIn(1f, 3f) })
                } else {
                    Text("IMG", color = textColor, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        HudWidgetType.VIDEO_WIDGET -> {
            val file = widget.mediaPath?.let { File(it) }?.takeIf { it.exists() }
            Box(
                modifier = Modifier.fillMaxSize().clip(shape).background(bgColor).then(if (widget.borderWidthDp > 0f) Modifier.border(widget.borderWidthDp.dp, borderColor, shape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                if (file != null) {
                    Media3VideoSurface(filePath = file.absolutePath, scaleMode = widget.mediaScaleMode, loop = widget.mediaLoop, muted = widget.mediaMuted, playing = widget.mediaPlaying, startMs = widget.mediaStartMs, endMs = widget.mediaEndMs, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = widget.mediaZoom.coerceIn(1f, 3f); scaleY = widget.mediaZoom.coerceIn(1f, 3f) })
                } else {
                    Text("VID", color = textColor, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        else -> {
            val previewText = when (widget.type) {
                HudWidgetType.FPS -> "FPS 120"
                HudWidgetType.CPS -> "CPS 8 | 14"
                HudWidgetType.COORDS -> "XYZ: --"
                HudWidgetType.PING -> "PING --"
                HudWidgetType.TIMER -> "00:12:45"
                HudWidgetType.CLOCK -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                HudWidgetType.CUSTOM_TEXT -> widget.customText.ifBlank { "Text" }
                HudWidgetType.VOICE_INDICATOR -> "MIC"
                else -> widget.label
            }
            Box(
                modifier = Modifier.fillMaxSize().clip(shape).background(bgColor).then(if (widget.borderWidthDp > 0f) Modifier.border(widget.borderWidthDp.dp, borderColor, shape) else Modifier).padding(widget.paddingDp.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(previewText, color = textColor, fontSize = widget.textSizeSp.sp, fontFamily = fontFamily, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun parseHex(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)
