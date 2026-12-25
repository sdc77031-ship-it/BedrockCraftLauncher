package com.bedrockcraft.launcher.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.model.CompatibilityLevel
import com.bedrockcraft.launcher.core.model.ServerPingStatus
import com.bedrockcraft.launcher.core.model.VoiceConnectionState
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import com.bedrockcraft.launcher.ui.theme.liquidGlass
import java.io.File

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onNavigateVersions: () -> Unit,
    onNavigateServers: () -> Unit,
    onNavigateVoice: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigatePerformance: () -> Unit,
    onNavigateWorlds: () -> Unit,
    onNavigateScreenshots: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateControls: () -> Unit = {},
    onNavigateForge: () -> Unit = {},
    onNavigatePlugins: () -> Unit = {},
    onNavigateAppearance: () -> Unit = {},
    onNavigateHudEditor: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profile by vm.userProfile.collectAsStateWithLifecycle()
    val instances by vm.instances.collectAsStateWithLifecycle()
    val recentServers by vm.recentServers.collectAsStateWithLifecycle()
    val pingStatuses by vm.pingStatuses.collectAsStateWithLifecycle()
    val news by vm.news.collectAsStateWithLifecycle()
    val newsRefreshing by vm.newsRefreshing.collectAsStateWithLifecycle()
    val newsOffline by vm.newsOffline.collectAsStateWithLifecycle()
    val voiceState by vm.voiceState.collectAsStateWithLifecycle()
    val unreadCount by vm.unreadNotifications.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val installedPlugins by vm.installedPlugins.collectAsStateWithLifecycle()

    val pluginBanners = remember(installedPlugins) {
        installedPlugins
            .filter {
                it.enabled && it.isCompatible &&
                    it.grantedPermissions.contains(com.bedrockcraft.launcher.core.model.PluginPermission.HOME_WIDGET) &&
                    !it.manifest.homeBannerText.isNullOrBlank()
            }
            .mapNotNull { it.manifest.homeBannerText }
    }
    val pluginWidgets = remember(installedPlugins) {
        installedPlugins
            .filter {
                it.enabled && it.isCompatible &&
                    it.grantedPermissions.contains(com.bedrockcraft.launcher.core.model.PluginPermission.HOME_WIDGET)
            }
            .flatMap { it.manifest.extraWidgets }
            .take(4)
    }

    var showVersionMenu by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showNotifDialog by remember { mutableStateOf(false) }

    val activeInstance = remember(instances) {
        instances.firstOrNull { it.isPrimary } ?: instances.firstOrNull()
    }
    val recentInstances = remember(instances) {
        instances.sortedByDescending { it.lastPlayedAt ?: it.createdAt }.take(5)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Slim minimal gaming header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showProfileDialog = true }
                        .padding(vertical = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.displayName.take(1).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (profile.friendCode.isNotBlank()) {
                                "${profile.gamertag} · ${profile.friendCode}"
                            } else {
                                profile.gamertag
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNavigateAppearance, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.PhotoLibrary,
                            contentDescription = "Appearance & Backgrounds",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(onClick = onNavigateHudEditor, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Custom HUD Editor",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { showNotifDialog = true }, modifier = Modifier.size(34.dp)) {
                        BadgedBox(badge = {
                            if (unreadCount > 0) Badge { Text("$unreadCount") }
                        }) {
                            Icon(Icons.Rounded.Notifications, contentDescription = stringResource(R.string.notifications), modifier = Modifier.size(19.dp))
                        }
                    }
                    IconButton(onClick = onNavigateSettings, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.quick_settings), modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        // Declarative UI plugin banners (honoring HOME_WIDGET permission)
        if (pluginBanners.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    pluginBanners.forEach { text ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Compact minimal game launch block
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(136.dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    ) {
                        AsyncImage(
                            model = R.drawable.mc_hero_cover,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color(0xBB171A1E)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeInstance?.displayName ?: "Minecraft Bedrock",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (activeInstance != null) {
                                    Text(
                                        text = "${stringResource(R.string.status_installed)} · v${activeInstance.versionName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFD0D7DE)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { vm.rescanMinecraftVersions() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.rescan_versions),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Bottom control bar inside card
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeInstance != null) {
                            val statusColor = when (activeInstance.compatibility.level) {
                                CompatibilityLevel.SUPPORTED -> BedrockColors.EmeraldBright
                                CompatibilityLevel.WARNING -> BedrockColors.Warning
                                CompatibilityLevel.UNSUPPORTED -> BedrockColors.Danger
                            }
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { if (instances.size > 1) showVersionMenu = true else onNavigateVersions() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(statusColor)
                                            )
                                            Text(
                                                text = "${activeInstance.profileName} · ${activeInstance.effectiveRendererMode.name} · ${activeInstance.effectiveLoaderMode.name}",
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showVersionMenu,
                                    onDismissRequest = { showVersionMenu = false }
                                ) {
                                    instances.forEach { inst ->
                                        DropdownMenuItem(
                                            text = { Text("${inst.displayName} (v${inst.versionName})") },
                                            onClick = {
                                                vm.setPrimaryInstance(inst.id)
                                                showVersionMenu = false
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.nav_versions)) },
                                        onClick = {
                                            showVersionMenu = false
                                            onNavigateVersions()
                                        }
                                    )
                                }
                            }

                            Button(
                                onClick = { vm.launchInstance(activeInstance) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BedrockColors.Emerald,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${stringResource(R.string.play_short)} ${activeInstance.versionName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.empty_instances_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onNavigateVersions,
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BedrockColors.Emerald,
                                    contentColor = Color.White
                                )
                            ) {
                                Text(stringResource(R.string.import_apk), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Compact quick links row (clean plain icons, no colored boxes)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { QuickLinkChip(Icons.Rounded.Dns, stringResource(R.string.nav_servers), onNavigateServers) }
                item { QuickLinkChip(Icons.Rounded.Speed, stringResource(R.string.perf_title), onNavigatePerformance) }
                item { QuickLinkChip(Icons.Rounded.Public, stringResource(R.string.worlds_title), onNavigateWorlds) }
                item { QuickLinkChip(Icons.Rounded.PhotoLibrary, stringResource(R.string.screenshots_title), onNavigateScreenshots) }
                item { QuickLinkChip(Icons.Rounded.History, stringResource(R.string.history_title), onNavigateHistory) }
            }
        }

        // Voice status row (static, zero 60fps infinite recomposition!)
        item {
            val statusText = when (voiceState.connectionState) {
                VoiceConnectionState.CONNECTED -> voiceState.currentRoom?.name ?: stringResource(R.string.voice_connected)
                VoiceConnectionState.DISABLED -> stringResource(R.string.voice_disabled)
                VoiceConnectionState.CONNECTING -> "Connecting…"
                VoiceConnectionState.ERROR -> voiceState.errorMessage ?: "Error"
                else -> stringResource(R.string.voice_disconnected)
            }
            val modeText = when {
                voiceState.currentRoom == null -> null
                voiceState.bridgeActive -> "Proximity"
                else -> "Group"
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateVoice() },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (voiceState.selfMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = when {
                            voiceState.selfMuted -> BedrockColors.Danger
                            voiceState.currentRoom != null -> BedrockColors.EmeraldBright
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.voice_status_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (modeText != null) "$statusText · $modeText" else statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (voiceState.currentRoom != null) {
                        IconButton(onClick = { vm.toggleMute() }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                if (voiceState.selfMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = stringResource(R.string.mute),
                                tint = if (voiceState.selfMuted) BedrockColors.Danger else BedrockColors.EmeraldBright,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        // Plugin widget cards (safe declarative HOME_WIDGET extensions)
        if (pluginWidgets.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pluginWidgets.forEach { w ->
                        val accent = runCatching { Color(android.graphics.Color.parseColor(w.accentHex)) }
                            .getOrDefault(MaterialTheme.colorScheme.primary)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (w.targetRoute) {
                                        "forge" -> onNavigateForge()
                                        "plugins" -> onNavigatePlugins()
                                        "voice" -> onNavigateVoice()
                                        "versions" -> onNavigateVersions()
                                        "servers" -> onNavigateServers()
                                        "performance" -> onNavigatePerformance()
                                        "worlds" -> onNavigateWorlds()
                                        "controls" -> onNavigateControls()
                                        "settings" -> onNavigateSettings()
                                    }
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.5.dp, accent.copy(alpha = 0.55f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(w.title, style = MaterialTheme.typography.titleSmall, color = accent)
                                Text(w.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Quick In-Game Menu / Forge / Plugins shortcut bar
        item {
            val isDarkGlass = when (settings.themeMode) {
                com.bedrockcraft.launcher.core.model.AppThemeMode.DARK -> true
                com.bedrockcraft.launcher.core.model.AppThemeMode.LIGHT -> false
                com.bedrockcraft.launcher.core.model.AppThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            val pillShape = remember { RoundedCornerShape(14.dp) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .liquidGlass(
                            shape = pillShape,
                            isDark = isDarkGlass,
                            accent = MaterialTheme.colorScheme.primary,
                            surfaceTint = MaterialTheme.colorScheme.surface,
                            elevation = 6.dp
                        )
                        .clickable { onNavigateControls() }
                ) {
                    Text(
                        "In-Game Menu & CPS",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(0.75f)
                        .liquidGlass(
                            shape = pillShape,
                            isDark = isDarkGlass,
                            accent = MaterialTheme.colorScheme.secondary,
                            surfaceTint = MaterialTheme.colorScheme.surface,
                            elevation = 6.dp
                        )
                        .clickable { onNavigateForge() }
                ) {
                    Text(
                        "Forge Catalog",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
                    )
                }
            }
        }

        // Recent versions
        if (recentInstances.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.recent_versions),
                    action = stringResource(R.string.see_all),
                    onAction = onNavigateVersions
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recentInstances, key = { it.id }) { inst ->
                        Surface(
                            modifier = Modifier
                                .width(164.dp)
                                .clickable { vm.launchInstance(inst) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!inst.iconPath.isNullOrBlank() && File(inst.iconPath!!).exists()) {
                                        AsyncImage(
                                            model = File(inst.iconPath!!),
                                            contentDescription = inst.displayName,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(inst.displayName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(inst.versionName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent servers
        item {
            SectionHeader(
                title = stringResource(R.string.recent_servers),
                action = stringResource(R.string.all_servers),
                onAction = onNavigateServers
            )
            if (recentServers.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { onNavigateServers() },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        text = stringResource(R.string.no_recent_servers),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recentServers, key = { it.id }) { srv ->
                        val st = pingStatuses[srv.id]
                        Surface(
                            modifier = Modifier.width(190.dp).clickable { vm.connectToServer(srv) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(srv.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${srv.host}:${srv.port}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                when (st) {
                                    is ServerPingStatus.Online -> Text(
                                        "${st.playersOnline}/${st.playersMax} · ${st.latencyMs} ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BedrockColors.EmeraldBright
                                    )
                                    else -> Text(
                                        stringResource(R.string.connect),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // News
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.latest_news),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { vm.refreshNews() }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.refresh), modifier = Modifier.size(18.dp))
                }
            }
            AnimatedVisibility(newsRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            if (newsOffline) {
                Text(
                    text = stringResource(R.string.news_offline),
                    style = MaterialTheme.typography.labelSmall,
                    color = BedrockColors.Warning
                )
            }
        }

        items(news.take(6), key = { it.id }) { item ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        item.readMoreUrl?.let { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column {
                    if (!settings.lowMemoryMode && !item.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.imageUrl,
                            contentDescription = item.title,
                            modifier = Modifier.fillMaxWidth().height(132.dp),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${item.category} · ${item.date}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!item.readMoreUrl.isNullOrBlank()) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            item.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }

    if (showProfileDialog) {
        var name by remember { mutableStateOf(profile.displayName) }
        var tag by remember { mutableStateOf(profile.gamertag) }
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                    Text(stringResource(R.string.edit_profile))
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.display_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tag,
                        onValueChange = { tag = it },
                        label = { Text(stringResource(R.string.gamertag_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (profile.friendCode.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${stringResource(R.string.friend_code)}: ${profile.friendCode}", fontWeight = FontWeight.SemiBold)
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("FriendCode", profile.friendCode))
                                vm.emitMessage(context.getString(R.string.copied))
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.copy))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.updateProfile(name, tag)
                    showProfileDialog = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showProfileDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showNotifDialog) {
        AlertDialog(
            onDismissRequest = { showNotifDialog = false },
            title = { Text(stringResource(R.string.notifications)) },
            text = {
                if (notifications.isEmpty()) {
                    Text(stringResource(R.string.no_notifications), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(notifications, key = { it.id }) { n ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (n.isRead) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp).fillMaxWidth()) {
                                    Text(n.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text(n.body, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        FormatUtils.formatDateTime(n.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!n.payloadRoomId.isNullOrBlank()) {
                                        TextButton(onClick = {
                                            vm.joinVoiceRoom(n.payloadRoomId!!)
                                            showNotifDialog = false
                                            onNavigateVoice()
                                        }) {
                                            Text(stringResource(R.string.join))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { vm.markAllNotificationsRead() }) { Text(stringResource(R.string.mark_all_read)) }
                    TextButton(onClick = { vm.clearNotifications() }) { Text(stringResource(R.string.clear_all)) }
                    Button(onClick = { showNotifDialog = false }) { Text(stringResource(R.string.close)) }
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String, action: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            text = action,
            style = MaterialTheme.typography.labelLarge,
            color = BedrockColors.EmeraldBright,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun QuickLinkChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
