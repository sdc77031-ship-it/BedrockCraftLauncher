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
    val customThemes by vm.customThemes.collectAsStateWithLifecycle()
    val activeThemeId by vm.activeThemeId.collectAsStateWithLifecycle()
    val catalog = vm.pluginCatalog

    var tabIndex by remember { mutableIntStateOf(0) }
    var typeFilter by remember { mutableStateOf<LauncherPluginType?>(null) }
    var permPlugin by remember { mutableStateOf<InstalledPlugin?>(null) }

    val pluginPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importPluginFromUri(uri)
    }

    val tabs = listOf("Installed", "Catalog", "Themes", "SDK")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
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
                Button(
                    onClick = { pluginPicker.launch(arrayOf("application/json", "*/*")) },
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import", maxLines = 1)
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenInGameControls,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(4.dp)
            ) {
                Icon(Icons.Rounded.SportsEsports, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.open_ingame_editor), fontWeight = FontWeight.SemiBold)
            }
        }

        TabRow(selectedTabIndex = tabIndex, containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = { Text(title, maxLines = 1) }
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
            2 -> CustomThemeBuilderTab(
                customThemes = customThemes,
                activeThemeId = activeThemeId,
                onApply = { vm.applyTheme(it) },
                onSave = { vm.saveCustomTheme(it) },
                onDelete = { vm.deleteCustomTheme(it) },
                onExportJson = { theme ->
                    val json = vm.exportThemeAsJson(theme)
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("BclThemePlugin", json))
                    vm.emitMessage("Theme plugin JSON copied to clipboard")
                }
            )
            3 -> PluginSdkTab(
                onCopySample = { json ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("BclPluginSample", json))
                    vm.emitMessage("Sample manifest copied")
                }
            )
        }
    }

    permPlugin?.let { current ->
        val fresh = installed.firstOrNull { it.manifest.id == current.manifest.id } ?: current
        AlertDialog(
            onDismissRequest = { permPlugin = null },
            title = { Text("Permissions: ${fresh.manifest.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "BedrockCraft plugins are declarative JSON only (no arbitrary code). Grant only the permissions you want this extension to use.",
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
    var primaryHex by remember { mutableStateOf("#2EC46A") }
    var secondaryHex by remember { mutableStateOf("#319795") }
    var bgHex by remember { mutableStateOf("#101214") }
    var surfaceHex by remember { mutableStateOf("#171A1E") }
    var radius by remember { mutableStateOf(14f) }
    var isDark by remember { mutableStateOf(true) }

    val presets = listOf(
        Triple("Emerald", "#2EC46A", "#319795"),
        Triple("Crimson", "#F43F5E", "#FB7185"),
        Triple("Amber", "#F59E0B", "#14B8A6"),
        Triple("Cyan", "#06B6D4", "#3B82F6"),
        Triple("Violet", "#A855F7", "#2DD4BF")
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
