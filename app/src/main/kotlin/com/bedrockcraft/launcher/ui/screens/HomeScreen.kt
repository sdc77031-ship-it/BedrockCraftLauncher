package com.bedrockcraft.launcher.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.model.CompatibilityLevel
import com.bedrockcraft.launcher.core.model.PluginPermission
import com.bedrockcraft.launcher.core.model.ServerPingStatus
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientIconButton
import com.bedrockcraft.launcher.ui.components.ClientSectionHeader
import com.bedrockcraft.launcher.ui.components.ClientTag
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import java.io.File

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onNavigateVersions: () -> Unit,
    onNavigateServers: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigatePerformance: () -> Unit,
    onNavigateWorlds: () -> Unit,
    onNavigateScreenshots: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateControls: () -> Unit = {},
    onNavigateForge: () -> Unit = {},
    onNavigatePlugins: () -> Unit = {},
    onNavigateAppearance: () -> Unit = {},
    onNavigateHudEditor: () -> Unit = {},
    onNavigateQuickLaunch: () -> Unit = {},
    onNavigateXboxAccounts: () -> Unit = {},
    onNavigateVirtualKeys: () -> Unit = {},
    onNavigateDiagnostics: () -> Unit = {}
) {
    val context = LocalContext.current
    val profile by vm.userProfile.collectAsStateWithLifecycle()
    val instances by vm.instances.collectAsStateWithLifecycle()
    val recentServers by vm.recentServers.collectAsStateWithLifecycle()
    val pingStatuses by vm.pingStatuses.collectAsStateWithLifecycle()
    val news by vm.news.collectAsStateWithLifecycle()
    val newsRefreshing by vm.newsRefreshing.collectAsStateWithLifecycle()
    val newsOffline by vm.newsOffline.collectAsStateWithLifecycle()
    val unreadCount by vm.unreadNotifications.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val installedPlugins by vm.installedPlugins.collectAsStateWithLifecycle()
    val pluginSafeMode by vm.pluginSafeMode.collectAsStateWithLifecycle()

    val pluginBanners = remember(installedPlugins, pluginSafeMode) {
        if (pluginSafeMode) emptyList()
        else installedPlugins
            .filter {
                it.enabled && !it.safeModeDisabled && it.isCompatible &&
                    it.grantedPermissions.contains(PluginPermission.HOME_WIDGET) &&
                    !it.manifest.homeBannerText.isNullOrBlank()
            }
            .mapNotNull { it.manifest.homeBannerText }
    }

    val pluginWidgets = remember(installedPlugins, pluginSafeMode) {
        if (pluginSafeMode) emptyList()
        else installedPlugins
            .filter {
                it.enabled && !it.safeModeDisabled && it.isCompatible &&
                    it.grantedPermissions.contains(PluginPermission.HOME_WIDGET)
            }
            .flatMap { p -> p.manifest.extraWidgets.map { w -> p.manifest.name to w } }
            .take(8)
    }

    fun navigatePluginRoute(route: String?) {
        when (route?.lowercase()) {
            "versions" -> onNavigateVersions()
            "forge" -> onNavigateForge()
            "addons" -> onNavigateForge()
            "plugins" -> onNavigatePlugins()
            "settings" -> onNavigateSettings()
            "performance" -> onNavigatePerformance()
            "appearance" -> onNavigateAppearance()
            "hud_editor" -> onNavigateHudEditor()
            "virtual_keys" -> onNavigateVirtualKeys()
            "diagnostics" -> onNavigateDiagnostics()
            "worlds" -> onNavigateWorlds()
            "servers" -> onNavigateServers()
            "quick_launch" -> onNavigateQuickLaunch()
            "xbox_accounts" -> onNavigateXboxAccounts()
        }
    }

    var showVersionMenu by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showNotifDialog by remember { mutableStateOf(false) }

    val activeInstance = remember(instances) {
        instances.firstOrNull { it.isPrimary } ?: instances.firstOrNull()
    }
    val recentInstances = remember(instances) {
        instances.sortedByDescending { it.lastPlayedAt ?: it.createdAt }.take(4)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Flat unobtrusive optional cover strip (no rounded card wrapper, no loud gradients)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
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
                            .background(Color(0x880B0D10))
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = activeInstance?.displayName ?: "Minecraft Bedrock",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (activeInstance != null) {
                                "v${activeInstance.versionName} · ${activeInstance.effectiveLoaderMode.name} · ${activeInstance.effectiveRendererMode.name}"
                            } else {
                                stringResource(R.string.empty_instances_desc)
                            },
                            fontSize = 11.sp,
                            color = Color(0xFFD0D5DD),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        ClientIconButton(
                            icon = Icons.Rounded.Notifications,
                            contentDescription = stringResource(R.string.notifications),
                            tint = if (unreadCount > 0) MaterialTheme.colorScheme.primary else Color.White,
                            onClick = { showNotifDialog = true },
                            sizeDp = 28
                        )
                        ClientIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.rescan_versions),
                            tint = Color.White,
                            onClick = { vm.rescanMinecraftVersions() },
                            sizeDp = 28
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            }

            // Plugin banners (flat surface strip + 1dp hairline divider)
            if (pluginBanners.isNotEmpty()) {
                item {
                    pluginBanners.forEach { text ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            // Plugin widgets (real clickable shortcuts from enabled .cornplug manifests)
            if (pluginWidgets.isNotEmpty()) {
                item {
                    ClientSectionHeader("Плагины") {
                        Text(
                            "${pluginWidgets.size}",
                            style = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(pluginWidgets, key = { (pName, w) -> "pw_${pName}_${w.id}" }) { (pName, w) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable(enabled = !w.targetRoute.isNullOrBlank()) { navigatePluginRoute(w.targetRoute) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(com.bedrockcraft.launcher.ui.components.hexToColorSafe(w.accentHex, MaterialTheme.colorScheme.primary))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(w.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                w.body.ifBlank { pName },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!w.targetRoute.isNullOrBlank()) {
                            ClientTag(w.targetRoute!!, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            // Compact inline launch strip (Prism / Modrinth / Java Launcher feel)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.90f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeInstance != null) {
                        val statusColor = when (activeInstance.compatibility.level) {
                            CompatibilityLevel.SUPPORTED -> BedrockColors.Emerald
                            CompatibilityLevel.WARNING -> BedrockColors.Warning
                            CompatibilityLevel.UNSUPPORTED -> BedrockColors.Danger
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
                                    .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                                    .clickable { if (instances.size > 1) showVersionMenu = true else onNavigateVersions() }
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(statusColor)
                                    )
                                    Text(
                                        text = "${activeInstance.profileName} · ${activeInstance.versionName}",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            DropdownMenu(
                                expanded = showVersionMenu,
                                onDismissRequest = { showVersionMenu = false }
                            ) {
                                instances.forEach { inst ->
                                    DropdownMenuItem(
                                        text = { Text("${inst.displayName} (v${inst.versionName})", fontSize = 12.sp) },
                                        onClick = {
                                            vm.setPrimaryInstance(inst.id)
                                            showVersionMenu = false
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.nav_versions), fontSize = 12.sp) },
                                    onClick = {
                                        showVersionMenu = false
                                        onNavigateVersions()
                                    }
                                )
                            }
                        }

                        ClientButton(
                            text = stringResource(R.string.play_short),
                            icon = Icons.Rounded.PlayArrow,
                            style = ClientButtonStyle.PRIMARY,
                            onClick = { vm.launchInstance(activeInstance) },
                            heightDp = 32
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.empty_instances_title),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        ClientButton(
                            text = stringResource(R.string.import_apk),
                            style = ClientButtonStyle.PRIMARY,
                            onClick = onNavigateVersions,
                            heightDp = 32
                        )
                    }
                }
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
            }

            // Compact tools strip (flat hairline row, zero rounded pills)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ClientButton(stringResource(R.string.nav_servers), onNavigateServers, icon = Icons.Rounded.Dns, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton(stringResource(R.string.perf_title), onNavigatePerformance, icon = Icons.Rounded.Speed, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton(stringResource(R.string.worlds_title), onNavigateWorlds, icon = Icons.Rounded.Public, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton(stringResource(R.string.screenshots_title), onNavigateScreenshots, icon = Icons.Rounded.PhotoLibrary, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton(stringResource(R.string.history_title), onNavigateHistory, icon = Icons.Rounded.History, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton("Quick Launch", onNavigateQuickLaunch, icon = Icons.Rounded.PlayArrow, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton("Xbox", onNavigateXboxAccounts, icon = Icons.Rounded.Notifications, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton("Virtual Keys", onNavigateVirtualKeys, icon = Icons.Rounded.DashboardCustomize, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton("Diagnostics", onNavigateDiagnostics, icon = Icons.Rounded.Speed, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton("Appearance", onNavigateAppearance, icon = Icons.Rounded.Wallpaper, style = ClientButtonStyle.GHOST, heightDp = 28)
                    ClientButton("HUD", onNavigateHudEditor, icon = Icons.Rounded.DashboardCustomize, style = ClientButtonStyle.GHOST, heightDp = 28)
                }
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
            }

            // Recent instances flat list
            if (recentInstances.isNotEmpty()) {
                item {
                    ClientSectionHeader(stringResource(R.string.recent_versions)) {
                        Text(
                            stringResource(R.string.see_all),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onNavigateVersions).padding(horizontal = 4.dp)
                        )
                    }
                }
                items(recentInstances, key = { "rec_${it.id}" }) { inst ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.launchInstance(inst) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!inst.iconPath.isNullOrBlank() && File(inst.iconPath!!).exists()) {
                                AsyncImage(model = File(inst.iconPath!!), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            inst.displayName,
                            fontSize = 12.5.sp,
                            fontWeight = if (inst.isPrimary) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        ClientTag("v${inst.versionName}", if (inst.isPrimary) BedrockColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            // Recent servers flat list
            item {
                ClientSectionHeader(stringResource(R.string.recent_servers)) {
                    Text(
                        stringResource(R.string.all_servers),
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onNavigateServers).padding(horizontal = 4.dp)
                    )
                }
            }
            if (recentServers.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.no_recent_servers),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onNavigateServers).padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            } else {
                items(recentServers.take(4), key = { "srv_${it.id}" }) { srv ->
                    val st = pingStatuses[srv.id]
                    val online = st is ServerPingStatus.Online
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onNavigateServers)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (online) BedrockColors.Emerald else MaterialTheme.colorScheme.outline)
                        )
                        Text(srv.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${srv.host}:${srv.port}", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            // News flat rows (desktop client changelog feel)
            item {
                ClientSectionHeader(stringResource(R.string.latest_news)) {
                    if (newsOffline) Text("Offline", fontSize = 10.sp, color = BedrockColors.Warning)
                    ClientIconButton(Icons.Rounded.Refresh, "Refresh news", { vm.refreshNews() }, sizeDp = 24)
                }
                if (newsRefreshing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
                }
            }
            items(news.take(8), key = { it.id }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val link = item.readMoreUrl
                            if (!link.isNullOrBlank()) {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!item.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            item.summary,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }

    // Profile dialog
    if (showProfileDialog) {
        var name by remember(profile.displayName) { mutableStateOf(profile.displayName) }
        var tag by remember(profile.gamertag) { mutableStateOf(profile.gamertag) }
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text(stringResource(R.string.edit_profile), style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.display_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tag, onValueChange = { tag = it }, label = { Text(stringResource(R.string.gamertag_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (profile.friendCode.isNotBlank()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${stringResource(R.string.friend_code)}: ${profile.friendCode}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("FriendCode", profile.friendCode))
                                vm.emitMessage(context.getString(R.string.copied))
                            }) { Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.copy), modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { vm.updateProfile(name, tag); showProfileDialog = false }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showProfileDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    // Notifications dialog
    if (showNotifDialog) {
        AlertDialog(
            onDismissRequest = { showNotifDialog = false },
            title = { Text(stringResource(R.string.notifications), style = MaterialTheme.typography.titleMedium) },
            text = {
                if (notifications.isEmpty()) {
                    Text(stringResource(R.string.no_notifications), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.height(240.dp)) {
                        items(notifications, key = { it.id }) { n ->
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text(n.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(n.body, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(FormatUtils.formatDateTime(n.createdAt), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { vm.markAllNotificationsRead() }) { Text(stringResource(R.string.mark_all_read), fontSize = 11.sp) }
                    TextButton(onClick = { vm.clearNotifications() }) { Text(stringResource(R.string.clear_all), fontSize = 11.sp) }
                    Button(onClick = { showNotifDialog = false }) { Text(stringResource(R.string.close), fontSize = 11.sp) }
                }
            }
        )
    }
}
