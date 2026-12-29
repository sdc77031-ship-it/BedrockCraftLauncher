package com.bedrockcraft.launcher.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.model.CustomThemeTokens
import com.bedrockcraft.launcher.core.model.InstalledPlugin
import com.bedrockcraft.launcher.core.model.LauncherPluginType
import com.bedrockcraft.launcher.core.model.PluginCatalogItem
import com.bedrockcraft.launcher.core.model.PluginPermission
import com.bedrockcraft.launcher.core.model.SUPPORTED_PLUGIN_API_VERSION
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import java.util.UUID

@Composable
fun PluginsScreen(
    vm: MainViewModel,
    onOpenInGameControls: () -> Unit
) {
    val context = LocalContext.current
    val installed by vm.installedPlugins.collectAsStateWithLifecycle()
    val safeMode by vm.pluginSafeMode.collectAsStateWithLifecycle()
    val errorLog by vm.pluginErrorLog.collectAsStateWithLifecycle()
    val customThemes by vm.customThemes.collectAsStateWithLifecycle()
    val activeThemeId by vm.activeThemeId.collectAsStateWithLifecycle()
    val catalog = vm.pluginCatalog

    var tabIndex by remember { mutableIntStateOf(0) }
    var typeFilter by remember { mutableStateOf<LauncherPluginType?>(null) }
    var permPlugin by remember { mutableStateOf<InstalledPlugin?>(null) }
    var showErrorLog by remember { mutableStateOf(false) }

    val pluginPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importPluginFromUri(uri)
    }

    val tabs = listOf("Installed", "Catalog", "Builder", "Themes", "SDK")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.plugins_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.plugins_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            vm.refreshPluginErrorLog()
                            showErrorLog = true
                        },
                        shape = RoundedCornerShape(4.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(if (errorLog.isNotBlank()) "Log (!)" else "Log", maxLines = 1, fontSize = 11.sp)
                    }
                    Button(
                        onClick = { pluginPicker.launch(arrayOf("application/json", "*/*")) },
                        shape = RoundedCornerShape(4.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", maxLines = 1, fontSize = 11.sp)
                    }
                }
            }
            // Safe Mode bar
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (safeMode) BedrockColors.Warning.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.75.dp, if (safeMode) BedrockColors.Warning else MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (safeMode) "Безопасный режим активен (плагины выключены)" else "Безопасный режим (без плагинов)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Отключает темы и расширения при сбоях, без удаления файлов.",
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = safeMode, onCheckedChange = { vm.setPluginSafeMode(it) })
                }
            }
            OutlinedButton(
                onClick = onOpenInGameControls,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(4.dp)
            ) {
                Icon(Icons.Rounded.SportsEsports, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.open_ingame_editor), fontWeight = FontWeight.Medium, fontSize = 12.sp)
            }
        }

        TabRow(selectedTabIndex = tabIndex, containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = { Text(title, maxLines = 1, fontSize = 11.sp) }
                )
            }
        }

        when (tabIndex) {
            0 -> InstalledPluginsTab(
                installed = installed,
                onToggle = { p, en -> vm.togglePlugin(p.manifest.id, en) },
                onPermissions = { permPlugin = it },
                onUninstall = { vm.uninstallPlugin(it.manifest.id) }
            )
            1 -> CatalogPluginsTab(
                catalog = catalog,
                installedIds = installed.map { it.manifest.id }.toSet(),
                typeFilter = typeFilter,
                onTypeFilter = { typeFilter = it },
                onInstall = { vm.installPluginFromCatalog(it.manifest) }
            )
            2 -> CornPluginBuilderTab(
                vm = vm,
                onInstalled = { tabIndex = 0 }
            )
            3 -> CustomThemeBuilderTab(
                customThemes = customThemes,
                activeThemeId = activeThemeId,
                onApply = { vm.applyTheme(it) },
                onSave = { vm.saveCustomTheme(it) },
                onDelete = { vm.deleteCustomTheme(it) },
                onExportJson = { theme ->
                    val json = vm.exportThemeAsJson(theme)
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("CornThemePlugin", json))
                    vm.emitMessage("Theme .cornplug JSON copied to clipboard")
                }
            )
            4 -> PluginSdkTab(
                onCopySample = { json ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("CornPluginSample", json))
                    vm.emitMessage("Sample .cornplug copied")
                }
            )
        }
    }

    if (showErrorLog) {
        AlertDialog(
            onDismissRequest = { showErrorLog = false },
            title = { Text("Журнал ошибок плагинов", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (errorLog.isBlank()) {
                        Text("Ошибок не зафиксировано.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(4.dp))
                                .padding(8.dp)
                        ) {
                            LazyColumn {
                                item {
                                    Text(
                                        errorLog.takeLast(4000),
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (errorLog.isNotBlank()) {
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("CornPluginErrors", errorLog))
                            vm.emitMessage("Лог скопирован")
                        }) { Text("Copy") }
                        TextButton(onClick = { vm.clearPluginErrorLog() }) { Text("Clear") }
                    }
                    Button(onClick = { showErrorLog = false }) { Text(stringResource(R.string.close)) }
                }
            }
        )
    }

    permPlugin?.let { current ->
        val fresh = installed.firstOrNull { it.manifest.id == current.manifest.id } ?: current
        AlertDialog(
            onDismissRequest = { permPlugin = null },
            title = { Text("Permissions: ${fresh.manifest.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Corn Plugins (.cornplug) — декларативный JSON без выполнения произвольного кода. Выдавайте только нужные разрешения.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (fresh.manifest.permissions.isEmpty()) {
                        Text("No special permissions declared.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        fresh.manifest.permissions.forEach { perm ->
                            val granted = perm in fresh.grantedPermissions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(perm.name.replace('_', ' '), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = granted,
                                    onCheckedChange = { vm.setPluginPermission(fresh.manifest.id, perm, it) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { permPlugin = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}

@Composable
private fun InstalledPluginsTab(
    installed: List<InstalledPlugin>,
    onToggle: (InstalledPlugin, Boolean) -> Unit,
    onPermissions: (InstalledPlugin) -> Unit,
    onUninstall: (InstalledPlugin) -> Unit
) {
    if (installed.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "No launcher plugins installed yet. Open the Catalog tab or Import a .cornplug file.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(installed, key = { it.manifest.id }) { p ->
            val accent = runCatching { Color(android.graphics.Color.parseColor(p.manifest.iconHex)) }.getOrDefault(BedrockColors.Teal)
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Extension, contentDescription = null, tint = accent)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.manifest.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${p.manifest.type.name} • v${p.manifest.version} • API v${p.manifest.apiVersion} • ${p.manifest.author}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = p.enabled, onCheckedChange = { onToggle(p, it) }, enabled = p.isCompatible)
                    }
                    Text(p.manifest.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!p.isCompatible) {
                        Text(
                            "Incompatible API v${p.manifest.apiVersion} (requires v$SUPPORTED_PLUGIN_API_VERSION).",
                            style = MaterialTheme.typography.labelSmall,
                            color = BedrockColors.Danger
                        )
                    }
                    p.lastError?.let { err ->
                        Text("Safe-mode error: $err", style = MaterialTheme.typography.labelSmall, color = BedrockColors.Warning)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        OutlinedButton(onClick = { onPermissions(p) }, shape = RoundedCornerShape(4.dp)) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Permissions (${p.grantedPermissions.size}/${p.manifest.permissions.size})")
                        }
                        IconButton(onClick = { onUninstall(p) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Uninstall", tint = BedrockColors.Danger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogPluginsTab(
    catalog: List<PluginCatalogItem>,
    installedIds: Set<String>,
    typeFilter: LauncherPluginType?,
    onTypeFilter: (LauncherPluginType?) -> Unit,
    onInstall: (PluginCatalogItem) -> Unit
) {
    val filtered = remember(catalog, typeFilter) {
        catalog.filter { typeFilter == null || it.manifest.type == typeFilter }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = typeFilter == null, onClick = { onTypeFilter(null) }, label = { Text("All") })
            LauncherPluginType.entries.forEach { t ->
                FilterChip(selected = typeFilter == t, onClick = { onTypeFilter(t) }, label = { Text(t.name) })
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it.manifest.id }) { item ->
                val isInstalled = item.manifest.id in installedIds
                val accent = runCatching { Color(android.graphics.Color.parseColor(item.manifest.iconHex)) }.getOrDefault(BedrockColors.EmeraldBright)
                Card(
                    shape = RoundedCornerShape(4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Widgets, contentDescription = null, tint = accent)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.manifest.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${item.manifest.type.name} • v${item.manifest.version} • ${item.sizeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { onInstall(item) },
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isInstalled) "Reinstall" else "Install")
                            }
                        }
                        Text(item.manifest.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Permissions: ${item.manifest.permissions.joinToString { it.name.replace('_', ' ') }.ifBlank { "none" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomThemeBuilderTab(
    customThemes: List<CustomThemeTokens>,
    activeThemeId: String?,
    onApply: (String?) -> Unit,
    onSave: (CustomThemeTokens) -> Unit,
    onDelete: (String) -> Unit,
    onExportJson: (CustomThemeTokens) -> Unit
) {
    var name by remember { mutableStateOf("My Custom Theme") }
    var primaryHex by remember { mutableStateOf("#D49B35") }
    var secondaryHex by remember { mutableStateOf("#9AA0A6") }
    var bgHex by remember { mutableStateOf("#0F1012") }
    var surfaceHex by remember { mutableStateOf("#17191C") }
    var radius by remember { mutableStateOf(10f) }
    var isDark by remember { mutableStateOf(true) }

    val presets = listOf(
        Triple("Corn Amber", "#D49B35", "#9AA0A6"),
        Triple("Neutral Slate", "#9AA0A6", "#6E747E"),
        Triple("Crimson", "#C95B5B", "#9AA0A6"),
        Triple("Sage", "#4FA36B", "#9AA0A6"),
        Triple("Ochre", "#C9923B", "#9AA0A6")
    )

    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Custom Theme Builder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Theme Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { (label, p, s) ->
                            FilterChip(
                                selected = primaryHex.equals(p, true),
                                onClick = { primaryHex = p; secondaryHex = s },
                                label = { Text(label) }
                            )
                        }
                    }
                    var activeColorSlot by remember { mutableStateOf(0) }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Primary" to primaryHex, "Accent" to secondaryHex, "Background" to bgHex, "Surface" to surfaceHex).forEachIndexed { idx, (label, hex) ->
                            FilterChip(
                                selected = activeColorSlot == idx,
                                onClick = { activeColorSlot = idx },
                                label = { Text(label, fontSize = 11.sp) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(com.bedrockcraft.launcher.ui.components.hexToColorSafe(hex))
                                    )
                                }
                            )
                        }
                    }
                    when (activeColorSlot) {
                        0 -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Primary Color", primaryHex, { primaryHex = it })
                        1 -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Accent Color", secondaryHex, { secondaryHex = it })
                        2 -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Background Color", bgHex, { bgHex = it })
                        else -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Surface Color", surfaceHex, { surfaceHex = it })
                    }
                    Text("Corner Radius: ${radius.toInt()} dp", style = MaterialTheme.typography.labelMedium)
                    Slider(value = radius, onValueChange = { radius = it }, valueRange = 4f..24f)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark Mode Palette", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isDark, onCheckedChange = { isDark = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onApply(null) }, modifier = Modifier.weight(1f)) { Text("Reset Default") }
                        Button(
                            onClick = {
                                val theme = CustomThemeTokens(
                                    id = "user_${UUID.randomUUID().toString().take(8)}",
                                    name = name.trim().ifBlank { "Custom Theme" },
                                    primaryHex = primaryHex,
                                    secondaryHex = secondaryHex,
                                    bgHex = bgHex,
                                    surfaceHex = surfaceHex,
                                    surfaceHighHex = if (isDark) "#20242A" else "#EBEEF1",
                                    textHex = if (isDark) "#F1F3F5" else "#14171A",
                                    mutedTextHex = if (isDark) "#949CA8" else "#5B6470",
                                    outlineHex = if (isDark) "#2C323B" else "#D5DAE0",
                                    cornerRadiusDp = radius.toInt(),
                                    isDark = isDark
                                )
                                onSave(theme)
                            },
                            modifier = Modifier.weight(1.3f)
                        ) { Text("Save & Apply") }
                    }
                }
            }
        }

        if (customThemes.isNotEmpty()) {
            item { Text("Saved Themes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(customThemes, key = { it.id }) { theme ->
                val isActive = activeThemeId == theme.id
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(0.75.dp, if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(theme.name, style = MaterialTheme.typography.titleSmall)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(com.bedrockcraft.launcher.ui.components.hexToColorSafe(theme.primaryHex)))
                                Box(modifier = Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(com.bedrockcraft.launcher.ui.components.hexToColorSafe(theme.secondaryHex)))
                                Box(modifier = Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(com.bedrockcraft.launcher.ui.components.hexToColorSafe(theme.bgHex)))
                                Text("${theme.cornerRadiusDp}dp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { onExportJson(theme) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Export JSON")
                        }
                        IconButton(onClick = { onDelete(theme.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = BedrockColors.Danger)
                        }
                        Button(onClick = { onApply(theme.id) }) { Text(if (isActive) "Active" else "Apply") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginSdkTab(onCopySample: (String) -> Unit) {
    val sampleJson = remember {
        """
        {
          "id": "corn.sample.welcome",
          "name": "Corn Sample Plugin",
          "version": "1.0.0",
          "apiVersion": 1,
          "author": "SeamedCorn17140",
          "description": "Adds a Home shortcut widget, theme, and In-Game Menu actions.",
          "type": "WIDGET",
          "permissions": ["HOME_WIDGET", "QUICK_MENU", "THEME_OVERRIDE"],
          "iconHex": "#E0A43B",
          "extraWidgets": [
            {
              "id": "w_corn_forge",
              "title": "Forge & Аддоны",
              "body": "Open Bedrock add-ons catalog.",
              "accentHex": "#E0A43B",
              "targetRoute": "forge"
            }
          ],
          "quickMenuActions": [
            { "id": "qa_corn_cps", "label": "Reset CPS", "action": "reset_cps" }
          ]
        }
        """.trimIndent()
    }
    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Plugin SDK • API v$SUPPORTED_PLUGIN_API_VERSION", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text("• Format: .cornplug (declarative JSON, zero arbitrary DEX/native code).", style = MaterialTheme.typography.bodySmall)
                    Text("• Sample file: samples/corn_demo.cornplug", style = MaterialTheme.typography.bodySmall)
                    Text("• Types: UI, THEME, MENU, UTILITY, INTEGRATION, WIDGET", style = MaterialTheme.typography.bodySmall)
                    Text("• Local imports start disabled until permissions are granted.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Sample .cornplug", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { onCopySample(sampleJson) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy")
                        }
                    }
                    Text(sampleJson, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
private fun CornPluginBuilderTab(
    vm: MainViewModel,
    onInstalled: () -> Unit
) {
    var name by remember { mutableStateOf("My Corn Plugin") }
    var id by remember { mutableStateOf("user.custom.plugin") }
    var version by remember { mutableStateOf("1.0.0") }
    var author by remember { mutableStateOf("SeamedCorn17140") }
    var description by remember { mutableStateOf("Мой пользовательский плагин .cornplug") }
    var pluginType by remember { mutableStateOf(LauncherPluginType.WIDGET) }
    var bannerText by remember { mutableStateOf("") }
    var accentHex by remember { mutableStateOf("#D4A03E") }
    var includeTheme by remember { mutableStateOf(false) }
    var themeName by remember { mutableStateOf("My Corn Theme") }
    var bgHex by remember { mutableStateOf("#0E0F12") }
    var surfaceHex by remember { mutableStateOf("#15171B") }
    var widgetTitle by remember { mutableStateOf("") }
    var widgetBody by remember { mutableStateOf("") }
    var widgetRoute by remember { mutableStateOf("forge") }
    var actionResetCps by remember { mutableStateOf(false) }
    var actionTimer by remember { mutableStateOf(false) }
    var actionMute by remember { mutableStateOf(false) }

    val buildManifest: () -> com.bedrockcraft.launcher.core.model.PluginManifest = {
        val perms = mutableListOf<PluginPermission>()
        if (bannerText.isNotBlank() || widgetTitle.isNotBlank()) perms.add(PluginPermission.HOME_WIDGET)
        if (actionResetCps || actionTimer || actionMute) perms.add(PluginPermission.QUICK_MENU)
        if (includeTheme) perms.add(PluginPermission.THEME_OVERRIDE)
        val widgets = if (widgetTitle.isNotBlank()) listOf(
            com.bedrockcraft.launcher.core.model.PluginWidgetSpec(
                id = "w_custom_1",
                title = widgetTitle.trim(),
                body = widgetBody.trim().ifBlank { "Открыть раздел $widgetRoute" },
                accentHex = accentHex,
                targetRoute = widgetRoute
            )
        ) else emptyList()
        val actions = buildList {
            if (actionResetCps) add(com.bedrockcraft.launcher.core.model.PluginMenuActionSpec("qa_cps", "Reset CPS", "reset_cps"))
            if (actionTimer) add(com.bedrockcraft.launcher.core.model.PluginMenuActionSpec("qa_timer", "Timer Toggle", "toggle_timer"))
            if (actionMute) add(com.bedrockcraft.launcher.core.model.PluginMenuActionSpec("qa_mute", "Toggle Mic", "toggle_mute"))
        }
        val theme = if (includeTheme) CustomThemeTokens(
            id = id.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "custom_corn_theme" },
            name = themeName.trim().ifBlank { "Custom Corn Theme" },
            primaryHex = accentHex,
            secondaryHex = "#8C93A0",
            bgHex = bgHex,
            surfaceHex = surfaceHex,
            surfaceHighHex = surfaceHex,
            textHex = "#E8EAEE",
            mutedTextHex = "#969CA8",
            outlineHex = "#262A32",
            cornerRadiusDp = 6,
            isDark = true
        ) else null
        com.bedrockcraft.launcher.core.model.PluginManifest(
            id = id.trim(),
            name = name.trim(),
            version = version.trim().ifBlank { "1.0.0" },
            apiVersion = SUPPORTED_PLUGIN_API_VERSION,
            author = author.trim().ifBlank { "User" },
            description = description.trim(),
            type = pluginType,
            permissions = perms,
            iconHex = accentHex,
            themeTokens = theme,
            homeBannerText = bannerText.trim().ifBlank { null },
            extraWidgets = widgets,
            quickMenuActions = actions
        )
    }

    val currentValidation = remember(
        name, id, version, author, description, pluginType, bannerText, accentHex,
        includeTheme, themeName, bgHex, surfaceHex, widgetTitle, widgetBody, widgetRoute,
        actionResetCps, actionTimer, actionMute
    ) {
        com.bedrockcraft.launcher.core.common.PluginStore.validateManifest(buildManifest())
    }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            vm.exportCornPluginToUri(buildManifest(), uri)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Конструктор .cornplug", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Создайте, проверьте, установите или экспортируйте готовый плагин .cornplug прямо в лаунчере.",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = id, onValueChange = { id = it.take(64) }, label = { Text("ID (a-z0-9._-)") }, singleLine = true, modifier = Modifier.weight(1.4f))
                        OutlinedTextField(value = version, onValueChange = { version = it.take(16) }, label = { Text("Версия") }, singleLine = true, modifier = Modifier.weight(0.6f))
                    }
                    OutlinedTextField(value = author, onValueChange = { author = it.take(48) }, label = { Text("Автор") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it.take(240) }, label = { Text("Описание") }, maxLines = 2, modifier = Modifier.fillMaxWidth())

                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        LauncherPluginType.entries.forEach { t ->
                            FilterChip(selected = pluginType == t, onClick = { pluginType = t }, label = { Text(t.name, fontSize = 10.sp) })
                        }
                    }

                    com.bedrockcraft.launcher.ui.components.VisualColorPicker("Цвет акцента / иконки", accentHex, { accentHex = it })

                    OutlinedTextField(value = bannerText, onValueChange = { bannerText = it.take(96) }, label = { Text("Баннер на главной (необязательно)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Включить тему плагина", fontSize = 11.5.sp)
                        Switch(checked = includeTheme, onCheckedChange = { includeTheme = it })
                    }
                    if (includeTheme) {
                        OutlinedTextField(value = themeName, onValueChange = { themeName = it.take(40) }, label = { Text("Название темы") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        com.bedrockcraft.launcher.ui.components.VisualColorPicker("Фон темы", bgHex, { bgHex = it })
                        com.bedrockcraft.launcher.ui.components.VisualColorPicker("Поверхность темы", surfaceHex, { surfaceHex = it })
                    }

                    OutlinedTextField(value = widgetTitle, onValueChange = { widgetTitle = it.take(48) }, label = { Text("Виджет: заголовок (необязательно)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (widgetTitle.isNotBlank()) {
                        OutlinedTextField(value = widgetBody, onValueChange = { widgetBody = it.take(140) }, label = { Text("Виджет: описание") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("forge", "voice", "performance", "versions", "addons", "settings").forEach { r ->
                                FilterChip(selected = widgetRoute == r, onClick = { widgetRoute = r }, label = { Text(r, fontSize = 10.sp) })
                            }
                        }
                    }

                    Text("Быстрые действия меню", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected = actionResetCps, onClick = { actionResetCps = !actionResetCps }, label = { Text("Reset CPS", fontSize = 10.sp) })
                        FilterChip(selected = actionTimer, onClick = { actionTimer = !actionTimer }, label = { Text("Timer", fontSize = 10.sp) })
                        FilterChip(selected = actionMute, onClick = { actionMute = !actionMute }, label = { Text("Mute Mic", fontSize = 10.sp) })
                    }

                    Text(
                        text = if (currentValidation.isSuccess) "Валидация пройдена (API v$SUPPORTED_PLUGIN_API_VERSION)"
                        else "Ошибка: ${currentValidation.exceptionOrNull()?.message}",
                        fontSize = 10.5.sp,
                        color = if (currentValidation.isSuccess) MaterialTheme.colorScheme.primary else BedrockColors.Danger
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                vm.buildAndInstallCornPlugin(buildManifest(), enableNow = true)
                                onInstalled()
                            },
                            enabled = currentValidation.isSuccess,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Собрать и установить", maxLines = 1, fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = {
                                val fileId = id.trim().ifBlank { "custom_plugin" }.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                exportPicker.launch("$fileId.cornplug")
                            },
                            enabled = currentValidation.isSuccess,
                            shape = RoundedCornerShape(4.dp)
                        ) { Text("Экспорт .cornplug", maxLines = 1, fontSize = 11.sp) }
                    }
                }
            }
        }
    }
}
