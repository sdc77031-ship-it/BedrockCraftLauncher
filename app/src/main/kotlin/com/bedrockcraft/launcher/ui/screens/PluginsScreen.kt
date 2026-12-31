package com.bedrockcraft.launcher.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.theme.CornRadii
import com.bedrockcraft.launcher.ui.theme.CornSpacing
import com.bedrockcraft.launcher.ui.theme.CornTokens
import java.util.UUID

private fun colorToHexRgb(color: Color): String =
    String.format("#%06X", 0xFFFFFF and color.toArgb())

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
    var showUrlImport by remember { mutableStateOf(false) }
    var showJsonImport by remember { mutableStateOf(false) }
    var pluginSearch by remember { mutableStateOf("") }
    var installedFilter by remember { mutableStateOf<LauncherPluginType?>(null) }
    var pendingExportPlugin by remember { mutableStateOf<InstalledPlugin?>(null) }

    val pluginPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importPluginFromUri(uri)
    }
    val pluginExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val target = pendingExportPlugin
        pendingExportPlugin = null
        if (uri != null && target != null) vm.exportCornPluginToUri(target.manifest, uri)
    }

    val tabs = listOf("Installed", "Catalog", "Builder", "Themes", "SDK")
    val enabledCount = remember(installed) { installed.count { it.enabled && !it.safeModeDisabled } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Compact 48-52dp single-row top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = CornSpacing.md, vertical = CornSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)
            ) {
                Text(
                    stringResource(R.string.plugins_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "$enabledCount / ${installed.size}",
                    style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                ClientButton(
                    text = if (errorLog.isNotBlank()) "Log!" else "Log",
                    style = if (errorLog.isNotBlank()) ClientButtonStyle.DANGER else ClientButtonStyle.SECONDARY,
                    onClick = {
                        vm.refreshPluginErrorLog()
                        showErrorLog = true
                    },
                    heightDp = 32
                )
                ClientButton(
                    text = "URL",
                    icon = Icons.Rounded.Link,
                    style = ClientButtonStyle.SECONDARY,
                    onClick = { showUrlImport = true },
                    heightDp = 32
                )
                ClientButton(
                    text = "JSON",
                    icon = Icons.Rounded.Code,
                    style = ClientButtonStyle.SECONDARY,
                    onClick = { showJsonImport = true },
                    heightDp = 32
                )
                ClientButton(
                    text = "File",
                    icon = Icons.Rounded.FileUpload,
                    style = ClientButtonStyle.PRIMARY,
                    onClick = { pluginPicker.launch(arrayOf("application/json", "*/*")) },
                    heightDp = 32
                )
            }
        }
        HorizontalDivider(thickness = CornTokens.BorderWidth, color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CornSpacing.md, vertical = CornSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)
        ) {
            // Safe Mode bar: flat surface + full 1dp border (error color when active, neutral otherwise)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(CornRadii.control))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        CornTokens.BorderWidth,
                        if (safeMode) CornTokens.StatusError else MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(CornRadii.control)
                    )
                    .padding(horizontal = CornSpacing.md, vertical = CornSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = CornSpacing.sm)) {
                    Text(
                        if (safeMode) "Безопасный режим активен" else "Безопасный режим",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (safeMode) CornTokens.StatusError else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Отключает темы и расширения без удаления файлов",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(checked = safeMode, onCheckedChange = { vm.setPluginSafeMode(it) })
            }

            ClientButton(
                text = stringResource(R.string.open_ingame_editor),
                icon = Icons.Rounded.SportsEsports,
                style = ClientButtonStyle.SECONDARY,
                onClick = onOpenInGameControls,
                modifier = Modifier.fillMaxWidth(),
                heightDp = 36
            )
        }

        TabRow(
            selectedTabIndex = tabIndex,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[tabIndex]),
                    height = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            divider = {
                HorizontalDivider(thickness = CornTokens.BorderWidth, color = MaterialTheme.colorScheme.outlineVariant)
            }
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = {
                        Text(
                            title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                            fontWeight = if (tabIndex == idx) FontWeight.Medium else FontWeight.Normal,
                            color = if (tabIndex == idx) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
        }

        when (tabIndex) {
            0 -> InstalledPluginsTab(
                installed = installed,
                searchQuery = pluginSearch,
                onSearchChange = { pluginSearch = it },
                typeFilter = installedFilter,
                onTypeFilter = { installedFilter = it },
                onToggle = { p, en -> vm.togglePlugin(p.manifest.id, en) },
                onPermissions = { permPlugin = it },
                onExport = { p ->
                    pendingExportPlugin = p
                    pluginExportPicker.launch("${p.manifest.id}.cornplug")
                },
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
            shape = RoundedCornerShape(CornRadii.container),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Журнал ошибок плагинов", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    if (errorLog.isBlank()) {
                        Text("Ошибок не зафиксировано.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(CornRadii.badge))
                                .background(MaterialTheme.colorScheme.background)
                                .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(CornRadii.badge))
                                .padding(CornSpacing.sm)
                        ) {
                            LazyColumn {
                                item {
                                    Text(
                                        errorLog.takeLast(4000),
                                        style = TextStyle(
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    if (errorLog.isNotBlank()) {
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("CornPluginErrors", errorLog))
                            vm.emitMessage("Лог скопирован")
                        }) { Text("Copy") }
                        TextButton(onClick = { vm.clearPluginErrorLog() }) { Text("Clear", color = CornTokens.StatusError) }
                    }
                    ClientButton(
                        text = stringResource(R.string.close),
                        style = ClientButtonStyle.PRIMARY,
                        onClick = { showErrorLog = false },
                        heightDp = 34
                    )
                }
            }
        )
    }

    if (showUrlImport) {
        var urlText by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!busy) showUrlImport = false },
            shape = RoundedCornerShape(CornRadii.container),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Импорт .cornplug по HTTPS", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    Text(
                        "Укажите прямую HTTPS-ссылку на файл .cornplug или JSON-манифест (макс. 256 KB). Плагины импортируются выключенными до выдачи разрешений.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it.take(512) },
                        label = { Text("https://raw.githubusercontent.com/...") },
                        singleLine = true,
                        shape = RoundedCornerShape(CornRadii.control),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                ClientButton(
                    text = if (busy) "Загрузка..." else "Скачать",
                    style = ClientButtonStyle.PRIMARY,
                    enabled = !busy && urlText.trim().startsWith("https://"),
                    onClick = {
                        busy = true
                        vm.importPluginFromUrl(urlText.trim()) {
                            busy = false
                            showUrlImport = false
                            tabIndex = 0
                        }
                    },
                    heightDp = 34
                )
            },
            dismissButton = {
                TextButton(onClick = { showUrlImport = false }, enabled = !busy) { Text("Отмена") }
            }
        )
    }

    if (showJsonImport) {
        var rawJson by remember { mutableStateOf("") }
        val previewValid = remember(rawJson) {
            val trimmed = rawJson.trimStart('﻿').trim()
            if (trimmed.isBlank()) null
            else runCatching {
                val parsed = com.google.gson.Gson().fromJson(trimmed, com.bedrockcraft.launcher.core.model.PluginManifest::class.java)
                    ?: throw IllegalArgumentException("Неверный JSON")
                com.bedrockcraft.launcher.core.common.PluginStore.validateManifest(parsed).getOrThrow()
            }
        }
        AlertDialog(
            onDismissRequest = { showJsonImport = false },
            shape = RoundedCornerShape(CornRadii.container),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Вставить JSON плагина", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    OutlinedTextField(
                        value = rawJson,
                        onValueChange = { rawJson = it.take(26000) },
                        label = { Text("""{ "id": "...", "apiVersion": 1, ... }""") },
                        minLines = 5,
                        maxLines = 9,
                        shape = RoundedCornerShape(CornRadii.control),
                        textStyle = TextStyle(fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (previewValid != null) {
                        Text(
                            text = if (previewValid.isSuccess) {
                                val m = previewValid.getOrThrow()
                                "Готово: ${m.name} v${m.version} (${m.type.name})"
                            } else {
                                "Ошибка: ${previewValid.exceptionOrNull()?.message}"
                            },
                            fontSize = 12.sp,
                            color = if (previewValid.isSuccess) CornTokens.StatusSuccess else CornTokens.StatusError
                        )
                    }
                }
            },
            confirmButton = {
                ClientButton(
                    text = "Установить",
                    style = ClientButtonStyle.PRIMARY,
                    enabled = previewValid?.isSuccess == true,
                    onClick = {
                        vm.importPluginFromJson(rawJson) {
                            showJsonImport = false
                            tabIndex = 0
                        }
                    },
                    heightDp = 34
                )
            },
            dismissButton = {
                TextButton(onClick = { showJsonImport = false }) { Text("Отмена") }
            }
        )
    }

    permPlugin?.let { current ->
        val fresh = installed.firstOrNull { it.manifest.id == current.manifest.id } ?: current
        AlertDialog(
            onDismissRequest = { permPlugin = null },
            shape = RoundedCornerShape(CornRadii.container),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Permissions: ${fresh.manifest.name}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    Text(
                        "Corn Plugins (.cornplug) — декларативный JSON без произвольного кода.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (fresh.manifest.permissions.isEmpty()) {
                        Text("No special permissions declared.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        fresh.manifest.permissions.forEach { perm ->
                            val granted = perm in fresh.grantedPermissions
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(perm.name.replace('_', ' '), fontSize = 14.sp, modifier = Modifier.weight(1f))
                                    Switch(
                                        checked = granted,
                                        onCheckedChange = { vm.setPluginPermission(fresh.manifest.id, perm, it) }
                                    )
                                }
                                HorizontalDivider(thickness = CornTokens.BorderWidth, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                ClientButton(
                    text = stringResource(R.string.close),
                    style = ClientButtonStyle.PRIMARY,
                    onClick = { permPlugin = null },
                    heightDp = 34
                )
            }
        )
    }
}

@Composable
private fun InstalledPluginsTab(
    installed: List<InstalledPlugin>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    typeFilter: LauncherPluginType?,
    onTypeFilter: (LauncherPluginType?) -> Unit,
    onToggle: (InstalledPlugin, Boolean) -> Unit,
    onPermissions: (InstalledPlugin) -> Unit,
    onExport: (InstalledPlugin) -> Unit,
    onUninstall: (InstalledPlugin) -> Unit
) {
    val filtered = remember(installed, searchQuery, typeFilter) {
        installed.filter { p ->
            val matchType = typeFilter == null || p.manifest.type == typeFilter
            val q = searchQuery.trim()
            val matchQuery = q.isBlank() ||
                p.manifest.name.contains(q, ignoreCase = true) ||
                p.manifest.id.contains(q, ignoreCase = true) ||
                p.manifest.author.contains(q, ignoreCase = true)
            matchType && matchQuery
        }
    }
    if (installed.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(CornSpacing.lg),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Rounded.Extension,
                contentDescription = null,
                tint = CornTokens.NeutralDarkMuted,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.height(CornSpacing.sm))
            Text(
                "Плагины не установлены",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(CornSpacing.xs))
            Text(
                "Откройте вкладку Catalog или импортируйте .cornplug",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = CornSpacing.md, vertical = CornSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(CornSpacing.xs)
        ) {
            com.bedrockcraft.launcher.ui.components.ClientSearchField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = "Поиск по названию, ID или автору...",
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)
            ) {
                ClientButton(
                    text = "Все (${installed.size})",
                    style = if (typeFilter == null) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                    onClick = { onTypeFilter(null) },
                    heightDp = 30
                )
                LauncherPluginType.entries.forEach { t ->
                    val cnt = installed.count { it.manifest.type == t }
                    if (cnt > 0 || typeFilter == t) {
                        ClientButton(
                            text = "${t.name} ($cnt)",
                            style = if (typeFilter == t) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                            onClick = { onTypeFilter(t) },
                            heightDp = 30
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = CornTokens.BorderWidth, color = MaterialTheme.colorScheme.outlineVariant)
        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(CornSpacing.lg), contentAlignment = Alignment.Center) {
                Text("Ничего не найдено", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = CornSpacing.sm)
            ) {
                itemsIndexed(filtered, key = { _, p -> p.manifest.id }) { index, p ->
                    val isFirst = index == 0
                    val isLast = index == filtered.lastIndex
            if (isFirst) {
                HorizontalDivider(thickness = CornTokens.BorderWidth, color = MaterialTheme.colorScheme.outline)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = CornSpacing.md, vertical = CornSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CornSpacing.md)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(CornRadii.badge))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Extension,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)
                        ) {
                            Text(
                                p.manifest.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                "v${p.manifest.version}",
                                style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        val metaColor = when {
                            !p.isCompatible || p.lastError != null -> CornTokens.StatusError
                            else -> CornTokens.NeutralDarkMuted
                        }
                        val metaText = when {
                            !p.isCompatible -> "API v${p.manifest.apiVersion} несовместим (нужен v$SUPPORTED_PLUGIN_API_VERSION)"
                            p.lastError != null -> "Ошибка: ${p.lastError}"
                            else -> "${p.manifest.type.name} · API v${p.manifest.apiVersion} · ${p.manifest.author}"
                        }
                        Text(
                            metaText,
                            style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                            color = metaColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(checked = p.enabled, onCheckedChange = { onToggle(p, it) }, enabled = p.isCompatible)
                }
                if (p.manifest.description.isNotBlank()) {
                    Text(
                        p.manifest.description,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = CornSpacing.md)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CornSpacing.md, vertical = CornSpacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClientButton(
                        text = "Permissions (${p.grantedPermissions.size}/${p.manifest.permissions.size})",
                        icon = Icons.Rounded.Security,
                        style = ClientButtonStyle.SECONDARY,
                        onClick = { onPermissions(p) },
                        heightDp = 32
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onExport(p) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Rounded.FileDownload,
                                contentDescription = "Export .cornplug",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onUninstall(p) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Uninstall",
                                tint = CornTokens.StatusError,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(
                thickness = CornTokens.BorderWidth,
                color = if (isLast) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
            )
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
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = CornSpacing.md, vertical = CornSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)
        ) {
            ClientButton(
                text = "All",
                style = if (typeFilter == null) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                onClick = { onTypeFilter(null) },
                heightDp = 32
            )
            LauncherPluginType.entries.forEach { t ->
                ClientButton(
                    text = t.name,
                    style = if (typeFilter == t) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                    onClick = { onTypeFilter(t) },
                    heightDp = 32
                )
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(vertical = CornSpacing.xs)
        ) {
            itemsIndexed(filtered, key = { _, item -> item.manifest.id }) { index, item ->
                val isInstalled = item.manifest.id in installedIds
                val isFirst = index == 0
                val isLast = index == filtered.lastIndex
                if (isFirst) {
                    HorizontalDivider(thickness = CornTokens.BorderWidth, color = MaterialTheme.colorScheme.outline)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = CornSpacing.md, vertical = CornSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(CornSpacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CornSpacing.md)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(CornRadii.badge))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)
                            ) {
                                Text(
                                    item.manifest.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Text(
                                    "v${item.manifest.version}",
                                    style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Text(
                                "${item.manifest.type.name} · ${item.sizeLabel}",
                                style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                                color = CornTokens.NeutralDarkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ClientButton(
                            text = if (isInstalled) "Reinstall" else "Install",
                            icon = Icons.Rounded.Download,
                            style = if (isInstalled) ClientButtonStyle.SECONDARY else ClientButtonStyle.PRIMARY,
                            onClick = { onInstall(item) },
                            heightDp = 32
                        )
                    }
                    Text(
                        item.manifest.description,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Permissions: ${item.manifest.permissions.joinToString { it.name.replace('_', ' ') }.ifBlank { "none" }}",
                        fontSize = 12.sp,
                        color = CornTokens.NeutralDarkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                HorizontalDivider(
                    thickness = CornTokens.BorderWidth,
                    color = if (isLast) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
                )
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
    var primaryHex by remember { mutableStateOf(colorToHexRgb(CornTokens.Amber)) }
    var secondaryHex by remember { mutableStateOf(colorToHexRgb(CornTokens.NeutralDarkSecondary)) }
    var bgHex by remember { mutableStateOf(colorToHexRgb(CornTokens.NeutralDarkBg)) }
    var surfaceHex by remember { mutableStateOf(colorToHexRgb(CornTokens.NeutralDarkSurface)) }
    var radius by remember { mutableStateOf(10f) }
    var isDark by remember { mutableStateOf(true) }

    val presets = remember {
        listOf(
            Triple("Corn Amber", colorToHexRgb(CornTokens.Amber), colorToHexRgb(CornTokens.NeutralDarkSecondary)),
            Triple("Neutral Slate", colorToHexRgb(CornTokens.NeutralDarkSecondary), colorToHexRgb(CornTokens.NeutralDarkMuted)),
            Triple("Crimson", colorToHexRgb(CornTokens.StatusError), colorToHexRgb(CornTokens.NeutralDarkSecondary)),
            Triple("Sage", colorToHexRgb(CornTokens.StatusSuccess), colorToHexRgb(CornTokens.NeutralDarkSecondary)),
            Triple("Ochre", colorToHexRgb(CornTokens.StatusWarning), colorToHexRgb(CornTokens.NeutralDarkSecondary))
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(CornSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CornSpacing.md)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornRadii.container))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.container))
                    .padding(CornSpacing.md),
                verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Text("Custom Theme Builder", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Theme Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(CornRadii.control),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    presets.forEach { (label, p, s) ->
                        ClientButton(
                            text = label,
                            style = if (primaryHex.equals(p, true)) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                            onClick = { primaryHex = p; secondaryHex = s },
                            heightDp = 32
                        )
                    }
                }
                var activeColorSlot by remember { mutableStateOf(0) }
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    listOf("Primary" to primaryHex, "Accent" to secondaryHex, "Background" to bgHex, "Surface" to surfaceHex).forEachIndexed { idx, (label, _) ->
                        ClientButton(
                            text = label,
                            style = if (activeColorSlot == idx) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                            onClick = { activeColorSlot = idx },
                            heightDp = 32
                        )
                    }
                }
                when (activeColorSlot) {
                    0 -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Primary Color", primaryHex, { primaryHex = it })
                    1 -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Accent Color", secondaryHex, { secondaryHex = it })
                    2 -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Background Color", bgHex, { bgHex = it })
                    else -> com.bedrockcraft.launcher.ui.components.VisualColorPicker("Surface Color", surfaceHex, { surfaceHex = it })
                }
                Text(
                    "Corner Radius: ${radius.toInt()} dp",
                    style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(value = radius, onValueChange = { radius = it }, valueRange = 4f..24f)
                Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Dark Mode Palette", fontSize = 14.sp)
                    Switch(checked = isDark, onCheckedChange = { isDark = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    ClientButton(
                        text = "Reset Default",
                        style = ClientButtonStyle.SECONDARY,
                        onClick = { onApply(null) },
                        modifier = Modifier.weight(1f),
                        heightDp = 36
                    )
                    ClientButton(
                        text = "Save & Apply",
                        style = ClientButtonStyle.PRIMARY,
                        onClick = {
                            val theme = CustomThemeTokens(
                                id = "user_${UUID.randomUUID().toString().take(8)}",
                                name = name.trim().ifBlank { "Custom Theme" },
                                primaryHex = primaryHex,
                                secondaryHex = secondaryHex,
                                bgHex = bgHex,
                                surfaceHex = surfaceHex,
                                surfaceHighHex = colorToHexRgb(if (isDark) CornTokens.NeutralDarkSurfaceHigh else CornTokens.NeutralLightSurfaceHigh),
                                textHex = colorToHexRgb(if (isDark) CornTokens.NeutralDarkText else CornTokens.NeutralLightText),
                                mutedTextHex = colorToHexRgb(if (isDark) CornTokens.NeutralDarkSecondary else CornTokens.NeutralLightMuted),
                                outlineHex = colorToHexRgb(if (isDark) CornTokens.NeutralDarkOutline else CornTokens.NeutralLightOutline),
                                cornerRadiusDp = radius.toInt(),
                                isDark = isDark
                            )
                            onSave(theme)
                        },
                        modifier = Modifier.weight(1.3f),
                        heightDp = 36
                    )
                }
            }
        }

        if (customThemes.isNotEmpty()) {
            item {
                Text(
                    "Saved Themes",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            itemsIndexed(customThemes, key = { _, theme -> theme.id }) { index, theme ->
                val isActive = activeThemeId == theme.id
                if (index == 0) {
                    HorizontalDivider(thickness = CornTokens.BorderWidth, color = MaterialTheme.colorScheme.outline)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = CornSpacing.md, vertical = CornSpacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                        Text(theme.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                            Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(CornRadii.badge)).background(com.bedrockcraft.launcher.ui.components.hexToColorSafe(theme.primaryHex)))
                            Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(CornRadii.badge)).background(com.bedrockcraft.launcher.ui.components.hexToColorSafe(theme.secondaryHex)))
                            Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(CornRadii.badge)).background(com.bedrockcraft.launcher.ui.components.hexToColorSafe(theme.bgHex)))
                            Text(
                                "${theme.cornerRadiusDp}dp",
                                style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { onExportJson(theme) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Export JSON", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDelete(theme.id) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = CornTokens.StatusError, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(CornSpacing.xs))
                    ClientButton(
                        text = if (isActive) "Active" else "Apply",
                        style = if (isActive) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                        onClick = { onApply(theme.id) },
                        heightDp = 32
                    )
                }
                HorizontalDivider(
                    thickness = CornTokens.BorderWidth,
                    color = if (index == customThemes.lastIndex) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
                )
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
          "iconHex": "${colorToHexRgb(CornTokens.Amber)}",
          "extraWidgets": [
            {
              "id": "w_corn_forge",
              "title": "Forge & Аддоны",
              "body": "Open Bedrock add-ons catalog.",
              "accentHex": "${colorToHexRgb(CornTokens.Amber)}",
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
        contentPadding = PaddingValues(CornSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CornSpacing.md)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornRadii.container))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.container))
                    .padding(CornSpacing.md),
                verticalArrangement = Arrangement.spacedBy(CornSpacing.xs)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Text(
                        "Plugin SDK · API v$SUPPORTED_PLUGIN_API_VERSION",
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
                    )
                }
                Text("Format: .cornplug (declarative JSON, zero arbitrary DEX/native code).", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Sample file: samples/corn_demo.cornplug", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Types: UI, THEME, MENU, UTILITY, INTEGRATION, WIDGET", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Local imports start disabled until permissions are granted.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornRadii.container))
                    .background(MaterialTheme.colorScheme.background)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(CornRadii.container))
                    .padding(CornSpacing.md),
                verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Sample .cornplug", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    ClientButton(
                        text = "Copy",
                        icon = Icons.Rounded.ContentCopy,
                        style = ClientButtonStyle.SECONDARY,
                        onClick = { onCopySample(sampleJson) },
                        heightDp = 32
                    )
                }
                Text(
                    sampleJson,
                    style = TextStyle(fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
    var accentHex by remember { mutableStateOf(colorToHexRgb(CornTokens.Amber)) }
    var includeTheme by remember { mutableStateOf(false) }
    var themeName by remember { mutableStateOf("My Corn Theme") }
    var bgHex by remember { mutableStateOf(colorToHexRgb(CornTokens.NeutralDarkBg)) }
    var surfaceHex by remember { mutableStateOf(colorToHexRgb(CornTokens.NeutralDarkSurface)) }
    var widgetTitle by remember { mutableStateOf("") }
    var widgetBody by remember { mutableStateOf("") }
    var widgetRoute by remember { mutableStateOf("forge") }
    var actionResetCps by remember { mutableStateOf(false) }
    var actionTimer by remember { mutableStateOf(false) }
    var actionToggleHud by remember { mutableStateOf(false) }
    var actionOpenPerf by remember { mutableStateOf(false) }
    var actionOpenAppearance by remember { mutableStateOf(false) }

    val buildManifest: () -> com.bedrockcraft.launcher.core.model.PluginManifest = {
        val perms = mutableListOf<PluginPermission>()
        if (bannerText.isNotBlank() || widgetTitle.isNotBlank()) perms.add(PluginPermission.HOME_WIDGET)
        if (actionResetCps || actionTimer || actionToggleHud || actionOpenPerf || actionOpenAppearance) perms.add(PluginPermission.QUICK_MENU)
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
            if (actionToggleHud) add(com.bedrockcraft.launcher.core.model.PluginMenuActionSpec("qa_hud", "Toggle HUD", "toggle_hud"))
            if (actionOpenPerf) add(com.bedrockcraft.launcher.core.model.PluginMenuActionSpec("qa_perf", "Performance", "open_performance"))
            if (actionOpenAppearance) add(com.bedrockcraft.launcher.core.model.PluginMenuActionSpec("qa_app", "Appearance", "open_appearance"))
        }
        val theme = if (includeTheme) CustomThemeTokens(
            id = id.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "custom_corn_theme" },
            name = themeName.trim().ifBlank { "Custom Corn Theme" },
            primaryHex = accentHex,
            secondaryHex = colorToHexRgb(CornTokens.NeutralDarkSecondary),
            bgHex = bgHex,
            surfaceHex = surfaceHex,
            surfaceHighHex = surfaceHex,
            textHex = colorToHexRgb(CornTokens.NeutralDarkText),
            mutedTextHex = colorToHexRgb(CornTokens.NeutralDarkSecondary),
            outlineHex = colorToHexRgb(CornTokens.NeutralDarkOutline),
            cornerRadiusDp = 8,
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
        actionResetCps, actionTimer, actionToggleHud, actionOpenPerf, actionOpenAppearance
    ) {
        com.bedrockcraft.launcher.core.common.PluginStore.validateManifest(buildManifest())
    }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            vm.exportCornPluginToUri(buildManifest(), uri)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(CornSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornRadii.container))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.container))
                    .padding(CornSpacing.md),
                verticalArrangement = Arrangement.spacedBy(CornSpacing.sm)
            ) {
                Text("Конструктор .cornplug", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Название") },
                    singleLine = true,
                    shape = RoundedCornerShape(CornRadii.control),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm)) {
                    OutlinedTextField(
                        value = id,
                        onValueChange = { id = it.take(64) },
                        label = { Text("ID (a-z0-9._-)") },
                        singleLine = true,
                        shape = RoundedCornerShape(CornRadii.control),
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = version,
                        onValueChange = { version = it.take(16) },
                        label = { Text("Версия") },
                        singleLine = true,
                        shape = RoundedCornerShape(CornRadii.control),
                        modifier = Modifier.weight(0.6f)
                    )
                }
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it.take(48) },
                    label = { Text("Автор") },
                    singleLine = true,
                    shape = RoundedCornerShape(CornRadii.control),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(240) },
                    label = { Text("Описание") },
                    maxLines = 2,
                    shape = RoundedCornerShape(CornRadii.control),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                    LauncherPluginType.entries.forEach { t ->
                        ClientButton(
                            text = t.name,
                            style = if (pluginType == t) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                            onClick = { pluginType = t },
                            heightDp = 32
                        )
                    }
                }

                com.bedrockcraft.launcher.ui.components.VisualColorPicker("Цвет акцента / иконки", accentHex, { accentHex = it })

                OutlinedTextField(
                    value = bannerText,
                    onValueChange = { bannerText = it.take(96) },
                    label = { Text("Баннер на главной (необязательно)") },
                    singleLine = true,
                    shape = RoundedCornerShape(CornRadii.control),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Включить тему плагина", fontSize = 14.sp)
                    Switch(checked = includeTheme, onCheckedChange = { includeTheme = it })
                }
                if (includeTheme) {
                    OutlinedTextField(
                        value = themeName,
                        onValueChange = { themeName = it.take(40) },
                        label = { Text("Название темы") },
                        singleLine = true,
                        shape = RoundedCornerShape(CornRadii.control),
                        modifier = Modifier.fillMaxWidth()
                    )
                    com.bedrockcraft.launcher.ui.components.VisualColorPicker("Фон темы", bgHex, { bgHex = it })
                    com.bedrockcraft.launcher.ui.components.VisualColorPicker("Поверхность темы", surfaceHex, { surfaceHex = it })
                }

                OutlinedTextField(
                    value = widgetTitle,
                    onValueChange = { widgetTitle = it.take(48) },
                    label = { Text("Виджет: заголовок (необязательно)") },
                    singleLine = true,
                    shape = RoundedCornerShape(CornRadii.control),
                    modifier = Modifier.fillMaxWidth()
                )
                if (widgetTitle.isNotBlank()) {
                    OutlinedTextField(
                        value = widgetBody,
                        onValueChange = { widgetBody = it.take(140) },
                        label = { Text("Виджет: описание") },
                        singleLine = true,
                        shape = RoundedCornerShape(CornRadii.control),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                        listOf("forge", "versions", "addons", "performance", "appearance", "hud_editor", "virtual_keys", "worlds", "servers", "diagnostics", "settings").forEach { r ->
                            ClientButton(
                                text = r,
                                style = if (widgetRoute == r) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                onClick = { widgetRoute = r },
                                heightDp = 32
                            )
                        }
                    }
                }

                Text("Быстрые действия меню", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(CornSpacing.xs)) {
                    ClientButton(
                        text = "Reset CPS",
                        style = if (actionResetCps) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                        onClick = { actionResetCps = !actionResetCps },
                        heightDp = 32
                    )
                    ClientButton(
                        text = "Timer",
                        style = if (actionTimer) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                        onClick = { actionTimer = !actionTimer },
                        heightDp = 32
                    )
                    ClientButton(
                        text = "Toggle HUD",
                        style = if (actionToggleHud) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                        onClick = { actionToggleHud = !actionToggleHud },
                        heightDp = 32
                    )
                    ClientButton(
                        text = "Performance",
                        style = if (actionOpenPerf) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                        onClick = { actionOpenPerf = !actionOpenPerf },
                        heightDp = 32
                    )
                    ClientButton(
                        text = "Appearance",
                        style = if (actionOpenAppearance) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                        onClick = { actionOpenAppearance = !actionOpenAppearance },
                        heightDp = 32
                    )
                }

                Text(
                    text = if (currentValidation.isSuccess) "Валидация пройдена (API v$SUPPORTED_PLUGIN_API_VERSION)"
                    else "Ошибка: ${currentValidation.exceptionOrNull()?.message}",
                    style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                    color = if (currentValidation.isSuccess) CornTokens.StatusSuccess else CornTokens.StatusError
                )

                Row(horizontalArrangement = Arrangement.spacedBy(CornSpacing.sm), modifier = Modifier.fillMaxWidth()) {
                    ClientButton(
                        text = "Собрать и установить",
                        style = ClientButtonStyle.PRIMARY,
                        enabled = currentValidation.isSuccess,
                        onClick = {
                            vm.buildAndInstallCornPlugin(buildManifest(), enableNow = true)
                            onInstalled()
                        },
                        modifier = Modifier.weight(1f),
                        heightDp = 36
                    )
                    ClientButton(
                        text = "Экспорт .cornplug",
                        style = ClientButtonStyle.SECONDARY,
                        enabled = currentValidation.isSuccess,
                        onClick = {
                            val fileId = id.trim().ifBlank { "custom_plugin" }.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            exportPicker.launch("$fileId.cornplug")
                        },
                        heightDp = 36
                    )
                }
            }
        }
    }
}
