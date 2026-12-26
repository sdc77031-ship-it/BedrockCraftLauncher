package com.bedrockcraft.launcher.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.common.PermissionHelper
import com.bedrockcraft.launcher.core.model.AppLanguage
import com.bedrockcraft.launcher.core.model.AppThemeMode
import com.bedrockcraft.launcher.core.model.ProximityCurve
import com.bedrockcraft.launcher.core.model.VoiceAudioQuality
import com.bedrockcraft.launcher.core.model.VoiceTransmissionMode
import com.bedrockcraft.launcher.ui.theme.BedrockColors

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onNavigatePerformance: () -> Unit = {},
    onNavigateServers: () -> Unit = {},
    onNavigateScreenshots: () -> Unit = {},
    onNavigateWorlds: () -> Unit = {},
    onNavigateHistory: () -> Unit = {},
    onNavigateAppearance: () -> Unit = {},
    onNavigateHudEditor: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val cacheBytes by vm.cacheSizeBytes.collectAsStateWithLifecycle()
    val installed by vm.installedVersions.collectAsStateWithLifecycle()
    val instances by vm.instances.collectAsStateWithLifecycle()
    val updateResult by vm.updateResult.collectAsStateWithLifecycle()

    var serverUrlDraft by remember(settings.voiceServerUrl) { mutableStateOf(settings.voiceServerUrl) }
    var turnUrlDraft by remember(settings.turnServerUrl) { mutableStateOf(settings.turnServerUrl) }
    var turnUserDraft by remember(settings.turnUsername) { mutableStateOf(settings.turnUsername) }
    var turnCredDraft by remember(settings.turnCredential) { mutableStateOf(settings.turnCredential) }
    var updateFeedDraft by remember(settings.updateFeedUrl) { mutableStateOf(settings.updateFeedUrl) }

    val runtimePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshPermissions()
                vm.refreshCacheSize()
                vm.refreshAuthLog()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        vm.refreshAuthLog()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Transparent),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // Quick Tools Hub (Appearance, HUD Editor, Servers, Performance, Worlds, Screenshots, History)
        item {
            SettingsCard(stringResource(R.string.section_tools)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = onNavigateAppearance, shape = RoundedCornerShape(6.dp)) {
                        Text("Backgrounds / Video")
                    }
                    OutlinedButton(onClick = onNavigateHudEditor, shape = RoundedCornerShape(6.dp)) {
                        Text("HUD Editor")
                    }
                    OutlinedButton(onClick = onNavigatePerformance, shape = RoundedCornerShape(6.dp)) {
                        Text(stringResource(R.string.perf_title))
                    }
                    OutlinedButton(onClick = onNavigateServers, shape = RoundedCornerShape(4.dp)) {
                        Text(stringResource(R.string.nav_servers))
                    }
                    OutlinedButton(onClick = onNavigateWorlds, shape = RoundedCornerShape(4.dp)) {
                        Text(stringResource(R.string.worlds_title))
                    }
                    OutlinedButton(onClick = onNavigateScreenshots, shape = RoundedCornerShape(4.dp)) {
                        Text(stringResource(R.string.screenshots_title))
                    }
                    OutlinedButton(onClick = onNavigateHistory, shape = RoundedCornerShape(4.dp)) {
                        Text(stringResource(R.string.history_title))
                    }
                }
            }
        }

        // Interface
        item {
            SettingsCard(stringResource(R.string.section_interface)) {
                Text(stringResource(R.string.theme_label), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { vm.updateSettings { it.copy(themeMode = mode) } },
                            label = {
                                Text(
                                    when (mode) {
                                        AppThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                                        AppThemeMode.DARK -> stringResource(R.string.theme_dark)
                                        AppThemeMode.LIGHT -> stringResource(R.string.theme_light)
                                    }
                                )
                            }
                        )
                    }
                }
                Text(stringResource(R.string.language_label), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { vm.setLanguage(lang) },
                            label = {
                                Text(
                                    when (lang) {
                                        AppLanguage.SYSTEM -> stringResource(R.string.lang_system)
                                        AppLanguage.RU -> stringResource(R.string.lang_ru)
                                        AppLanguage.EN -> stringResource(R.string.lang_en)
                                    }
                                )
                            }
                        )
                    }
                }
                SwitchRow(
                    title = stringResource(R.string.animations_enabled),
                    checked = settings.animationsEnabled,
                    onCheckedChange = { v -> vm.updateSettings { it.copy(animationsEnabled = v) } }
                )
                var quickAccentHex by remember { mutableStateOf("#1F9D55") }
                com.bedrockcraft.launcher.ui.components.VisualColorPicker(
                    title = "Theme Accent / Neon Color",
                    currentHex = quickAccentHex,
                    onColorChanged = { quickAccentHex = it }
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.applyTheme(null) }, modifier = Modifier.weight(1f)) {
                        Text("Default")
                    }
                    Button(
                        onClick = {
                            vm.saveCustomTheme(
                                com.bedrockcraft.launcher.core.model.CustomThemeTokens(
                                    id = "quick_accent",
                                    name = "Quick Accent",
                                    primaryHex = quickAccentHex,
                                    secondaryHex = quickAccentHex,
                                    bgHex = if (settings.themeMode == AppThemeMode.LIGHT) "#F4F5F7" else "#0F1013",
                                    surfaceHex = if (settings.themeMode == AppThemeMode.LIGHT) "#FFFFFF" else "#15171C",
                                    surfaceHighHex = if (settings.themeMode == AppThemeMode.LIGHT) "#EBEEF1" else "#20242A",
                                    textHex = if (settings.themeMode == AppThemeMode.LIGHT) "#14171A" else "#F1F3F5",
                                    mutedTextHex = if (settings.themeMode == AppThemeMode.LIGHT) "#5B6470" else "#949CA8",
                                    outlineHex = if (settings.themeMode == AppThemeMode.LIGHT) "#D5DAE0" else "#242830",
                                    cornerRadiusDp = 6,
                                    isDark = settings.themeMode != AppThemeMode.LIGHT
                                )
                            )
                        },
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text("Apply Color")
                    }
                }
            }
        }

        // Performance
        item {
            SettingsCard(stringResource(R.string.section_performance)) {
                SwitchRow(
                    title = stringResource(R.string.low_memory_mode),
                    subtitle = stringResource(R.string.low_memory_desc),
                    checked = settings.lowMemoryMode,
                    onCheckedChange = { v -> vm.updateSettings { it.copy(lowMemoryMode = v) } }
                )
                Text("Ping Timeout: ${settings.serverPingTimeoutMs} ms", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.serverPingTimeoutMs.toFloat(),
                    onValueChange = { v -> vm.updateSettings { it.copy(serverPingTimeoutMs = v.toInt()) } },
                    valueRange = 1000f..8000f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cache: ${FormatUtils.formatBytes(cacheBytes)}", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { vm.clearCache() }) { Text(stringResource(R.string.clear_cache)) }
                }
            }
        }

        // Voice Chat (WebRTC + Opus)
        item {
            SettingsCard(stringResource(R.string.section_voice)) {
                SwitchRow(
                    title = stringResource(R.string.voice_enabled_toggle),
                    checked = settings.voiceEnabled,
                    onCheckedChange = { v -> vm.updateSettings { it.copy(voiceEnabled = v) } }
                )
                OutlinedTextField(
                    value = serverUrlDraft,
                    onValueChange = { serverUrlDraft = it },
                    label = { Text(stringResource(R.string.voice_server_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        vm.updateSettings { it.copy(voiceServerUrl = serverUrlDraft.trim()) }
                        vm.testVoiceServer(serverUrlDraft.trim())
                    }) { Text(stringResource(R.string.test_connection)) }
                    OutlinedButton(onClick = {
                        vm.updateSettings { it.copy(voiceServerUrl = serverUrlDraft.trim()) }
                        vm.refreshVoiceAndSocial()
                    }) { Text(stringResource(R.string.save)) }
                }
                Text(stringResource(R.string.transmission_mode), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.transmissionMode == VoiceTransmissionMode.VOICE_ACTIVITY,
                        onClick = { vm.updateSettings { it.copy(transmissionMode = VoiceTransmissionMode.VOICE_ACTIVITY) } },
                        label = { Text(stringResource(R.string.mode_vad)) }
                    )
                    FilterChip(
                        selected = settings.transmissionMode == VoiceTransmissionMode.PUSH_TO_TALK,
                        onClick = { vm.updateSettings { it.copy(transmissionMode = VoiceTransmissionMode.PUSH_TO_TALK) } },
                        label = { Text(stringResource(R.string.mode_ptt)) }
                    )
                }
                Text(stringResource(R.string.audio_quality), style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceAudioQuality.entries.forEach { q ->
                        FilterChip(
                            selected = settings.audioQuality == q,
                            onClick = { vm.updateSettings { it.copy(audioQuality = q) } },
                            label = { Text("${q.name} (${q.label})") }
                        )
                    }
                }
                Text("${stringResource(R.string.vad_sensitivity)}: ${(settings.vadThreshold * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.vadThreshold,
                    onValueChange = { v -> vm.updateSettings { it.copy(vadThreshold = v) } },
                    valueRange = 0.02f..0.4f
                )
                Text("${stringResource(R.string.mic_gain)}: ${(settings.micGain * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.micGain,
                    onValueChange = { v -> vm.updateSettings { it.copy(micGain = v) } },
                    valueRange = 0.5f..2.0f
                )
                Text("${stringResource(R.string.proximity_radius)}: ${settings.proximityRadius.toInt()} blocks", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.proximityRadius,
                    onValueChange = { v -> vm.updateSettings { it.copy(proximityRadius = v) } },
                    valueRange = 10f..120f
                )
                Text(stringResource(R.string.proximity_curve), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProximityCurve.entries.forEach { curve ->
                        FilterChip(
                            selected = settings.proximityCurve == curve,
                            onClick = { vm.updateSettings { it.copy(proximityCurve = curve) } },
                            label = { Text(curve.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = turnUrlDraft,
                    onValueChange = { turnUrlDraft = it },
                    label = { Text(stringResource(R.string.turn_server_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (turnUrlDraft.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = turnUserDraft, onValueChange = { turnUserDraft = it }, label = { Text("User") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = turnCredDraft, onValueChange = { turnCredDraft = it }, label = { Text("Pass") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedButton(onClick = {
                        vm.updateSettings {
                            it.copy(turnServerUrl = turnUrlDraft.trim(), turnUsername = turnUserDraft.trim(), turnCredential = turnCredDraft)
                        }
                    }) { Text("Save TURN") }
                }
            }
        }

        // Android Permissions Manager
        item {
            SettingsCard(stringResource(R.string.section_permissions)) {
                PermissionRow(stringResource(R.string.perm_mic), perms.recordAudioGranted) {
                    runtimePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionRow(stringResource(R.string.perm_notif), perms.notificationsGranted) {
                        runtimePermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PermissionRow(stringResource(R.string.perm_bt), perms.bluetoothConnectGranted) {
                        runtimePermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                }
                PermissionRow(stringResource(R.string.perm_overlay), perms.overlayGranted) {
                    runCatching { context.startActivity(PermissionHelper.overlaySettingsIntent(context)) }
                }
                PermissionRow(stringResource(R.string.perm_battery), perms.ignoringBatteryOptimizations) {
                    runCatching { context.startActivity(PermissionHelper.batteryOptimizationIntent(context)) }
                }
            }
        }

        // Notifications
        item {
            SettingsCard(stringResource(R.string.section_notifications)) {
                SwitchRow(stringResource(R.string.notify_invites), checked = settings.notifyVoiceInvites) { v ->
                    vm.updateSettings { it.copy(notifyVoiceInvites = v) }
                }
                SwitchRow(stringResource(R.string.notify_dms), checked = settings.notifyDirectMessages) { v ->
                    vm.updateSettings { it.copy(notifyDirectMessages = v) }
                }
                SwitchRow(stringResource(R.string.notify_online), checked = settings.notifyFriendOnline) { v ->
                    vm.updateSettings { it.copy(notifyFriendOnline = v) }
                }
                SwitchRow(stringResource(R.string.notify_bg), checked = settings.notifyVoiceBackground) { v ->
                    vm.updateSettings { it.copy(notifyVoiceBackground = v) }
                }
            }
        }

        // Launch settings
        item {
            SettingsCard(stringResource(R.string.section_launch)) {
                SwitchRow(
                    title = stringResource(R.string.auto_overlay_launch),
                    checked = settings.autoStartOverlayOnLaunch,
                    onCheckedChange = { v -> vm.updateSettings { it.copy(autoStartOverlayOnLaunch = v) } }
                )
                Text(stringResource(R.string.preferred_package), style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.preferredMinecraftPackage == "auto",
                        onClick = { vm.updateSettings { it.copy(preferredMinecraftPackage = "auto") } },
                        label = { Text("Auto") }
                    )
                    installed.forEach { ver ->
                        FilterChip(
                            selected = settings.preferredMinecraftPackage == ver.packageName,
                            onClick = { vm.updateSettings { it.copy(preferredMinecraftPackage = ver.packageName) } },
                            label = { Text(ver.channel) }
                        )
                    }
                }
            }
        }

        // Launcher Updates (real configurable JSON / GitHub Releases API check)
        item {
            SettingsCard(stringResource(R.string.section_updates)) {
                Text(
                    "v${com.bedrockcraft.launcher.BuildConfig.VERSION_NAME} (${com.bedrockcraft.launcher.BuildConfig.VERSION_CODE}) • ${Build.SUPPORTED_ABIS.joinToString()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
                OutlinedTextField(
                    value = updateFeedDraft,
                    onValueChange = { updateFeedDraft = it },
                    label = { Text(stringResource(R.string.update_feed_url)) },
                    placeholder = { Text("https://api.github.com/repos/owner/repo/releases/latest") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.checkForUpdates(updateFeedDraft) }) {
                        Text(stringResource(R.string.check_updates))
                    }
                    if (updateResult is com.bedrockcraft.launcher.core.model.UpdateCheckResult.UpdateAvailable) {
                        val avail = updateResult as com.bedrockcraft.launcher.core.model.UpdateCheckResult.UpdateAvailable
                        avail.downloadUrl?.let { url ->
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                    )
                                }
                            }) { Text(stringResource(R.string.download_update)) }
                        }
                    }
                }
                when (val res = updateResult) {
                    is com.bedrockcraft.launcher.core.model.UpdateCheckResult.Idle -> Unit
                    is com.bedrockcraft.launcher.core.model.UpdateCheckResult.Checking ->
                        Text(stringResource(R.string.update_checking), style = MaterialTheme.typography.bodySmall)
                    is com.bedrockcraft.launcher.core.model.UpdateCheckResult.NotConfigured ->
                        Text(stringResource(R.string.update_not_configured), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    is com.bedrockcraft.launcher.core.model.UpdateCheckResult.UpToDate ->
                        Text("${stringResource(R.string.update_up_to_date)} (${res.checkedTag ?: res.currentVersion})", style = MaterialTheme.typography.bodySmall, color = BedrockColors.EmeraldBright)
                    is com.bedrockcraft.launcher.core.model.UpdateCheckResult.UpdateAvailable ->
                        Text("${stringResource(R.string.update_available)}: ${res.latestVersion}\n${res.notes.take(240)}", style = MaterialTheme.typography.bodySmall, color = BedrockColors.TealGlow)
                    is com.bedrockcraft.launcher.core.model.UpdateCheckResult.Error ->
                        Text("${stringResource(R.string.update_error)}: ${res.message}", style = MaterialTheme.typography.bodySmall, color = BedrockColors.Warning)
                }
            }
        }

        // Microsoft / Xbox Auth Diagnostic Journal (redacted: no passwords, codes, or tokens)
        item {
            val authLog by vm.authLog.collectAsStateWithLifecycle()
            val mcLogcat by vm.mcAuthLogcat.collectAsStateWithLifecycle()
            SettingsCard(stringResource(R.string.section_auth_diag)) {
                Text(
                    stringResource(R.string.auth_diag_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { vm.refreshAuthLog() }, shape = RoundedCornerShape(4.dp)) {
                        Text(stringResource(R.string.refresh))
                    }
                    if (mcLogcat.isNotBlank()) {
                        OutlinedButton(onClick = {
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("BclMcLogcat", mcLogcat))
                            vm.emitMessage(context.getString(R.string.copied))
                        }, shape = RoundedCornerShape(4.dp)) {
                            Text("Logcat")
                        }
                    }
                    if (authLog.isNotBlank()) {
                        OutlinedButton(onClick = {
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("BclAuthLog", authLog))
                            vm.emitMessage(context.getString(R.string.copied))
                        }, shape = RoundedCornerShape(4.dp)) {
                            Text(stringResource(R.string.copy))
                        }
                        OutlinedButton(onClick = { vm.clearAuthLog() }, shape = RoundedCornerShape(4.dp)) {
                            Text(stringResource(R.string.clear_all))
                        }
                    }
                }
                if (authLog.isNotBlank()) {
                    Text(
                        text = authLog.takeLast(4000),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        stringResource(R.string.auth_diag_empty),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // About / Author Info & Architecture Disclosure
        item {
            SettingsCard(stringResource(R.string.section_about)) {
                val totalDataBytes = instances.sumOf { it.totalSizeBytes }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "Название: Кукурузный Лаунчер",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "Версия приложения: ${com.bedrockcraft.launcher.BuildConfig.VERSION_NAME} (${com.bedrockcraft.launcher.BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Автор лаунчера: SeamedCorn17140",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Основной Telegram-аккаунт: Рюсэй Канэко",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Telegram username: @SeamedCorn17140",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.about_limits_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "ARM64 • Instances: ${instances.size} (${FormatUtils.formatBytes(totalDataBytes)}) • Vulkan: ${if (vm.isVulkanSupported()) "Yes" else "No"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onRequest: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (granted) {
            Text(stringResource(R.string.granted), style = MaterialTheme.typography.labelMedium, color = BedrockColors.EmeraldBright, fontWeight = FontWeight.Bold)
        } else {
            OutlinedButton(onClick = onRequest, shape = RoundedCornerShape(4.dp)) { Text(stringResource(R.string.grant)) }
        }
    }
}
