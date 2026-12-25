package com.bedrockcraft.launcher.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import com.bedrockcraft.launcher.ui.theme.BedrockColors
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

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.importApkInstance(uri)
    }

    LaunchedEffect(Unit) { vm.reloadInstances() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.versions_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        stringResource(R.string.versions_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNavigateWorlds) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.Public, contentDescription = stringResource(R.string.worlds_title))
                    }
                    IconButton(onClick = onNavigateHistory) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.History, contentDescription = stringResource(R.string.history_title))
                    }
                    IconButton(onClick = onNavigateSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.quick_settings))
                    }
                }
            }
        }

        // Direct Import Mode Status Card (no launcher-side Google Play requirement)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = BedrockColors.Emerald.copy(alpha = 0.12f)
                ),
                border = BorderStroke(1.dp, BedrockColors.Emerald)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = BedrockColors.EmeraldBright
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (license.isInstalled) {
                                "Direct APK Import • System MC ${license.installedVersion ?: ""} detected"
                            } else {
                                "Direct APK Import Enabled"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Any Minecraft Bedrock APK/bundle is accepted without a launcher-side Google Play check. Each instance runs in isolated :minecraft storage.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Import APK / Snapshot Installed Controls
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { apkPicker.launch(arrayOf("*/*")) },
                    enabled = importProgress == null,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BedrockColors.EmeraldBright,
                        contentColor = Color(0xFF062111)
                    )
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.import_apk), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { vm.importInstalledAsInstance() },
                    enabled = license.isInstalled && importProgress == null,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.install_from_system), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Active import progress bar
        importProgress?.let { prog ->
            item {
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${prog.status} (${prog.percent}%)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        LinearProgressIndicator(progress = { prog.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        // Empty state
        if (instances.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.tertiary)
                        Text(stringResource(R.string.empty_instances_title), fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.empty_instances_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(instances, key = { it.id }) { inst ->
                InstanceCard(
                    instance = inst,
                    onPlay = { vm.launchInstance(inst) },
                    onSetPrimary = { vm.setPrimaryInstance(inst.id) },
                    onRename = { pendingRenameInstance = inst },
                    onBackups = { pendingBackupInstance = inst },
                    onConfigure = { pendingConfigInstance = inst },
                    onDelete = { pendingDeleteInstance = inst }
                )
            }
        }

        // Honest launch matrix guide
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.compat_matrix_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.compat_matrix_body),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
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
            title = { Text(stringResource(R.string.rename_profile)) },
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
                        value = profile,
                        onValueChange = { profile = it },
                        label = { Text(stringResource(R.string.profile_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.renameInstanceProfile(inst, name, profile)
                    pendingRenameInstance = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRenameInstance = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    pendingDeleteInstance?.let { inst ->
        AlertDialog(
            onDismissRequest = { pendingDeleteInstance = null },
            title = { Text(stringResource(R.string.delete_instance_title)) },
            text = { Text("Delete '${inst.displayName}' (v${inst.versionName}), its isolated worlds, backups, and ${FormatUtils.formatBytes(inst.totalSizeBytes)} on disk?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = BedrockColors.Danger),
                    onClick = {
                        vm.deleteInstance(inst.id)
                        pendingDeleteInstance = null
                    }
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteInstance = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun InstanceCard(
    instance: GameInstance,
    onPlay: () -> Unit,
    onSetPrimary: () -> Unit,
    onRename: () -> Unit,
    onBackups: () -> Unit,
    onConfigure: () -> Unit,
    onDelete: () -> Unit
) {
    val compatColor = when (instance.compatibility.level) {
        CompatibilityLevel.SUPPORTED -> BedrockColors.EmeraldBright
        CompatibilityLevel.WARNING -> BedrockColors.Warning
        CompatibilityLevel.UNSUPPORTED -> BedrockColors.Danger
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            if (instance.isPrimary) 1.5.dp else 1.dp,
            if (instance.isPrimary) BedrockColors.EmeraldBright else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!instance.iconPath.isNullOrBlank() && File(instance.iconPath!!).exists()) {
                        AsyncImage(
                            model = File(instance.iconPath!!),
                            contentDescription = instance.displayName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            instance.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (instance.isPrimary) {
                            Surface(shape = RoundedCornerShape(6.dp), color = BedrockColors.Emerald.copy(alpha = 0.22f)) {
                                Text("PRIMARY", style = MaterialTheme.typography.labelSmall, color = BedrockColors.EmeraldBright, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                            }
                        }
                    }
                    Text(
                        "v${instance.versionName} (${instance.versionCode}) • ${if (instance.source == InstanceSource.SYSTEM_INSTALLED) "System Snapshot" else "Imported APK"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "${instance.packageName} • ABI: ${instance.abiList.ifEmpty { listOf("none") }.joinToString()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "APK ${FormatUtils.formatBytes(instance.apkSizeBytes)} • Data ${FormatUtils.formatBytes(instance.dataSizeBytes)} • Splits ${instance.splitCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onSetPrimary) {
                    Icon(
                        if (instance.isPrimary) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Set Primary",
                        tint = if (instance.isPrimary) BedrockColors.EmeraldBright else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Compatibility + ELF status pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = compatColor.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            if (instance.compatibility.level == CompatibilityLevel.SUPPORTED) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = compatColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(instance.compatibility.summary, style = MaterialTheme.typography.labelMedium, color = compatColor, fontWeight = FontWeight.Bold)
                    }
                    instance.elfInfo?.let { elf ->
                        Text(
                            "ELF: ${elf.abiName} • 64-bit=${elf.is64Bit} • Align=${elf.pageAlignmentBytes}B (${if (elf.is16KbAligned) "16KB OK" else "4KB"})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "Loader: ${loaderModeLabel(instance.effectiveLoaderMode)} • Render: ${rendererModeLabel(instance.effectiveRendererMode)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Medium
                    )
                    instance.compatibility.reasons.forEach { reason ->
                        Text("• $reason", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row {
                    IconButton(onClick = onRename) { Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.rename_profile)) }
                    IconButton(onClick = onBackups) { Icon(Icons.Rounded.Backup, contentDescription = "World Backups") }
                    IconButton(onClick = onConfigure) { Icon(Icons.Rounded.Tune, contentDescription = "Instance Settings") }
                    IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = BedrockColors.Danger) }
                }
                Button(
                    onClick = onPlay,
                    enabled = instance.compatibility.level != CompatibilityLevel.UNSUPPORTED,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BedrockColors.EmeraldBright,
                        contentColor = Color(0xFF062111)
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.play_short), fontWeight = FontWeight.Bold)
                }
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
                    Card {
                        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(w.worldName, fontWeight = FontWeight.Bold)
                                Text(FormatUtils.formatBytes(w.sizeBytes), style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = {
                                vm.backupWorld(instance.id, w) { reloadTick++ }
                            }) { Text(stringResource(R.string.backup_action)) }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(8.dp))
                    Text("Backups (${backups.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
                items(backups, key = { it.filePath }) { b ->
                    Card {
                        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(b.worldName, fontWeight = FontWeight.Bold)
                                Text("${FormatUtils.formatBytes(b.sizeBytes)} • ${FormatUtils.formatDateTime(b.createdAt)}", style = MaterialTheme.typography.labelSmall)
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
                                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = BedrockColors.Danger)
                            }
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
    RendererMode.OPENGL_ES -> stringResource(R.string.renderer_opengl)
    RendererMode.VULKAN -> stringResource(R.string.renderer_vulkan)
    RendererMode.VIBRANT_VISUALS -> stringResource(R.string.renderer_vibrant)
}

@Composable
private fun rendererModeDesc(mode: RendererMode): String = when (mode) {
    RendererMode.AUTO -> stringResource(R.string.renderer_desc_auto)
    RendererMode.OPENGL_ES -> stringResource(R.string.renderer_desc_opengl)
    RendererMode.VULKAN -> stringResource(R.string.renderer_desc_vulkan)
    RendererMode.VIBRANT_VISUALS -> stringResource(R.string.renderer_desc_vibrant)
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
    var voiceOverlay by remember { mutableStateOf(instance.enableVoiceOverlay) }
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
                            FilterChip(
                                selected = rendererMode == mode,
                                onClick = { rendererMode = mode },
                                label = { Text(rendererModeLabel(mode), style = MaterialTheme.typography.labelSmall) }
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
                            FilterChip(
                                selected = loaderMode == mode,
                                onClick = { loaderMode = mode },
                                label = { Text(loaderModeLabel(mode), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text(
                        loaderModeDesc(loaderMode),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (instance.compatibility.requiresGxCoreClosedRuntime) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = BedrockColors.Warning.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            Text(
                                stringResource(R.string.malloc_warn_12670),
                                style = MaterialTheme.typography.labelSmall,
                                color = BedrockColors.Warning,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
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
                            FilterChip(
                                selected = preferredAbi == abi,
                                onClick = { preferredAbi = abi },
                                label = {
                                    Text(
                                        if (abi == "auto") stringResource(R.string.abi_auto) else abi,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Voice Overlay during play", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = voiceOverlay, onCheckedChange = { voiceOverlay = it })
                    }
                }
                item {
                    Text("Isolated options.txt", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                    Text("Render Distance: ${options.renderDistanceChunks} chunks", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.renderDistanceChunks.toFloat(), onValueChange = { options = options.copy(renderDistanceChunks = it.toInt()) }, valueRange = 4f..28f)
                    Text("Max FPS: ${options.maxFramerate}", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.maxFramerate.toFloat(), onValueChange = { options = options.copy(maxFramerate = it.toInt()) }, valueRange = 30f..144f)
                    Text("FOV: ${options.fov.toInt()}", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.fov, onValueChange = { options = options.copy(fov = it) }, valueRange = 30f..110f)
                    Text("Main Audio: ${(options.mainVolume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = options.mainVolume, onValueChange = { options = options.copy(mainVolume = it) }, valueRange = 0f..1f)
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
                        enableVoiceOverlay = voiceOverlay,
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
