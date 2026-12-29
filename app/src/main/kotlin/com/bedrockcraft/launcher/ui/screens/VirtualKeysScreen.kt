package com.bedrockcraft.launcher.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.core.common.GameControlsStore
import com.bedrockcraft.launcher.core.model.ButtonContext
import com.bedrockcraft.launcher.core.model.KeyBehavior
import com.bedrockcraft.launcher.core.model.VirtualKeyButton
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientSectionHeader
import com.bedrockcraft.launcher.ui.components.VisualColorPicker
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VirtualKeysScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val cfg by vm.gameControls.collectAsStateWithLifecycle()
    val latestCfg by rememberUpdatedState(cfg)
    val accentColor = MaterialTheme.colorScheme.primary
    var selectedId by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showComboDialog by remember { mutableStateOf(false) }
    var showMacroDialog by remember { mutableStateOf(false) }
    var ioStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { vm.reloadGameControls() }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = GameControlsStore.encodeJson(latestCfg)
            context.contentResolver.openOutputStream(uri)?.use {
                it.write(json.toByteArray(StandardCharsets.UTF_8))
            } ?: error("Cannot open output file")
        }.onSuccess {
            ioStatus = "Layout exported (${latestCfg.buttons.size} buttons)"
        }.onFailure {
            ioStatus = "Export failed: ${it.localizedMessage}"
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(StandardCharsets.UTF_8)
            } ?: error("Cannot read file")
            val decoded = GameControlsStore.decodeJson(raw)
            vm.saveGameControls(decoded)
            decoded.buttons.size
        }.onSuccess { count ->
            selectedId = null
            ioStatus = "Layout imported ($count buttons)"
        }.onFailure {
            ioStatus = "Import failed: ${it.localizedMessage}"
        }
    }

    val selected = cfg.buttons.firstOrNull { it.id == selectedId } ?: cfg.buttons.firstOrNull()

    fun updateButton(id: String, transform: (VirtualKeyButton) -> VirtualKeyButton) {
        val current = latestCfg
        vm.saveGameControls(current.copy(buttons = current.buttons.map { if (it.id == id) transform(it) else it }))
    }

    fun duplicateButton(src: VirtualKeyButton) {
        val copy = src.copy(
            id = "k_${UUID.randomUUID().toString().take(6)}",
            xFraction = (src.xFraction + 0.06f).coerceIn(0f, 1f),
            yFraction = (src.yFraction + 0.06f).coerceIn(0f, 1f),
            locked = false
        )
        vm.saveGameControls(latestCfg.copy(buttons = latestCfg.buttons + copy))
        selectedId = copy.id
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top toggles (flat 10dp card containers with 1dp border, zero elevation)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable In-Game Virtual Keycaps", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Sends real KeyEvent (SOURCE_KEYBOARD) inside MinecraftHostActivity.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = cfg.enabled, onCheckedChange = { vm.saveGameControls(latestCfg.copy(enabled = it)) })
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Unbuffered Touchscreen Input", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Calls requestUnbufferedDispatch() for lower touch latency.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = cfg.unbufferedTouchEnabled, onCheckedChange = { vm.saveGameControls(latestCfg.copy(unbufferedTouchEnabled = it)) })
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Input Debug Log (logcat)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Logs [CTRL_UI] -> [CTRL_DISPATCH] -> [CTRL_NATIVE] under tag BclCtrlInput.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = cfg.inputDebugLogEnabled, onCheckedChange = { vm.saveGameControls(latestCfg.copy(inputDebugLogEnabled = it)) })
            }
        }

        // Presets + Add + JSON Import/Export
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ClientButton("Add Button", icon = Icons.Rounded.Add, style = ClientButtonStyle.PRIMARY, onClick = { showAddDialog = true }, heightDp = 30)
            ClientButton("PvP", style = ClientButtonStyle.SECONDARY, onClick = { vm.saveGameControls(GameControlsStore.presetPvp()) }, heightDp = 30)
            ClientButton("Survival", style = ClientButtonStyle.SECONDARY, onClick = { vm.saveGameControls(GameControlsStore.presetSurvival()) }, heightDp = 30)
            ClientButton("Mini Games", style = ClientButtonStyle.SECONDARY, onClick = { vm.saveGameControls(GameControlsStore.presetMiniGames()) }, heightDp = 30)
            ClientButton("Minimal", style = ClientButtonStyle.SECONDARY, onClick = { vm.saveGameControls(GameControlsStore.presetMinimal()) }, heightDp = 30)
            ClientButton("Export JSON", icon = Icons.Rounded.FileUpload, style = ClientButtonStyle.GHOST, onClick = { exportJsonLauncher.launch("corn_controls_layout.json") }, heightDp = 30)
            ClientButton("Import JSON", icon = Icons.Rounded.FileDownload, style = ClientButtonStyle.GHOST, onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/*")) }, heightDp = 30)
        }
        ioStatus?.let {
            Text(it, fontSize = 10.sp, color = accentColor)
        }

        // Drag preview canvas
        ClientSectionHeader("LAYOUT CANVAS (${cfg.buttons.size} / ${GameControlsStore.MAX_BUTTONS} BUTTONS)")
        val density = LocalDensity.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F1012))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
        ) {
            val canvasW = with(density) { maxWidth.toPx() }
            val canvasH = with(density) { maxHeight.toPx() }

            cfg.buttons.filter { it.visible }.forEach { btn ->
                val isSel = selected?.id == btn.id
                val bwDp = (btn.widthDp * btn.scale * 0.65f).dp
                val bhDp = (btn.heightDp * btn.scale * 0.65f).dp
                val bwPx = with(density) { bwDp.toPx() }
                val bhPx = with(density) { bhDp.toPx() }
                val maxX = (canvasW - bwPx).coerceAtLeast(1f)
                val maxY = (canvasH - bhPx).coerceAtLeast(1f)

                val bgColor = runCatching { Color(android.graphics.Color.parseColor(btn.bgColorHex)) }.getOrDefault(Color(0xFF14161A))
                val borderColor = if (isSel) {
                    if (btn.locked) Color(0xFFD99A2B) else accentColor
                } else {
                    runCatching { Color(android.graphics.Color.parseColor(btn.borderColorHex)) }.getOrDefault(Color(0x88FFFFFF))
                }
                val textColor = runCatching { Color(android.graphics.Color.parseColor(btn.textColorHex)) }.getOrDefault(Color(0xFFE8EAEE))
                val align = when (btn.textAlign) {
                    "TOP" -> Alignment.TopCenter
                    "BOTTOM" -> Alignment.BottomCenter
                    "LEFT" -> Alignment.CenterStart
                    "RIGHT" -> Alignment.CenterEnd
                    else -> Alignment.Center
                }

                Box(
                    modifier = Modifier
                        .offset { IntOffset((btn.xFraction * maxX).roundToInt(), (btn.yFraction * maxY).roundToInt()) }
                        .width(bwDp)
                        .height(bhDp)
                        .alpha(btn.opacity)
                        .clip(RoundedCornerShape(btn.cornerRadiusDp.dp))
                        .background(bgColor)
                        .border(if (isSel) 1.5.dp else btn.borderWidthDp.coerceAtLeast(0.5f).dp, borderColor, RoundedCornerShape(btn.cornerRadiusDp.dp))
                        .clickable { selectedId = btn.id }
                        .pointerInput(btn.id, btn.locked, canvasW, canvasH) {
                            if (btn.locked) return@pointerInput
                            var curX = 0f
                            var curY = 0f
                            detectDragGestures(
                                onDragStart = {
                                    val live = latestCfg.buttons.firstOrNull { it.id == btn.id } ?: return@detectDragGestures
                                    curX = live.xFraction * maxX
                                    curY = live.yFraction * maxY
                                    selectedId = btn.id
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    curX = (curX + drag.x).coerceIn(0f, maxX)
                                    curY = (curY + drag.y).coerceIn(0f, maxY)
                                    updateButton(btn.id) {
                                        it.copy(
                                            xFraction = (curX / maxX).coerceIn(0f, 1f),
                                            yFraction = (curY / maxY).coerceIn(0f, 1f)
                                        )
                                    }
                                }
                            )
                        }
                        .padding(2.dp),
                    contentAlignment = align
                ) {
                    val display = buildString {
                        if (btn.iconName.isNotBlank() && !btn.showText) append(btn.iconName.take(3).uppercase())
                        else {
                            if (btn.showText) append(btn.label)
                            if (btn.comboKeyCodes.isNotEmpty()) append("+${btn.comboKeyCodes.size}")
                            if (btn.macroSequence.isNotEmpty()) append("M${btn.macroSequence.size}")
                        }
                    }
                    Text(display, fontSize = (btn.textSizeSp * 0.78f).sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Wrapped chip list so 10, 20, 40+ buttons remain directly visible and selectable
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            cfg.buttons.forEach { btn ->
                val isSel = selected?.id == btn.id
                ClientButton(
                    text = (if (!btn.visible) "[H] " else "") + (if (btn.locked) "[L] " else "") + btn.label,
                    style = if (isSel) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                    onClick = { selectedId = btn.id },
                    heightDp = 26
                )
            }
        }

        // Selected key inspector
        if (selected != null) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${selected.label} · ${GameControlsStore.keyNameForCode(selected.keyCode)} (${selected.keyCode})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row {
                        IconButton(onClick = { updateButton(selected.id) { it.copy(visible = !it.visible) } }, modifier = Modifier.size(28.dp)) {
                            Icon(if (selected.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, "Toggle", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { updateButton(selected.id) { it.copy(locked = !it.locked) } }, modifier = Modifier.size(28.dp)) {
                            Icon(if (selected.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, "Lock", tint = if (selected.locked) Color(0xFFC9923B) else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { duplicateButton(selected) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.ContentCopy, "Copy", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                val current = latestCfg
                                vm.saveGameControls(current.copy(buttons = current.buttons.filterNot { it.id == selected.id }))
                                selectedId = null
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, "Delete", tint = BedrockColors.Danger, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                OutlinedTextField(
                    value = selected.label,
                    onValueChange = { txt -> updateButton(selected.id) { it.copy(label = txt.take(12)) } },
                    label = { Text("Custom label", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Show text", fontSize = 11.sp)
                    Switch(checked = selected.showText, onCheckedChange = { v -> updateButton(selected.id) { it.copy(showText = v) } })
                }

                Text("Behavior", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    KeyBehavior.entries.forEach { bh ->
                        val active = selected.resolvedBehavior() == bh
                        ClientButton(bh.label, { updateButton(selected.id) { it.copy(behavior = bh, toggleMode = bh == KeyBehavior.TOGGLE) } }, style = if (active) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                    }
                }
                if (selected.resolvedBehavior() == KeyBehavior.REPEAT) {
                    Text("Repeat interval: ${selected.repeatIntervalMs}ms", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = selected.repeatIntervalMs.toFloat(),
                        onValueChange = { ms -> updateButton(selected.id) { it.copy(repeatIntervalMs = ms.roundToInt()) } },
                        valueRange = 30f..500f
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Combo keys: " + if (selected.comboKeyCodes.isEmpty()) "None" else selected.comboKeyCodes.joinToString("+") { GameControlsStore.keyNameForCode(it) },
                        fontSize = 10.5.sp,
                        modifier = Modifier.weight(1f)
                    )
                    ClientButton("Edit Combo", { showComboDialog = true }, style = ClientButtonStyle.SECONDARY, heightDp = 24)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Macro sequence: " + if (selected.macroSequence.isEmpty()) "None" else selected.macroSequence.joinToString(" → ") { GameControlsStore.keyNameForCode(it) },
                        fontSize = 10.5.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    ClientButton("Edit Macro", { showMacroDialog = true }, style = ClientButtonStyle.SECONDARY, heightDp = 24)
                }

                Text("Display context", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ButtonContext.entries.forEach { ctx ->
                        ClientButton(ctx.label, { updateButton(selected.id) { it.copy(context = ctx) } }, style = if (selected.context == ctx) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pass-through / Swipeable", fontSize = 11.sp)
                        Text("Forwards drag/swipe touch motion underneath to the game.", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = selected.passThrough, onCheckedChange = { v -> updateButton(selected.id) { it.copy(passThrough = v) } })
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = selected.groupId,
                        onValueChange = { g -> updateButton(selected.id) { it.copy(groupId = g.take(20)) } },
                        label = { Text("Drawer group ID", fontSize = 9.5.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Toggle", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Switch(checked = selected.isDrawerToggle, onCheckedChange = { v -> updateButton(selected.id) { it.copy(isDrawerToggle = v) } })
                    }
                }

                Text("Icon", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    GameControlsStore.AVAILABLE_ICONS.forEach { (id, name) ->
                        ClientButton(name, { updateButton(selected.id) { it.copy(iconName = id) } }, style = if (selected.iconName == id) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                    }
                }

                Text("Text align", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("CENTER", "TOP", "BOTTOM", "LEFT", "RIGHT").forEach { a ->
                        ClientButton(a, { updateButton(selected.id) { it.copy(textAlign = a) } }, style = if (selected.textAlign == a) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 22)
                    }
                }

                Text(
                    "Width: ${selected.widthDp}dp · Height: ${selected.heightDp}dp · Scale: ${(selected.scale * 100).roundToInt()}%",
                    fontSize = 10.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(value = selected.widthDp.toFloat(), onValueChange = { w -> updateButton(selected.id) { it.copy(widthDp = w.roundToInt()) } }, valueRange = 28f..160f)
                Slider(value = selected.heightDp.toFloat(), onValueChange = { h -> updateButton(selected.id) { it.copy(heightDp = h.roundToInt()) } }, valueRange = 26f..120f)
                Slider(value = selected.scale, onValueChange = { s -> updateButton(selected.id) { it.copy(scale = s) } }, valueRange = 0.5f..2.2f)

                Text(
                    "Opacity: ${(selected.opacity * 100).roundToInt()}% · Text: ${selected.textSizeSp.roundToInt()}sp · Radius: ${selected.cornerRadiusDp}dp · Border: ${"%.1f".format(selected.borderWidthDp)}dp",
                    fontSize = 10.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(value = selected.opacity, onValueChange = { o -> updateButton(selected.id) { it.copy(opacity = o) } }, valueRange = 0.12f..1f)
                Slider(value = selected.textSizeSp, onValueChange = { t -> updateButton(selected.id) { it.copy(textSizeSp = t) } }, valueRange = 7f..22f)
                Slider(value = selected.cornerRadiusDp.toFloat(), onValueChange = { r -> updateButton(selected.id) { it.copy(cornerRadiusDp = r.roundToInt()) } }, valueRange = 0f..30f)
                Slider(value = selected.borderWidthDp, onValueChange = { bw -> updateButton(selected.id) { it.copy(borderWidthDp = bw) } }, valueRange = 0f..4f)

                VisualColorPicker("Text Color", selected.textColorHex, { hex -> updateButton(selected.id) { it.copy(textColorHex = hex) } })
                VisualColorPicker("Background Color", selected.bgColorHex, { hex -> updateButton(selected.id) { it.copy(bgColorHex = hex) } })
                VisualColorPicker("Border Color", selected.borderColorHex, { hex -> updateButton(selected.id) { it.copy(borderColorHex = hex) } })
            }
        }
    }

    if (showAddDialog) {
        var category by remember { mutableStateOf(GameControlsStore.KeyCategory.POPULAR) }
        var query by remember { mutableStateOf("") }
        var picked by remember { mutableStateOf(GameControlsStore.AVAILABLE_KEYS.first()) }
        var customLabel by remember { mutableStateOf(picked.shortLabel) }
        var listeningKey by remember { mutableStateOf(false) }
        val focusRequester = remember { FocusRequester() }
        val filtered = remember(category, query) {
            if (query.isNotBlank()) GameControlsStore.searchKeys(query)
            else GameControlsStore.keysByCategory(category)
        }
        LaunchedEffect(listeningKey) {
            if (listeningKey) runCatching { focusRequester.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Button (Full Key & Mouse Catalog)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .focusRequester(focusRequester)
                        .focusable()
                        .onKeyEvent { ev ->
                            if (listeningKey && ev.type == KeyEventType.KeyDown) {
                                val code = ev.nativeKeyEvent.keyCode
                                if (code > 0) {
                                    val found = GameControlsStore.AVAILABLE_KEYS.firstOrNull { it.keyCode == code }
                                    picked = found ?: GameControlsStore.KeyOption(
                                        label = android.view.KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_"),
                                        shortLabel = android.view.KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").take(4),
                                        keyCode = code,
                                        category = GameControlsStore.KeyCategory.CORE
                                    )
                                    customLabel = picked.shortLabel
                                    listeningKey = false
                                    return@onKeyEvent true
                                }
                            }
                            false
                        }
                ) {
                    ClientButton(
                        text = if (listeningKey) "Listening… Press any hardware/BT key" else "Press a key to bind",
                        icon = Icons.Rounded.Keyboard,
                        style = if (listeningKey) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                        onClick = { listeningKey = !listeningKey },
                        modifier = Modifier.fillMaxWidth(),
                        heightDp = 30
                    )
                    OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search key (A-Z, Symbols, Mouse, F5…)", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (query.isBlank()) {
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            GameControlsStore.KeyCategory.entries.forEach { cat ->
                                ClientButton(cat.label, { category = cat }, style = if (category == cat) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                            }
                        }
                    }
                    Column(modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        filtered.chunked(3).forEach { trio ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                trio.forEach { opt ->
                                    ClientButton(
                                        text = opt.shortLabel,
                                        style = if (picked == opt) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                        onClick = { picked = opt; customLabel = opt.shortLabel; listeningKey = false },
                                        modifier = Modifier.weight(1f),
                                        heightDp = 28
                                    )
                                }
                                repeat(3 - trio.size) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Text(
                        "${picked.label} (code=${picked.keyCode})" + if (picked.bedrockNote.isNotBlank()) " · ${picked.bedrockNote}" else "",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(value = customLabel, onValueChange = { customLabel = it.take(12) }, label = { Text("Button label", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val current = latestCfg
                    val idx = current.buttons.size
                    val newBtn = VirtualKeyButton(
                        id = "k_${UUID.randomUUID().toString().take(6)}",
                        label = customLabel.ifBlank { picked.shortLabel },
                        keyCode = picked.keyCode,
                        xFraction = (0.10f + (idx % 8) * 0.11f).coerceIn(0.04f, 0.92f),
                        yFraction = (0.18f + ((idx / 8) % 6) * 0.13f).coerceIn(0.08f, 0.88f),
                        toggleMode = picked.defaultToggle,
                        behavior = if (picked.defaultToggle) KeyBehavior.TOGGLE else KeyBehavior.TAP,
                        isHideHudAction = picked.keyCode == android.view.KeyEvent.KEYCODE_F1
                    )
                    vm.saveGameControls(current.copy(enabled = true, buttons = current.buttons + newBtn))
                    selectedId = newBtn.id
                    showAddDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    if (showComboDialog && selected != null) {
        AlertDialog(
            onDismissRequest = { showComboDialog = false },
            title = { Text("Simultaneous Combo Keys", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Selected with ${selected.label} (up to 4):", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    GameControlsStore.AVAILABLE_KEYS.distinctBy { it.keyCode }.chunked(3).forEach { trio ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            trio.forEach { opt ->
                                val active = selected.comboKeyCodes.contains(opt.keyCode)
                                ClientButton(
                                    text = opt.shortLabel,
                                    style = if (active) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                    onClick = {
                                        val next = if (active) selected.comboKeyCodes - opt.keyCode
                                        else (selected.comboKeyCodes + opt.keyCode).take(4)
                                        updateButton(selected.id) { it.copy(comboKeyCodes = next) }
                                    },
                                    modifier = Modifier.weight(1f),
                                    heightDp = 26
                                )
                            }
                            repeat(3 - trio.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showComboDialog = false }) { Text("Done") } }
        )
    }

    if (showMacroDialog && selected != null) {
        AlertDialog(
            onDismissRequest = { showMacroDialog = false },
            title = { Text("Sequential Macro (max 8 steps)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (selected.macroSequence.isEmpty()) "Tap keys below to append sequence:"
                        else selected.macroSequence.joinToString(" → ") { GameControlsStore.keyNameForCode(it) },
                        fontSize = 11.sp,
                        color = accentColor
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ClientButton("Undo step", {
                            if (selected.macroSequence.isNotEmpty()) {
                                updateButton(selected.id) { it.copy(macroSequence = it.macroSequence.dropLast(1)) }
                            }
                        }, style = ClientButtonStyle.SECONDARY, heightDp = 24)
                        ClientButton("Clear", {
                            updateButton(selected.id) { it.copy(macroSequence = emptyList()) }
                        }, style = ClientButtonStyle.GHOST, heightDp = 24)
                    }
                    Column(modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GameControlsStore.AVAILABLE_KEYS.distinctBy { it.keyCode }.chunked(3).forEach { trio ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                trio.forEach { opt ->
                                    ClientButton(
                                        text = opt.shortLabel,
                                        style = ClientButtonStyle.SECONDARY,
                                        onClick = {
                                            if (selected.macroSequence.size < 8) {
                                                updateButton(selected.id) { it.copy(macroSequence = it.macroSequence + opt.keyCode) }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        heightDp = 26
                                    )
                                }
                                repeat(3 - trio.size) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMacroDialog = false }) { Text("Done") } }
        )
    }
}
