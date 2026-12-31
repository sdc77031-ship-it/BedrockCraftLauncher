package com.bedrockcraft.launcher.core.common

import android.content.Context
import android.net.Uri
import com.bedrockcraft.launcher.core.model.CustomThemeTokens
import com.bedrockcraft.launcher.core.model.InstalledPlugin
import com.bedrockcraft.launcher.core.model.LauncherPluginType
import com.bedrockcraft.launcher.core.model.PluginCatalogItem
import com.bedrockcraft.launcher.core.model.PluginManifest
import com.bedrockcraft.launcher.core.model.PluginMenuActionSpec
import com.bedrockcraft.launcher.core.model.PluginPermission
import com.bedrockcraft.launcher.core.model.PluginWidgetSpec
import com.bedrockcraft.launcher.core.model.SUPPORTED_PLUGIN_API_VERSION
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Hardened declarative Corn Plugin Manager (`.cornplug`, API v1).
 *
 * Security & crash-isolation guarantees:
 * - Declarative JSON manifests ONLY — zero DEX/JAR/native code execution.
 * - Thread-safe `@Synchronized` atomic persistence (temp file + fallback + backup).
 * - Constructor-based null-safe sanitization for all Gson-deserialized objects (zero Kotlin NPEs).
 * - Strict schema validation (id regex, API version, path traversal guard, HTTPS URLs).
 * - Error journal + crash counter + global Safe Mode toggle ("launch without plugins").
 */
object PluginStore {
    const val PLUGIN_EXTENSION = ".cornplug"
    const val MAX_MANIFEST_BYTES = 256 * 1024

    private const val PLUGINS_FILE = "launcher_plugins_v1.json"
    private const val CUSTOM_THEMES_FILE = "custom_themes_v1.json"
    private const val ACTIVE_THEME_FILE = "active_theme_id.txt"
    private const val ERROR_LOG_FILE = "plugin_error_log.txt"
    private const val SAFE_MODE_FILE = "plugin_safe_mode.txt"

    private val lock = Any()
    private val ID_REGEX = Regex("^[a-zA-Z0-9._-]{2,64}$")
    private val HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val ALLOWED_ROUTES = setOf(
        "versions", "forge", "addons", "plugins", "settings", "performance",
        "appearance", "hud_editor", "virtual_keys", "diagnostics",
        "worlds", "servers", "quick_launch", "xbox_accounts"
    )
    private val ALLOWED_ACTIONS = setOf(
        "open_forge", "open_settings", "open_performance", "open_appearance",
        "open_hud_editor", "open_virtual_keys", "reset_cps", "toggle_timer", "toggle_hud"
    )
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun builtinCatalog(): List<PluginCatalogItem> = listOf(
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "corn.sample.welcome",
                name = "Corn Gold Sample",
                version = "1.1.0",
                apiVersion = 1,
                author = "SeamedCorn17140",
                description = "Эталонный плагин .cornplug: тема Corn Gold, баннер, виджет и быстрые действия в игре.",
                type = LauncherPluginType.WIDGET,
                permissions = listOf(PluginPermission.HOME_WIDGET, PluginPermission.QUICK_MENU, PluginPermission.THEME_OVERRIDE),
                iconHex = "#C9943A",
                homeBannerText = "Кукурузный Лаунчер • Corn Gold активен",
                themeTokens = CustomThemeTokens(
                    id = "corn_gold_dark",
                    name = "Corn Gold Dark",
                    primaryHex = "#C9943A",
                    secondaryHex = "#949AA6",
                    bgHex = "#0E0F11",
                    surfaceHex = "#16181B",
                    surfaceHighHex = "#1F2227",
                    textHex = "#E6E8EC",
                    mutedTextHex = "#949AA6",
                    outlineHex = "#2C3037",
                    cornerRadiusDp = 8,
                    isDark = true
                ),
                extraWidgets = listOf(
                    PluginWidgetSpec("w_corn_forge", "Forge & Аддоны", "Каталог дополнений и ресурс-паков.", "#C9943A", "forge")
                ),
                quickMenuActions = listOf(
                    PluginMenuActionSpec("qa_corn_cps", "Reset CPS", "reset_cps"),
                    PluginMenuActionSpec("qa_corn_timer", "Timer Toggle", "toggle_timer")
                )
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "corn.preset.pvp_compact",
                name = "Corn PvP Quick Bar",
                version = "1.1.0",
                apiVersion = 1,
                author = "SeamedCorn17140",
                description = "Быстрые действия для PvP (сброс CPS, таймер, HUD) и переход к производительности.",
                type = LauncherPluginType.MENU,
                permissions = listOf(PluginPermission.HOME_WIDGET, PluginPermission.QUICK_MENU, PluginPermission.HUD_PRESET),
                iconHex = "#C9943A",
                hudPresetName = "PvP",
                homeBannerText = "PvP Quick Bar активен",
                extraWidgets = listOf(
                    PluginWidgetSpec("w_pvp_perf", "PvP Профиль", "Производительность и пресеты options.txt.", "#C9943A", "performance"),
                    PluginWidgetSpec("w_pvp_keys", "Виртуальные клавиши", "Раскладка кнопок для PvP.", "#949AA6", "virtual_keys")
                ),
                quickMenuActions = listOf(
                    PluginMenuActionSpec("qa_pvp_cps", "Reset CPS", "reset_cps"),
                    PluginMenuActionSpec("qa_pvp_timer", "Timer Toggle", "toggle_timer"),
                    PluginMenuActionSpec("qa_pvp_hud", "Toggle HUD", "toggle_hud")
                )
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "corn.theme.obsidian_mono",
                name = "Obsidian Mono Theme",
                version = "1.0.0",
                apiVersion = 1,
                author = "Corn Launcher",
                description = "Максимально сдержанная монохромная тёмная тема с малыми скруглениями 6dp.",
                type = LauncherPluginType.THEME,
                permissions = listOf(PluginPermission.THEME_OVERRIDE, PluginPermission.HOME_WIDGET),
                iconHex = "#949AA6",
                themeTokens = CustomThemeTokens(
                    id = "obsidian_mono",
                    name = "Obsidian Mono",
                    primaryHex = "#D0D4DC",
                    secondaryHex = "#7E8594",
                    bgHex = "#0A0B0D",
                    surfaceHex = "#121417",
                    surfaceHighHex = "#1A1D22",
                    textHex = "#E6E8EC",
                    mutedTextHex = "#8B919E",
                    outlineHex = "#262A32",
                    cornerRadiusDp = 6,
                    isDark = true
                ),
                extraWidgets = listOf(
                    PluginWidgetSpec("w_obs_appearance", "Оформление", "Настройка фонов, цветов и скруглений.", "#949AA6", "appearance")
                )
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.theme.graphite_slate",
                name = "Graphite Slate Theme",
                version = "1.1.0",
                apiVersion = 1,
                author = "Corn Launcher",
                description = "Нейтральная графитовая тема с минимальным контрастным акцентом.",
                type = LauncherPluginType.THEME,
                permissions = listOf(PluginPermission.THEME_OVERRIDE),
                iconHex = "#7A8CA5",
                themeTokens = CustomThemeTokens(
                    id = "graphite_slate",
                    name = "Graphite Slate",
                    primaryHex = "#7A8CA5",
                    secondaryHex = "#5A6577",
                    bgHex = "#0D0E11",
                    surfaceHex = "#14161A",
                    surfaceHighHex = "#1B1E24",
                    textHex = "#E5E7EB",
                    mutedTextHex = "#9299A6",
                    outlineHex = "#252932",
                    cornerRadiusDp = 6,
                    isDark = true
                )
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.utility.perf_tip",
                name = "Device Diagnostics Widget",
                version = "1.0.0",
                apiVersion = 1,
                author = "Corn Launcher",
                description = "Быстрый переход к мониторингу RAM, CPU и профилям options.txt для слабых устройств.",
                type = LauncherPluginType.UTILITY,
                permissions = listOf(PluginPermission.HOME_WIDGET, PluginPermission.READ_SYSTEM_METRICS),
                iconHex = "#C48F3B",
                extraWidgets = listOf(
                    PluginWidgetSpec("w_perf_diag", "Диагностика", "Реальные показатели RAM, heap и options.txt.", "#C48F3B", "performance")
                )
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.integration.mojang_samples",
                name = "Mojang Samples Feed",
                version = "1.0.0",
                apiVersion = 1,
                author = "Corn Launcher",
                description = "Ссылка на официальный публичный репозиторий Mojang/bedrock-samples.",
                type = LauncherPluginType.INTEGRATION,
                permissions = listOf(PluginPermission.CATALOG_FEED),
                iconHex = "#6B8EAE",
                catalogFeedUrl = "https://api.github.com/repos/Mojang/bedrock-samples/releases/latest"
            ),
            sizeLabel = "1 KB"
        )
    )

    // ---- Thread-safe atomic file helpers ----

    private fun writeAtomic(file: File, content: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.${Thread.currentThread().id}.tmp")
        val bak = File(file.parentFile, "${file.name}.bak")
        tmp.writeText(content, StandardCharsets.UTF_8)
        if (file.exists()) {
            runCatching { file.copyTo(bak, overwrite = true) }
        }
        if (!tmp.renameTo(file)) {
            file.writeText(content, StandardCharsets.UTF_8)
            tmp.delete()
        }
    }

    private fun sanitizeHex(raw: String?, fallback: String): String {
        val clean = raw?.trim().orEmpty()
        return if (HEX_REGEX.matches(clean)) clean.uppercase(Locale.ROOT) else fallback
    }

    // ---- Null-safe constructor-based sanitizers (prevents Gson Kotlin NPEs) ----

    @Suppress("USELESS_ELVIS", "SENSELESS_COMPARISON")
    fun sanitizeTheme(raw: CustomThemeTokens): CustomThemeTokens {
        val safeId = (raw.id as String?)?.trim()?.takeIf { it.isNotBlank() } ?: "custom_theme"
        val safeName = (raw.name as String?)?.trim()?.take(40)?.takeIf { it.isNotBlank() } ?: "Custom Theme"
        return CustomThemeTokens(
            id = safeId,
            name = safeName,
            primaryHex = sanitizeHex(raw.primaryHex as String?, "#D4A03E"),
            secondaryHex = sanitizeHex(raw.secondaryHex as String?, "#8C93A0"),
            bgHex = sanitizeHex(raw.bgHex as String?, "#0E0F12"),
            surfaceHex = sanitizeHex(raw.surfaceHex as String?, "#15171B"),
            surfaceHighHex = sanitizeHex(raw.surfaceHighHex as String?, "#1C1F25"),
            textHex = sanitizeHex(raw.textHex as String?, "#E8EAEE"),
            mutedTextHex = sanitizeHex(raw.mutedTextHex as String?, "#969CA8"),
            outlineHex = sanitizeHex(raw.outlineHex as String?, "#262A32"),
            cornerRadiusDp = (if (raw.cornerRadiusDp <= 0) 6 else raw.cornerRadiusDp).coerceIn(2, 16),
            isDark = raw.isDark
        )
    }

    @Suppress("USELESS_ELVIS", "SENSELESS_COMPARISON")
    fun validateManifest(raw: PluginManifest): Result<PluginManifest> = runCatching {
        val id = (raw.id as String?)?.trim().orEmpty()
        require(id.isNotBlank() && ID_REGEX.matches(id)) {
            "Некорректный id плагина '$id' (допустимы a-z, 0-9, '.', '_', '-', 2–64 символа)"
        }
        require(!id.contains("..") && !id.contains('/') && !id.contains('\\')) {
            "Запрещённый путь в id плагина"
        }
        val name = (raw.name as String?)?.trim().orEmpty()
        require(name.isNotBlank() && name.length <= 60) { "Некорректное название плагина (1–60 символов)" }
        val version = (raw.version as String?)?.trim().orEmpty()
        require(version.isNotBlank() && version.length <= 24) { "Некорректная версия плагина" }
        require(raw.apiVersion == SUPPORTED_PLUGIN_API_VERSION) {
            "Несовместимая версия API v${raw.apiVersion} (лаунчер поддерживает API v$SUPPORTED_PLUGIN_API_VERSION)"
        }
        val entry = (raw.entryPoint as String?)?.trim()?.takeIf { it.isNotBlank() }
        if (entry != null) {
            require(!entry.contains("..") && !entry.startsWith('/') && !entry.contains('\\')) {
                "Обнаружен небезопасный путь entryPoint"
            }
        }
        val feedUrl = (raw.catalogFeedUrl as String?)?.trim()?.takeIf { it.isNotBlank() }
        if (feedUrl != null) {
            require(feedUrl.startsWith("https://")) { "URL каталога обязан использовать HTTPS" }
        }
        val homeUrl = (raw.homepageUrl as String?)?.trim()?.takeIf { it.isNotBlank() }
        if (homeUrl != null) {
            require(homeUrl.startsWith("https://")) { "homepageUrl обязан использовать HTTPS" }
        }
        val safeDeps = (raw.dependencies as List<String>?)
            ?.filterNotNull()
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.onEach { dep -> require(ID_REGEX.matches(dep)) { "Некорректная зависимость: $dep" } }
            ?.distinct()
            ?.take(8)
            ?: emptyList()
        val safeType = (raw.type as LauncherPluginType?) ?: LauncherPluginType.WIDGET
        val safeAuthor = (raw.author as String?)?.trim()?.take(48)?.ifBlank { "Unknown" } ?: "Unknown"
        val safeDesc = (raw.description as String?)?.trim()?.take(280).orEmpty()
        val safeMinVer = (raw.minLauncherVersion as String?)?.trim()?.take(24)?.ifBlank { "3.0.0" } ?: "3.0.0"
        val safePerms = (raw.permissions as List<PluginPermission>?)?.filterNotNull()?.distinct() ?: emptyList()
        val safeWidgets = (raw.extraWidgets as List<PluginWidgetSpec>?)
            ?.filterNotNull()
            ?.take(4)
            ?.mapIndexed { idx, w ->
                val route = (w.targetRoute as String?)?.trim()?.lowercase(Locale.ROOT)?.takeIf { it in ALLOWED_ROUTES }
                PluginWidgetSpec(
                    id = (w.id as String?)?.trim()?.takeIf { it.isNotBlank() } ?: "w_$idx",
                    title = (w.title as String?)?.trim()?.take(48)?.ifBlank { "Widget" } ?: "Widget",
                    body = (w.body as String?)?.trim()?.take(140).orEmpty(),
                    accentHex = sanitizeHex(w.accentHex as String?, "#D4A03E"),
                    targetRoute = route
                )
            } ?: emptyList()
        val safeActions = (raw.quickMenuActions as List<PluginMenuActionSpec>?)
            ?.filterNotNull()
            ?.take(6)
            ?.mapIndexedNotNull { idx, a ->
                val act = (a.action as String?)?.trim()?.lowercase(Locale.ROOT).orEmpty()
                if (act !in ALLOWED_ACTIONS) return@mapIndexedNotNull null
                PluginMenuActionSpec(
                    id = (a.id as String?)?.trim()?.takeIf { it.isNotBlank() } ?: "qa_$idx",
                    label = (a.label as String?)?.trim()?.take(28)?.ifBlank { act } ?: act,
                    action = act
                )
            } ?: emptyList()
        val safeTheme = (raw.themeTokens as CustomThemeTokens?)?.let { sanitizeTheme(it) }

        PluginManifest(
            id = id,
            name = name,
            version = version,
            apiVersion = raw.apiVersion,
            author = safeAuthor,
            description = safeDesc,
            type = safeType,
            permissions = safePerms,
            iconHex = sanitizeHex(raw.iconHex as String?, "#D4A03E"),
            minLauncherVersion = safeMinVer,
            homepageUrl = homeUrl,
            themeTokens = safeTheme,
            homeBannerText = (raw.homeBannerText as String?)?.trim()?.take(96)?.ifBlank { null },
            extraWidgets = safeWidgets,
            quickMenuActions = safeActions,
            catalogFeedUrl = feedUrl,
            hudPresetName = (raw.hudPresetName as String?)?.trim()?.take(32)?.ifBlank { null },
            entryPoint = entry,
            dependencies = safeDeps
        )
    }

    fun validateTheme(theme: CustomThemeTokens): Result<CustomThemeTokens> = runCatching {
        val safeId = (theme.id as String?)?.trim().orEmpty()
        val safeName = (theme.name as String?)?.trim().orEmpty()
        require(safeId.isNotBlank()) { "Theme id is required" }
        require(safeName.isNotBlank() && safeName.length <= 40) { "Theme name is required (max 40 chars)" }
        sanitizeTheme(theme)
    }

    @Suppress("USELESS_ELVIS", "SENSELESS_COMPARISON")
    private fun sanitizeInstalled(raw: InstalledPlugin): InstalledPlugin? {
        val rawManifest = raw.manifest as PluginManifest? ?: return null
        val validManifest = validateManifest(rawManifest).getOrNull() ?: return null
        val safeGranted = (raw.grantedPermissions as Set<PluginPermission>?)
            ?.filterNotNull()
            ?.intersect(validManifest.permissions.toSet())
            ?: emptySet()
        return InstalledPlugin(
            manifest = validManifest,
            enabled = raw.enabled && !raw.safeModeDisabled,
            grantedPermissions = safeGranted,
            source = (raw.source as String?)?.takeIf { it.isNotBlank() } ?: "local_import",
            installedAt = if (raw.installedAt <= 0L) System.currentTimeMillis() else raw.installedAt,
            lastError = raw.lastError,
            crashCount = raw.crashCount.coerceAtLeast(0),
            safeModeDisabled = raw.safeModeDisabled,
            latestVersion = raw.latestVersion
        )
    }

    // ---- Installed plugin store ----

    fun loadInstalled(context: Context): List<InstalledPlugin> = synchronized(lock) {
        val appCtx = context.applicationContext
        val file = File(appCtx.filesDir, PLUGINS_FILE)
        val bak = File(appCtx.filesDir, "$PLUGINS_FILE.bak")
        if (!file.exists() && !bak.exists()) return emptyList()

        fun readFile(target: File): List<InstalledPlugin>? = runCatching {
            if (!target.exists()) return@runCatching null
            val type = object : TypeToken<List<InstalledPlugin>>() {}.type
            gson.fromJson<List<InstalledPlugin>>(target.readText(StandardCharsets.UTF_8), type)
                ?.filterNotNull()
                ?.mapNotNull { sanitizeInstalled(it) }
        }.onFailure { err ->
            appendErrorLog(appCtx, "system", "load_installed", err.message ?: "Corrupted plugins JSON", err)
        }.getOrNull()

        return readFile(file) ?: readFile(bak) ?: emptyList()
    }

    fun saveInstalled(context: Context, list: List<InstalledPlugin>) = synchronized(lock) {
        val appCtx = context.applicationContext
        val file = File(appCtx.filesDir, PLUGINS_FILE)
        val clean = list.mapNotNull { sanitizeInstalled(it) }
        writeAtomic(file, gson.toJson(clean))
    }

    fun installFromCatalog(context: Context, manifest: PluginManifest): Result<List<InstalledPlugin>> = runCatching {
        val valid = validateManifest(manifest).getOrThrow()
        synchronized(lock) {
            val list = loadInstalled(context).toMutableList()
            val idx = list.indexOfFirst { it.manifest.id == valid.id }
            val entry = InstalledPlugin(
                manifest = valid,
                enabled = true,
                grantedPermissions = valid.permissions.toSet(),
                source = "catalog",
                installedAt = System.currentTimeMillis(),
                crashCount = 0,
                safeModeDisabled = false
            )
            if (idx >= 0) list[idx] = entry else list.add(entry)
            saveInstalled(context, list)
            list
        }
    }

    fun installBuiltManifest(context: Context, manifest: PluginManifest, enableNow: Boolean = true): Result<InstalledPlugin> = runCatching {
        val valid = validateManifest(manifest).getOrThrow()
        synchronized(lock) {
            val entry = InstalledPlugin(
                manifest = valid,
                enabled = enableNow,
                grantedPermissions = if (enableNow) valid.permissions.toSet() else emptySet(),
                source = "builder",
                installedAt = System.currentTimeMillis(),
                crashCount = 0,
                safeModeDisabled = false
            )
            val list = loadInstalled(context).toMutableList()
            val idx = list.indexOfFirst { it.manifest.id == valid.id }
            if (idx >= 0) list[idx] = entry else list.add(entry)
            saveInstalled(context, list)
            entry
        }
    }

    fun importFromJsonString(
        context: Context,
        rawJson: String,
        source: String = "json_paste"
    ): Result<InstalledPlugin> = runCatching {
        val appCtx = context.applicationContext
        val bytes = rawJson.toByteArray(StandardCharsets.UTF_8)
        require(bytes.isNotEmpty()) { "Пустой JSON-манифест" }
        require(bytes.size <= MAX_MANIFEST_BYTES) { "Манифест плагина превышает лимит 256 KB" }
        val trimmed = rawJson.trimStart('\uFEFF').trim()
        require(trimmed.startsWith("{")) {
            "Поддерживаются только декларативные JSON-плагины ($PLUGIN_EXTENSION / .bclplugin.json / .json)"
        }
        val parsed = gson.fromJson(trimmed, PluginManifest::class.java)
            ?: throw IllegalArgumentException("Повреждённый JSON плагина")
        val valid = validateManifest(parsed).getOrThrow()

        synchronized(lock) {
            val existing = loadInstalled(appCtx).toMutableList()
            val installedIds = existing.map { it.manifest.id }.toSet()
            val missingDeps = valid.dependencies.filter { it !in installedIds }
            val installed = InstalledPlugin(
                manifest = valid,
                enabled = false, // Disabled until user reviews & grants permissions
                grantedPermissions = emptySet(),
                source = source,
                installedAt = System.currentTimeMillis(),
                lastError = if (missingDeps.isNotEmpty()) "Не установлены зависимости: ${missingDeps.joinToString()}" else null
            )
            val idx = existing.indexOfFirst { it.manifest.id == valid.id }
            if (idx >= 0) existing[idx] = installed else existing.add(installed)
            saveInstalled(appCtx, existing)
            installed
        }
    }.onFailure { err ->
        appendErrorLog(context.applicationContext, "import", source, err.message ?: "Import failed", err)
    }

    fun importFromUrl(context: Context, rawUrl: String): Result<InstalledPlugin> = runCatching {
        val cleanUrl = rawUrl.trim()
        require(cleanUrl.startsWith("https://")) { "URL плагина обязан начинаться с https://" }
        val conn = (java.net.URL(cleanUrl).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("User-Agent", "CornLauncher-PluginManager/1.0")
        }
        try {
            val code = conn.responseCode
            val targetConn = if (code in 301..308) {
                val loc = conn.getHeaderField("Location").orEmpty()
                require(loc.startsWith("https://")) { "Редирект на небезопасный URL отклонён" }
                conn.disconnect()
                (java.net.URL(loc).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "CornLauncher-PluginManager/1.0")
                }
            } else conn
            try {
                val finalCode = targetConn.responseCode
                require(finalCode in 200..299) { "HTTP $finalCode при загрузке плагина" }
                val bytes = targetConn.inputStream.use { ins ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val read = ins.read(buf)
                        if (read <= 0) break
                        total += read
                        require(total <= MAX_MANIFEST_BYTES) { "Файл по URL превышает лимит 256 KB" }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                val text = String(bytes, StandardCharsets.UTF_8)
                importFromJsonString(context, text, "url_import").getOrThrow()
            } finally {
                if (targetConn !== conn) targetConn.disconnect()
            }
        } finally {
            conn.disconnect()
        }
    }

    fun importFromUri(context: Context, uri: Uri): Result<InstalledPlugin> = runCatching {
        val appCtx = context.applicationContext
        val raw = appCtx.contentResolver.openInputStream(uri)?.use { ins ->
            val bytes = ins.readBytes()
            require(bytes.isNotEmpty()) { "Выбран пустой файл" }
            require(bytes.size <= MAX_MANIFEST_BYTES) { "Манифест плагина превышает лимит 256 KB" }
            String(bytes, StandardCharsets.UTF_8)
        } ?: throw IllegalStateException("Не удалось прочитать выбранный файл")
        importFromJsonString(appCtx, raw, "local_import").getOrThrow()
    }.onFailure { err ->
        appendErrorLog(context.applicationContext, "import", "import_uri", err.message ?: "Import failed", err)
    }

    fun toggleEnabled(context: Context, pluginId: String, enabled: Boolean): List<InstalledPlugin> = synchronized(lock) {
        val list = loadInstalled(context).map {
            if (it.manifest.id == pluginId) {
                InstalledPlugin(
                    manifest = it.manifest,
                    enabled = enabled,
                    grantedPermissions = it.grantedPermissions,
                    source = it.source,
                    installedAt = it.installedAt,
                    lastError = if (enabled) null else it.lastError,
                    crashCount = if (enabled) 0 else it.crashCount,
                    safeModeDisabled = false,
                    latestVersion = it.latestVersion
                )
            } else it
        }
        saveInstalled(context, list)
        list
    }

    fun updatePermission(
        context: Context,
        pluginId: String,
        permission: PluginPermission,
        granted: Boolean
    ): List<InstalledPlugin> = synchronized(lock) {
        val list = loadInstalled(context).map { p ->
            if (p.manifest.id == pluginId) {
                val set = p.grantedPermissions.toMutableSet()
                if (granted) set.add(permission) else set.remove(permission)
                p.copy(grantedPermissions = set)
            } else p
        }
        saveInstalled(context, list)
        list
    }

    fun recordErrorAndDisable(
        context: Context,
        pluginId: String,
        error: String,
        stage: String = "runtime",
        throwable: Throwable? = null
    ): List<InstalledPlugin> = synchronized(lock) {
        appendErrorLog(context.applicationContext, pluginId, stage, error, throwable)
        val list = loadInstalled(context).map { p ->
            if (p.manifest.id == pluginId) {
                p.copy(
                    enabled = false,
                    safeModeDisabled = true,
                    crashCount = p.crashCount + 1,
                    lastError = error.take(240)
                )
            } else p
        }
        saveInstalled(context, list)
        list
    }

    fun uninstall(context: Context, pluginId: String): List<InstalledPlugin> = synchronized(lock) {
        val list = loadInstalled(context).filterNot { it.manifest.id == pluginId }
        saveInstalled(context, list)
        list
    }

    fun exportManifestJson(manifest: PluginManifest): String = gson.toJson(validateManifest(manifest).getOrThrow())

    // ---- Global Safe Mode & Persistent Error Journal ----

    fun isSafeMode(context: Context): Boolean = synchronized(lock) {
        runCatching {
            File(context.applicationContext.filesDir, SAFE_MODE_FILE).exists()
        }.getOrDefault(false)
    }

    fun setSafeMode(context: Context, enabled: Boolean) = synchronized(lock) {
        val f = File(context.applicationContext.filesDir, SAFE_MODE_FILE)
        if (enabled) runCatching { f.writeText("1", StandardCharsets.UTF_8) }
        else runCatching { f.delete() }
    }

    fun appendErrorLog(
        context: Context,
        pluginId: String,
        stage: String,
        message: String,
        throwable: Throwable? = null
    ) = synchronized(lock) {
        runCatching {
            val f = File(context.applicationContext.filesDir, ERROR_LOG_FILE)
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val trace = throwable?.stackTraceToString()?.take(600)?.let { "\n$it" }.orEmpty()
            val entry = "[$ts] plugin=$pluginId stage=$stage error=$message$trace\n---\n"
            val existing = if (f.exists()) f.readText(StandardCharsets.UTF_8).takeLast(12_000) else ""
            f.writeText(existing + entry, StandardCharsets.UTF_8)
        }
    }

    fun readErrorLog(context: Context): String = synchronized(lock) {
        runCatching {
            val f = File(context.applicationContext.filesDir, ERROR_LOG_FILE)
            if (f.exists()) f.readText(StandardCharsets.UTF_8) else ""
        }.getOrDefault("")
    }

    fun clearErrorLog(context: Context) = synchronized(lock) {
        runCatching { File(context.applicationContext.filesDir, ERROR_LOG_FILE).delete() }
    }

    // ---- Custom Theme Builder Persistence ----

    fun loadCustomThemes(context: Context): List<CustomThemeTokens> = synchronized(lock) {
        val file = File(context.applicationContext.filesDir, CUSTOM_THEMES_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<CustomThemeTokens>>() {}.type
            gson.fromJson<List<CustomThemeTokens>>(file.readText(StandardCharsets.UTF_8), type)
                ?.filterNotNull()
                ?.map { sanitizeTheme(it) }
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun saveCustomTheme(context: Context, theme: CustomThemeTokens): Result<List<CustomThemeTokens>> = runCatching {
        val valid = validateTheme(theme).getOrThrow()
        synchronized(lock) {
            val list = loadCustomThemes(context).toMutableList()
            val idx = list.indexOfFirst { it.id == valid.id }
            if (idx >= 0) list[idx] = valid else list.add(valid)
            writeAtomic(File(context.applicationContext.filesDir, CUSTOM_THEMES_FILE), gson.toJson(list))
            list
        }
    }

    fun deleteCustomTheme(context: Context, themeId: String): List<CustomThemeTokens> = synchronized(lock) {
        val list = loadCustomThemes(context).filterNot { it.id == themeId }
        writeAtomic(File(context.applicationContext.filesDir, CUSTOM_THEMES_FILE), gson.toJson(list))
        if (readActiveThemeId(context) == themeId) {
            saveActiveThemeId(context, null)
        }
        list
    }

    fun readActiveThemeId(context: Context): String? = synchronized(lock) {
        runCatching {
            val f = File(context.applicationContext.filesDir, ACTIVE_THEME_FILE)
            if (f.exists()) f.readText(StandardCharsets.UTF_8).trim().ifBlank { null } else null
        }.getOrNull()
    }

    fun saveActiveThemeId(context: Context, themeId: String?) = synchronized(lock) {
        val f = File(context.applicationContext.filesDir, ACTIVE_THEME_FILE)
        if (themeId.isNullOrBlank()) f.delete() else f.writeText(themeId.trim(), StandardCharsets.UTF_8)
    }

    fun exportThemeAsPluginJson(theme: CustomThemeTokens): String {
        val clean = sanitizeTheme(theme)
        val manifest = PluginManifest(
            id = "custom.theme.${clean.id.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_")}",
            name = "${clean.name} Theme",
            version = "1.0.0",
            apiVersion = SUPPORTED_PLUGIN_API_VERSION,
            author = "User",
            description = "Custom Corn Launcher theme exported from Theme Builder.",
            type = LauncherPluginType.THEME,
            permissions = listOf(PluginPermission.THEME_OVERRIDE),
            iconHex = clean.primaryHex,
            themeTokens = clean
        )
        return gson.toJson(manifest)
    }
}
