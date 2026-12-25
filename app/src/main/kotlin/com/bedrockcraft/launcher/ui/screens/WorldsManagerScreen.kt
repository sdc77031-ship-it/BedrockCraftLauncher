package com.bedrockcraft.launcher.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.model.CrossInstanceBackupEntry
import com.bedrockcraft.launcher.core.model.CrossInstanceWorldEntry
import com.bedrockcraft.launcher.core.model.WorldBackupEntry
import com.bedrockcraft.launcher.core.model.WorldMetadata
import com.bedrockcraft.launcher.feature.versions.WorldToolsManager
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientIconButton
import com.bedrockcraft.launcher.ui.components.ClientTabItem
import com.bedrockcraft.launcher.ui.components.ClientTag
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldsManagerScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val instances by vm.instances.collectAsStateWithLifecycle()
    val defaultInstance = instances.firstOrNull { it.isPrimary } ?: instances.firstOrNull()

    var selectedTab by remember { mutableIntStateOf(0) }
    var worlds by remember { mutableStateOf<List<CrossInstanceWorldEntry>>(emptyList()) }
    var backups by remember { mutableStateOf<List<CrossInstanceBackupEntry>>(emptyList()) }
    var reloadTick by remember { mutableIntStateOf(0) }

    var pendingExportBackup by remember { mutableStateOf<WorldBackupEntry?>(null) }
    var pendingExportWorld by remember { mutableStateOf<CrossInstanceWorldEntry?>(null) }
    var editingWorld by remember { mutableStateOf<CrossInstanceWorldEntry?>(null) }
    var editingMeta by remember { mutableStateOf<WorldMetadata?>(null) }
    var showCreateFlatDialog by remember { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val b = pendingExportBackup
        pendingExportBackup = null
        if (uri != null && b != null) {
            vm.exportWorldBackup(b, uri)
        }
    }

    val exportWorldLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val w = pendingExportWorld
        pendingExportWorld = null
        if (uri != null && w != null) {
            vm.exportWorldAsMcWorld(File(w.world.folderPath), uri)
        }
    }

    val importWorldLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val instId = defaultInstance?.id
        if (uri != null && instId != null) {
            vm.importMcWorld(instId, uri) { reloadTick++ }
        } else if (uri != null) {
            vm.emitMessage("Import a Minecraft instance first")
        }
    }

    LaunchedEffect(reloadTick) {
        worlds = vm.loadAllWorldsAcrossInstances()
        backups = vm.loadAllBackupsAcrossInstances()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Slim desktop-client toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ClientButton(
                text = "Flat World",
                icon = Icons.Rounded.Add,
                style = ClientButtonStyle.PRIMARY,
                enabled = defaultInstance != null,
                onClick = { showCreateFlatDialog = true },
                heightDp = 28
            )
            ClientButton(
                text = "Import .mcworld",
                icon = Icons.Rounded.FileUpload,
                style = ClientButtonStyle.SECONDARY,
                enabled = defaultInstance != null,
                onClick = { importWorldLauncher.launch(arrayOf("*/*")) },
                heightDp = 28
            )
            Spacer(Modifier.weight(1f))
            ClientIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.refresh),
                onClick = { reloadTick++ },
                sizeDp = 28
            )
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        // Flat underline tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ClientTabItem(
                label = "${stringResource(R.string.worlds_title)} (${worlds.size})",
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 }
            )
            ClientTabItem(
                label = "${stringResource(R.string.backups_label)} (${backups.size})",
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 }
            )
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        if (selectedTab == 0) {
            if (worlds.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.no_worlds_found),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(worlds, key = { "${it.instanceId}:${it.world.folderPath}" }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!item.world.iconPath.isNullOrBlank() && File(item.world.iconPath!!).exists()) {
                                    AsyncImage(
                                        model = File(item.world.iconPath!!),
                                        contentDescription = item.world.worldName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(Icons.Rounded.Public, contentDescription = null, tint = BedrockColors.Info, modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.world.worldName, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.instanceName} v${item.versionName} • ${FormatUtils.formatBytes(item.world.sizeBytes)}",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            ClientIconButton(
                                icon = Icons.Rounded.Edit,
                                contentDescription = "Edit level.dat",
                                onClick = {
                                    vm.readWorldMetadata(File(item.world.folderPath)) { meta ->
                                        editingWorld = item
                                        editingMeta = meta
                                    }
                                },
                                sizeDp = 28
                            )
                            ClientIconButton(
                                icon = Icons.Rounded.FileDownload,
                                contentDescription = "Export .mcworld",
                                onClick = {
                                    val safe = item.world.worldName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "world" }
                                    pendingExportWorld = item
                                    exportWorldLauncher.launch("$safe.mcworld")
                                },
                                sizeDp = 28
                            )
                            ClientIconButton(
                                icon = Icons.Rounded.Backup,
                                contentDescription = stringResource(R.string.backup_action),
                                onClick = { vm.backupWorld(item.instanceId, item.world) { reloadTick++ } },
                                sizeDp = 28
                            )
                        }
                    }
                }
            }
        } else {
            if (backups.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.no_backups_found),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(backups, key = { it.backup.filePath }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.backup.worldName, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    ClientTag(".mcworld")
                                }
                                Text(
                                    "${item.instanceName} v${item.versionName} • ${FormatUtils.formatBytes(item.backup.sizeBytes)} • ${FormatUtils.formatDateTime(item.backup.createdAt)}",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            ClientIconButton(
                                icon = Icons.Rounded.Restore,
                                contentDescription = stringResource(R.string.restore_action),
                                onClick = { vm.restoreWorldBackup(item.instanceId, item.backup) { reloadTick++ } },
                                sizeDp = 28
                            )
                            ClientIconButton(
                                icon = Icons.Rounded.FileDownload,
                                contentDescription = stringResource(R.string.export_action),
                                onClick = {
                                    pendingExportBackup = item.backup
                                    exportBackupLauncher.launch(item.backup.fileName)
                                },
                                sizeDp = 28
                            )
                            IconButton(
                                onClick = { vm.deleteWorldBackup(item.backup) { reloadTick++ } },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = BedrockColors.Danger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // level.dat NBT Editor Dialog
    val wEdit = editingWorld
    val mEdit = editingMeta
    if (wEdit != null && mEdit != null) {
        var name by remember(wEdit) { mutableStateOf(mEdit.levelName) }
        var gameType by remember(wEdit) { mutableIntStateOf(mEdit.gameType) }
        var difficulty by remember(wEdit) { mutableIntStateOf(mEdit.difficulty) }
        var generator by remember(wEdit) { mutableIntStateOf(mEdit.generator) }
        var cheats by remember(wEdit) { mutableStateOf(mEdit.cheatsEnabled) }
        var hardcore by remember(wEdit) { mutableStateOf(mEdit.isHardcore) }
        var seedText by remember(wEdit) { mutableStateOf(mEdit.randomSeed.toString()) }
        var spawnX by remember(wEdit) { mutableStateOf(mEdit.spawnX.toString()) }
        var spawnY by remember(wEdit) { mutableStateOf(mEdit.spawnY.toString()) }
        var spawnZ by remember(wEdit) { mutableStateOf(mEdit.spawnZ.toString()) }

        AlertDialog(
            onDismissRequest = { editingWorld = null; editingMeta = null },
            title = { Text("level.dat Editor", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "A backup copy (level.dat_bcl_bak) is kept automatically before saving.",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("World Name", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Text("Game Mode", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(0 to "Survival", 1 to "Creative", 2 to "Adventure", 6 to "Spectator").forEach { (id, label) ->
                            ClientButton(label, style = if (gameType == id) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, onClick = { gameType = id }, heightDp = 26)
                        }
                    }

                    Text("Difficulty", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(0 to "Peaceful", 1 to "Easy", 2 to "Normal", 3 to "Hard").forEach { (id, label) ->
                            ClientButton(label, style = if (difficulty == id) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, onClick = { difficulty = id }, heightDp = 26)
                        }
                    }

                    Text("Generator", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(0 to "Old", 1 to "Infinite", 2 to "Flat").forEach { (id, label) ->
                            ClientButton(label, style = if (generator == id) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, onClick = { generator = id }, heightDp = 26)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Cheats / Commands", fontSize = 11.5.sp)
                        Switch(checked = cheats, onCheckedChange = { cheats = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Hardcore Mode", fontSize = 11.5.sp)
                        Switch(checked = hardcore, onCheckedChange = { hardcore = it })
                    }
                    OutlinedTextField(value = seedText, onValueChange = { seedText = it }, label = { Text("Seed (Int64)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(value = spawnX, onValueChange = { spawnX = it }, label = { Text("Spawn X", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = spawnY, onValueChange = { spawnY = it }, label = { Text("Spawn Y", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = spawnZ, onValueChange = { spawnZ = it }, label = { Text("Spawn Z", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Text("Storage version: ${mEdit.storageVersion}", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val updated = mEdit.copy(
                        levelName = name.trim().ifBlank { mEdit.levelName },
                        gameType = gameType,
                        difficulty = difficulty,
                        generator = generator,
                        cheatsEnabled = cheats,
                        commandsEnabled = cheats,
                        isHardcore = hardcore,
                        randomSeed = seedText.toLongOrNull() ?: mEdit.randomSeed,
                        spawnX = spawnX.toIntOrNull() ?: mEdit.spawnX,
                        spawnY = spawnY.toIntOrNull() ?: mEdit.spawnY,
                        spawnZ = spawnZ.toIntOrNull() ?: mEdit.spawnZ
                    )
                    vm.saveWorldMetadata(File(wEdit.world.folderPath), updated) { reloadTick++ }
                    editingWorld = null
                    editingMeta = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingWorld = null; editingMeta = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    // Create Custom Flat World Dialog
    if (showCreateFlatDialog && defaultInstance != null) {
        var worldName by remember { mutableStateOf("Flat World") }
        var targetInstId by remember { mutableStateOf(defaultInstance.id) }
        var presetIdx by remember { mutableIntStateOf(0) }
        var gameType by remember { mutableIntStateOf(1) } // Creative default
        var difficulty by remember { mutableIntStateOf(0) } // Peaceful default
        var cheats by remember { mutableStateOf(true) }
        var layersJson by remember { mutableStateOf(WorldToolsManager.FLAT_PRESETS.first().layersJson) }
        var instExpanded by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCreateFlatDialog = false },
            title = { Text("Create Custom Flat World", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = worldName, onValueChange = { worldName = it }, label = { Text("World Name", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Box {
                        val instName = instances.firstOrNull { it.id == targetInstId }?.displayName ?: defaultInstance.displayName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                                .clickable { instExpanded = true }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Instance: $instName", fontSize = 11.5.sp)
                            Text("Change", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        DropdownMenu(expanded = instExpanded, onDismissRequest = { instExpanded = false }) {
                            instances.forEach { inst ->
                                DropdownMenuItem(
                                    text = { Text("${inst.displayName} (v${inst.versionName})", fontSize = 12.sp) },
                                    onClick = { targetInstId = inst.id; instExpanded = false }
                                )
                            }
                        }
                    }

                    Text("Preset", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        WorldToolsManager.FLAT_PRESETS.forEachIndexed { idx, p ->
                            ClientButton(
                                text = p.label,
                                style = if (presetIdx == idx) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                onClick = { presetIdx = idx; layersJson = p.layersJson },
                                heightDp = 26
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ClientButton("Creative", style = if (gameType == 1) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, onClick = { gameType = 1 }, heightDp = 26)
                        ClientButton("Survival", style = if (gameType == 0) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY, onClick = { gameType = 0 }, heightDp = 26)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Cheats enabled", fontSize = 11.5.sp)
                        Switch(checked = cheats, onCheckedChange = { cheats = it })
                    }
                    OutlinedTextField(
                        value = layersJson,
                        onValueChange = { layersJson = it },
                        label = { Text("FlatWorldLayers JSON", fontSize = 10.sp) },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val preset = WorldToolsManager.FLAT_PRESETS.getOrElse(presetIdx) { WorldToolsManager.FLAT_PRESETS.first() }
                    vm.createFlatWorld(targetInstId, worldName, gameType, difficulty, cheats, layersJson, preset.spawnY) {
                        reloadTick++
                    }
                    showCreateFlatDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFlatDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
