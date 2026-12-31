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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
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
import com.bedrockcraft.launcher.core.model.HudAnchor
import com.bedrockcraft.launcher.core.model.HudFontFamily
import com.bedrockcraft.launcher.core.model.HudShapeType
import com.bedrockcraft.launcher.core.model.HudWidgetConfig
import com.bedrockcraft.launcher.core.model.HudWidgetStyle
import com.bedrockcraft.launcher.core.model.HudWidgetType
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientIconButton
import com.bedrockcraft.launcher.ui.components.ClientTabItem
import com.bedrockcraft.launcher.ui.components.Media3VideoSurface
import com.bedrockcraft.launcher.ui.components.VisualColorPicker
import com.bedrockcraft.launcher.ui.components.toContentScale
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import com.bedrockcraft.launcher.ui.theme.CornTokens
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full Custom HUD Workbench:
 * - Free X/Y placement anywhere on screen, grid, guides, edge snap, center buttons, preview zoom.
 * - Undo / Redo history, Save / Cancel draft, Edit / Preview toggle.
 * - One-tap Add Image & Add Video (Photo Picker + SAF fallback), Volume / Trim / AutoPlay / Loop.
 * - Layers panel with rename, reorder (Up/Down), hide, lock, duplicate, and delete.
 */
@Composable
fun HudEditorScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val profiles by vm.appearanceProfiles.collectAsStateWithLifecycle()
    val savedActive = remember(profiles) {
        profiles.firstOrNull { it.isActive } ?: profiles.firstOrNull() ?: AppearanceStore.presetMinimal()
    }
    val config = LocalConfiguration.current
    val isWide = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 640

    var draftProfile by remember(savedActive.id) { mutableStateOf(savedActive) }
    var isDirty by remember(savedActive.id) { mutableStateOf(false) }
    val undoStack = remember(savedActive.id) { mutableStateListOf<AppearanceProfile>() }
    val redoStack = remember(savedActive.id) { mutableStateListOf<AppearanceProfile>() }

    // Keep draft synced when background media imports update savedActive (unless user has local unsaved edits)
    LaunchedEffect(savedActive) {
        if (!isDirty) {
            draftProfile = savedActive
        } else {
            // Merge any newly imported mediaPath / newly created media widget into draft without resetting positions
            val savedById = savedActive.hudWidgets.associateBy { it.id }
            val draftIds = draftProfile.hudWidgets.map { it.id }.toSet()
            val added = savedActive.hudWidgets.filter { it.id !in draftIds }
            val merged = draftProfile.hudWidgets.map { dw ->
                val sw = savedById[dw.id]
                if (sw != null && sw.mediaPath != dw.mediaPath && !sw.mediaPath.isNullOrBlank()) {
                    dw.copy(mediaPath = sw.mediaPath, mediaDurationMs = sw.mediaDurationMs, mediaEndMs = sw.mediaEndMs)
                } else dw
            }
            if (added.isNotEmpty() || merged != draftProfile.hudWidgets) {
                draftProfile = draftProfile.copy(hudWidgets = merged + added)
            }
        }
    }

    var selectedId by remember(savedActive.id) { mutableStateOf(savedActive.hudWidgets.firstOrNull()?.id) }
    var mobileTab by remember { mutableIntStateOf(0) } // Layers | Transform | Style
    var showAddDialog by remember { mutableStateOf(false) }
    var previewMode by remember { mutableStateOf(false) }
    var previewZoom by remember { mutableFloatStateOf(1f) }
    var showGuideX by remember { mutableStateOf(false) }
    var showGuideY by remember { mutableStateOf(false) }
    var lastCanvasW by remember { mutableFloatStateOf(1000f) }
    var lastCanvasH by remember { mutableFloatStateOf(562f) }

    val selectedWidget = draftProfile.hudWidgets.firstOrNull { it.id == selectedId }
    val density = LocalDensity.current
    val accentColor = MaterialTheme.colorScheme.primary
    val latestDraft by rememberUpdatedState(draftProfile)

    fun commitDraft(pushUndo: Boolean = true, transform: (AppearanceProfile) -> AppearanceProfile) {
        if (pushUndo) {
            undoStack.add(draftProfile)
            if (undoStack.size > 30) undoStack.removeAt(0)
            redoStack.clear()
        }
        val next = transform(draftProfile)
        draftProfile = next
        isDirty = true
    }

    fun updateWidget(id: String, pushUndo: Boolean = false, transform: (HudWidgetConfig) -> HudWidgetConfig) {
        commitDraft(pushUndo = pushUndo) { p ->
            p.copy(hudWidgets = p.hudWidgets.map { if (it.id == id) transform(it) else it })
        }
    }

    fun saveNow() {
        vm.saveAppearanceProfile(draftProfile)
        isDirty = false
    }

    fun changeAnchor(w: HudWidgetConfig, newAnchor: HudAnchor) {
        val wPx = with(density) { (w.widthDp * w.scale * (if (w.lockAspect) 1f else w.scaleX)).dp.toPx() }
        val hPx = with(density) { (w.heightDp * w.scale * (if (w.lockAspect) 1f else w.scaleY)).dp.toPx() }
        val (curX, curY) = AppearanceStore.resolveWidgetPosition(
            w.anchor, w.xFraction, w.yFraction, lastCanvasW, lastCanvasH, wPx, hPx
        )
        val (newFx, newFy) = AppearanceStore.positionToFraction(
            newAnchor, curX, curY, lastCanvasW, lastCanvasH, wPx, hPx
        )
        updateWidget(w.id, pushUndo = true) {
            it.copy(anchor = newAnchor, xFraction = newFx, yFraction = newFy)
        }
    }

    fun moveLayer(id: String, delta: Int) {
        commitDraft(pushUndo = true) { p ->
            val list = p.hudWidgets.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@commitDraft p
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (target == idx) return@commitDraft p
            val item = list.removeAt(idx)
            list.add(target, item)
            p.copy(hudWidgets = list)
        }
    }

    fun duplicateWidget(w: HudWidgetConfig) {
        val copy = w.copy(
            id = "hud_${w.type.name.lowercase()}_${UUID.randomUUID().toString().take(6)}",
            label = "${w.label} Copy",
            xFraction = (w.xFraction + 0.05f).coerceIn(0f, 1f),
            yFraction = (w.yFraction + 0.05f).coerceIn(0f, 1f),
            locked = false
        )
        commitDraft(pushUndo = true) { p -> p.copy(hudWidgets = p.hudWidgets + copy) }
        selectedId = copy.id
    }

    // Gallery / File pickers for replacing media on selected widget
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

    // One-tap Add Image / Add Video directly from toolbar
    val addNewImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            if (isDirty) saveNow()
            vm.importNewHudMediaWidget(uri, isVideo = false) { newId -> selectedId = newId }
        }
    }
    val addNewVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            if (isDirty) saveNow()
            vm.importNewHudMediaWidget(uri, isVideo = true) { newId -> selectedId = newId }
        }
    }

    val activeVideoCount = draftProfile.hudWidgets.count { it.enabled && it.type == HudWidgetType.VIDEO_WIDGET && !it.mediaPath.isNullOrBlank() }

    val canvasView: @Composable (Modifier) -> Unit = { mod ->
        BoxWithConstraints(
            modifier = mod
                .background(CornTokens.NeutralDarkBg)
                .border(0.75.dp, MaterialTheme.colorScheme.outline)
                .graphicsLayer {
                    scaleX = previewZoom
                    scaleY = previewZoom
                }
        ) {
            val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            lastCanvasW = canvasW
            lastCanvasH = canvasH
            val gridPx = with(density) { draftProfile.gridSizeDp.dp.toPx() }.coerceAtLeast(12f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                if (!previewMode && draftProfile.showGrid) {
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
                if (!previewMode && showGuideX) {
                    drawLine(accentColor, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = 1.5f)
                }
                if (!previewMode && showGuideY) {
                    drawLine(accentColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = 1.5f)
                }
            }

            draftProfile.hudWidgets.filter { it.enabled }.forEach { widget ->
                val isSelected = !previewMode && widget.id == selectedId
                val effW = widget.widthDp * widget.scale * (if (widget.lockAspect) 1f else widget.scaleX)
                val effH = widget.heightDp * widget.scale * (if (widget.lockAspect) 1f else widget.scaleY)
                val wPx = with(density) { effW.dp.toPx() }
                val hPx = with(density) { effH.dp.toPx() }
                val maxX = (canvasW - wPx).coerceAtLeast(0f)
                val maxY = (canvasH - hPx).coerceAtLeast(0f)
                val (xPx, yPx) = AppearanceStore.resolveWidgetPosition(
                    widget.anchor, widget.xFraction, widget.yFraction, canvasW, canvasH, wPx, hPx
                )

                Box(
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                        .width(effW.dp)
                        .height(effH.dp)
                        .graphicsLayer {
                            alpha = widget.opacity.coerceIn(0.1f, 1f)
                            rotationZ = widget.rotationDeg
                        }
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    1.dp,
                                    if (widget.locked) Color(0xFFD99A2B) else accentColor,
                                    RoundedCornerShape(widget.cornerRadiusDp.dp)
                                )
                            } else Modifier
                        )
                        .clickable(enabled = !previewMode) { selectedId = widget.id }
                        .pointerInput(widget.id, widget.locked, previewMode, canvasW, canvasH) {
                            if (previewMode || widget.locked) return@pointerInput
                            var dragCurX = 0f
                            var dragCurY = 0f
                            detectDragGestures(
                                onDragStart = {
                                    val curProfile = latestDraft
                                    val cur = curProfile.hudWidgets.firstOrNull { it.id == widget.id } ?: return@detectDragGestures
                                    val cw = with(density) { (cur.widthDp * cur.scale * (if (cur.lockAspect) 1f else cur.scaleX)).dp.toPx() }
                                    val ch = with(density) { (cur.heightDp * cur.scale * (if (cur.lockAspect) 1f else cur.scaleY)).dp.toPx() }
                                    val pos = AppearanceStore.resolveWidgetPosition(cur.anchor, cur.xFraction, cur.yFraction, canvasW, canvasH, cw, ch)
                                    dragCurX = pos.first
                                    dragCurY = pos.second
                                    selectedId = widget.id
                                    undoStack.add(curProfile)
                                    if (undoStack.size > 30) undoStack.removeAt(0)
                                    redoStack.clear()
                                },
                                onDragEnd = { showGuideX = false; showGuideY = false },
                                onDragCancel = { showGuideX = false; showGuideY = false },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val curProfile = latestDraft
                                    val cur = curProfile.hudWidgets.firstOrNull { it.id == widget.id } ?: return@detectDragGestures
                                    val cw = with(density) { (cur.widthDp * cur.scale * (if (cur.lockAspect) 1f else cur.scaleX)).dp.toPx() }
                                    val ch = with(density) { (cur.heightDp * cur.scale * (if (cur.lockAspect) 1f else cur.scaleY)).dp.toPx() }
                                    val localMaxX = (canvasW - cw).coerceAtLeast(0f)
                                    val localMaxY = (canvasH - ch).coerceAtLeast(0f)
                                    dragCurX = (dragCurX + dragAmount.x).coerceIn(0f, localMaxX)
                                    dragCurY = (dragCurY + dragAmount.y).coerceIn(0f, localMaxY)
                                    var nx = dragCurX
                                    var ny = dragCurY
                                    val cx = nx + cw / 2f
                                    val cy = ny + ch / 2f
                                    showGuideX = abs(cx - canvasW / 2f) < 10f
                                    showGuideY = abs(cy - canvasH / 2f) < 10f
                                    if (showGuideX) nx = (canvasW / 2f - cw / 2f).coerceIn(0f, localMaxX)
                                    if (showGuideY) ny = (canvasH / 2f - ch / 2f).coerceIn(0f, localMaxY)
                                    if (curProfile.snapToGrid && !showGuideX && !showGuideY) {
                                        val gPx = with(density) { curProfile.gridSizeDp.dp.toPx() }.coerceAtLeast(12f)
                                        nx = ((nx / gPx).roundToInt() * gPx).coerceIn(0f, localMaxX)
                                        ny = ((ny / gPx).roundToInt() * gPx).coerceIn(0f, localMaxY)
                                    }
                                    if (abs(nx) < 8f) nx = 0f
                                    if (abs(nx - localMaxX) < 8f) nx = localMaxX
                                    if (abs(ny) < 8f) ny = 0f
                                    if (abs(ny - localMaxY) < 8f) ny = localMaxY
                                    val (nfx, nfy) = AppearanceStore.positionToFraction(
                                        cur.anchor, nx, ny, canvasW, canvasH, cw, ch
                                    )
                                    updateWidget(widget.id, pushUndo = false) {
                                        it.copy(xFraction = nfx, yFraction = nfy)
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
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Слои (${draftProfile.hudWidgets.size})",
                    style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    ClientIconButton(Icons.Rounded.Image, "Add image", {
                        addNewImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, sizeDp = 24)
                    ClientIconButton(Icons.Rounded.VideoLibrary, "Add video", {
                        addNewVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }, sizeDp = 24)
                    ClientIconButton(Icons.Rounded.Add, "Add layer", { showAddDialog = true }, sizeDp = 24)
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            draftProfile.hudWidgets.forEachIndexed { idx, w ->
                val selected = w.id == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { selectedId = w.id }
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ClientIconButton(
                        icon = if (w.enabled) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = "Toggle visibility",
                        tint = if (w.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { updateWidget(w.id, pushUndo = true) { it.copy(enabled = !it.enabled) } },
                        sizeDp = 22
                    )
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 2.dp)) {
                        Text(
                            w.label.ifBlank { w.type.label },
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${w.type.shortTag} · ${w.anchor.label} · ${(w.xFraction * 100).roundToInt()}%, ${(w.yFraction * 100).roundToInt()}%",
                            fontSize = 9.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ClientIconButton(Icons.Rounded.ArrowUpward, "Move up", { moveLayer(w.id, -1) }, sizeDp = 20)
                    ClientIconButton(Icons.Rounded.ArrowDownward, "Move down", { moveLayer(w.id, 1) }, sizeDp = 20)
                    ClientIconButton(
                        icon = if (w.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = "Lock position",
                        tint = if (w.locked) CornTokens.StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { updateWidget(w.id, pushUndo = true) { it.copy(locked = !it.locked) } },
                        sizeDp = 20
                    )
                    ClientIconButton(
                        icon = Icons.Rounded.ContentCopy,
                        contentDescription = "Duplicate",
                        onClick = { duplicateWidget(w) },
                        sizeDp = 20
                    )
                    ClientIconButton(
                        icon = Icons.Rounded.Delete,
                        contentDescription = "Delete",
                        tint = BedrockColors.Danger,
                        onClick = {
                            commitDraft(pushUndo = true) { p -> p.copy(hudWidgets = p.hudWidgets.filterNot { it.id == w.id }) }
                            if (selectedId == w.id) selectedId = draftProfile.hudWidgets.firstOrNull { it.id != w.id }?.id
                        },
                        sizeDp = 20
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }

    val transformPane: @Composable () -> Unit = {
        val w = selectedWidget
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (w == null) {
                Text("Select or add a layer.", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("${w.type.label} · Позиция", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = w.label,
                    onValueChange = { txt -> updateWidget(w.id) { it.copy(label = txt.take(28)) } },
                    label = { Text("Layer name", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Lock position", fontSize = 11.sp)
                    Switch(checked = w.locked, onCheckedChange = { lk -> updateWidget(w.id, pushUndo = true) { it.copy(locked = lk) } })
                }
                // 9-point anchor selector (preserves visual position on switch)
                Text("Anchor (${w.anchor.label})", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    HudAnchor.entries.chunked(3).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { a ->
                                ClientButton(
                                    text = a.label,
                                    onClick = { changeAnchor(w, a) },
                                    style = if (w.anchor == a) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                    modifier = Modifier.weight(1f),
                                    heightDp = 24
                                )
                            }
                        }
                    }
                }
                // Fine nudge buttons (1% step, anchor-aware)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val step = 0.01f
                    ClientButton("◀", {
                        val dx = if (w.anchor.ax >= 1f) step else -step
                        updateWidget(w.id, true) { it.copy(xFraction = (it.xFraction + dx).coerceIn(0f, 1f)) }
                    }, style = ClientButtonStyle.SECONDARY, heightDp = 24)
                    ClientButton("▶", {
                        val dx = if (w.anchor.ax >= 1f) -step else step
                        updateWidget(w.id, true) { it.copy(xFraction = (it.xFraction + dx).coerceIn(0f, 1f)) }
                    }, style = ClientButtonStyle.SECONDARY, heightDp = 24)
                    ClientButton("▲", {
                        val dy = if (w.anchor.ay >= 1f) step else -step
                        updateWidget(w.id, true) { it.copy(yFraction = (it.yFraction + dy).coerceIn(0f, 1f)) }
                    }, style = ClientButtonStyle.SECONDARY, heightDp = 24)
                    ClientButton("▼", {
                        val dy = if (w.anchor.ay >= 1f) -step else step
                        updateWidget(w.id, true) { it.copy(yFraction = (it.yFraction + dy).coerceIn(0f, 1f)) }
                    }, style = ClientButtonStyle.SECONDARY, heightDp = 24)
                    ClientButton("CX", { updateWidget(w.id, true) { it.copy(xFraction = 0.5f) } }, style = ClientButtonStyle.GHOST, heightDp = 24)
                    ClientButton("CY", { updateWidget(w.id, true) { it.copy(yFraction = 0.5f) } }, style = ClientButtonStyle.GHOST, heightDp = 24)
                }
                LabeledSlider("X Offset", "${(w.xFraction * 100).roundToInt()}%", w.xFraction, 0f..1f) { v -> updateWidget(w.id) { it.copy(xFraction = v) } }
                LabeledSlider("Y Offset", "${(w.yFraction * 100).roundToInt()}%", w.yFraction, 0f..1f) { v -> updateWidget(w.id) { it.copy(yFraction = v) } }
                LabeledSlider("Width", "${w.widthDp}dp", w.widthDp.toFloat(), 24f..360f) { v -> updateWidget(w.id) { it.copy(widthDp = v.roundToInt()) } }
                LabeledSlider("Height", "${w.heightDp}dp", w.heightDp.toFloat(), 16f..280f) { v -> updateWidget(w.id) { it.copy(heightDp = v.roundToInt()) } }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Lock aspect ratio", fontSize = 11.sp)
                    Switch(checked = w.lockAspect, onCheckedChange = { lk -> updateWidget(w.id, pushUndo = true) { it.copy(lockAspect = lk, scaleX = 1f, scaleY = 1f) } })
                }
                LabeledSlider("Scale", "${(w.scale * 100).roundToInt()}%", w.scale, 0.3f..2.5f) { v -> updateWidget(w.id) { it.copy(scale = v) } }
                if (!w.lockAspect) {
                    LabeledSlider("Scale X", "${(w.scaleX * 100).roundToInt()}%", w.scaleX, 0.3f..2.5f) { v -> updateWidget(w.id) { it.copy(scaleX = v) } }
                    LabeledSlider("Scale Y", "${(w.scaleY * 100).roundToInt()}%", w.scaleY, 0.3f..2.5f) { v -> updateWidget(w.id) { it.copy(scaleY = v) } }
                }
                LabeledSlider("Rotation", "${w.rotationDeg.roundToInt()}°", w.rotationDeg, -180f..180f) { v -> updateWidget(w.id) { it.copy(rotationDeg = v) } }
                LabeledSlider("Opacity", "${(w.opacity * 100).roundToInt()}%", w.opacity, 0.1f..1f) { v -> updateWidget(w.id) { it.copy(opacity = v) } }

                if (w.type == HudWidgetType.IMAGE_WIDGET || w.type == HudWidgetType.VIDEO_WIDGET) {
                    val isVideo = w.type == HudWidgetType.VIDEO_WIDGET
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ClientButton(
                            text = if (isVideo) "Pick Video" else "Pick Photo",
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
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        BackgroundScaleMode.entries.forEach { sm ->
                            ClientButton(sm.name, { updateWidget(w.id, true) { it.copy(mediaScaleMode = sm) } }, style = if (w.mediaScaleMode == sm) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                        }
                    }
                    LabeledSlider("Zoom", "${(w.mediaZoom * 100).roundToInt()}%", w.mediaZoom, 1f..3f) { v -> updateWidget(w.id) { it.copy(mediaZoom = v) } }
                    if (isVideo) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ClientButton(if (w.mediaPlaying) "Playing" else "Paused", { updateWidget(w.id, true) { it.copy(mediaPlaying = !it.mediaPlaying) } }, style = if (w.mediaPlaying) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                            ClientButton(if (w.mediaAutoPlay) "Auto" else "Manual", { updateWidget(w.id, true) { it.copy(mediaAutoPlay = !it.mediaAutoPlay) } }, style = if (w.mediaAutoPlay) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                            ClientButton(if (w.mediaLoop) "Loop" else "Once", { updateWidget(w.id, true) { it.copy(mediaLoop = !it.mediaLoop) } }, style = if (w.mediaLoop) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                            ClientButton(if (w.mediaMuted) "Muted" else "Audio", { updateWidget(w.id, true) { it.copy(mediaMuted = !it.mediaMuted) } }, style = if (w.mediaMuted) ClientButtonStyle.SECONDARY else ClientButtonStyle.PRIMARY, heightDp = 24)
                        }
                        if (!w.mediaMuted) {
                            LabeledSlider("Volume", "${(w.mediaVolume * 100).roundToInt()}%", w.mediaVolume, 0f..1f) { v -> updateWidget(w.id) { it.copy(mediaVolume = v) } }
                        }
                        if (w.mediaDurationMs > 1500L) {
                            val dur = w.mediaDurationMs / 1000f
                            val s = (w.mediaStartMs / 1000f).coerceIn(0f, dur - 0.5f)
                            val e = if (w.mediaEndMs > w.mediaStartMs) (w.mediaEndMs / 1000f).coerceIn(s + 0.5f, dur) else dur
                            Text("Trim ${s.roundToInt()}s – ${e.roundToInt()}s", fontSize = 10.sp, style = TextStyle(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            ClientButton(st.label, { updateWidget(w.id, true) { it.copy(shapeType = st) } }, style = if (w.shapeType == st) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                        }
                    }
                }
                if (w.type != HudWidgetType.IMAGE_WIDGET && w.type != HudWidgetType.VIDEO_WIDGET && w.type != HudWidgetType.SHAPE) {
                    Text("Widget style", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HudWidgetStyle.entries.forEach { ws ->
                            ClientButton(ws.label, { updateWidget(w.id, true) { it.copy(widgetStyle = ws) } }, style = if (w.widgetStyle == ws) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                        }
                    }
                    LabeledSlider("Refresh", "${w.updateIntervalMs}ms", w.updateIntervalMs.toFloat(), 100f..2000f) { v -> updateWidget(w.id) { it.copy(updateIntervalMs = ((v / 50f).roundToInt() * 50).coerceIn(100, 2000)) } }
                }
                LabeledSlider("Corner", "${w.cornerRadiusDp}dp", w.cornerRadiusDp.toFloat(), 0f..36f) { v -> updateWidget(w.id) { it.copy(cornerRadiusDp = v.roundToInt()) } }
                LabeledSlider("Border", "${"%.1f".format(w.borderWidthDp)}dp", w.borderWidthDp, 0f..4f) { v -> updateWidget(w.id) { it.copy(borderWidthDp = v) } }
                LabeledSlider("BG Alpha", "${(w.bgAlpha * 100).roundToInt()}%", w.bgAlpha, 0f..1f) { v -> updateWidget(w.id) { it.copy(bgAlpha = v) } }
                LabeledSlider("Padding", "${w.paddingDp}dp", w.paddingDp.toFloat(), 0f..16f) { v -> updateWidget(w.id) { it.copy(paddingDp = v.roundToInt()) } }
                if (w.type != HudWidgetType.IMAGE_WIDGET && w.type != HudWidgetType.VIDEO_WIDGET && w.type != HudWidgetType.SHAPE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HudFontFamily.entries.forEach { ff ->
                            ClientButton(ff.label, { updateWidget(w.id, true) { it.copy(fontFamily = ff) } }, style = if (w.fontFamily == ff) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                        }
                    }
                    LabeledSlider("Font Size", "${w.textSizeSp.roundToInt()}sp", w.textSizeSp, 8f..28f) { v -> updateWidget(w.id) { it.copy(textSizeSp = v) } }
                    VisualColorPicker("Text Color", w.textColorHex, { hex -> updateWidget(w.id) { it.copy(textColorHex = hex) } })
                }
                VisualColorPicker("Background Color", w.bgColorHex, { hex -> updateWidget(w.id) { it.copy(bgColorHex = hex) } })
                VisualColorPicker("Border Color", w.borderColorHex, { hex -> updateWidget(w.id) { it.copy(borderColorHex = hex) } })
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Editor toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ClientButton(
                text = if (isDirty) "Save *" else "Saved",
                icon = Icons.Rounded.Save,
                style = if (isDirty) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                onClick = { saveNow() },
                heightDp = 26
            )
            if (isDirty) {
                ClientButton("Cancel", {
                    draftProfile = savedActive
                    undoStack.clear()
                    redoStack.clear()
                    isDirty = false
                }, style = ClientButtonStyle.GHOST, heightDp = 26)
            }
            ClientIconButton(Icons.AutoMirrored.Rounded.Undo, "Undo", {
                if (undoStack.isNotEmpty()) {
                    redoStack.add(draftProfile)
                    draftProfile = undoStack.removeAt(undoStack.lastIndex)
                    isDirty = true
                }
            }, sizeDp = 26)
            ClientIconButton(Icons.AutoMirrored.Rounded.Redo, "Redo", {
                if (redoStack.isNotEmpty()) {
                    undoStack.add(draftProfile)
                    draftProfile = redoStack.removeAt(redoStack.lastIndex)
                    isDirty = true
                }
            }, sizeDp = 26)
            ClientButton(if (previewMode) "Edit" else "Preview", { previewMode = !previewMode }, style = if (previewMode) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 26)
            ClientButton(if (draftProfile.showInGameHud) "HUD ON" else "HUD OFF", { commitDraft(true) { it.copy(showInGameHud = !it.showInGameHud) } }, style = if (draftProfile.showInGameHud) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 26)
            ClientButton(if (draftProfile.snapToGrid) "Snap" else "Free", { commitDraft(true) { it.copy(snapToGrid = !it.snapToGrid) } }, style = if (draftProfile.snapToGrid) ClientButtonStyle.SECONDARY else ClientButtonStyle.GHOST, heightDp = 26)
            ClientIconButton(Icons.Rounded.GridOn, "Grid", { commitDraft(true) { it.copy(showGrid = !it.showGrid) } }, selected = draftProfile.showGrid, sizeDp = 26)
            ClientButton("${(previewZoom * 100).roundToInt()}%", {
                previewZoom = when {
                    previewZoom < 0.85f -> 1f
                    previewZoom < 1.15f -> 1.25f
                    else -> 0.75f
                }
            }, style = ClientButtonStyle.GHOST, heightDp = 26)
            ClientButton("+Img", {
                addNewImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, style = ClientButtonStyle.SECONDARY, heightDp = 26)
            ClientButton("+Vid", {
                addNewVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }, style = ClientButtonStyle.SECONDARY, heightDp = 26)
            Spacer(Modifier.width(4.dp))
            profiles.forEach { prof ->
                ClientButton(prof.name, { vm.selectAppearanceProfile(prof.id) }, style = if (prof.id == savedActive.id) ClientButtonStyle.SECONDARY else ClientButtonStyle.GHOST, heightDp = 26)
            }
            ClientButton("Dup", { vm.duplicateAppearanceProfile(savedActive.id) }, style = ClientButtonStyle.GHOST, heightDp = 26)
        }
        if (activeVideoCount >= 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x22C9923B))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = Color(0xFFC9923B),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    "$activeVideoCount active video widgets — multiple simultaneous decoders may increase RAM/battery usage on mobile.",
                    fontSize = 10.sp,
                    color = Color(0xFFC9923B)
                )
            }
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        if (isWide) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Box(modifier = Modifier.width(196.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))) {
                    layersPane()
                }
                VerticalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(10.dp), contentAlignment = Alignment.Center) {
                    canvasView(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                }
                VerticalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                LazyColumn(modifier = Modifier.width(236.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))) {
                    item { transformPane() }
                    item { HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline) }
                    item { stylePane() }
                }
            }
        } else {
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
                    HudWidgetType.entries.filter { it != HudWidgetType.VOICE_INDICATOR }.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { type ->
                                ClientButton(
                                    text = type.label,
                                    style = ClientButtonStyle.SECONDARY,
                                    onClick = {
                                        val w = AppearanceStore.createDefaultWidget(type)
                                        commitDraft(pushUndo = true) { p -> p.copy(hudWidgets = p.hudWidgets + w) }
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
private fun HudWidgetPreview(widget: HudWidgetConfig) {
    val bgColor = parseHex(widget.bgColorHex, Color(0xFF14161A)).copy(alpha = widget.bgAlpha.coerceIn(0f, 1f))
    val borderColor = parseHex(widget.borderColorHex, MaterialTheme.colorScheme.primary)
    val textColor = parseHex(widget.textColorHex, Color(0xFFE8EAEE))
    val shape = RoundedCornerShape(widget.cornerRadiusDp.dp)
    val fontFamily = when (widget.fontFamily) {
        HudFontFamily.DEFAULT -> FontFamily.Default
        HudFontFamily.SANS -> FontFamily.SansSerif
        HudFontFamily.MONOSPACE -> FontFamily.Monospace
        HudFontFamily.SERIF -> FontFamily.Serif
    }
    val shouldClipMedia = widget.cornerRadiusDp > 0 && widget.mediaScaleMode != BackgroundScaleMode.FIT

    when (widget.type) {
        HudWidgetType.SHAPE -> {
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (widget.shapeType) {
                    HudShapeType.ROUNDED_RECT -> {
                        val r = widget.cornerRadiusDp.dp.toPx()
                        drawRoundRect(bgColor, cornerRadius = CornerRadius(r, r))
                        if (widget.borderWidthDp > 0f) drawRoundRect(borderColor, cornerRadius = CornerRadius(r, r), style = Stroke(widget.borderWidthDp.dp.toPx()))
                    }
                    HudShapeType.PILL -> {
                        val r = size.height / 2f
                        drawRoundRect(bgColor, cornerRadius = CornerRadius(r, r))
                        if (widget.borderWidthDp > 0f) drawRoundRect(borderColor, cornerRadius = CornerRadius(r, r), style = Stroke(widget.borderWidthDp.dp.toPx()))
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
            val file = widget.mediaPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            val containerMod = Modifier
                .fillMaxSize()
                .then(if (shouldClipMedia) Modifier.clip(shape) else Modifier)
                .background(if (file != null) bgColor else Color(0x332A1818), shape)
                .then(if (widget.borderWidthDp > 0f) Modifier.border(widget.borderWidthDp.dp, borderColor, shape) else Modifier)
            Box(modifier = containerMod, contentAlignment = Alignment.Center) {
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
                    Text(
                        if (widget.mediaPath.isNullOrBlank()) "IMG" else "IMG —",
                        color = if (widget.mediaPath.isNullOrBlank()) textColor else Color(0xFFD99A2B),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        HudWidgetType.VIDEO_WIDGET -> {
            val file = widget.mediaPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            val containerMod = Modifier
                .fillMaxSize()
                .then(if (shouldClipMedia) Modifier.clip(shape) else Modifier)
                .background(if (file != null) bgColor else Color(0x332A1818), shape)
                .then(if (widget.borderWidthDp > 0f) Modifier.border(widget.borderWidthDp.dp, borderColor, shape) else Modifier)
            Box(modifier = containerMod, contentAlignment = Alignment.Center) {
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
                    Text(
                        if (widget.mediaPath.isNullOrBlank()) "VID" else "VID —",
                        color = if (widget.mediaPath.isNullOrBlank()) textColor else Color(0xFFD99A2B),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        else -> {
            val previewText = when (widget.type) {
                HudWidgetType.FPS -> "FPS 120"
                HudWidgetType.CPS -> "CPS 8 | 14"
                HudWidgetType.BATTERY -> "BAT 84%"
                HudWidgetType.RAM -> "RAM 2.4G"
                HudWidgetType.COORDS -> "XYZ: --"
                HudWidgetType.PING -> "PING --"
                HudWidgetType.TIMER -> "00:12:45"
                HudWidgetType.CLOCK -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                HudWidgetType.CUSTOM_TEXT -> widget.customText.ifBlank { "Text" }
                HudWidgetType.VOICE_INDICATOR -> "MIC"
                else -> widget.label
            }
            val effectiveBg = when (widget.widgetStyle) {
                HudWidgetStyle.BADGE -> bgColor
                HudWidgetStyle.TEXT_ONLY -> Color.Transparent
                HudWidgetStyle.MINIMAL -> bgColor.copy(alpha = (widget.bgAlpha * 0.45f).coerceIn(0f, 0.45f))
            }
            val showBorder = widget.widgetStyle == HudWidgetStyle.BADGE && widget.borderWidthDp > 0f
            val minimalMod = if (widget.widgetStyle == HudWidgetStyle.MINIMAL) {
                Modifier.border(0.5.dp, borderColor.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
            } else Modifier
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(effectiveBg)
                    .then(if (showBorder) Modifier.border(widget.borderWidthDp.dp, borderColor, shape) else minimalMod)
                    .padding(widget.paddingDp.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    previewText,
                    color = textColor,
                    fontSize = widget.textSizeSp.sp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum"),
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
