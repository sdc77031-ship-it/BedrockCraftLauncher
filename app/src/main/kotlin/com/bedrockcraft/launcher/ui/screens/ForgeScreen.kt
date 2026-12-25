package com.bedrockcraft.launcher.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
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
import com.bedrockcraft.launcher.core.model.ForgeCategory
import com.bedrockcraft.launcher.core.model.ForgeItem
import com.bedrockcraft.launcher.core.model.ForgeSortOrder
import com.bedrockcraft.launcher.feature.addons.ForgeCatalogRepository
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientIconButton
import com.bedrockcraft.launcher.ui.components.ClientSearchField
import com.bedrockcraft.launcher.ui.components.ClientTabItem
import com.bedrockcraft.launcher.ui.components.ClientTag
import com.bedrockcraft.launcher.ui.theme.BedrockColors

private enum class ForgeSourceFilter(val label: String) {
    ALL("All"),
    VERIFIED("Verified"),
    LIVE_SEARCH("Search"),
    CUSTOM("Custom")
}

/**
 * Software package catalog view (Modrinth App / desktop client style):
 * compact search toolbar, flat underline category tabs, dense hairline-divided package rows.
 */
@Composable
fun ForgeScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val items by vm.forgeItems.collectAsStateWithLifecycle()
    val liveSearchItems by vm.forgeSearchItems.collectAsStateWithLifecycle()
    val searching by vm.forgeSearching.collectAsStateWithLifecycle()
    val favoriteIds by vm.forgeFavorites.collectAsStateWithLifecycle()
    val addons by vm.addons.collectAsStateWithLifecycle()
    val refreshing by vm.forgeRefreshing.collectAsStateWithLifecycle()
    val progressMap by vm.forgeDownloadProgress.collectAsStateWithLifecycle()
    val customFeedUrl by vm.customForgeFeedUrl.collectAsStateWithLifecycle()
    val customGithubRepos by vm.customGithubRepos.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ForgeCategory.ALL) }
    var sourceFilter by remember { mutableStateOf(ForgeSourceFilter.ALL) }
    var sortOrder by remember { mutableStateOf(ForgeSortOrder.POPULAR) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSourceDialog by remember { mutableStateOf(false) }
    var selectedItem by remember { mutableStateOf<ForgeItem?>(null) }

    LaunchedEffect(Unit) {
        if (items.none { it.downloadUrl != null }) {
            vm.refreshForgeCatalog(force = false, silentError = true)
        }
    }

    val combinedItems = remember(items, liveSearchItems) {
        val seen = HashSet<String>()
        buildList {
            for (it in items) if (seen.add(it.id)) add(it)
            for (it in liveSearchItems) if (seen.add(it.id)) add(it)
        }
    }

    val enriched = remember(combinedItems, favoriteIds, addons) {
        val favSet = favoriteIds.toSet()
        combinedItems.map { item ->
            val installedMatch = addons.firstOrNull { a ->
                (a.sourceUrl != null && a.sourceUrl == item.pageUrl) ||
                    (a.sourceUrl != null && item.downloadUrl != null && a.sourceUrl == item.downloadUrl) ||
                    a.name.equals(item.title, ignoreCase = true)
            }
            val hasUpdate = installedMatch != null &&
                item.version != "Live…" &&
                item.version != "Releases" &&
                item.version != "Repo" &&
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

    val filtered = remember(enriched, query, category, sourceFilter, sortOrder, favoritesOnly) {
        val q = query.trim().lowercase()
        val base = enriched.filter { item ->
            val matchesSource = when (sourceFilter) {
                ForgeSourceFilter.ALL -> true
                ForgeSourceFilter.VERIFIED -> item.sourceName == ForgeCatalogRepository.SOURCE_VERIFIED_GITHUB
                ForgeSourceFilter.LIVE_SEARCH -> item.sourceName == ForgeCatalogRepository.SOURCE_LIVE_SEARCH
                ForgeSourceFilter.CUSTOM -> item.sourceName == ForgeCatalogRepository.SOURCE_CUSTOM_REPO ||
                    item.sourceName == ForgeCatalogRepository.SOURCE_CUSTOM_FEED
            }
            matchesSource &&
                (!favoritesOnly || item.isFavorite) &&
                (category == ForgeCategory.ALL || item.category == category) &&
                (q.isEmpty() || item.title.lowercase().contains(q) ||
                    item.summary.lowercase().contains(q) ||
                    item.author.lowercase().contains(q) ||
                    (item.githubRepo?.lowercase()?.contains(q) == true))
        }
        when (sortOrder) {
            ForgeSortOrder.POPULAR -> base.sortedWith(
                compareByDescending<ForgeItem> { it.isFeatured }
                    .thenByDescending { it.downloadUrl != null }
                    .thenByDescending { it.downloadCount }
            )
            ForgeSortOrder.RECENT -> base.sortedByDescending { it.updatedDate }
            ForgeSortOrder.NAME_ASC -> base.sortedBy { it.title.lowercase() }
            ForgeSortOrder.SIZE_ASC -> base.sortedBy { if (it.fileSizeBytes > 0) it.fileSizeBytes else Long.MAX_VALUE }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        // Slim search & tools bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ClientSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.search_hint),
                onSearch = {
                    vm.searchGithubBedrock(query)
                    sourceFilter = ForgeSourceFilter.ALL
                },
                modifier = Modifier.weight(1f)
            )
            ClientIconButton(
                icon = Icons.Rounded.Explore,
                contentDescription = "Live search GitHub",
                onClick = {
                    vm.searchGithubBedrock(query)
                    sourceFilter = ForgeSourceFilter.LIVE_SEARCH
                },
                sizeDp = 30
            )
            ClientIconButton(
                icon = if (favoritesOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Favorites",
                tint = if (favoritesOnly) BedrockColors.Danger else MaterialTheme.colorScheme.onSurfaceVariant,
                selected = favoritesOnly,
                onClick = { favoritesOnly = !favoritesOnly },
                sizeDp = 30
            )
            ClientIconButton(
                icon = Icons.Rounded.Link,
                contentDescription = "Add Repo / Feed",
                onClick = { showSourceDialog = true },
                sizeDp = 30
            )
            Box {
                ClientIconButton(
                    icon = Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = "Sort",
                    onClick = { showSortMenu = true },
                    sizeDp = 30
                )
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    ForgeSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = { Text(order.name.replace('_', ' '), fontSize = 12.sp) },
                            onClick = { sortOrder = order; showSortMenu = false }
                        )
                    }
                }
            }
            ClientIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "Refresh",
                onClick = { vm.refreshForgeCatalog(force = true) },
                sizeDp = 30
            )
        }
        if (refreshing || searching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        // Flat underline category navigation strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
                .horizontalScroll(rememberScrollState())
        ) {
            ForgeCategory.entries.forEach { cat ->
                ClientTabItem(
                    label = cat.label(),
                    selected = category == cat,
                    onClick = { category = cat }
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        // Compact source filter + external browser links row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ForgeSourceFilter.entries.forEach { sf ->
                ClientButton(
                    text = sf.label,
                    style = if (sourceFilter == sf) ClientButtonStyle.PRIMARY else ClientButtonStyle.GHOST,
                    onClick = { sourceFilter = sf },
                    heightDp = 24
                )
            }
            Spacer(Modifier.width(8.dp))
            listOf(
                "MCPEDL" to "https://mcpedl.com/",
                "CurseForge" to "https://www.curseforge.com/minecraft-bedrock",
                "Tweaks" to "https://bedrocktweaks.net/resource-packs/",
                "PlanetMC" to "https://www.planetminecraft.com/texture-packs/?platform=2"
            ).forEach { (label, url) ->
                ClientButton(
                    text = label,
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    style = ClientButtonStyle.GHOST,
                    onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } },
                    heightDp = 24
                )
            }
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        // Dense software catalog list
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            if (sourceFilter == ForgeSourceFilter.LIVE_SEARCH) "Search GitHub topics to discover Bedrock packages."
                            else "No packages match current filters.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (sourceFilter == ForgeSourceFilter.LIVE_SEARCH) {
                            ClientButton("Discover Topics", { vm.searchGithubBedrock(query) }, icon = Icons.Rounded.Explore, style = ClientButtonStyle.PRIMARY)
                        } else if (sourceFilter == ForgeSourceFilter.CUSTOM) {
                            ClientButton("Add owner/repo", { showSourceDialog = true }, icon = Icons.Rounded.Add, style = ClientButtonStyle.SECONDARY)
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { item ->
                    val dlProgress = progressMap[item.id]
                    ForgePackageRow(
                        item = item,
                        downloadProgress = dlProgress,
                        onClick = { selectedItem = item },
                        onToggleFav = { vm.toggleForgeFavorite(item.id, item.isFavorite) },
                        onDownload = { vm.downloadAndInstallForgeItem(item) },
                        onOpenPage = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.pageUrl))) } }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            item {
                Text(
                    "Note: Java CurseForge .jar mods do not run on Bedrock. Forge connects directly to open-source GitHub Bedrock releases, live topic search, and user feeds.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }

    selectedItem?.let { item ->
        val dlProgress = progressMap[item.id]
        AlertDialog(
            onDismissRequest = { selectedItem = null },
            title = { Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!item.coverUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.coverUrl,
                            contentDescription = item.title,
                            modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(4.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Text("${item.author} · ${item.sourceName} · v${item.version}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)
                    Text(
                        buildString {
                            append("MC ${item.mcCompatibility}")
                            if (item.fileSizeBytes > 0L) append(" · ${FormatUtils.formatBytes(item.fileSizeBytes)}")
                            append(" · ${item.updatedDate}")
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (dlProgress != null) LinearProgressIndicator(progress = { dlProgress }, modifier = Modifier.fillMaxWidth())
                    Text(item.description, fontSize = 11.5.sp)
                }
            },
            confirmButton = {
                if (item.downloadUrl != null && dlProgress == null) {
                    Button(onClick = { vm.downloadAndInstallForgeItem(item); selectedItem = null }) {
                        Text(if (item.hasUpdate) "Update" else if (item.isInstalled) "Reinstall" else "Install")
                    }
                } else {
                    Button(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.pageUrl))) }
                        selectedItem = null
                    }) { Text("Open Releases") }
                }
            },
            dismissButton = { TextButton(onClick = { selectedItem = null }) { Text(stringResource(R.string.close)) } }
        )
    }

    if (showSourceDialog) {
        var repoDraft by remember { mutableStateOf("") }
        var feedDraft by remember { mutableStateOf(customFeedUrl) }
        var proxyDraft by remember(showSourceDialog) { mutableStateOf(vm.githubProxyUrl.value) }
        AlertDialog(
            onDismissRequest = { showSourceDialog = false },
            title = { Text("GitHub Repos, Proxy & Feed", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = repoDraft, onValueChange = { repoDraft = it }, placeholder = { Text("owner/repo") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = { if (repoDraft.isNotBlank()) { vm.addCustomGithubRepo(repoDraft); repoDraft = "" } }) { Text("Add") }
                    }
                    customGithubRepos.forEach { repo ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(repo, fontSize = 11.5.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { vm.removeCustomGithubRepo(repo) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = BedrockColors.Danger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("GitHub Download Proxy (for slow/blocked GitHub)", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.bedrockcraft.launcher.ui.components.ClientButton(
                            "Direct",
                            style = if (proxyDraft.isBlank()) com.bedrockcraft.launcher.ui.components.ClientButtonStyle.PRIMARY else com.bedrockcraft.launcher.ui.components.ClientButtonStyle.SECONDARY,
                            onClick = { proxyDraft = "" },
                            heightDp = 26
                        )
                        com.bedrockcraft.launcher.ui.components.ClientButton(
                            "gh-proxy.org",
                            style = if (proxyDraft == "https://gh-proxy.org/") com.bedrockcraft.launcher.ui.components.ClientButtonStyle.PRIMARY else com.bedrockcraft.launcher.ui.components.ClientButtonStyle.SECONDARY,
                            onClick = { proxyDraft = "https://gh-proxy.org/" },
                            heightDp = 26
                        )
                    }
                    OutlinedTextField(value = proxyDraft, onValueChange = { proxyDraft = it }, placeholder = { Text("https://gh-proxy.org/ (empty = direct)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    HorizontalDivider()
                    OutlinedTextField(value = feedDraft, onValueChange = { feedDraft = it }, placeholder = { Text("https://example.com/catalog.json") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (repoDraft.isNotBlank()) vm.addCustomGithubRepo(repoDraft)
                    vm.setGithubProxyUrl(proxyDraft)
                    vm.setCustomForgeFeedUrl(feedDraft)
                    vm.refreshForgeCatalog(force = true)
                    showSourceDialog = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showSourceDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun ForgePackageRow(
    item: ForgeItem,
    downloadProgress: Float?,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
    onDownload: () -> Unit,
    onOpenPage: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Small 40dp square cover thumbnail
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!item.coverUrl.isNullOrBlank()) {
                AsyncImage(model = item.coverUrl, contentDescription = item.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    item.title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                ClientTag(item.category.label())
            }
            Text(
                item.summary,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    append(item.author)
                    append(" · v")
                    append(item.version)
                    if (item.fileSizeBytes > 0) append(" · ${FormatUtils.formatBytes(item.fileSizeBytes)}")
                },
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (downloadProgress != null) {
                LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth().height(2.dp).padding(top = 2.dp))
            }
        }

        ClientIconButton(
            icon = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Favorite",
            tint = if (item.isFavorite) BedrockColors.Danger else MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onToggleFav,
            sizeDp = 26
        )

        if (item.downloadUrl != null) {
            ClientButton(
                text = when {
                    downloadProgress != null -> "${(downloadProgress * 100).toInt()}%"
                    item.hasUpdate -> "Update"
                    item.isInstalled -> "Done"
                    else -> "Install"
                },
                icon = if (item.isInstalled && !item.hasUpdate) Icons.Rounded.Check else Icons.Rounded.Download,
                style = when {
                    item.hasUpdate -> ClientButtonStyle.PRIMARY
                    item.isInstalled -> ClientButtonStyle.SECONDARY
                    else -> ClientButtonStyle.PRIMARY
                },
                enabled = downloadProgress == null,
                onClick = onDownload,
                heightDp = 28
            )
        } else {
            ClientButton(
                text = "Open",
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                style = ClientButtonStyle.SECONDARY,
                onClick = onOpenPage,
                heightDp = 28
            )
        }
    }
}

private fun ForgeCategory.label(): String = when (this) {
    ForgeCategory.ALL -> "All"
    ForgeCategory.MODS_ADDONS -> "Addons"
    ForgeCategory.RESOURCE_PACKS -> "Resource"
    ForgeCategory.TEXTURE_PACKS -> "Textures"
    ForgeCategory.SHADERS -> "Shaders"
    ForgeCategory.BEHAVIOR_PACKS -> "Behavior"
    ForgeCategory.SKINS -> "Skins"
    ForgeCategory.MAPS -> "Maps"
    ForgeCategory.UI_PACKS -> "UI"
    ForgeCategory.SOUNDS -> "Sounds"
    ForgeCategory.OTHER -> "Other"
}
