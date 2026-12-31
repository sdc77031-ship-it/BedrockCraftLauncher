package com.bedrockcraft.launcher.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.core.common.ControlProfileStore
import com.bedrockcraft.launcher.core.common.InGameSessionState
import com.bedrockcraft.launcher.core.model.ControlProfile
import com.bedrockcraft.launcher.core.model.CustomButtonAction
import com.bedrockcraft.launcher.core.model.CustomButtonConfig
import com.bedrockcraft.launcher.core.model.HudElementConfig
import com.bedrockcraft.launcher.core.model.HudElementType
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.theme.CornRadii
import com.bedrockcraft.launcher.ui.theme.CornTokens
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun InGameControlsScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val profiles by vm.controlProfiles.collectAsStateWithLifecycle()
    val overlayRunning by InGameSessionState.overlayRunning.collectAsStateWithLifecycle()
    val cps by InGameSessionState.cpsStats.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val timerRunning by InGameSessionState.timerRunning.collectAsStateWithLifecycle()
    val timerSec by InGameSessionState.timerElapsedSec.collectAsStateWithLifecycle()

    val activeProfile = remember(profiles) {
        profiles.firstOrNull { it.isActive } ?: profiles.firstOrNull() ?: ControlProfileStore.defaultProfile()
    }

    var tabIndex by remember { mutableIntStateOf(0) }
    var editMode by remember { mutableStateOf(true) }
    var showAddButtonDialog by remember { mutableStateOf(false) }
    var showNewProfileDialog by remember { mutableStateOf(false) }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importControlProfile(uri)
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportControlProfile(activeProfile, uri)
    }

    LaunchedEffect(Unit) {
        while (true) {
            InGameSessionState.tickCpsWindow()
            InGameSessionState.tickTimer()
            delay(250L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("In-Game Menu & Controls", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Floating menu • CPS • Custom Buttons • HUD",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { importPicker.launch(arrayOf("application/json", "*/*")) }) {
                Icon(Icons.Rounded.FileUpload, contentDescription = "Import profile")
            }
            IconButton(onClick = { exportPicker.launch("${activeProfile.name.replace(' ', '_')}.json") }) {
                Icon(Icons.Rounded.FileDownload, contentDescription = "Export profile")
            }
        }

        // Start / Stop Overlay Banner
        val bannerShape = RoundedCornerShape(CornRadii.container)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(bannerShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    CornTokens.BorderWidth,
                    if (overlayRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    bannerShape
                )
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (overlayRunning) "HUD Overlay Active" else "Floating HUD Overlay",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (overlayRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (perms.overlayGranted) "SYSTEM_ALERT_WINDOW only: HUD/CPS. Cannot inject keys into Minecraft — use Virtual Keys inside the game window."
                        else "Overlay permission required for floating HUD. Real game buttons run inside MinecraftHostActivity without this permission.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!perms.overlayGranted) {
                    Button(onClick = {
                        vm.refreshPermissions()
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            )
                        }
                    }) { Text("Grant") }
                } else if (overlayRunning) {
                    Button(
                        onClick = { vm.stopInGameOverlay() },
                        colors = ButtonDefaults.buttonColors(containerColor = CornTokens.StatusError)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop")
                    }
                } else {
                    Button(onClick = { vm.startInGameOverlay() }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Start")
                    }
                }
        }

        // Profile switcher strip
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            profiles.forEach { prof ->
                ClientButton(
                    text = prof.name,
                    style = if (prof.id == activeProfile.id) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                    onClick = { vm.selectControlProfile(prof.id) },
                    heightDp = 30
                )
            }
            OutlinedButton(
                onClick = { showNewProfileDialog = true },
                shape = RoundedCornerShape(CornRadii.control),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("New")
            }
            IconButton(onClick = { vm.resetControlProfile(activeProfile.id) }) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset layout")
            }
        }

        TabRow(selectedTabIndex = tabIndex, containerColor = MaterialTheme.colorScheme.surface) {
            listOf("Layout", "Buttons", "HUD", "CPS").forEachIndexed { idx, title ->
                Tab(selected = tabIndex == idx, onClick = { tabIndex = idx }, text = { Text(title) })
            }
        }

        when (tabIndex) {
            0 -> LayoutCanvasTab(
                profile = activeProfile,
                editMode = editMode,
                onEditModeChange = { editMode = it },
                onUpdateProfile = { vm.saveControlProfile(it) },
                onTapCps = { InGameSessionState.recordRealTap() },
                cpsCurrent = cps.currentCps
            )
            1 -> ButtonsListTab(
                profile = activeProfile,
                onAddButton = { showAddButtonDialog = true },
                onUpdateProfile = { vm.saveControlProfile(it) }
            )
            2 -> HudListTab(
                profile = activeProfile,
                onUpdateProfile = { vm.saveControlProfile(it) }
            )
            3 -> CpsTesterTab(
                profile = activeProfile,
                cpsCurrent = cps.currentCps,
                cpsMax = cps.maxCps,
                cpsAvg = cps.avgCps,
                totalClicks = cps.totalClicks,
                timerRunning = timerRunning,
                timerText = InGameSessionState.formatDuration(timerSec),
                onTap = { InGameSessionState.recordRealTap() },
                onResetCps = { InGameSessionState.resetCps() },
                onToggleTimer = { InGameSessionState.toggleTimer() },
                onResetTimer = { InGameSessionState.resetTimer() },
                onUpdateProfile = { vm.saveControlProfile(it) }
            )
        }
    }

    if (showAddButtonDialog) {
        var label by remember { mutableStateOf("BTN") }
        var action by remember { mutableStateOf(CustomButtonAction.RESET_CPS) }
        var colorHex by remember { mutableStateOf("#319795") }
        AlertDialog(
            onDismissRequest = { showAddButtonDialog = false },
            title = { Text("Add Custom Button") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = label, onValueChange = { label = it.take(12) }, label = { Text("Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Action (real launcher/overlay capability)", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CustomButtonAction.entries.filter { it !in setOf(CustomButtonAction.TOGGLE_MENU, CustomButtonAction.PTT_HOLD, CustomButtonAction.MUTE_VOICE, CustomButtonAction.TOGGLE_VOICE_OVERLAY) }.forEach { act ->
                            ClientButton(
                                text = act.name.replace('_', ' '),
                                style = if (action == act) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                onClick = { action = act },
                                heightDp = 28
                            )
                        }
                    }
                    com.bedrockcraft.launcher.ui.components.VisualColorPicker("Button Color", colorHex, { colorHex = it })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newBtn = CustomButtonConfig(
                        id = "btn_${UUID.randomUUID().toString().take(6)}",
                        label = label.ifBlank { "BTN" },
                        action = action,
                        xFraction = 0.5f,
                        yFraction = 0.5f,
                        colorHex = colorHex
                    )
                    vm.saveControlProfile(activeProfile.copy(buttons = activeProfile.buttons + newBtn))
                    showAddButtonDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddButtonDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNewProfileDialog) {
        var profName by remember { mutableStateOf("PvP Layout") }
        AlertDialog(
            onDismissRequest = { showNewProfileDialog = false },
            title = { Text("New Control Profile") },
            text = {
                OutlinedTextField(value = profName, onValueChange = { profName = it }, label = { Text("Profile Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    val created = ControlProfileStore.defaultProfile(
                        id = "prof_${UUID.randomUUID().toString().take(8)}",
                        name = profName.trim().ifBlank { "Custom Profile" }
                    )
                    vm.saveControlProfile(created)
                    vm.selectControlProfile(created.id)
                    showNewProfileDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewProfileDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun LayoutCanvasTab(
    profile: ControlProfile,
    editMode: Boolean,
    onEditModeChange: (Boolean) -> Unit,
    onUpdateProfile: (ControlProfile) -> Unit,
    onTapCps: () -> Unit,
    cpsCurrent: Int
) {
    val density = LocalDensity.current
    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (editMode) "Edit Mode — drag buttons & HUD items" else "Preview Mode — tap buttons to test",
                style = MaterialTheme.typography.labelLarge
            )
            Switch(checked = editMode, onCheckedChange = onEditModeChange)
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(CornTokens.NeutralDarkBg, RoundedCornerShape(CornRadii.control))
                .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.control))
        ) {
            val wPx = with(density) { maxWidth.toPx() }
            val hPx = with(density) { maxHeight.toPx() }

            Text(
                text = "Minecraft Viewport Preview",
                color = Color(0x33FFFFFF),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.Center)
            )

            // HUD elements
            profile.hudElements.filter { it.enabled }.forEach { el ->
                val xPx = (el.xFraction * wPx).roundToInt()
                val yPx = (el.yFraction * hPx).roundToInt()
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xBF101214),
                    border = BorderStroke(0.75.dp, if (editMode) CornTokens.Amber else CornTokens.NeutralDarkOutline),
                    modifier = Modifier
                        .offset { IntOffset(xPx, yPx) }
                        .alpha(el.opacity.coerceIn(0.2f, 1f))
                        .pointerInput(editMode, el.id, profile) {
                            if (!editMode) return@pointerInput
                            var curX = el.xFraction
                            var curY = el.yFraction
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                curX = (curX + dragAmount.x / wPx).coerceIn(0f, 0.85f)
                                curY = (curY + dragAmount.y / hPx).coerceIn(0f, 0.88f)
                                onUpdateProfile(
                                    profile.copy(hudElements = profile.hudElements.map {
                                        if (it.id == el.id) it.copy(xFraction = curX, yFraction = curY) else it
                                    })
                                )
                            }
                        }
                ) {
                    Text(
                        text = if (el.type == HudElementType.CPS) "CPS: $cpsCurrent" else el.label,
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            // Custom buttons
            profile.buttons.filter { it.visible }.forEach { b ->
                val xPx = (b.xFraction * wPx).roundToInt()
                val yPx = (b.yFraction * hPx).roundToInt()
                val color = runCatching { Color(android.graphics.Color.parseColor(b.colorHex)) }.getOrDefault(CornTokens.Amber)
                Surface(
                    shape = RoundedCornerShape(CornRadii.control),
                    color = color,
                    border = if (b.showBorder) BorderStroke(0.75.dp, Color.White.copy(alpha = 0.6f)) else null,
                    modifier = Modifier
                        .offset { IntOffset(xPx, yPx) }
                        .size((b.widthDp * 0.78f).dp, (b.heightDp * 0.78f).dp)
                        .alpha(b.opacity.coerceIn(0.2f, 1f))
                        .pointerInput(editMode, b.id, profile) {
                            if (!editMode) return@pointerInput
                            var curX = b.xFraction
                            var curY = b.yFraction
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                curX = (curX + dragAmount.x / wPx).coerceIn(0f, 0.85f)
                                curY = (curY + dragAmount.y / hPx).coerceIn(0f, 0.82f)
                                onUpdateProfile(
                                    profile.copy(buttons = profile.buttons.map {
                                        if (it.id == b.id) it.copy(xFraction = curX, yFraction = curY) else it
                                    })
                                )
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(b.label, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Text(
            "Note: Custom buttons trigger genuine Android/launcher actions (In-Game Menu, Reset CPS, Timer, Ping). No illegal touch injection or hidden APIs are used.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ButtonsListTab(
    profile: ControlProfile,
    onAddButton: () -> Unit,
    onUpdateProfile: (ControlProfile) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(onClick = onAddButton, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Create Custom Button")
            }
        }
        items(profile.buttons, key = { it.id }) { b ->
            val itemShape = RoundedCornerShape(CornRadii.container)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(itemShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, itemShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(b.label, style = MaterialTheme.typography.titleSmall)
                            Text("Action: ${b.action.name.replace('_', ' ')}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = b.visible, onCheckedChange = { vis ->
                            onUpdateProfile(profile.copy(buttons = profile.buttons.map { if (it.id == b.id) it.copy(visible = vis) else it }))
                        })
                        if (b.action != CustomButtonAction.TOGGLE_MENU) {
                            IconButton(onClick = {
                                onUpdateProfile(profile.copy(buttons = profile.buttons.filterNot { it.id == b.id }))
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = CornTokens.StatusError)
                            }
                        }
                    }
                    Text("Size: ${b.widthDp}x${b.heightDp}dp • Opacity: ${(b.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = b.opacity,
                        onValueChange = { op ->
                            onUpdateProfile(profile.copy(buttons = profile.buttons.map { if (it.id == b.id) it.copy(opacity = op) else it }))
                        },
                        valueRange = 0.2f..1f
                    )
            }
        }
    }
}

@Composable
private fun HudListTab(
    profile: ControlProfile,
    onUpdateProfile: (ControlProfile) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(profile.hudElements, key = { it.id }) { el ->
            val hudShape = RoundedCornerShape(CornRadii.container)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(hudShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, hudShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${el.label} (${el.type.name})", style = MaterialTheme.typography.titleSmall)
                            val note = when (el.type) {
                                HudElementType.FPS -> "Honest limit: Android blocks cross-process GPU FPS"
                                HudElementType.COORDS, HudElementType.FACING -> "Requires active BDS proximity bridge"
                                else -> "Live value in floating HUD"
                            }
                            Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = el.enabled, onCheckedChange = { en ->
                            onUpdateProfile(profile.copy(hudElements = profile.hudElements.map { if (it.id == el.id) it.copy(enabled = en) else it }))
                        })
                    }
                    if (el.enabled) {
                        Text("Scale: ${"%.1f".format(el.scale)}x • Opacity: ${(el.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = el.scale,
                            onValueChange = { sc ->
                                onUpdateProfile(profile.copy(hudElements = profile.hudElements.map { if (it.id == el.id) it.copy(scale = sc) else it }))
                            },
                            valueRange = 0.6f..1.8f
                        )
                        Slider(
                            value = el.opacity,
                            onValueChange = { op ->
                                onUpdateProfile(profile.copy(hudElements = profile.hudElements.map { if (it.id == el.id) it.copy(opacity = op) else it }))
                            },
                            valueRange = 0.2f..1f
                        )
                    }
            }
        }
    }
}

@Composable
private fun CpsTesterTab(
    profile: ControlProfile,
    cpsCurrent: Int,
    cpsMax: Int,
    cpsAvg: Float,
    totalClicks: Long,
    timerRunning: Boolean,
    timerText: String,
    onTap: () -> Unit,
    onResetCps: () -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onUpdateProfile: (ControlProfile) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            val cpsShape = RoundedCornerShape(CornRadii.container)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cpsShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, cpsShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    CpsMetric("Current", "$cpsCurrent")
                    CpsMetric("Max", "$cpsMax")
                    CpsMetric("Avg", "%.1f".format(cpsAvg))
                    CpsMetric("Total", "$totalClicks")
                }
                Button(
                    onClick = onTap,
                    modifier = Modifier.fillMaxWidth().height(92.dp),
                    shape = RoundedCornerShape(CornRadii.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    border = BorderStroke(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline)
                ) {
                    Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Tap to measure CPS", fontWeight = FontWeight.SemiBold)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onResetCps, modifier = Modifier.weight(1f), shape = RoundedCornerShape(CornRadii.control)) { Text("Reset CPS") }
                    Button(onClick = onToggleTimer, modifier = Modifier.weight(1f), shape = RoundedCornerShape(CornRadii.control)) {
                        Text(if (timerRunning) "Pause $timerText" else "Start $timerText")
                    }
                    OutlinedButton(onClick = onResetTimer, shape = RoundedCornerShape(CornRadii.control)) { Text("0:00") }
                }
            }
        }
        item {
            val cfgShape = RoundedCornerShape(CornRadii.container)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cfgShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, cfgShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Show CPS in Overlay", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = profile.cpsEnabled, onCheckedChange = { onUpdateProfile(profile.copy(cpsEnabled = it)) })
                }
                Text("CPS Scale: ${"%.1f".format(profile.cpsScale)}x", style = MaterialTheme.typography.labelSmall)
                Slider(value = profile.cpsScale, onValueChange = { onUpdateProfile(profile.copy(cpsScale = it)) }, valueRange = 0.6f..2.0f)
                Text("CPS Opacity: ${(profile.cpsOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(value = profile.cpsOpacity, onValueChange = { onUpdateProfile(profile.copy(cpsOpacity = it)) }, valueRange = 0.2f..1f)
            }
        }
    }
}

@Composable
private fun CpsMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
