package com.bedrockcraft.launcher.feature.addons

import android.content.Context
import com.bedrockcraft.launcher.core.database.ForgeFavoriteDao
import com.bedrockcraft.launcher.core.database.ForgeFavoriteEntity
import com.bedrockcraft.launcher.core.model.ForgeCategory
import com.bedrockcraft.launcher.core.model.ForgeItem
import com.bedrockcraft.launcher.core.network.NetworkFactory
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Real Bedrock-compatible catalog powered by verified public GitHub Releases APIs
 * (zero scraping, zero private API keys, zero fake data) plus optional user-supplied
 * HTTPS JSON catalog feeds. External sites that prohibit automated API access (e.g. MCPEDL)
 * are surfaced honestly as safe external browse links.
 */
class ForgeCatalogRepository(
    private val context: Context,
    private val favoriteDao: ForgeFavoriteDao
) {
    private val gson = Gson()
    private val cacheFile: File
        get() = File(context.cacheDir, "forge_catalog_cache_v1.json")

    val favoriteIds: Flow<List<String>> = favoriteDao.observeIds()

    /**
     * Verified open-source Minecraft Bedrock repositories whose latest release metadata
     * and `.mcpack`/`.mcaddon`/`.zip` download links are fetched live from `api.github.com`.
     */
    private data class SeedRepo(
        val id: String,
        val repo: String,
        val fallbackTitle: String,
        val fallbackSummary: String,
        val fallbackAuthor: String,
        val category: ForgeCategory,
        val mcCompatibility: String,
        val isFeatured: Boolean,
        val licenseNote: String
    )

    private val seedRepos = listOf(
        SeedRepo(
            id = "gh_emerald_essentials",
            repo = "CorruptedVariant/Emerald-Essentials",
            fallbackTitle = "Emerald Essentials",
            fallbackSummary = "Open-source Bedrock essentials add-on: economy, shops, homes, warps, TPA, claims, and moderation.",
            fallbackAuthor = "CorruptedVariant",
            category = ForgeCategory.MODS_ADDONS,
            mcCompatibility = "1.21+ / 26.x",
            isFeatured = true,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_bedrock_technical_rp",
            repo = "RavinMaddHatter/Bedrock-Technical-Resource-Pack",
            fallbackTitle = "Bedrock Technical Resource Pack",
            fallbackSummary = "Survival-friendly technical tools for designing farms with achievements enabled.",
            fallbackAuthor = "RavinMaddHatter",
            category = ForgeCategory.RESOURCE_PACKS,
            mcCompatibility = "1.20+ / 1.21+ / 26.x",
            isFeatured = true,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_qof_addon",
            repo = "aitji/QoF",
            fallbackTitle = "Quality of Features (QoF)",
            fallbackSummary = "Lightweight vanilla-friendly Bedrock add-on introducing small survival improvements.",
            fallbackAuthor = "aitji",
            category = ForgeCategory.BEHAVIOR_PACKS,
            mcCompatibility = "1.21+",
            isFeatured = false,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_bomd_bedrock",
            repo = "vandaaniels/BOMD-Bedrock",
            fallbackTitle = "Bosses of Mass Destruction (Bedrock)",
            fallbackSummary = "Open-source Bedrock port featuring custom boss encounters with behavior and resource packs.",
            fallbackAuthor = "vandaaniels",
            category = ForgeCategory.MODS_ADDONS,
            mcCompatibility = "1.21+",
            isFeatured = true,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_mojang_samples",
            repo = "Mojang/bedrock-samples",
            fallbackTitle = "Mojang Official Bedrock Samples",
            fallbackSummary = "Official vanilla resource, texture, sound, UI, and behavior reference assets from Mojang.",
            fallbackAuthor = "Mojang Studios",
            category = ForgeCategory.TEXTURE_PACKS,
            mcCompatibility = "Latest Release",
            isFeatured = true,
            licenseNote = "Mojang Bedrock Samples license"
        )
    )

    fun loadInitialCatalog(): List<ForgeItem> {
        if (cacheFile.exists()) {
            val cached = runCatching {
                val type = object : TypeToken<List<ForgeItem>>() {}.type
                gson.fromJson<List<ForgeItem>>(cacheFile.readText(StandardCharsets.UTF_8), type)
            }.getOrNull()
            if (!cached.isNullOrEmpty()) return cached
        }
        return seedRepos.map { s ->
            ForgeItem(
                id = s.id,
                title = s.fallbackTitle,
                summary = s.fallbackSummary,
                description = s.fallbackSummary + "\n\nTap Refresh to load the latest release tag, changelog, file size, and direct download link from GitHub.",
                author = s.fallbackAuthor,
                version = "Refresh to check",
                mcCompatibility = s.mcCompatibility,
                fileSizeBytes = 0L,
                updatedDate = "GitHub Live",
                category = s.category,
                downloadUrl = null,
                pageUrl = "https://github.com/${s.repo}/releases",
                sourceName = "GitHub Releases",
                githubRepo = s.repo,
                isFeatured = s.isFeatured,
                licenseNote = s.licenseNote
            )
        }
    }

    suspend fun refreshCatalog(customFeedUrl: String? = null): Result<List<ForgeItem>> = withContext(Dispatchers.IO) {
        val results = mutableListOf<ForgeItem>()
        var anyNetworkSuccess = false
        var lastErr: Throwable? = null

        for (seed in seedRepos) {
            runCatching {
                fetchGithubLatest(seed)
            }.onSuccess { item ->
                results.add(item)
                anyNetworkSuccess = true
            }.onFailure { err ->
                lastErr = err
                results.add(
                    ForgeItem(
                        id = seed.id,
                        title = seed.fallbackTitle,
                        summary = seed.fallbackSummary,
                        description = "${seed.fallbackSummary}\n\nOffline/rate-limited (${err.javaClass.simpleName}). You can still open the official GitHub releases page directly.",
                        author = seed.fallbackAuthor,
                        version = "See GitHub",
                        mcCompatibility = seed.mcCompatibility,
                        fileSizeBytes = 0L,
                        updatedDate = "—",
                        category = seed.category,
                        pageUrl = "https://github.com/${seed.repo}/releases",
                        sourceName = "GitHub Releases",
                        githubRepo = seed.repo,
                        isFeatured = seed.isFeatured,
                        licenseNote = seed.licenseNote
                    )
                )
            }
        }

        if (!customFeedUrl.isNullOrBlank() && customFeedUrl.startsWith("https://")) {
            runCatching {
                fetchCustomJsonFeed(customFeedUrl.trim())
            }.onSuccess { customItems ->
                results.addAll(customItems)
                anyNetworkSuccess = true
            }.onFailure { lastErr = it }
        }

        if (results.isNotEmpty() && anyNetworkSuccess) {
            runCatching {
                cacheFile.writeText(gson.toJson(results), StandardCharsets.UTF_8)
            }
        }

        if (anyNetworkSuccess) {
            Result.success(results)
        } else {
            Result.failure(lastErr ?: IllegalStateException("Unable to reach catalog sources"))
        }
    }

    private fun fetchGithubLatest(seed: SeedRepo): ForgeItem {
        val url = "https://api.github.com/repos/${seed.repo}/releases/latest"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "BedrockCraftLauncher/3.0")
            .build()
        NetworkFactory.sharedOkHttp.newCall(req).execute().use { resp ->
            require(resp.isSuccessful) { "GitHub HTTP ${resp.code}" }
            val body = resp.body?.string() ?: throw IllegalStateException("Empty GitHub response")
            val obj = JsonParser.parseString(body).asJsonObject
            val tag = obj.get("tag_name")?.asString ?: "latest"
            val name = obj.get("name")?.asString?.takeIf { it.isNotBlank() } ?: "${seed.fallbackTitle} $tag"
            val notes = obj.get("body")?.asString?.trim().orEmpty()
            val published = obj.get("published_at")?.asString?.take(10) ?: "—"
            val htmlUrl = obj.get("html_url")?.asString ?: "https://github.com/${seed.repo}/releases"

            // Pick best downloadable Bedrock asset (.mcaddon / .mcpack / .mcworld / .zip)
            val assets = obj.getAsJsonArray("assets")
            var chosenUrl: String? = null
            var chosenName: String? = null
            var chosenSize = 0L
            var totalDownloads = 0L
            if (assets != null) {
                var bestRank = -1
                for (el in assets) {
                    val asset = el.asJsonObject
                    val aName = asset.get("name")?.asString ?: continue
                    val aUrl = asset.get("browser_download_url")?.asString ?: continue
                    val aSize = asset.get("size")?.asLong ?: 0L
                    totalDownloads += asset.get("download_count")?.asLong ?: 0L
                    val lower = aName.lowercase()
                    val rank = when {
                        lower.endsWith(".mcaddon") -> 4
                        lower.endsWith(".mcpack") -> 3
                        lower.endsWith(".mcworld") -> 2
                        lower.endsWith("-min.zip") -> 1
                        lower.endsWith(".zip") && !lower.contains("full") -> 1
                        lower.endsWith(".zip") -> 0
                        else -> -1
                    }
                    if (rank > bestRank && aUrl.startsWith("https://")) {
                        bestRank = rank
                        chosenUrl = aUrl
                        chosenName = aName
                        chosenSize = aSize
                    }
                }
            }

            return ForgeItem(
                id = seed.id,
                title = seed.fallbackTitle,
                summary = seed.fallbackSummary,
                description = buildString {
                    append(seed.fallbackSummary)
                    if (notes.isNotBlank()) {
                        append("\n\nRelease notes ($name):\n")
                        append(notes.take(1800))
                    }
                },
                author = seed.fallbackAuthor,
                version = tag.removePrefix("v"),
                mcCompatibility = seed.mcCompatibility,
                fileSizeBytes = chosenSize,
                updatedDate = published,
                category = seed.category,
                coverUrl = "https://opengraph.githubassets.com/1/${seed.repo}",
                downloadUrl = chosenUrl,
                assetFileName = chosenName,
                pageUrl = htmlUrl,
                sourceName = "GitHub Releases",
                githubRepo = seed.repo,
                isFeatured = seed.isFeatured,
                downloadCount = totalDownloads,
                licenseNote = seed.licenseNote
            )
        }
    }

    private fun fetchCustomJsonFeed(url: String): List<ForgeItem> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "BedrockCraftLauncher/3.0")
            .build()
        NetworkFactory.sharedOkHttp.newCall(req).execute().use { resp ->
            require(resp.isSuccessful) { "Feed HTTP ${resp.code}" }
            val text = resp.body?.string().orEmpty()
            val arr = JsonParser.parseString(text).asJsonArray
            return arr.mapNotNull { el ->
                runCatching {
                    val o = el.asJsonObject
                    val dl = o.get("downloadUrl")?.asString?.takeIf { it.startsWith("https://") }
                    ForgeItem(
                        id = "custom_${o.get("id")?.asString ?: return@runCatching null}",
                        title = o.get("title")?.asString ?: return@runCatching null,
                        summary = o.get("summary")?.asString.orEmpty(),
                        description = o.get("description")?.asString ?: o.get("summary")?.asString.orEmpty(),
                        author = o.get("author")?.asString ?: "Community",
                        version = o.get("version")?.asString ?: "1.0.0",
                        mcCompatibility = o.get("mcCompatibility")?.asString ?: "Bedrock",
                        fileSizeBytes = o.get("fileSizeBytes")?.asLong ?: 0L,
                        updatedDate = o.get("updatedDate")?.asString ?: "—",
                        category = runCatching { ForgeCategory.valueOf(o.get("category")?.asString ?: "OTHER") }
                            .getOrDefault(ForgeCategory.OTHER),
                        coverUrl = o.get("coverUrl")?.asString?.takeIf { it.startsWith("https://") },
                        downloadUrl = dl,
                        assetFileName = o.get("assetFileName")?.asString,
                        pageUrl = o.get("pageUrl")?.asString?.takeIf { it.startsWith("https://") } ?: dl ?: url,
                        sourceName = "Custom Feed",
                        isFeatured = o.get("isFeatured")?.asBoolean ?: false,
                        licenseNote = o.get("licenseNote")?.asString ?: "Custom feed item"
                    )
                }.getOrNull()
            }.take(50)
        }
    }

    suspend fun toggleFavorite(itemId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            favoriteDao.delete(itemId)
        } else {
            favoriteDao.upsert(ForgeFavoriteEntity(itemId = itemId, savedAt = System.currentTimeMillis()))
        }
    }
}
