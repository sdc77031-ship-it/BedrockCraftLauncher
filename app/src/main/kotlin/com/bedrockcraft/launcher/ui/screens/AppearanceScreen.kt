package com.bedrockcraft.launcher.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.core.common.AppearanceStore
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.model.BackgroundConfig
import com.bedrockcraft.launcher.core.model.BackgroundMediaType
import com.bedrockcraft.launcher.core.model.BackgroundScaleMode
import com.bedrockcraft.launcher.core.model.ScreenBackgroundTarget
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientIconButton
import com.bedrockcraft.launcher.ui.components.ClientTabItem
import com.bedrockcraft.launcher.ui.components.CustomBackgroundLayer
import com.bedrockcraft.launcher.core.model.CustomThemeTokens
import com.bedrockcraft.launcher.core.model.LauncherPluginType
import com.bedrockcraft.launcher.core.model.PluginManifest
import com.bedrockcraft.launcher.core.model.PluginPermission
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import com.bedrockcraft.launcher.ui.theme.CornRadii
import com.bedrockcraft.launcher.ui.theme.CornSpacing
import com.bedrockcraft.launcher.ui.theme.CornTokens
import kotlin.math.roundToInt

/**
 * Desktop-style Appearance & Backgrounds Workbench:
 * - Wide/landscape: Left Targets panel | Center interactive preview | Right Properties inspector
 * - Portrait: Top toolbar | Interactive preview | Tabbed Targets / Media / Adjust workbench
 */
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
    val config = LocalConfiguration.current
    val isWide = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 640

    var target by remember { mutableStateOf(ScreenBackgroundTarget.GLOBAL) }
    var previewPlaying by remember { mutableStateOf(true) }
    var mobileTab by remember { mutableIntStateOf(0) } // Targets | Media | Adjust
    var showNewDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val hasOverride = target != ScreenBackgroundTarget.GLOBAL &&
        activeProfile.screenBackgrounds[target.key]?.type.let { it != null && it != BackgroundMediaType.NONE }

    val currentBg = remember(activeProfile, target) {
        if (target == ScreenBackgroundTarget.GLOBAL) activeProfile.globalBackground
        else activeProfile.screenBackgrounds[target.key] ?: activeProfile.globalBackground
    }

    fun updateBg(transform: (BackgroundConfig) -> BackgroundConfig) {
        val next = transform(currentBg)
        val updated = if (target == ScreenBackgroundTarget.GLOBAL) {
            activeProfile.copy(globalBackground = next)
        } else {
            activeProfile.copy(screenBackgrounds = activeProfile.screenBackgrounds + (target.key to next))
        }
        vm.saveAppearanceProfile(updated)
    }

    fun clearTargetOverride() {
        val updated = if (target == ScreenBackgroundTarget.GLOBAL) {
            activeProfile.copy(globalBackground = BackgroundConfig())
        } else {
            activeProfile.copy(screenBackgrounds = activeProfile.screenBackgrounds - target.key)
        }
        vm.saveAppearanceProfile(updated)
    }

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
    val activeThemeId by vm.activeThemeId.collectAsStateWithLifecycle()
    val customThemes by vm.customThemes.collectAsStateWithLifecycle()
    val currentTheme = remember(activeThemeId, customThemes) {
        customThemes.firstOrNull { it.id == activeThemeId }
    }
    var pendingThemeExport by remember { mutableStateOf<CustomThemeTokens?>(null) }
    val exportThemePluginPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val th = pendingThemeExport
        pendingThemeExport = null
        if (uri != null && th != null) {
            val manifest = PluginManifest(
                id = "user.theme.${th.id.lowercase().replace(Regex("[^a-z0-9._-]"), "_")}",
                name = th.name,
                version = "1.0.0",
                apiVersion = 1,
                author = "User",
                description = "Пользовательская тема, экспортированная из Appearance",
                type = LauncherPluginType.THEME,
                permissions = listOf(PluginPermission.THEME_OVERRIDE),
                iconHex = th.primaryHex,
                themeTokens = th
            )
            vm.exportCornPluginToUri(manifest, uri)
        }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importAppearanceProfile(uri)
    }

    val previewCanvas: @Composable (Modifier) -> Unit = { mod ->
        Box(
            modifier = mod
                .background(CornTokens.NeutralDarkBg)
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
            CustomBackgroundLayer(config = currentBg, playVideo = previewPlaying)
            if (currentBg.type == BackgroundMediaType.NONE) {
                Text("No media for ${target.label}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
            } else {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Color(0xAA0A0C0F))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "${currentBg.type.name} · ${currentBg.originalName.ifBlank { "media" }} (${FormatUtils.formatBytes(currentBg.fileSizeBytes)})",
                        fontSize = 10.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (currentBg.type == BackgroundMediaType.VIDEO) {
                        ClientIconButton(
                            icon = if (previewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            onClick = { previewPlaying = !previewPlaying },
                            sizeDp = 22
                        )
                    }
                    ClientIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = CornTokens.StatusError,
                        onClick = { clearTargetOverride() },
                        sizeDp = 22
                    )
                }
            }
            if (target != ScreenBackgroundTarget.GLOBAL && !hasOverride && currentBg.type != BackgroundMediaType.NONE) {
                Text(
                    "Inheriting Global",
                    fontSize = 9.5.sp,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(Color(0xAA0B0D10), RoundedCornerShape(CornRadii.badge))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
    }

    val targetsPane: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(
                "Экраны",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            ScreenBackgroundTarget.entries.filter { it != ScreenBackgroundTarget.VOICE }.forEach { t ->
                val selected = target == t
                val overridden = t != ScreenBackgroundTarget.GLOBAL &&
                    activeProfile.screenBackgrounds[t.key]?.type.let { it != null && it != BackgroundMediaType.NONE }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { target = t }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        t.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (overridden) {
                        Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
            Spacer(Modifier.height(8.dp))
            ClientButton(
                text = "HUD Editor",
                icon = Icons.Rounded.DashboardCustomize,
                style = ClientButtonStyle.SECONDARY,
                onClick = onOpenHudEditor,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                heightDp = 30
            )
        }
    }

    val mediaControlsPane: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Источник · ${target.label}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClientButton("Photo", { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, icon = Icons.Rounded.Image, style = ClientButtonStyle.PRIMARY, modifier = Modifier.weight(1f), heightDp = 30)
                ClientButton("Video", { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }, icon = Icons.Rounded.VideoLibrary, style = ClientButtonStyle.SECONDARY, modifier = Modifier.weight(1f), heightDp = 30)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClientButton("Image File", { fileImagePicker.launch(arrayOf("image/jpeg", "image/png", "image/webp")) }, icon = Icons.Rounded.FolderOpen, style = ClientButtonStyle.GHOST, modifier = Modifier.weight(1f), heightDp = 28)
                ClientButton("Video File", { fileVideoPicker.launch(arrayOf("video/mp4", "video/webm", "video/*")) }, icon = Icons.Rounded.FolderOpen, style = ClientButtonStyle.GHOST, modifier = Modifier.weight(1f), heightDp = 28)
            }
            Text("Limits: 20 MB image · 80 MB / 180s video. Auto-pauses in background.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    val propertiesPane: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (currentBg.type == BackgroundMediaType.NONE) {
                Text("Select an image or video first.", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackgroundScaleMode.entries.forEach { m ->
                        ClientButton(m.name, { updateBg { it.copy(scaleMode = m) } }, style = if (currentBg.scaleMode == m) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, heightDp = 24)
                    }
                    Spacer(Modifier.weight(1f))
                    ClientButton("Reset", { updateBg { it.copy(zoom = 1f, panX = 0f, panY = 0f) } }, style = ClientButtonStyle.GHOST, heightDp = 24)
                }
                LabeledSlider("Zoom", "${(currentBg.zoom * 100).roundToInt()}%", currentBg.zoom, 1f..3f) { v -> updateBg { it.copy(zoom = v) } }
                LabeledSlider("Dimming", "${(currentBg.dimAlpha * 100).roundToInt()}%", currentBg.dimAlpha, 0f..0.9f) { v -> updateBg { it.copy(dimAlpha = v) } }
                LabeledSlider("Blur (12+)", "${currentBg.blurRadiusDp.roundToInt()}dp", currentBg.blurRadiusDp, 0f..25f) { v -> updateBg { it.copy(blurRadiusDp = v) } }
                LabeledSlider("Opacity", "${(currentBg.opacity * 100).roundToInt()}%", currentBg.opacity, 0.1f..1f) { v -> updateBg { it.copy(opacity = v) } }
                LabeledSlider("Brightness", "${(currentBg.brightness * 100).roundToInt()}%", currentBg.brightness, 0.3f..1.5f) { v -> updateBg { it.copy(brightness = v) } }

                if (currentBg.type == BackgroundMediaType.VIDEO) {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchRow("Enabled", currentBg.videoEnabled) { en -> updateBg { it.copy(videoEnabled = en) } }
                    SwitchRow("Loop", currentBg.videoLoop) { en -> updateBg { it.copy(videoLoop = en) } }
                    SwitchRow("Muted", currentBg.videoMuted) { en -> updateBg { it.copy(videoMuted = en) } }
                    val durSec = (currentBg.videoDurationMs / 1000f).coerceAtLeast(1f)
                    if (currentBg.videoDurationMs > 1500L) {
                        val startSec = (currentBg.videoStartMs / 1000f).coerceIn(0f, durSec - 0.5f)
                        val endSec = if (currentBg.videoEndMs > currentBg.videoStartMs) (currentBg.videoEndMs / 1000f).coerceIn(startSec + 0.5f, durSec) else durSec
                        Text("Trim: ${startSec.roundToInt()}s – ${endSec.roundToInt()}s", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        RangeSlider(
                            value = startSec..endSec,
                            onValueChange = { r -> updateBg { it.copy(videoStartMs = (r.start * 1000f).toLong(), videoEndMs = (r.endInclusive * 1000f).toLong()) } },
                            valueRange = 0f..durSec
                        )
                    }
                }
            }
        }
    }

    var accentHex by remember(currentTheme?.id) { mutableStateOf(currentTheme?.primaryHex ?: "#C9943A") }
    var secondHex by remember(currentTheme?.id) { mutableStateOf(currentTheme?.secondaryHex ?: "#949AA6") }
    var bgHex by remember(currentTheme?.id) { mutableStateOf(currentTheme?.bgHex ?: "#0E0F11") }
    var surfaceHex by remember(currentTheme?.id) { mutableStateOf(currentTheme?.surfaceHex ?: "#16181B") }
    var cornerRadiusDp by remember(currentTheme?.id) { mutableIntStateOf((currentTheme?.cornerRadiusDp ?: 8).coerceIn(4, 10)) }
    var isDarkTheme by remember(currentTheme?.id) { mutableStateOf(currentTheme?.isDark ?: true) }
    var colorSlot by remember { mutableIntStateOf(0) }

    val buildCustomTokens: () -> CustomThemeTokens = {
        CustomThemeTokens(
            id = "appearance_custom",
            name = "Custom Theme",
            primaryHex = accentHex,
            secondaryHex = secondHex,
            bgHex = bgHex,
            surfaceHex = surfaceHex,
            surfaceHighHex = if (isDarkTheme) "#1F2227" else "#E6E9EE",
            textHex = if (isDarkTheme) "#E6E8EC" else "#16181B",
            mutedTextHex = if (isDarkTheme) "#949AA6" else "#5A606B",
            outlineHex = if (isDarkTheme) "#2C3037" else "#CDD2DA",
            cornerRadiusDp = cornerRadiusDp.coerceIn(4, 10),
            isDark = isDarkTheme
        )
    }

    val themeColorsPane: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth().padding(CornSpacing.md), verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
            Text("Пресеты оформления", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                val presets = listOf(
                    Triple("Corn Amber", "#C9943A", "#0E0F11" to "#16181B"),
                    Triple("Obsidian", "#D0D4DC", "#0A0B0D" to "#121417"),
                    Triple("Slate", "#7A8CA5", "#0D0E11" to "#14161A"),
                    Triple("Moss", "#4E9A68", "#0E100F" to "#151816"),
                    Triple("Light", "#A67628", "#F4F5F7" to "#FFFFFF")
                )
                presets.forEach { (label, primary, pair) ->
                    val dark = label != "Light"
                    ClientButton(
                        text = label,
                        style = if (accentHex.equals(primary, ignoreCase = true) && isDarkTheme == dark) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                        onClick = {
                            accentHex = primary
                            secondHex = if (dark) "#949AA6" else "#5A606B"
                            bgHex = pair.first
                            surfaceHex = pair.second
                            isDarkTheme = dark
                            cornerRadiusDp = if (label == "Obsidian") 6 else 8
                        },
                        heightDp = 30
                    )
                }
            }
            HorizontalDivider(thickness = CornTokens.BorderWidth, color = MaterialTheme.colorScheme.outlineVariant)
            Text("Цвета интерфейса (без # кодов)", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                listOf("Акцент" to accentHex, "Вторичный" to secondHex, "Фон" to bgHex, "Панели" to surfaceHex).forEachIndexed { idx, (lbl, hex) ->
                    val sel = colorSlot == idx
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CornRadii.badge))
                            .background(if (sel) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface)
                            .border(CornTokens.BorderWidth, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.badge))
                            .clickable { colorSlot = idx }
                            .padding(horizontal = CornSpacing.sm, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(2.dp)).background(com.bedrockcraft.launcher.ui.components.hexToColorSafe(hex)))
                        Text(lbl, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            when (colorSlot) {
                0 -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Акцент", accentHex, { accentHex = it })
                1 -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Вторичный цвет", secondHex, { secondHex = it })
                2 -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Фон", bgHex, { bgHex = it })
                else -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Панели", surfaceHex, { surfaceHex = it })
            }
            LabeledSlider("Скругление углов", "${cornerRadiusDp}dp", cornerRadiusDp.toFloat(), 4f..10f) { cornerRadiusDp = it.roundToInt().coerceIn(4, 10) }
            SwitchRow("Тёмная база темы", isDarkTheme) { isDarkTheme = it }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                ClientButton("Сбросить", { vm.applyTheme(null) }, style = ClientButtonStyle.SECONDARY, modifier = Modifier.weight(0.9f), heightDp = 34)
                ClientButton(
                    ".cornplug",
                    {
                        val tokens = buildCustomTokens()
                        pendingThemeExport = tokens
                        exportThemePluginPicker.launch("custom_theme.cornplug")
                    },
                    style = ClientButtonStyle.SECONDARY,
                    modifier = Modifier.weight(1f),
                    heightDp = 34
                )
                ClientButton(
                    "Применить",
                    { vm.saveCustomTheme(buildCustomTokens()) },
                    style = ClientButtonStyle.PRIMARY,
                    modifier = Modifier.weight(1.2f),
                    heightDp = 34
                )
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Slim profile toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                profiles.forEach { prof ->
                    ClientButton(
                        text = prof.name,
                        style = if (prof.id == activeProfile.id) ClientButtonStyle.PRIMARY else ClientButtonStyle.GHOST,
                        onClick = { vm.selectAppearanceProfile(prof.id) },
                        heightDp = 26
                    )
                }
            }
            ClientIconButton(Icons.Rounded.Add, "New", { showNewDialog = true }, sizeDp = 26)
            ClientIconButton(Icons.Rounded.Edit, "Rename", { showRenameDialog = true }, sizeDp = 26)
            ClientIconButton(Icons.Rounded.DashboardCustomize, "Duplicate", {
                vm.saveAppearanceProfile(
                    activeProfile.copy(
                        id = "prof_${java.util.UUID.randomUUID().toString().take(8)}",
                        name = "${activeProfile.name} Copy",
                        isActive = true
                    )
                )
                vm.emitMessage("Профиль продублирован")
            }, sizeDp = 26)
            if (profiles.size > 1) {
                ClientIconButton(Icons.Rounded.Delete, "Delete", { vm.deleteAppearanceProfile(activeProfile.id) }, tint = BedrockColors.Danger, sizeDp = 26)
            }
            ClientIconButton(Icons.Rounded.FileUpload, "Import JSON", { importPicker.launch(arrayOf("application/json", "*/*")) }, sizeDp = 26)
            ClientIconButton(Icons.Rounded.FileDownload, "Export JSON", { exportPicker.launch("${activeProfile.name.replace(' ', '_')}.json") }, sizeDp = 26)
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        if (isWide) {
            // 3-pane desktop workbench layout
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Box(modifier = Modifier.width(142.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))) {
                    targetsPane()
                }
                VerticalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(10.dp), contentAlignment = Alignment.Center) {
                    previewCanvas(Modifier.fillMaxWidth().aspectRatio(16f / 9f).border(0.75.dp, MaterialTheme.colorScheme.outline))
                }
                VerticalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                LazyColumn(modifier = Modifier.width(248.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))) {
                    item { mediaControlsPane() }
                    item { HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline) }
                    item { propertiesPane() }
                    item { HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline) }
                    item { themeColorsPane() }
                }
            }
        } else {
            // Portrait workbench: preview pinned above compact flat tabs
            previewCanvas(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
            Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                listOf("Screens", "Media", "Adjust", "Colors").forEachIndexed { idx, lbl ->
                    ClientTabItem(lbl, mobileTab == idx, { mobileTab = idx }, modifier = Modifier.weight(1f))
                }
            }
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (mobileTab) {
                    0 -> targetsPane()
                    1 -> Column(Modifier.verticalScroll(rememberScrollState())) { mediaControlsPane() }
                    2 -> Column(Modifier.verticalScroll(rememberScrollState())) { propertiesPane() }
                    else -> Column(Modifier.verticalScroll(rememberScrollState())) { themeColorsPane() }
                }
            }
        }
    }

    if (showNewDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("New Profile", style = MaterialTheme.typography.titleMedium) },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, placeholder = { Text("Custom") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { Button(onClick = { vm.createAppearanceProfile(name.ifBlank { "Custom" }); showNewDialog = false }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { showNewDialog = false }) { Text("Cancel") } }
        )
    }
    if (showRenameDialog) {
        var name by remember(activeProfile.id) { mutableStateOf(activeProfile.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Profile", style = MaterialTheme.typography.titleMedium) },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { Button(onClick = { vm.renameAppearanceProfile(activeProfile.id, name); showRenameDialog = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun MinimalChip(label: String, selected: Boolean, onClick: () -> Unit) {
    ClientButton(
        text = label,
        style = if (selected) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
        onClick = onClick,
        heightDp = 26
    )
}

@Composable
internal fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChangeFinished: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(
                valueText,
                style = androidx.compose.ui.text.TextStyle(fontSize = 10.5.sp, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { onValueChange(it.coerceIn(range.start, range.endInclusive)) },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.5.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
