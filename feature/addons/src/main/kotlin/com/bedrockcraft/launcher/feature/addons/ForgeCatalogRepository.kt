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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Real Bedrock-compatible catalog powered by verified public GitHub Releases APIs,
 * live GitHub Topic Discovery (`mcaddon`, `mcpack`, `renderdragon`), user-added
 * GitHub `owner/repo` entries, and optional user-supplied HTTPS JSON feeds.
 *
 * Note: Java CurseForge `.jar` mods cannot run on Minecraft Bedrock, CurseForge's
 * REST API requires a private developer API key, and MCPEDL blocks automated scraping.
 * Those sites are surfaced cleanly as safe external browser links instead.
 */
class ForgeCatalogRepository(
    private val context: Context,
    private val favoriteDao: ForgeFavoriteDao
) {
    private val gson = Gson()
    private val prefs by lazy {
        context.getSharedPreferences("forge_catalog_prefs", Context.MODE_PRIVATE)
    }

    private val cacheFile: File
        get() = File(context.cacheDir, "forge_catalog_cache_v2.json")

    val favoriteIds: Flow<List<String>> = favoriteDao.observeIds()

    companion object {
        private const val KEY_LAST_REFRESH_MS = "last_refresh_ms"
        private const val KEY_CUSTOM_REPOS = "custom_github_repos"
        private const val KEY_CUSTOM_FEED_URL = "custom_feed_url"
        private const val KEY_GITHUB_PROXY = "github_proxy_url"
        private const val CACHE_TTL_MS = 30L * 60L * 1000L // 30 min TTL to respect GitHub 60 req/hr limit
        private val REPO_PATTERN = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
        private const val MAX_CONCURRENT_REQUESTS = 4

        const val PROXY_GH_ORG = "https://gh-proxy.org/"
        const val SOURCE_VERIFIED_GITHUB = "GitHub Releases"
        const val SOURCE_LIVE_SEARCH = "GitHub Search"
        const val SOURCE_CUSTOM_REPO = "Custom GitHub"
        const val SOURCE_CUSTOM_FEED = "Custom Feed"

        fun wrapWithProxy(url: String, proxyBase: String): String {
            val p = proxyBase.trim()
            if (p.isBlank()) return url
            val cleanProxy = if (p.endsWith("/")) p else "$p/"
            val isGithub = url.startsWith("https://github.com/") || url.startsWith("https://raw.githubusercontent.com/")
            return if (isGithub && !url.startsWith(cleanProxy)) "$cleanProxy$url" else url
        }
    }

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

    /**
     * Verified open-source Minecraft Bedrock repositories whose latest release metadata
     * and `.mcpack`/`.mcaddon`/`.mcworld`/`.zip` download links are fetched live from `api.github.com`.
     */
    private val seedRepos = listOf(
        SeedRepo(
            id = "gh_canopy",
            repo = "ForestOfLight/Canopy",
            fallbackTitle = "Canopy (Technical Add-on)",
            fallbackSummary = "Popular open-source Bedrock add-on with technical informatics, spawn tracking, counters, and survival tools.",
            fallbackAuthor = "ForestOfLight",
            category = ForgeCategory.MODS_ADDONS,
            mcCompatibility = "1.21+ / 26.x",
            isFeatured = true,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_construct",
            repo = "ForestOfLight/Construct",
            fallbackTitle = "Construct (Building Add-on)",
            fallbackSummary = "Bedrock add-on designed to speed up and simplify survival building with helper tools.",
            fallbackAuthor = "ForestOfLight",
            category = ForgeCategory.MODS_ADDONS,
            mcCompatibility = "1.21+ / 26.x",
            isFeatured = true,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_tcvm",
            repo = "Keyyard/Minecraft-Tree-Capitator-and-Vein-Miner-Addon",
            fallbackTitle = "Tree Capitator & Vein Miner",
            fallbackSummary = "Break entire trees and ore veins at once with this survival-ready .mcaddon.",
            fallbackAuthor = "Keyyard",
            category = ForgeCategory.MODS_ADDONS,
            mcCompatibility = "1.20+ / 1.21+",
            isFeatured = true,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_bedrock_technical_rp",
            repo = "RavinMaddHatter/Bedrock-Technical-Resource-Pack",
            fallbackTitle = "Bedrock Technical Resource Pack",
            fallbackSummary = "Survival-friendly technical resource pack for designing farms with achievements enabled.",
            fallbackAuthor = "RavinMaddHatter",
            category = ForgeCategory.RESOURCE_PACKS,
            mcCompatibility = "1.20+ / 1.21+ / 26.x",
            isFeatured = true,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_zk_ui_pack",
            repo = "Zev-Kaapor/ZK_UI_Pack",
            fallbackTitle = "ZK UI Pack",
            fallbackSummary = "Clean Bedrock UI resource pack (.mcpack) improving menus, HUD, and quick controls.",
            fallbackAuthor = "Zev-Kaapor",
            category = ForgeCategory.UI_PACKS,
            mcCompatibility = "1.21+ / 26.x",
            isFeatured = true,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_notgen_mc",
            repo = "NOTGENZ/NOTGEN-MC",
            fallbackTitle = "NOTGEN Texture Pack",
            fallbackSummary = "Community Bedrock texture pack (.mcpack) shipped directly via GitHub Releases.",
            fallbackAuthor = "NOTGENZ",
            category = ForgeCategory.TEXTURE_PACKS,
            mcCompatibility = "1.21+",
            isFeatured = false,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_mastomys_shader",
            repo = "Rinloid/Mastomys_BE",
            fallbackTitle = "Mastomys Shaders BE",
            fallbackSummary = "Lightweight Bedrock shader pack (.mcpack) packaged directly for easy import.",
            fallbackAuthor = "Rinloid",
            category = ForgeCategory.SHADERS,
            mcCompatibility = "1.20+ / 1.21+",
            isFeatured = true,
            licenseNote = "Open-source GitHub release"
        ),
        SeedRepo(
            id = "gh_understudy",
            repo = "ForestOfLight/Understudy",
            fallbackTitle = "Understudy (Canopy Extension)",
            fallbackSummary = "Simulated player behavior pack extension for Canopy on Minecraft Bedrock.",
            fallbackAuthor = "ForestOfLight",
            category = ForgeCategory.BEHAVIOR_PACKS,
            mcCompatibility = "1.21+ / 26.x",
            isFeatured = false,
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
            id = "gh_void_world",
            repo = "Minecraft-Bedrock-Packs/void-world-behavior-pack",
            fallbackTitle = "Void World Pack",
            fallbackSummary = "Minimalist empty void world generator pack (.mcpack) for building and testing.",
            fallbackAuthor = "Minecraft-Bedrock-Packs",
            category = ForgeCategory.MAPS,
            mcCompatibility = "1.20+ / 1.21+",
            isFeatured = false,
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
        ),
        SeedRepo(
            id = "gh_emerald_essentials",
            repo = "CorruptedVariant/Emerald-Essentials",
            fallbackTitle = "Emerald Essentials",
            fallbackSummary = "Open-source Bedrock essentials add-on: economy, shops, homes, warps, TPA, claims, and moderation.",
            fallbackAuthor = "CorruptedVariant",
            category = ForgeCategory.MODS_ADDONS,
            mcCompatibility = "1.21+ / 26.x",
            isFeatured = false,
            licenseNote = "Open-source GitHub release (external release files)"
        ),
        SeedRepo(
            id = "gh_newb_x_shader",
            repo = "devendrn/newb-x-mcbe",
            fallbackTitle = "Newb X MCBE Shader",
            fallbackSummary = "Well-known RenderDragon shader project for Bedrock. Release downloads are linked on the project page.",
            fallbackAuthor = "devendrn",
            category = ForgeCategory.SHADERS,
            mcCompatibility = "RenderDragon / 1.21+",
            isFeatured = false,
            licenseNote = "MIT / Open-source GitHub repo"
        )
    )

    fun getCustomRepos(): List<String> {
        val raw = prefs.getString(KEY_CUSTOM_REPOS, null) ?: return emptyList()
        return raw.split('\n').map { it.trim() }.filter { REPO_PATTERN.matches(it) }.distinct()
    }

    fun addCustomRepo(input: String): Result<String> {
        val normalized = normalizeRepo(input)
            ?: return Result.failure(IllegalArgumentException("Enter owner/repo (e.g. ForestOfLight/Canopy)"))
        val current = getCustomRepos().toMutableList()
        if (current.none { it.equals(normalized, ignoreCase = true) }) {
            current.add(normalized)
            prefs.edit().putString(KEY_CUSTOM_REPOS, current.joinToString("\n")).apply()
        }
        return Result.success(normalized)
    }

    fun removeCustomRepo(repo: String) {
        val updated = getCustomRepos().filterNot { it.equals(repo.trim(), ignoreCase = true) }
        prefs.edit().putString(KEY_CUSTOM_REPOS, updated.joinToString("\n")).apply()
    }

    fun getCustomFeedUrl(): String = prefs.getString(KEY_CUSTOM_FEED_URL, "").orEmpty()

    fun setCustomFeedUrl(url: String) {
        prefs.edit().putString(KEY_CUSTOM_FEED_URL, url.trim()).apply()
    }

    fun getGithubProxyUrl(): String = prefs.getString(KEY_GITHUB_PROXY, "").orEmpty()

    fun setGithubProxyUrl(url: String) {
        prefs.edit().putString(KEY_GITHUB_PROXY, url.trim()).apply()
    }

    private fun normalizeRepo(raw: String): String? {
        val trimmed = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
        val parts = trimmed.split('/')
        if (parts.size < 2) return null
        val candidate = "${parts[0]}/${parts[1]}"
        return candidate.takeIf { REPO_PATTERN.matches(it) }
    }

    fun isCacheFresh(): Boolean {
        val last = prefs.getLong(KEY_LAST_REFRESH_MS, 0L)
        if (!cacheFile.exists() || last <= 0L) return false
        return (System.currentTimeMillis() - last) < CACHE_TTL_MS
    }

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
                description = s.fallbackSummary + "\n\nConnecting to GitHub Releases API…",
                author = s.fallbackAuthor,
                version = "Live…",
                mcCompatibility = s.mcCompatibility,
                fileSizeBytes = 0L,
                updatedDate = "GitHub",
                category = s.category,
                coverUrl = "https://opengraph.githubassets.com/1/${s.repo}",
                downloadUrl = null,
                pageUrl = "https://github.com/${s.repo}/releases",
                sourceName = SOURCE_VERIFIED_GITHUB,
                githubRepo = s.repo,
                isFeatured = s.isFeatured,
                licenseNote = s.licenseNote
            )
        }
    }

    suspend fun refreshCatalog(
        customFeedUrl: String? = getCustomFeedUrl().ifBlank { null },
        force: Boolean = false
    ): Result<List<ForgeItem>> = withContext(Dispatchers.IO) {
        if (!force && isCacheFresh()) {
            val cached = loadInitialCatalog()
            if (cached.any { it.downloadUrl != null }) {
                return@withContext Result.success(cached)
            }
        }

        val sem = Semaphore(MAX_CONCURRENT_REQUESTS)
        val customRepos = getCustomRepos()
        val allSeeds = seedRepos + customRepos.map { repo ->
            val owner = repo.substringBefore('/')
            val name = repo.substringAfter('/')
            SeedRepo(
                id = "custom_gh_${repo.lowercase().replace('/', '_')}",
                repo = repo,
                fallbackTitle = name,
                fallbackSummary = "User-connected GitHub Bedrock repository ($repo).",
                fallbackAuthor = owner,
                category = inferCategory("$name $repo"),
                mcCompatibility = "Bedrock",
                isFeatured = false,
                licenseNote = "Custom GitHub repository"
            )
        }
        val customIds = customRepos.map { "custom_gh_${it.lowercase().replace('/', '_')}" }.toSet()

        val fetched = coroutineScope {
            allSeeds.map { seed ->
                async {
                    val source = if (seed.id in customIds) SOURCE_CUSTOM_REPO else SOURCE_VERIFIED_GITHUB
                    sem.withPermit {
                        runCatching {
                            fetchGithubLatest(seed, source)
                        }.fold(
                            onSuccess = { it to true },
                            onFailure = { err ->
                                ForgeItem(
                                    id = seed.id,
                                    title = seed.fallbackTitle,
                                    summary = seed.fallbackSummary,
                                    description = "${seed.fallbackSummary}\n\nCould not fetch latest tag (${err.localizedMessage ?: err.javaClass.simpleName}). You can open the official GitHub releases page directly.",
                                    author = seed.fallbackAuthor,
                                    version = "Releases",
                                    mcCompatibility = seed.mcCompatibility,
                                    fileSizeBytes = 0L,
                                    updatedDate = "GitHub",
                                    category = seed.category,
                                    coverUrl = "https://opengraph.githubassets.com/1/${seed.repo}",
                                    pageUrl = "https://github.com/${seed.repo}/releases",
                                    sourceName = source,
                                    githubRepo = seed.repo,
                                    isFeatured = seed.isFeatured,
                                    licenseNote = seed.licenseNote
                                ) to false
                            }
                        )
                    }
                }
            }.awaitAll()
        }

        val results = fetched.map { it.first }.toMutableList()
        var anyNetworkSuccess = fetched.any { it.second }
        var lastErr: Throwable? = null

        // Preserve previously discovered live search items if offline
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
                prefs.edit().putLong(KEY_LAST_REFRESH_MS, System.currentTimeMillis()).apply()
            }
        }

        if (anyNetworkSuccess) {
            Result.success(results)
        } else {
            Result.failure(lastErr ?: IllegalStateException("GitHub API unavailable or rate-limited (60 req/hr)"))
        }
    }

    /**
     * Live discovery search across public GitHub Bedrock repositories (topics: mcaddon / mcpack).
     * Resolves direct `.mcaddon`/`.mcpack`/`.mcworld`/`.zip` release assets for the top matches.
     */
    suspend fun searchGithubBedrock(query: String): Result<List<ForgeItem>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val encodedQuery = if (clean.isEmpty()) {
            URLEncoder.encode("topic:mcaddon OR topic:mcpack stars:>2", "UTF-8")
        } else {
            URLEncoder.encode("$clean minecraft bedrock (mcpack OR mcaddon OR addon OR resource pack)", "UTF-8")
        }
        val url = "https://api.github.com/search/repositories?q=$encodedQuery&sort=stars&order=desc&per_page=8"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "BedrockCraftLauncher/3.0.2")
            .build()

        runCatching {
            val discovered = NetworkFactory.sharedOkHttp.newCall(req).execute().use { resp ->
                require(resp.isSuccessful) { "GitHub Search HTTP ${resp.code}" }
                val body = resp.body?.string().orEmpty()
                val root = JsonParser.parseString(body).asJsonObject
                val items = root.getAsJsonArray("items") ?: return@use emptyList<SeedRepo>()
                val existingRepos = seedRepos.map { it.repo.lowercase() }.toSet()
                items.mapNotNull { el ->
                    val o = el.asJsonObject
                    val fullName = o.get("full_name")?.asString ?: return@mapNotNull null
                    if (fullName.lowercase() in existingRepos) return@mapNotNull null
                    val desc = o.get("description")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                    val stars = o.get("stargazers_count")?.asInt ?: 0
                    val owner = o.getAsJsonObject("owner")?.get("login")?.asString ?: fullName.substringBefore('/')
                    val repoTitle = o.get("name")?.asString ?: fullName.substringAfter('/')
                    SeedRepo(
                        id = "ghs_${fullName.lowercase().replace('/', '_')}",
                        repo = fullName,
                        fallbackTitle = repoTitle.replace('-', ' ').replace('_', ' '),
                        fallbackSummary = if (desc.isNotBlank()) "$desc (★$stars)" else "Live GitHub Bedrock result (★$stars).",
                        fallbackAuthor = owner,
                        category = inferCategory("$repoTitle $desc"),
                        mcCompatibility = "Bedrock",
                        isFeatured = false,
                        licenseNote = "GitHub public repository"
                    )
                }
            }

            // Resolve latest release asset for top results in parallel (bounded)
            val sem = Semaphore(3)
            coroutineScope {
                discovered.map { seed ->
                    async {
                        sem.withPermit {
                            runCatching {
                                fetchGithubLatest(seed, SOURCE_LIVE_SEARCH)
                            }.getOrElse {
                                ForgeItem(
                                    id = seed.id,
                                    title = seed.fallbackTitle,
                                    summary = seed.fallbackSummary,
                                    description = "${seed.fallbackSummary}\n\nOpen the repository page on GitHub to view releases or source files.",
                                    author = seed.fallbackAuthor,
                                    version = "Repo",
                                    mcCompatibility = seed.mcCompatibility,
                                    fileSizeBytes = 0L,
                                    updatedDate = "Live",
                                    category = seed.category,
                                    coverUrl = "https://opengraph.githubassets.com/1/${seed.repo}",
                                    downloadUrl = null,
                                    pageUrl = "https://github.com/${seed.repo}",
                                    sourceName = SOURCE_LIVE_SEARCH,
                                    githubRepo = seed.repo,
                                    isFeatured = false,
                                    licenseNote = seed.licenseNote
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun fetchGithubLatest(seed: SeedRepo, sourceName: String): ForgeItem {
        val url = "https://api.github.com/repos/${seed.repo}/releases/latest"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "BedrockCraftLauncher/3.0.2")
            .build()
        NetworkFactory.sharedOkHttp.newCall(req).execute().use { resp ->
            require(resp.isSuccessful) { "GitHub HTTP ${resp.code}" }
            val body = resp.body?.string() ?: throw IllegalStateException("Empty GitHub response")
            val obj = JsonParser.parseString(body).asJsonObject
            val tag = obj.get("tag_name")?.asString ?: "latest"
            val name = obj.get("name")?.asString?.takeIf { it.isNotBlank() } ?: "${seed.fallbackTitle} $tag"
            val notes = obj.get("body")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
            val published = obj.get("published_at")?.asString?.take(10) ?: "—"
            val htmlUrl = obj.get("html_url")?.asString ?: "https://github.com/${seed.repo}/releases"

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
                    } else if (chosenUrl == null) {
                        append("\n\nNo direct .mcpack/.mcaddon asset is attached to this latest tag. Tap Open Releases to download from the project page.")
                    }
                },
                author = seed.fallbackAuthor,
                version = tag.removePrefix("v"),
                mcCompatibility = seed.mcCompatibility,
                fileSizeBytes = chosenSize,
                updatedDate = published,
                category = seed.category,
                coverUrl = "https://opengraph.githubassets.com/1/${seed.repo}",
                downloadUrl = chosenUrl?.let { wrapWithProxy(it, getGithubProxyUrl()) },
                assetFileName = chosenName,
                pageUrl = htmlUrl,
                sourceName = sourceName,
                githubRepo = seed.repo,
                isFeatured = seed.isFeatured,
                downloadCount = totalDownloads,
                licenseNote = seed.licenseNote
            )
        }
    }

    private fun inferCategory(text: String): ForgeCategory {
        val lower = text.lowercase()
        return when {
            lower.contains("shader") || lower.contains("renderdragon") || lower.contains("vibrant") -> ForgeCategory.SHADERS
            lower.contains("ui") || lower.contains("hud") -> ForgeCategory.UI_PACKS
            lower.contains("skin") -> ForgeCategory.SKINS
            lower.contains("sound") || lower.contains("audio") || lower.contains("music") -> ForgeCategory.SOUNDS
            lower.contains("map") || lower.contains("world") || lower.contains("void") -> ForgeCategory.MAPS
            lower.contains("texture") -> ForgeCategory.TEXTURE_PACKS
            lower.contains("resource") -> ForgeCategory.RESOURCE_PACKS
            lower.contains("behavior") || lower.contains("script") -> ForgeCategory.BEHAVIOR_PACKS
            lower.contains("addon") || lower.contains("mcaddon") || lower.contains("mod") -> ForgeCategory.MODS_ADDONS
            else -> ForgeCategory.OTHER
        }
    }

    private fun fetchCustomJsonFeed(url: String): List<ForgeItem> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "BedrockCraftLauncher/3.0.2")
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
                        sourceName = SOURCE_CUSTOM_FEED,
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
