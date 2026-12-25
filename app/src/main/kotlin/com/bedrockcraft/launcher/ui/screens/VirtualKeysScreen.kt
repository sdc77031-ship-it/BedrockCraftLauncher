package com.bedrockcraft.launcher.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.core.common.GameControlsStore
import com.bedrockcraft.launcher.core.model.VirtualKeyButton
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientSectionHeader
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun VirtualKeysScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val cfg by vm.gameControls.collectAsStateWithLifecycle()
    var selectedId by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.reloadGameControls() }

    val selected = cfg.buttons.firstOrNull { it.id == selectedId } ?: cfg.buttons.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top toggles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Enable In-Game Virtual Keycaps", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Dispatches real Android KeyEvents inside the game window.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = cfg.enabled, onCheckedChange = { vm.saveGameControls(cfg.copy(enabled = it)) })
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Unbuffered Touchscreen Input", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Calls requestUnbufferedDispatch() for lower touch latency (opt-in).", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = cfg.unbufferedTouchEnabled, onCheckedChange = { vm.saveGameControls(cfg.copy(unbufferedTouchEnabled = it)) })
        }

        // Presets + Add
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ClientButton("Add Key", icon = Icons.Rounded.Add, style = ClientButtonStyle.PRIMARY, onClick = { showAddDialog = true }, heightDp = 28)
            ClientButton("PvP Preset", style = ClientButtonStyle.SECONDARY, onClick = { vm.saveGameControls(GameControlsStore.presetPvp()) }, heightDp = 28)
            ClientButton("Survival Preset", style = ClientButtonStyle.SECONDARY, onClick = { vm.saveGameControls(GameControlsStore.presetSurvival()) }, heightDp = 28)
            ClientButton("Minimal", style = ClientButtonStyle.SECONDARY, onClick = { vm.saveGameControls(GameControlsStore.presetMinimal()) }, heightDp = 28)
        }

        // Drag preview canvas (16:9 landscape aspect simulation)
        ClientSectionHeader("LAYOUT CANVAS (DRAG KEYS)")
        val density = LocalDensity.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF0B0D10))
                .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
        ) {
            val canvasW = with(density) { maxWidth.toPx() }
            val canvasH = with(density) { maxHeight.toPx() }

            cfg.buttons.forEach { btn ->
                val isSel = selected?.id == btn.id
                val bwPx = with(density) { (btn.widthDp * 0.65f).dp.toPx() }
                val bhPx = with(density) { (btn.heightDp * 0.65f).dp.toPx() }
                val maxX = (canvasW - bwPx).coerceAtLeast(1f)
                val maxY = (canvasH - bhPx).coerceAtLeast(1f)

                Box(
                    modifier = Modifier
                        .offset { IntOffset((btn.xFraction * maxX).roundToInt(), (btn.yFraction * maxY).roundToInt()) }
                        .width((btn.widthDp * 0.65f).dp)
                        .height((btn.heightDp * 0.65f).dp)
                        .alpha(btn.opacity)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isSel) Color(0xCC1F9D55) else Color(0xCC1C2128))
                        .border(if (isSel) 1.5.dp else 0.75.dp, if (isSel) Color(0xFF2EC46A) else Color(0x88FFFFFF), RoundedCornerShape(4.dp))
                        .clickable { selectedId = btn.id }
                        .pointerInput(btn.id, canvasW, canvasH) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                selectedId = btn.id
                                val nx = ((btn.xFraction * maxX) + drag.x).coerceIn(0f, maxX) / maxX
                                val ny = ((btn.yFraction * maxY) + drag.y).coerceIn(0f, maxY) / maxY
                                vm.saveGameControls(
                                    cfg.copy(buttons = cfg.buttons.map { if (it.id == btn.id) it.copy(xFraction = nx, yFraction = ny) else it })
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(btn.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        // Selected key inspector
        if (selected != null) {
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Selected: ${selected.label} (keyCode=${selected.keyCode})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(
                        onClick = {
                            vm.saveGameControls(cfg.copy(buttons = cfg.buttons.filterNot { it.id == selected.id }))
                            selectedId = null
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = BedrockColors.Danger, modifier = Modifier.size(16.dp))
                    }
                }
                Text("Width: ${selected.widthDp}dp", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = selected.widthDp.toFloat(),
                    onValueChange = { w ->
                        vm.saveGameControls(cfg.copy(buttons = cfg.buttons.map { if (it.id == selected.id) it.copy(widthDp = w.roundToInt()) else it }))
                    },
                    valueRange = 30f..100f
                )
                Text("Height: ${selected.heightDp}dp", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = selected.heightDp.toFloat(),
                    onValueChange = { h ->
                        vm.saveGameControls(cfg.copy(buttons = cfg.buttons.map { if (it.id == selected.id) it.copy(heightDp = h.roundToInt()) else it }))
                    },
                    valueRange = 28f..80f
                )
                Text("Opacity: ${(selected.opacity * 100).roundToInt()}%", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = selected.opacity,
                    onValueChange = { o ->
                        vm.saveGameControls(cfg.copy(buttons = cfg.buttons.map { if (it.id == selected.id) it.copy(opacity = o) else it }))
                    },
                    valueRange = 0.15f..1f
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Toggle Mode (tap to latch)", fontSize = 11.5.sp)
                    Switch(
                        checked = selected.toggleMode,
                        onCheckedChange = { t ->
                            vm.saveGameControls(cfg.copy(buttons = cfg.buttons.map { if (it.id == selected.id) it.copy(toggleMode = t) else it }))
                        }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        var pickedIdx by remember { mutableStateOf(0) }
        var customLabel by remember { mutableStateOf("Q") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Virtual Key", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = customLabel, onValueChange = { customLabel = it.take(8) }, label = { Text("Button label", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        GameControlsStore.AVAILABLE_KEYS.forEachIndexed { idx, opt ->
                            ClientButton(
                                text = opt.label,
                                style = if (pickedIdx == idx) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                onClick = {
                                    pickedIdx = idx
                                    customLabel = opt.label.substringBefore(' ').take(6)
                                },
                                heightDp = 26
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val opt = GameControlsStore.AVAILABLE_KEYS[pickedIdx]
                    val newBtn = VirtualKeyButton(
                        id = "k_${UUID.randomUUID().toString().take(6)}",
                        label = customLabel.ifBlank { opt.label.take(4) },
                        keyCode = opt.keyCode,
                        xFraction = 0.5f,
                        yFraction = 0.5f,
                        toggleMode = opt.defaultToggle
                    )
                    vm.saveGameControls(cfg.copy(enabled = true, buttons = cfg.buttons + newBtn))
                    selectedId = newBtn.id
                    showAddDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
