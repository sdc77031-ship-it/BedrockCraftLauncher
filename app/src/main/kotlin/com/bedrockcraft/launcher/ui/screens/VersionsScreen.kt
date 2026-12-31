package com.bedrockcraft.launcher.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import com.bedrockcraft.launcher.core.model.GameInstance
import com.bedrockcraft.launcher.core.model.InstanceOptions
import com.bedrockcraft.launcher.core.model.InstanceSource
import com.bedrockcraft.launcher.core.model.LibraryLoaderMode
import com.bedrockcraft.launcher.core.model.NativeLibraryEntry
import com.bedrockcraft.launcher.core.model.RendererMode
import com.bedrockcraft.launcher.core.model.WorldBackupEntry
import com.bedrockcraft.launcher.core.model.WorldEntry
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import com.bedrockcraft.launcher.ui.theme.CornRadii
import com.bedrockcraft.launcher.ui.theme.CornTokens
import java.io.File

@Composable
fun VersionsScreen(
    vm: MainViewModel,
    onNavigateSettings: () -> Unit,
    onNavigateWorlds: () -> Unit = {},
    onNavigateHistory: () -> Unit = {}
) {
    val instances by vm.instances.collectAsStateWithLifecycle()
    val license by vm.licenseStatus.collectAsStateWithLifecycle()
    val importProgress by vm.importProgress.collectAsStateWithLifecycle()

    var pendingBackupInstance by remember { mutableStateOf<GameInstance?>(null) }
    var pendingConfigInstance by remember { mutableStateOf<GameInstance?>(null) }
    var pendingRenameInstance by remember { mutableStateOf<GameInstance?>(null) }
    var pendingDeleteInstance by remember { mutableStateOf<GameInstance?>(null) }
    var pendingExportModpackInstance by remember { mutableStateOf<GameInstance?>(null) }
    var pendingImportModpackUri by remember { mutableStateOf<Uri?>(null) }
    var pendingImportModpackManifest by remember { mutableStateOf<com.bedrockcraft.launcher.core.model.McModpackManifest?>(null) }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.importApkInstance(uri)
    }

    val modpackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            vm.inspectMcModpack(uri) { manifest ->
                pendingImportModpackUri = uri
                pendingImportModpackManifest = manifest
            }
        }
    }

    LaunchedEffect(Unit) { vm.reloadInstances() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        // Slim instance manager toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ClientButton(
                text = stringResource(R.string.import_apk),
                icon = Icons.Rounded.FileUpload,
                style = ClientButtonStyle.PRIMARY,
                enabled = importProgress == null,
                onClick = { apkPicker.launch(arrayOf("*/*")) },
                heightDp = 30
            )
            ClientButton(
                text = stringResource(R.string.install_from_system),
                icon = Icons.Rounded.Download,
                style = ClientButtonStyle.SECONDARY,
                enabled = license.isInstalled && importProgress == null,
                onClick = { vm.importInstalledAsInstance() },
                heightDp = 30
            )
            ClientButton(
                text = ".mcmodpack",
                icon = Icons.Rounded.FileDownload,
                style = ClientButtonStyle.SECONDARY,
                enabled = instances.isNotEmpty(),
                onClick = { modpackPicker.launch(arrayOf("*/*")) },
                heightDp = 30
            )
            Spacer(Modifier.weight(1f))
            com.bedrockcraft.launcher.ui.components.ClientIconButton(
                icon = Icons.Rounded.Public,
                contentDescription = stringResource(R.string.worlds_title),
                onClick = onNavigateWorlds,
                sizeDp = 28
            )
            com.bedrockcraft.launcher.ui.components.ClientIconButton(
                icon = Icons.Rounded.History,
                contentDescription = stringResource(R.string.history_title),
                onClick = onNavigateHistory,
                sizeDp = 28
            )
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        importProgress?.let { prog ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("${prog.status} (${prog.percent}%)", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                LinearProgressIndicator(progress = { prog.percent / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp))
            }
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
        }

        // Table header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Instance", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("Actions", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (instances.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.empty_instances_title), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(stringResource(R.string.empty_instances_desc), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(instances, key = { it.id }) { inst ->
                    InstanceRow(
                        instance = inst,
                        onPlay = { vm.launchInstance(inst) },
                        onSetPrimary = { vm.setPrimaryInstance(inst.id) },
                        onRename = { pendingRenameInstance = inst },
                        onBackups = { pendingBackupInstance = inst },
                        onConfigure = { pendingConfigInstance = inst },
                        onExportModpack = { pendingExportModpackInstance = inst },
                        onDelete = { pendingDeleteInstance = inst }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            // Compact inline status note at bottom
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (license.isInstalled) "Direct APK import active · System MC ${license.installedVersion ?: ""} detected"
                        else "Direct APK import active · Isolated :minecraft storage",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(stringResource(R.string.compat_matrix_body), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f))
                }
            }
        }
    }

    pendingBackupInstance?.let { inst ->
        WorldBackupsDialog(vm = vm, instance = inst, onDismiss = { pendingBackupInstance = null })
    }

    pendingConfigInstance?.let { inst ->
        InstanceSettingsDialog(vm = vm, instance = inst, onDismiss = { pendingConfigInstance = null })
    }

    pendingRenameInstance?.let { inst ->
        var name by remember(inst.id) { mutableStateOf(inst.displayName) }
        var profile by remember(inst.id) { mutableStateOf(inst.profileName) }
        AlertDialog(
            onDismissRequest = { pendingRenameInstance = null },
            title = { Text(stringResource(R.string.rename_profile), style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.display_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = profile, onValueChange = { profile = it }, label = { Text(stringResource(R.string.profile_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { vm.renameInstanceProfile(inst, name, profile); pendingRenameInstance = null }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { pendingRenameInstance = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    pendingDeleteInstance?.let { inst ->
        AlertDialog(
            onDismissRequest = { pendingDeleteInstance = null },
            title = { Text(stringResource(R.string.delete_instance_title), style = MaterialTheme.typography.titleMedium) },
            text = { Text("Delete '${inst.displayName}' (v${inst.versionName}), isolated worlds, backups, and ${FormatUtils.formatBytes(inst.totalSizeBytes)}?", fontSize = 12.sp) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = BedrockColors.Danger),
                    onClick = { vm.deleteInstance(inst.id); pendingDeleteInstance = null }
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteInstance = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    // Export .mcmodpack Dialog
    pendingExportModpackInstance?.let { inst ->
        var packName by remember(inst.id) { mutableStateOf(inst.displayName) }
        var author by remember(inst.id) { mutableStateOf("") }
        var desc by remember(inst.id) { mutableStateOf("") }
        var incWorlds by remember { mutableStateOf(true) }
        var incPacks by remember { mutableStateOf(true) }
        var incOptions by remember { mutableStateOf(true) }

        val exportLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { uri: Uri? ->
            if (uri != null) {
                vm.exportMcModpack(inst, packName, author, desc, incWorlds, incPacks, incOptions, uri)
            }
            pendingExportModpackInstance = null
        }

        AlertDialog(
            onDismissRequest = { pendingExportModpackInstance = null },
            title = { Text("Export .mcmodpack", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Packages isolated data for ${inst.displayName} (v${inst.versionName}). Never includes APK binaries or auth tokens.", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(value = packName, onValueChange = { packName = it }, label = { Text("Modpack name", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Author (optional)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description", fontSize = 11.sp) }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Include worlds", fontSize = 11.5.sp); Switch(checked = incWorlds, onCheckedChange = { incWorlds = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Include resource & behavior packs", fontSize = 11.5.sp); Switch(checked = incPacks, onCheckedChange = { incPacks = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Include options.txt", fontSize = 11.5.sp); Switch(checked = incOptions, onCheckedChange = { incOptions = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val safe = packName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "modpack" }
                    exportLauncher.launch("$safe.mcmodpack")
                }) { Text("Choose file") }
            },
            dismissButton = { TextButton(onClick = { pendingExportModpackInstance = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    // Import .mcmodpack Dialog
    val impUri = pendingImportModpackUri
    val impManifest = pendingImportModpackManifest
    if (impUri != null && impManifest != null && instances.isNotEmpty()) {
        val defaultTarget = instances.firstOrNull { it.isPrimary } ?: instances.first()
        var targetId by remember(impUri) {
            mutableStateOf(
                instances.firstOrNull { it.versionName == impManifest.targetMinecraftVersion }?.id ?: defaultTarget.id
            )
        }
        var overwriteOpts by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { pendingImportModpackUri = null; pendingImportModpackManifest = null },
            title = { Text("Import .mcmodpack", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${impManifest.packName} (${impManifest.targetMinecraftVersion.ifBlank { "any MC" }})", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("${impManifest.worldCount} worlds • ${impManifest.resourcePackCount} RP • ${impManifest.behaviorPackCount} BP • options.txt: ${if (impManifest.includesOptions) "yes" else "no"}", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Target instance:", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    instances.forEach { inst ->
                        val active = targetId == inst.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                .clickable { targetId = inst.id }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${inst.displayName} (v${inst.versionName})", fontSize = 11.5.sp)
                            if (active) Text("SELECTED", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Overwrite options.txt", fontSize = 11.5.sp); Switch(checked = overwriteOpts, onCheckedChange = { overwriteOpts = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.importMcModpack(targetId, impUri, overwriteOpts)
                    pendingImportModpackUri = null
                    pendingImportModpackManifest = null
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportModpackUri = null; pendingImportModpackManifest = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun InstanceRow(
    instance: GameInstance,
    onPlay: () -> Unit,
    onSetPrimary: () -> Unit,
    onRename: () -> Unit,
    onBackups: () -> Unit,
    onConfigure: () -> Unit,
    onExportModpack: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val compatColor = when (instance.compatibility.level) {
        CompatibilityLevel.SUPPORTED -> BedrockColors.Emerald
        CompatibilityLevel.WARNING -> BedrockColors.Warning
        CompatibilityLevel.UNSUPPORTED -> BedrockColors.Danger
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (instance.isPrimary) MaterialTheme.colorScheme.surfaceVariant
                else Color.Transparent
            )
            .clickable { menuOpen = true }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Crisp 32dp square icon
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!instance.iconPath.isNullOrBlank() && File(instance.iconPath!!).exists()) {
                AsyncImage(model = File(instance.iconPath!!), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }

        // Dense info block (name + status dot + version/size/loader)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = instance.displayName,
                    fontSize = 12.5.sp,
                    fontWeight = if (instance.isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (instance.isPrimary) {
                    com.bedrockcraft.launcher.ui.components.ClientTag("ACTIVE", BedrockColors.Emerald)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(compatColor))
                Text(
                    text = "v${instance.versionName} · ${FormatUtils.formatBytes(instance.apkSizeBytes + instance.dataSizeBytes)} · ${loaderModeLabel(instance.effectiveLoaderMode)} · ${rendererModeLabel(instance.effectiveRendererMode)}",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Compact Play button + context menu
        ClientButton(
            text = stringResource(R.string.play_short),
            icon = Icons.Rounded.PlayArrow,
            style = ClientButtonStyle.PRIMARY,
            enabled = instance.compatibility.level != CompatibilityLevel.UNSUPPORTED,
            onClick = onPlay,
            heightDp = 28
        )
        Box {
            com.bedrockcraft.launcher.ui.components.ClientIconButton(
                icon = Icons.Rounded.Tune,
                contentDescription = "Manage",
                onClick = { menuOpen = true },
                sizeDp = 28
            )
            androidx.compose.material3.DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(if (instance.isPrimary) "Primary instance" else "Set as Primary", fontSize = 12.sp) },
                    onClick = { menuOpen = false; onSetPrimary() }
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Configure (Loader / Renderer / options.txt)", fontSize = 12.sp) },
                    onClick = { menuOpen = false; onConfigure() }
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Rename profile", fontSize = 12.sp) },
                    onClick = { menuOpen = false; onRename() }
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("World backups", fontSize = 12.sp) },
                    onClick = { menuOpen = false; onBackups() }
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Export .mcmodpack", fontSize = 12.sp) },
                    onClick = { menuOpen = false; onExportModpack() }
                )
                HorizontalDivider()
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete), fontSize = 12.sp, color = BedrockColors.Danger) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun WorldBackupsDialog(
    vm: MainViewModel,
    instance: GameInstance,
    onDismiss: () -> Unit
) {
    var worlds by remember { mutableStateOf<List<WorldEntry>>(emptyList()) }
    var backups by remember { mutableStateOf<List<WorldBackupEntry>>(emptyList()) }
    var reloadTick by remember { mutableStateOf(0) }
    var pendingExport by remember { mutableStateOf<WorldBackupEntry?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val b = pendingExport
        pendingExport = null
        if (uri != null && b != null) vm.exportWorldBackup(b, uri)
    }

    LaunchedEffect(instance.id, reloadTick) {
        worlds = vm.loadInstanceWorlds(instance.id)
        backups = vm.loadInstanceBackups(instance.id)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Worlds & Backups — ${instance.versionName}") },
        text = {
            LazyColumn(modifier = Modifier.height(300.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("Isolated Worlds (${worlds.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge) }
                if (worlds.isEmpty()) {
                    item { Text("No worlds saved in this instance yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                items(worlds, key = { it.folderPath }) { w ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(CornRadii.control))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.control))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(w.worldName, fontWeight = FontWeight.SemiBold)
                            Text(FormatUtils.formatBytes(w.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            vm.backupWorld(instance.id, w) { reloadTick++ }
                        }) { Text(stringResource(R.string.backup_action)) }
                    }
                }
                item {
                    Spacer(Modifier.height(8.dp))
                    Text("Backups (${backups.size})", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                }
                items(backups, key = { it.filePath }) { b ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(CornRadii.control))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.control))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(b.worldName, fontWeight = FontWeight.SemiBold)
                            Text("${FormatUtils.formatBytes(b.sizeBytes)} • ${FormatUtils.formatDateTime(b.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {
                            pendingExport = b
                            exportLauncher.launch(b.fileName)
                        }) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = stringResource(R.string.export_action))
                        }
                        IconButton(onClick = { vm.restoreWorldBackup(instance.id, b) { reloadTick++ } }) {
                            Icon(Icons.Rounded.Restore, contentDescription = stringResource(R.string.restore_action))
                        }
                        IconButton(onClick = { vm.deleteWorldBackup(b) { reloadTick++ } }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = CornTokens.StatusError)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
private fun loaderModeLabel(mode: LibraryLoaderMode): String = when (mode) {
    LibraryLoaderMode.AUTO -> stringResource(R.string.loader_auto)
    LibraryLoaderMode.ATOMIC_NAMESPACE -> stringResource(R.string.loader_atomic)
    LibraryLoaderMode.MALLOC_REDIRECT_FIRST -> stringResource(R.string.loader_malloc_first)
    LibraryLoaderMode.GLOBAL_DEPS -> stringResource(R.string.loader_global_deps)
    LibraryLoaderMode.MINECRAFT_ONLY -> stringResource(R.string.loader_mc_only)
    LibraryLoaderMode.LEGACY_SYSTEM_LOAD -> stringResource(R.string.loader_legacy)
}

@Composable
private fun loaderModeDesc(mode: LibraryLoaderMode): String = when (mode) {
    LibraryLoaderMode.AUTO -> stringResource(R.string.loader_desc_auto)
    LibraryLoaderMode.ATOMIC_NAMESPACE -> stringResource(R.string.loader_desc_atomic)
    LibraryLoaderMode.MALLOC_REDIRECT_FIRST -> stringResource(R.string.loader_desc_malloc_first)
    LibraryLoaderMode.GLOBAL_DEPS -> stringResource(R.string.loader_desc_global_deps)
    LibraryLoaderMode.MINECRAFT_ONLY -> stringResource(R.string.loader_desc_mc_only)
    LibraryLoaderMode.LEGACY_SYSTEM_LOAD -> stringResource(R.string.loader_desc_legacy)
}

@Composable
private fun rendererModeLabel(mode: RendererMode): String = when (mode) {
    RendererMode.AUTO -> stringResource(R.string.renderer_auto)
    RendererMode.OPENGL_ES_POTATO -> stringResource(R.string.renderer_opengl_potato)
    RendererMode.OPENGL_ES_SIMPLE -> stringResource(R.string.renderer_opengl_simple)
    RendererMode.OPENGL_ES -> stringResource(R.string.renderer_opengl)
    RendererMode.VULKAN_SIMPLE -> stringResource(R.string.renderer_vulkan_simple)
    RendererMode.VULKAN -> stringResource(R.string.renderer_vulkan)
    RendererMode.VIBRANT_VISUALS -> stringResource(R.string.renderer_vibrant)
    RendererMode.RAY_TRACED -> stringResource(R.string.renderer_ray_traced)
}

@Composable
private fun rendererModeDesc(mode: RendererMode): String = when (mode) {
    RendererMode.AUTO -> stringResource(R.string.renderer_desc_auto)
    RendererMode.OPENGL_ES_POTATO -> stringResource(R.string.renderer_desc_opengl_potato)
    RendererMode.OPENGL_ES_SIMPLE -> stringResource(R.string.renderer_desc_opengl_simple)
    RendererMode.OPENGL_ES -> stringResource(R.string.renderer_desc_opengl)
    RendererMode.VULKAN_SIMPLE -> stringResource(R.string.renderer_desc_vulkan_simple)
    RendererMode.VULKAN -> stringResource(R.string.renderer_desc_vulkan)
    RendererMode.VIBRANT_VISUALS -> stringResource(R.string.renderer_desc_vibrant)
    RendererMode.RAY_TRACED -> stringResource(R.string.renderer_desc_ray_traced)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstanceSettingsDialog(
    vm: MainViewModel,
    instance: GameInstance,
    onDismiss: () -> Unit
) {
    var displayName by remember { mutableStateOf(instance.displayName) }
    var profileName by remember { mutableStateOf(instance.profileName) }
    var vertical by remember { mutableStateOf(instance.launchVertically) }
    var loaderMode by remember { mutableStateOf(instance.effectiveLoaderMode) }
    var rendererMode by remember { mutableStateOf(instance.effectiveRendererMode) }
    var preferredAbi by remember { mutableStateOf(instance.preferredAbi ?: "auto") }
    var excludedLibs by remember { mutableStateOf(instance.effectiveExcludedLibraries) }
    var availableLibs by remember { mutableStateOf<List<NativeLibraryEntry>>(emptyList()) }
    var options by remember { mutableStateOf(InstanceOptions()) }
    val vulkanSupported = remember { vm.isVulkanSupported() }

    LaunchedEffect(instance.id) {
        options = vm.loadInstanceOptionsAsync(instance.id)
        availableLibs = vm.loadInstanceLibraries(instance)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Instance Profile — v${instance.versionName}") },
        text = {
            LazyColumn(modifier = Modifier.height(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Instance Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = profileName, onValueChange = { profileName = it }, label = { Text("Profile Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }

                // Renderer / Graphics API selector
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        stringResource(R.string.section_renderer),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        stringResource(if (vulkanSupported) R.string.vulkan_device_ok else R.string.vulkan_device_no),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (vulkanSupported) BedrockColors.EmeraldBright else BedrockColors.Warning
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RendererMode.entries.forEach { mode ->
                            ClientButton(
                                text = rendererModeLabel(mode),
                                style = if (rendererMode == mode) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                onClick = { rendererMode = mode },
                                heightDp = 28
                            )
                        }
                    }
                    Text(
                        rendererModeDesc(rendererMode),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Native Library Loader selector
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        stringResource(R.string.section_loader),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LibraryLoaderMode.entries.forEach { mode ->
                            ClientButton(
                                text = loaderModeLabel(mode),
                                style = if (loaderMode == mode) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                onClick = { loaderMode = mode },
                                heightDp = 28
                            )
                        }
                    }
                    Text(
                        loaderModeDesc(loaderMode),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (instance.compatibility.requiresGxCoreClosedRuntime) {
                        Text(
                            stringResource(R.string.malloc_warn_12670),
                            style = MaterialTheme.typography.labelSmall,
                            color = CornTokens.StatusWarning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .clip(RoundedCornerShape(CornRadii.control))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(CornTokens.BorderWidth, CornTokens.StatusWarning, RoundedCornerShape(CornRadii.control))
                                .padding(8.dp)
                        )
                    }
                }

                // Target ABI selector
                item {
                    Text(
                        stringResource(R.string.section_abi),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val abiChoices = remember(instance.abiList) {
                        (listOf("auto") + instance.abiList).distinct()
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        abiChoices.forEach { abi ->
                            ClientButton(
                                text = if (abi == "auto") stringResource(R.string.abi_auto) else abi,
                                style = if (preferredAbi == abi) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                onClick = { preferredAbi = abi },
                                heightDp = 28
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.abi_runtime_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Individual .so library checklist
                item {
                    Text(
                        "${stringResource(R.string.section_native_libs)} (${availableLibs.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (availableLibs.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.native_libs_empty),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(availableLibs, key = { it.fileName }) { lib ->
                        val enabled = lib.isCore || lib.fileName !in excludedLibs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !lib.isCore) {
                                    excludedLibs = if (enabled) excludedLibs + lib.fileName else excludedLibs - lib.fileName
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = enabled,
                                enabled = !lib.isCore,
                                onCheckedChange = { checked ->
                                    excludedLibs = if (checked) excludedLibs - lib.fileName else excludedLibs + lib.fileName
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    lib.fileName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (lib.isCore || lib.fileName == "libMallocRedirect.so") FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val tag = when {
                                    lib.isCore -> stringResource(R.string.native_libs_core)
                                    lib.isNeededByMinecraft -> "${stringResource(R.string.native_libs_needed)} • ${FormatUtils.formatBytes(lib.sizeBytes)}"
                                    else -> FormatUtils.formatBytes(lib.sizeBytes)
                                }
                                Text(
                                    tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (lib.isCore) BedrockColors.EmeraldBright else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Portrait Launch", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = vertical, onCheckedChange = { vertical = it })
                    }
                }
                item {
                    Text("Isolated options.txt", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                    Text("Render Distance: ${options.renderDistanceChunks} chunks", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.renderDistanceChunks.toFloat(), onValueChange = { options = options.copy(renderDistanceChunks = it.toInt()) }, valueRange = 4f..32f)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Unlimited FPS (0 = unlocked)", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = options.maxFramerate <= 0,
                            onCheckedChange = { unlocked -> options = options.copy(maxFramerate = if (unlocked) 0 else 120) }
                        )
                    }
                    if (options.maxFramerate > 0) {
                        Text("Max FPS: ${options.maxFramerate}", style = MaterialTheme.typography.labelSmall)
                        Slider(value = options.maxFramerate.toFloat(), onValueChange = { options = options.copy(maxFramerate = it.toInt()) }, valueRange = 30f..240f)
                    }

                    Text("Gamma / Brightness: ${"%.2f".format(options.gamma)}${if (options.gamma > 1.0f) " (Fullbright boost)" else ""}", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.gamma, onValueChange = { options = options.copy(gamma = it) }, valueRange = 0f..5f)

                    Text("FOV: ${options.fov.toInt()}", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.fov, onValueChange = { options = options.copy(fov = it) }, valueRange = 30f..110f)

                    Text("GUI Scale: ${if (options.guiScale == -1) "Auto" else options.guiScale.toString()}", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.guiScale.toFloat(), onValueChange = { options = options.copy(guiScale = it.toInt()) }, valueRange = -2f..2f, steps = 3)

                    Text("Sensitivity: ${(options.sensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.sensitivity, onValueChange = { options = options.copy(sensitivity = it) }, valueRange = 0.05f..1f)

                    Text("Main Audio: ${(options.mainVolume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.mainVolume, onValueChange = { options = options.copy(mainVolume = it) }, valueRange = 0f..1f)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("VSync", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.vsyncEnabled, onCheckedChange = { options = options.copy(vsyncEnabled = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Fancy Graphics", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.fancyGraphics, onCheckedChange = { options = options.copy(fancyGraphics = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Smooth Lighting", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.smoothLighting, onCheckedChange = { options = options.copy(smoothLighting = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("View Bobbing", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.viewBobbing, onCheckedChange = { options = options.copy(viewBobbing = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Multithreaded Rendering", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.multithreadedRendering, onCheckedChange = { options = options.copy(multithreadedRendering = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Clouds (gfx_toggleclouds)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.renderClouds, onCheckedChange = { options = options.copy(renderClouds = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Fancy Skies (gfx_fancyskies)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.fancySkies, onCheckedChange = { options = options.copy(fancySkies = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Bubble Particles", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.bubbleParticles, onCheckedChange = { options = options.copy(bubbleParticles = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Texel Anti-Aliasing", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.texelAa, onCheckedChange = { options = options.copy(texelAa = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Upscaling (gfx_upscaling)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.upscaling, onCheckedChange = { options = options.copy(upscaling = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Async Texture Loads", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.asyncTextureLoads, onCheckedChange = { options = options.copy(asyncTextureLoads = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Screen Animations", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.screenAnimations, onCheckedChange = { options = options.copy(screenAnimations = it) })
                    }
                    Text("MSAA: ${if (options.msaaSamples <= 1) "Off (1x)" else "${options.msaaSamples}x"}", style = MaterialTheme.typography.labelSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2, 4).forEach { s ->
                            ClientButton(
                                text = if (s == 1) "Off" else "${s}x",
                                style = if (options.msaaSamples == s) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                onClick = { options = options.copy(msaaSamples = s) },
                                heightDp = 28
                            )
                        }
                    }
                    Text("Textures Dequeued/Frame: ${options.maxDequeuedTexturesPerFrame}", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = options.maxDequeuedTexturesPerFrame.toFloat().coerceIn(2f, 32f),
                        onValueChange = { options = options.copy(maxDequeuedTexturesPerFrame = it.toInt().coerceIn(2, 32)) },
                        valueRange = 2f..32f
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show Coordinates", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.showCoordinates, onCheckedChange = { options = options.copy(showCoordinates = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Invert Look", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = options.invertMouse, onCheckedChange = { options = options.copy(invertMouse = it) })
                    }
                }
                item {
                    Text("Isolated Path:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text(instance.rootDirPath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                vm.updateInstanceProfile(
                    instance.copy(
                        displayName = displayName.trim().ifBlank { instance.displayName },
                        profileName = profileName.trim().ifBlank { instance.profileName },
                        launchVertically = vertical,
                        enableVoiceOverlay = instance.enableVoiceOverlay,
                        libraryLoaderMode = loaderMode,
                        rendererMode = rendererMode,
                        preferredAbi = preferredAbi.takeIf { it != "auto" },
                        excludedLibraries = (excludedLibs - "libminecraftpe.so").sorted()
                    ),
                    options
                )
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
