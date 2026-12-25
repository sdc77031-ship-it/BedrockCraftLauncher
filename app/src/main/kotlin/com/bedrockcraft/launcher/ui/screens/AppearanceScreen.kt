package com.bedrockcraft.launcher.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.core.common.AppearanceStore
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.model.AppearanceProfile
import com.bedrockcraft.launcher.core.model.BackgroundConfig
import com.bedrockcraft.launcher.core.model.BackgroundMediaType
import com.bedrockcraft.launcher.core.model.BackgroundScaleMode
import com.bedrockcraft.launcher.core.model.ScreenBackgroundTarget
import com.bedrockcraft.launcher.ui.components.CustomBackgroundLayer
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import kotlin.math.roundToInt

@Composable
fun AppearanceScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenHudEditor: () -> Unit
) {
    val profiles by vm.appearanceProfiles.collectAsStateWithLifecycle()
    val activeProfile = remember(profiles) {
        profiles.firstOrNull { it.isActive } ?: profiles.firstOrNull() ?: AppearanceStore.presetMinimal()
    }

    var target by remember { mutableStateOf(ScreenBackgroundTarget.GLOBAL) }
    var previewPlaying by remember { mutableStateOf(true) }
    var showNewDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val hasOverride = target != ScreenBackgroundTarget.GLOBAL &&
        activeProfile.screenBackgrounds.containsKey(target.key) &&
        activeProfile.screenBackgrounds[target.key]?.type != BackgroundMediaType.NONE

    val currentBg = remember(activeProfile, target) {
        if (target == ScreenBackgroundTarget.GLOBAL) {
            activeProfile.globalBackground
        } else {
            activeProfile.screenBackgrounds[target.key] ?: activeProfile.globalBackground
        }
    }

    fun updateBg(transform: (BackgroundConfig) -> BackgroundConfig) {
        val next = transform(currentBg)
        val updatedProfile = if (target == ScreenBackgroundTarget.GLOBAL) {
            activeProfile.copy(globalBackground = next)
        } else {
            activeProfile.copy(screenBackgrounds = activeProfile.screenBackgrounds + (target.key to next))
        }
        vm.saveAppearanceProfile(updatedProfile)
    }

    fun clearTargetOverride() {
        val updated = if (target == ScreenBackgroundTarget.GLOBAL) {
            activeProfile.copy(globalBackground = BackgroundConfig())
        } else {
            activeProfile.copy(screenBackgrounds = activeProfile.screenBackgrounds - target.key)
        }
        vm.saveAppearanceProfile(updated)
    }

    // Android Photo Picker (Images & Videos) + SAF fallback
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.importBackgroundImage(uri, target)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.importBackgroundVideo(uri, target)
    }
    val fileImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackgroundImage(uri, target)
    }
    val fileVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackgroundVideo(uri, target)
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportAppearanceProfile(activeProfile, uri)
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importAppearanceProfile(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f))
    ) {
        // Slim gaming top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
            }
            Text(
                text = "Appearance & Backgrounds",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = { importPicker.launch(arrayOf("application/json", "*/*")) }) {
                Icon(Icons.Rounded.FileUpload, contentDescription = "Import profile", modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = { exportPicker.launch("${activeProfile.name.replace(' ', '_')}_appearance.json") }) {
                Icon(Icons.Rounded.FileDownload, contentDescription = "Export profile", modifier = Modifier.size(19.dp))
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Profiles strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "PROFILES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Row {
                        IconButton(onClick = { showRenameDialog = true }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Rename", modifier = Modifier.size(15.dp))
                        }
                        if (profiles.size > 1) {
                            IconButton(
                                onClick = { vm.deleteAppearanceProfile(activeProfile.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = BedrockColors.Danger, modifier = Modifier.size(15.dp))
                            }
                        }
                        IconButton(onClick = { showNewDialog = true }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = "New profile", modifier = Modifier.size(17.dp))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profiles.forEach { prof ->
                        val selected = prof.id == activeProfile.id
                        MinimalChip(
                            label = prof.name,
                            selected = selected,
                            onClick = { vm.selectAppearanceProfile(prof.id) }
                        )
                    }
                }
            }

            // Jump to Custom HUD Editor
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenHudEditor)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.DashboardCustomize, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Custom HUD Editor", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${activeProfile.hudWidgets.count { it.enabled }} active widgets · FPS, CPS, Image, Video, Shapes",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text("Open →", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            // Per-screen target selector
            item {
                Text(
                    "TARGET SCREEN",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScreenBackgroundTarget.entries.forEach { t ->
                        val overridden = t != ScreenBackgroundTarget.GLOBAL &&
                            activeProfile.screenBackgrounds[t.key]?.type.let { it != null && it != BackgroundMediaType.NONE }
                        MinimalChip(
                            label = if (overridden) "${t.label} •" else t.label,
                            selected = target == t,
                            onClick = { target = t }
                        )
                    }
                }
            }

            // Interactive live preview canvas (drag to pan/crop!)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp))
                        .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .pointerInput(target, currentBg.type, currentBg.localPath) {
                            if (currentBg.type != BackgroundMediaType.NONE) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val w = size.width.coerceAtLeast(1)
                                    val h = size.height.coerceAtLeast(1)
                                    updateBg {
                                        it.copy(
                                            panX = (it.panX + dragAmount.x / (w * 0.5f)).coerceIn(-1f, 1f),
                                            panY = (it.panY + dragAmount.y / (h * 0.5f)).coerceIn(-1f, 1f)
                                        )
                                    }
                                }
                            }
                        }
                ) {
                    CustomBackgroundLayer(
                        config = currentBg,
                        playVideo = previewPlaying
                    )
                    if (currentBg.type == BackgroundMediaType.NONE) {
                        Text(
                            "No background set for ${target.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color(0x99000000))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${currentBg.type.name} · ${currentBg.originalName.ifBlank { "media" }} (${FormatUtils.formatBytes(currentBg.fileSizeBytes)}) · Drag to pan",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (currentBg.type == BackgroundMediaType.VIDEO) {
                                IconButton(
                                    onClick = { previewPlaying = !previewPlaying },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        if (previewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { clearTargetOverride() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = BedrockColors.Danger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    if (target != ScreenBackgroundTarget.GLOBAL && !hasOverride && currentBg.type != BackgroundMediaType.NONE) {
                        Surface(
                            color = Color(0xAA0B0D10),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        ) {
                            Text("Using Global", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }
            }

            // Pick Image / Video buttons (Photo Picker + SAF Files)
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Photo", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Video", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { fileImagePicker.launch(arrayOf("image/jpeg", "image/png", "image/webp")) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Image File", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { fileVideoPicker.launch(arrayOf("video/mp4", "video/webm", "video/*")) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Video File", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Limits: images up to 20 MB (JPG/PNG/WEBP), videos up to 80 MB / 180s (MP4/WEBM). Videos auto-pause in background.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Transform & visual sliders
            if (currentBg.type != BackgroundMediaType.NONE) {
                item {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))
                    Text("SCALE & ADJUSTMENTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BackgroundScaleMode.entries.forEach { mode ->
                            MinimalChip(
                                label = mode.name,
                                selected = currentBg.scaleMode == mode,
                                onClick = { updateBg { it.copy(scaleMode = mode) } }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { updateBg { it.copy(zoom = 1f, panX = 0f, panY = 0f) } }) {
                            Text("Reset Crop", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    LabeledSlider("Zoom / Crop", "${((currentBg.zoom) * 100).roundToInt()}%", currentBg.zoom, 1f..3f) { v ->
                        updateBg { it.copy(zoom = v) }
                    }
                    LabeledSlider("Dimming", "${(currentBg.dimAlpha * 100).roundToInt()}%", currentBg.dimAlpha, 0f..0.90f) { v ->
                        updateBg { it.copy(dimAlpha = v) }
                    }
                    LabeledSlider("Blur (Android 12+)", "${currentBg.blurRadiusDp.roundToInt()}dp", currentBg.blurRadiusDp, 0f..25f) { v ->
                        updateBg { it.copy(blurRadiusDp = v) }
                    }
                    LabeledSlider("Opacity", "${(currentBg.opacity * 100).roundToInt()}%", currentBg.opacity, 0.1f..1f) { v ->
                        updateBg { it.copy(opacity = v) }
                    }
                    LabeledSlider("Brightness", "${(currentBg.brightness * 100).roundToInt()}%", currentBg.brightness, 0.3f..1.5f) { v ->
                        updateBg { it.copy(brightness = v) }
                    }
                }

                // Video-specific controls + trim range
                if (currentBg.type == BackgroundMediaType.VIDEO) {
                    item {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.height(8.dp))
                        Text("VIDEO OPTIONS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                        SwitchRow("Enable video background", currentBg.videoEnabled) { en -> updateBg { it.copy(videoEnabled = en) } }
                        SwitchRow("Auto-loop", currentBg.videoLoop) { en -> updateBg { it.copy(videoLoop = en) } }
                        SwitchRow("Muted", currentBg.videoMuted) { en -> updateBg { it.copy(videoMuted = en) } }

                        val durSec = (currentBg.videoDurationMs / 1000f).coerceAtLeast(1f)
                        if (currentBg.videoDurationMs > 1500L) {
                            val startSec = (currentBg.videoStartMs / 1000f).coerceIn(0f, durSec - 0.5f)
                            val endSec = if (currentBg.videoEndMs > currentBg.videoStartMs) {
                                (currentBg.videoEndMs / 1000f).coerceIn(startSec + 0.5f, durSec)
                            } else durSec
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Trim duration", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    "${startSec.roundToInt()}s – ${endSec.roundToInt()}s / ${durSec.roundToInt()}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            RangeSlider(
                                value = startSec..endSec,
                                onValueChange = { range ->
                                    updateBg {
                                        it.copy(
                                            videoStartMs = (range.start * 1000f).toLong(),
                                            videoEndMs = (range.endInclusive * 1000f).toLong()
                                        )
                                    }
                                },
                                valueRange = 0f..durSec
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("New Appearance Profile") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Custom / Night PvP / Clean") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.createAppearanceProfile(name.ifBlank { "Custom" })
                    showNewDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRenameDialog) {
        var name by remember(activeProfile.id) { mutableStateOf(activeProfile.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Profile") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.renameAppearanceProfile(activeProfile.id, name)
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
internal fun MinimalChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            0.75.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
internal fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
