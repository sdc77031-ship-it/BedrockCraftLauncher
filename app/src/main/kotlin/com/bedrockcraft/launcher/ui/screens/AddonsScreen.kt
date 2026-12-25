package com.bedrockcraft.launcher.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.bedrockcraft.launcher.core.model.AddonItem
import com.bedrockcraft.launcher.core.model.AddonSortOrder
import com.bedrockcraft.launcher.core.model.AddonType
import com.bedrockcraft.launcher.core.model.CompatibilityStatus
import com.bedrockcraft.launcher.core.model.PackSubCategory
import com.bedrockcraft.launcher.core.model.VersionCompatibility
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import java.io.File

@Composable
fun AddonsScreen(
    vm: MainViewModel,
    onNavigateForge: () -> Unit = {}
) {
    val addons by vm.addons.collectAsStateWithLifecycle()
    val forgeItems by vm.forgeItems.collectAsStateWithLifecycle()
    val instances by vm.instances.collectAsStateWithLifecycle()
    val installed by vm.installedVersions.collectAsStateWithLifecycle()
    val selectedPkg by vm.selectedPackage.collectAsStateWithLifecycle()

    val activeInstanceVer = (instances.firstOrNull { it.isPrimary } ?: instances.firstOrNull())?.versionName
    val targetMcVer = activeInstanceVer
        ?: (installed.firstOrNull { it.packageName == selectedPkg } ?: installed.firstOrNull())?.versionName

    var tabIndex by remember { mutableIntStateOf(0) } // Installed, Available, Updates, Favorites
    var query by remember { mutableStateOf("") }
    var subFilter by remember { mutableStateOf(PackSubCategory.ALL) }
    var sortOrder by remember { mutableStateOf(AddonSortOrder.DATE_DESC) }
    var showSortMenu by remember { mutableStateOf(false) }
    var inspectingItem by remember { mutableStateOf<AddonItem?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importAddon(uri)
    }

    val totalBytes = remember(addons) { addons.sumOf { it.sizeBytes } }
    val enabledCount = remember(addons) { addons.count { it.isEnabled } }
    val updatesList = remember(addons) { addons.filter { it.hasUpdate } }
    val favList = remember(addons) { addons.filter { it.isFavorite } }

    val filtered = remember(addons, tabIndex, subFilter, sortOrder, query) {
        val q = query.trim().lowercase()
        val source = when (tabIndex) {
            2 -> addons.filter { it.hasUpdate }
            3 -> addons.filter { it.isFavorite }
            else -> addons
        }
        val base = source.filter { item ->
            val catOk = when (subFilter) {
                PackSubCategory.ALL -> true
                PackSubCategory.TEXTURES -> item.subCategory == "TEXTURES" || item.type == AddonType.RESOURCE_PACK
                PackSubCategory.SOUNDS -> item.subCategory == "SOUNDS"
                PackSubCategory.UI -> item.subCategory == "UI"
                PackSubCategory.SHADERS -> item.subCategory == "SHADERS"
                PackSubCategory.BEHAVIOR -> item.type == AddonType.BEHAVIOR_PACK || item.subCategory == "BEHAVIOR"
                PackSubCategory.ADDONS -> item.type == AddonType.ADDON || item.subCategory == "ADDONS"
                PackSubCategory.WORLDS -> item.type == AddonType.WORLD || item.subCategory == "WORLDS"
                PackSubCategory.SKINS -> item.type == AddonType.SKIN_PACK || item.subCategory == "SKINS"
            }
            catOk && (q.isEmpty() || item.name.lowercase().contains(q) || item.description.lowercase().contains(q))
        }
        when (sortOrder) {
            AddonSortOrder.DATE_DESC -> base.sortedWith(compareBy<AddonItem> { it.loadOrder }.thenByDescending { it.importedAt })
            AddonSortOrder.NAME_ASC -> base.sortedBy { it.name.lowercase() }
            AddonSortOrder.TYPE -> base.sortedBy { it.type.name }
            AddonSortOrder.SIZE_DESC -> base.sortedByDescending { it.sizeBytes }
            AddonSortOrder.ENABLED_FIRST -> base.sortedByDescending { it.isEnabled }
        }
    }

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
                    Text(
                        stringResource(R.string.addons_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${addons.size} • $enabledCount ON • ${FormatUtils.formatBytes(totalBytes)}" +
                            (targetMcVer?.let { " • MC v$it" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = { vm.checkPackUpdates() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Check updates")
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.sort_label))
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            AddonSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.name.replace('_', ' ')) },
                                    onClick = {
                                        sortOrder = order
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(4.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color(0xFF041C0E)
                        )
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        TabRow(selectedTabIndex = tabIndex, containerColor = MaterialTheme.colorScheme.surface) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Installed (${addons.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Available", maxLines = 1) })
            Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Updates (${updatesList.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) })
            Tab(selected = tabIndex == 3, onClick = { tabIndex = 3 }, text = { Text("Favorites (${favList.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) })
        }

        if (tabIndex == 1) {
            LazyColumn(
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedButton(onClick = onNavigateForge, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Full Forge Catalog →")
                    }
                }
                items(forgeItems, key = { "avail_${it.id}" }) { item ->
                    Card(
                        shape = RoundedCornerShape(4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.author} • v${item.version} • ${item.mcCompatibility}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { vm.downloadAndInstallForgeItem(item) },
                                enabled = item.downloadUrl != null
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (item.downloadUrl != null) "Get" else "Forge")
                            }
                        }
                    }
                }
            }
            return@Column
        }

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PackSubCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = subFilter == cat,
                        onClick = { subFilter = cat },
                        label = { Text(cat.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = BedrockColors.TealGlow, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(R.string.scoped_storage_note),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f)
                    )
                    val targetInst = instances.firstOrNull { it.isPrimary } ?: instances.firstOrNull()
                    if (targetInst != null && addons.any { it.isEnabled }) {
                        com.bedrockcraft.launcher.ui.components.ClientButton(
                            text = "Apply Order",
                            style = com.bedrockcraft.launcher.ui.components.ClientButtonStyle.PRIMARY,
                            onClick = { vm.applyPackOrderToInstance(targetInst.id, addons) },
                            heightDp = 26
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when (tabIndex) {
                            2 -> "All installed packs are up to date."
                            3 -> "Tap the heart icon on any pack to favorite it."
                            else -> stringResource(R.string.empty_addons)
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        AddonCard(
                            item = item,
                            installedMcVersion = targetMcVer,
                            showReorder = tabIndex == 0 && sortOrder == AddonSortOrder.DATE_DESC && query.isBlank() && subFilter == PackSubCategory.ALL,
                            onInspect = { inspectingItem = item },
                            onToggle = { vm.toggleAddonEnabled(item) },
                            onToggleFav = { vm.toggleAddonFavorite(item) },
                            onMoveUp = { vm.moveAddonLoadOrder(item, -1) },
                            onMoveDown = { vm.moveAddonLoadOrder(item, +1) },
                            onUpdate = { vm.updateInstalledAddon(item) },
                            onOpen = { vm.openAddonInMinecraft(item) },
                            onDelete = { vm.deleteAddon(item) }
                        )
                    }
                }
            }
        }
    }

    inspectingItem?.let { item ->
        val compat = VersionCompatibility.check(item.minEngineVersion, targetMcVer)
        AlertDialog(
            onDismissRequest = { inspectingItem = null },
            title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!item.iconPath.isNullOrBlank() && File(item.iconPath!!).exists()) {
                        AsyncImage(
                            model = File(item.iconPath!!),
                            contentDescription = item.name,
                            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(4.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Text("Type: ${item.type.name.replace('_', ' ')} • Category: ${item.subCategory.ifBlank { "PACK" }}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    if (item.author.isNotBlank()) Text("Author: ${item.author}", style = MaterialTheme.typography.bodySmall)
                    Text("Version: v${item.version} • Load Order: #${item.loadOrder + 1}", style = MaterialTheme.typography.bodySmall)
                    Text("Min Engine: ${item.minEngineVersion ?: "unspecified"}", style = MaterialTheme.typography.bodySmall)
                    Text("Compatibility vs ${targetMcVer ?: "?"}: ${compat.name}", style = MaterialTheme.typography.bodySmall, color = BedrockColors.TealGlow)
                    Text("UUID: ${item.uuid}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("File: ${item.fileName} (${FormatUtils.formatBytes(item.sizeBytes)})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (item.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(item.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.openAddonInMinecraft(item)
                    inspectingItem = null
                }) { Text(stringResource(R.string.open_in_minecraft)) }
            },
            dismissButton = {
                TextButton(onClick = { inspectingItem = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}

@Composable
private fun AddonCard(
    item: AddonItem,
    installedMcVersion: String?,
    showReorder: Boolean,
    onInspect: () -> Unit,
    onToggle: () -> Unit,
    onToggleFav: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onUpdate: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val compat = VersionCompatibility.check(item.minEngineVersion, installedMcVersion)
    val compatLabel = when (compat) {
        CompatibilityStatus.COMPATIBLE -> stringResource(R.string.compat_ok)
        CompatibilityStatus.MAY_NEED_UPDATE -> stringResource(R.string.compat_update)
        CompatibilityStatus.UNKNOWN -> stringResource(R.string.compat_unknown)
    }
    val compatColor = when (compat) {
        CompatibilityStatus.COMPATIBLE -> BedrockColors.EmeraldBright
        CompatibilityStatus.MAY_NEED_UPDATE -> BedrockColors.Warning
        CompatibilityStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onInspect),
        shape = RoundedCornerShape(4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier.size(50.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!item.iconPath.isNullOrBlank() && File(item.iconPath!!).exists()) {
                        AsyncImage(
                            model = File(item.iconPath!!),
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${item.subCategory.ifBlank { item.type.name.replace('_', ' ') }} • v${item.version} • ${FormatUtils.formatBytes(item.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 3.dp)) {
                        Surface(shape = RoundedCornerShape(6.dp), color = compatColor.copy(alpha = 0.16f)) {
                            Text(
                                text = compatLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = compatColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (item.hasUpdate) {
                            Surface(shape = RoundedCornerShape(6.dp), color = BedrockColors.Warning.copy(alpha = 0.2f)) {
                                Text(
                                    text = "Update ${item.latestVersion}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BedrockColors.Warning,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                Switch(checked = item.isEnabled, onCheckedChange = { onToggle() })
            }
            if (item.description.isNotBlank()) {
                Text(
                    item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleFav) {
                        Icon(
                            if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (item.isFavorite) BedrockColors.Danger else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showReorder) {
                        IconButton(onClick = onMoveUp) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onMoveDown) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = BedrockColors.Danger)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.hasUpdate) {
                        Button(onClick = onUpdate, shape = RoundedCornerShape(4.dp), colors = ButtonDefaults.buttonColors(containerColor = BedrockColors.Warning)) {
                            Icon(Icons.Rounded.Update, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Update")
                        }
                    }
                    OutlinedButton(onClick = onOpen, shape = RoundedCornerShape(4.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open")
                    }
                }
            }
        }
    }
}
