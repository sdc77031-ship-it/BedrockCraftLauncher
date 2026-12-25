package com.bedrockcraft.launcher.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.model.ForgeCategory
import com.bedrockcraft.launcher.core.model.ForgeItem
import com.bedrockcraft.launcher.core.model.ForgeSortOrder
import com.bedrockcraft.launcher.ui.theme.BedrockColors

@Composable
fun ForgeScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val items by vm.forgeItems.collectAsStateWithLifecycle()
    val favoriteIds by vm.forgeFavorites.collectAsStateWithLifecycle()
    val addons by vm.addons.collectAsStateWithLifecycle()
    val refreshing by vm.forgeRefreshing.collectAsStateWithLifecycle()
    val progressMap by vm.forgeDownloadProgress.collectAsStateWithLifecycle()
    val customFeedUrl by vm.customForgeFeedUrl.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ForgeCategory.ALL) }
    var sortOrder by remember { mutableStateOf(ForgeSortOrder.POPULAR) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFeedDialog by remember { mutableStateOf(false) }
    var selectedItem by remember { mutableStateOf<ForgeItem?>(null) }

    val enriched = remember(items, favoriteIds, addons) {
        val favSet = favoriteIds.toSet()
        items.map { item ->
            val installedMatch = addons.firstOrNull { a ->
                (a.sourceUrl != null && a.sourceUrl == item.pageUrl) ||
                    (a.sourceUrl != null && item.downloadUrl != null && a.sourceUrl == item.downloadUrl) ||
                    a.name.equals(item.title, ignoreCase = true)
            }
            val hasUpdate = installedMatch != null &&
                item.version != "Refresh to check" &&
                item.version != "See GitHub" &&
                !installedMatch.version.equals(item.version, ignoreCase = true) &&
                item.downloadUrl != null
            item.copy(
                isFavorite = item.id in favSet,
                isInstalled = installedMatch != null,
                installedVersion = installedMatch?.version,
                hasUpdate = hasUpdate
            )
        }
    }

    val featured = remember(enriched) { enriched.filter { it.isFeatured } }

    val filtered = remember(enriched, query, category, sortOrder, favoritesOnly) {
        val q = query.trim().lowercase()
        val base = enriched.filter { item ->
            (!favoritesOnly || item.isFavorite) &&
                (category == ForgeCategory.ALL || item.category == category) &&
                (q.isEmpty() || item.title.lowercase().contains(q) ||
                    item.summary.lowercase().contains(q) ||
                    item.author.lowercase().contains(q))
        }
        when (sortOrder) {
            ForgeSortOrder.POPULAR -> base.sortedWith(compareByDescending<ForgeItem> { it.isFeatured }.thenByDescending { it.downloadCount })
            ForgeSortOrder.RECENT -> base.sortedByDescending { it.updatedDate }
            ForgeSortOrder.NAME_ASC -> base.sortedBy { it.title.lowercase() }
            ForgeSortOrder.SIZE_ASC -> base.sortedBy { if (it.fileSizeBytes > 0) it.fileSizeBytes else Long.MAX_VALUE }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.forge_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = stringResource(R.string.forge_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = { showFeedDialog = true }) {
                        Icon(Icons.Rounded.Link, contentDescription = "Feed URL")
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.sort_label))
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            ForgeSortOrder.entries.forEach { order ->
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
                    IconButton(onClick = { vm.refreshForgeCatalog() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                }
            }
            if (refreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }

        // Honest disclaimer banner (Bedrock content hub, NOT Java Forge)
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = BedrockColors.TealGlow, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.forge_honest_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // External verified Bedrock catalogs (safe browser open)
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "MCPEDL" to "https://mcpedl.com/",
                    "CurseForge Bedrock" to "https://www.curseforge.com/minecraft-bedrock",
                    "Mojang Samples" to "https://github.com/Mojang/bedrock-samples/releases"
                ).forEach { (label, url) ->
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // Search & Favorites toggle
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    label = {
                        Icon(
                            if (favoritesOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorites",
                            tint = if (favoritesOnly) BedrockColors.Danger else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }
        }

        // Category pills (all 10+ requested categories)
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ForgeCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label(), style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }

        // Featured / Popular row
        if (category == ForgeCategory.ALL && query.isBlank() && !favoritesOnly && featured.isNotEmpty()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.forge_popular),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(featured, key = { "feat_${it.id}" }) { item ->
                        FeaturedForgeCard(
                            item = item,
                            onClick = { selectedItem = item }
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = if (favoritesOnly) stringResource(R.string.favorites_only) else stringResource(R.string.forge_latest),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("No matching items in this category yet.", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Try another category, refresh GitHub feeds, add a custom HTTPS JSON feed, or browse MCPEDL above.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                val dlProgress = progressMap[item.id]
                ForgeItemCard(
                    item = item,
                    downloadProgress = dlProgress,
                    onClick = { selectedItem = item },
                    onToggleFav = { vm.toggleForgeFavorite(item.id, item.isFavorite) },
                    onDownload = { vm.downloadAndInstallForgeItem(item) },
                    onOpenPage = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.pageUrl))) }
                    }
                )
            }
        }
    }

    selectedItem?.let { item ->
        val dlProgress = progressMap[item.id]
        AlertDialog(
            onDismissRequest = { selectedItem = null },
            title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!item.coverUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.coverUrl,
                            contentDescription = item.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Text("Author: ${item.author} • Source: ${item.sourceName}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Version: ${item.version} • MC: ${item.mcCompatibility} • Updated: ${item.updatedDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.fileSizeBytes > 0L) {
                        Text("Size: ${FormatUtils.formatBytes(item.fileSizeBytes)}", style = MaterialTheme.typography.labelSmall)
                    }
                    Text("License: ${item.licenseNote}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (dlProgress != null) {
                        LinearProgressIndicator(progress = { dlProgress }, modifier = Modifier.fillMaxWidth())
                    }
                    Text(item.description, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                if (item.downloadUrl != null && dlProgress == null) {
                    Button(onClick = {
                        vm.downloadAndInstallForgeItem(item)
                        selectedItem = null
                    }) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (item.hasUpdate) "Update" else if (item.isInstalled) "Reinstall" else "Download & Install")
                    }
                } else {
                    Button(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.pageUrl))) }
                        selectedItem = null
                    }) {
                        Text("Open Source Page")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedItem = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    if (showFeedDialog) {
        var feedDraft by remember { mutableStateOf(customFeedUrl) }
        AlertDialog(
            onDismissRequest = { showFeedDialog = false },
            title = { Text("Custom HTTPS Catalog Feed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Provide an HTTPS JSON array URL of Bedrock add-ons/resource packs. Only HTTPS and .mcpack/.mcaddon/.mcworld/.zip assets are accepted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = feedDraft,
                        onValueChange = { feedDraft = it },
                        placeholder = { Text("https://example.com/bedrock-catalog.json") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.setCustomForgeFeedUrl(feedDraft)
                    vm.refreshForgeCatalog()
                    showFeedDialog = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showFeedDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun FeaturedForgeCard(item: ForgeItem, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .width(220.dp)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (!item.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xCC101214),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                ) {
                    Text(
                        text = item.category.label(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${item.author} • ${item.version}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ForgeItemCard(
    item: ForgeItem,
    downloadProgress: Float?,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
    onDownload: () -> Unit,
    onOpenPage: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!item.coverUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.coverUrl,
                            contentDescription = item.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.isInstalled) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Installed", tint = BedrockColors.EmeraldBright, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        "${item.author} • ${item.category.label()} • ${item.version}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        buildString {
                            append("MC ${item.mcCompatibility}")
                            if (item.fileSizeBytes > 0) append(" • ${FormatUtils.formatBytes(item.fileSizeBytes)}")
                            if (item.updatedDate.isNotBlank()) append(" • ${item.updatedDate}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                IconButton(onClick = onToggleFav) {
                    Icon(
                        if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (item.isFavorite) BedrockColors.Danger else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (downloadProgress != null) {
                LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenPage,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Source", maxLines = 1)
                }
                Button(
                    onClick = onDownload,
                    enabled = item.downloadUrl != null && downloadProgress == null,
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (item.hasUpdate) BedrockColors.Warning else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when {
                            downloadProgress != null -> "${(downloadProgress * 100).toInt()}%"
                            item.hasUpdate -> "Update"
                            item.isInstalled -> "Installed"
                            item.downloadUrl != null -> "Download"
                            else -> "Refresh First"
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun ForgeCategory.label(): String = when (this) {
    ForgeCategory.ALL -> "All"
    ForgeCategory.MODS_ADDONS -> "Mods / Addons"
    ForgeCategory.RESOURCE_PACKS -> "Resource Packs"
    ForgeCategory.TEXTURE_PACKS -> "Textures"
    ForgeCategory.SHADERS -> "Shaders"
    ForgeCategory.BEHAVIOR_PACKS -> "Behavior"
    ForgeCategory.SKINS -> "Skins"
    ForgeCategory.MAPS -> "Maps"
    ForgeCategory.UI_PACKS -> "UI Packs"
    ForgeCategory.SOUNDS -> "Sounds"
    ForgeCategory.OTHER -> "Other"
}
