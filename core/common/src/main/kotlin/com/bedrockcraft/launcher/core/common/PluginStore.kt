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

/**
 * Safe declarative Launcher Plugin Manager (API v1).
 *
 * Security model:
 * - Plugins are declarative JSON manifests ONLY — no DEX/JAR/native code execution.
 * - Strict API version matching (`SUPPORTED_PLUGIN_API_VERSION = 1`).
 * - Explicit permission grants controlled per plugin.
 * - Safe-mode disable flag isolates malfunctioning manifests without affecting Minecraft or worlds.
 */
object PluginStore {
    private const val PLUGINS_FILE = "launcher_plugins_v1.json"
    private const val CUSTOM_THEMES_FILE = "custom_themes_v1.json"
    private const val ACTIVE_THEME_FILE = "active_theme_id.txt"
    private val HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun builtinCatalog(): List<PluginCatalogItem> = listOf(
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.theme.nether_obsidian",
                name = "Obsidian Amber Theme",
                version = "1.0.0",
                apiVersion = 1,
                author = "BedrockCraft Team",
                description = "High-contrast dark obsidian palette with warm amber and muted cyan accents.",
                type = LauncherPluginType.THEME,
                permissions = listOf(PluginPermission.THEME_OVERRIDE),
                iconHex = "#E0A43B",
                themeTokens = CustomThemeTokens(
                    id = "obsidian_amber",
                    name = "Obsidian Amber",
                    primaryHex = "#E0A43B",
                    secondaryHex = "#38B2AC",
                    bgHex = "#0D0D10",
                    surfaceHex = "#16161C",
                    surfaceHighHex = "#22222C",
                    textHex = "#F5F3EF",
                    mutedTextHex = "#9E9990",
                    outlineHex = "#31313D",
                    cornerRadiusDp = 12,
                    isDark = true
                )
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.theme.deep_ocean",
                name = "Deep Prismarine Theme",
                version = "1.0.0",
                apiVersion = 1,
                author = "BedrockCraft Team",
                description = "Cool deep-slate ocean monument palette with crisp teal and emerald accents.",
                type = LauncherPluginType.THEME,
                permissions = listOf(PluginPermission.THEME_OVERRIDE),
                iconHex = "#38BDF8",
                themeTokens = CustomThemeTokens(
                    id = "deep_prismarine",
                    name = "Deep Prismarine",
                    primaryHex = "#2DD4BF",
                    secondaryHex = "#38BDF8",
                    bgHex = "#0B1117",
                    surfaceHex = "#111A24",
                    surfaceHighHex = "#192634",
                    textHex = "#ECF4FA",
                    mutedTextHex = "#8FA6BC",
                    outlineHex = "#243649",
                    cornerRadiusDp = 16,
                    isDark = true
                )
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.ui.compact_banner",
                name = "Compact Status Banner",
                version = "1.1.0",
                apiVersion = 1,
                author = "BedrockCraft Team",
                description = "Adds a clean top status banner & quick shortcuts card on the Home screen.",
                type = LauncherPluginType.UI,
                permissions = listOf(PluginPermission.HOME_WIDGET),
                iconHex = "#2EC46A",
                homeBannerText = "BedrockCraft Stage 3 • Forge & In-Game Menu Ready",
                extraWidgets = listOf(
                    PluginWidgetSpec(
                        id = "w_forge_quick",
                        title = "Forge Quick Access",
                        body = "Browse open-source Bedrock add-ons, textures, UI packs, and updates.",
                        accentHex = "#2EC46A",
                        targetRoute = "forge"
                    )
                )
            ),
            sizeLabel = "3 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.widget.voice_check",
                name = "Squad Voice Widget",
                version = "1.0.0",
                apiVersion = 1,
                author = "BedrockCraft Team",
                description = "Home widget linking straight to active WebRTC rooms and overlay controls.",
                type = LauncherPluginType.WIDGET,
                permissions = listOf(PluginPermission.HOME_WIDGET, PluginPermission.VOICE_STATUS),
                iconHex = "#319795",
                extraWidgets = listOf(
                    PluginWidgetSpec(
                        id = "w_voice_hub",
                        title = "Voice Chat Ready",
                        body = "Join a room or toggle Push-to-Talk & floating controls over Minecraft.",
                        accentHex = "#319795",
                        targetRoute = "voice"
                    )
                )
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.menu.esports_quick",
                name = "Quick Match Actions",
                version = "1.0.0",
                apiVersion = 1,
                author = "BedrockCraft Team",
                description = "Adds extra quick shortcuts to the floating In-Game Menu (Reset CPS, Timer, Mute).",
                type = LauncherPluginType.MENU,
                permissions = listOf(PluginPermission.QUICK_MENU),
                iconHex = "#6366F1",
                quickMenuActions = listOf(
                    PluginMenuActionSpec("qa_cps", "Reset CPS", "reset_cps"),
                    PluginMenuActionSpec("qa_timer", "Start/Pause Timer", "toggle_timer"),
                    PluginMenuActionSpec("qa_mute", "Toggle Mic", "toggle_mute")
                )
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.integration.mojang_samples",
                name = "Mojang Official Catalog Connector",
                version = "1.0.0",
                apiVersion = 1,
                author = "BedrockCraft Team",
                description = "Documents verified public GitHub Bedrock release feeds for the Forge catalog.",
                type = LauncherPluginType.INTEGRATION,
                permissions = listOf(PluginPermission.CATALOG_FEED),
                iconHex = "#5CA8DC",
                catalogFeedUrl = "https://api.github.com/repos/Mojang/bedrock-samples/releases/latest"
            ),
            sizeLabel = "2 KB"
        ),
        PluginCatalogItem(
            manifest = PluginManifest(
                id = "bcl.utility.perf_tip",
                name = "Device Diagnostics Widget",
                version = "1.0.0",
                apiVersion = 1,
                author = "BedrockCraft Team",
                description = "Adds a Home card jumping to honest OS RAM/CPU/Thermal monitoring.",
                type = LauncherPluginType.UTILITY,
                permissions = listOf(PluginPermission.HOME_WIDGET, PluginPermission.READ_SYSTEM_METRICS),
                iconHex = "#22A959",
                extraWidgets = listOf(
                    PluginWidgetSpec(
                        id = "w_perf_diag",
                        title = "Performance & HUD",
                        body = "Inspect real Android RAM, heap, thermal status, and options.txt presets.",
                        accentHex = "#22A959",
                        targetRoute = "performance"
                    )
                )
            ),
            sizeLabel = "2 KB"
        )
    )

    fun loadInstalled(context: Context): List<InstalledPlugin> {
        val file = File(context.filesDir, PLUGINS_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<InstalledPlugin>>() {}.type
            gson.fromJson<List<InstalledPlugin>>(file.readText(StandardCharsets.UTF_8), type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun saveInstalled(context: Context, list: List<InstalledPlugin>) {
        val file = File(context.filesDir, PLUGINS_FILE)
        val tmp = File(file.parentFile, "$PLUGINS_FILE.tmp")
        tmp.writeText(gson.toJson(list), StandardCharsets.UTF_8)
        tmp.renameTo(file)
    }

    fun validateManifest(manifest: PluginManifest): Result<PluginManifest> = runCatching {
        require(manifest.id.isNotBlank() && manifest.id.length <= 64) { "Invalid plugin id" }
        require(Regex("^[a-zA-Z0-9._-]+$").matches(manifest.id)) {
            "Plugin id may only contain letters, digits, '.', '_', '-'"
        }
        require(manifest.name.isNotBlank() && manifest.name.length <= 60) { "Invalid plugin name" }
        require(manifest.version.isNotBlank() && manifest.version.length <= 24) { "Invalid version" }
        require(manifest.apiVersion == SUPPORTED_PLUGIN_API_VERSION) {
            "Incompatible plugin API v${manifest.apiVersion} (launcher supports API v$SUPPORTED_PLUGIN_API_VERSION)"
        }
        manifest.catalogFeedUrl?.let { url ->
            require(url.startsWith("https://")) { "Catalog feed URL must use HTTPS" }
        }
        manifest.themeTokens?.let { t ->
            validateTheme(t).getOrThrow()
        }
        manifest.copy(
            extraWidgets = manifest.extraWidgets.take(4).map {
                it.copy(
                    title = it.title.take(48),
                    body = it.body.take(140),
                    accentHex = sanitizeHex(it.accentHex, "#2EC46A")
                )
            },
            quickMenuActions = manifest.quickMenuActions.take(6).map {
                it.copy(label = it.label.take(28))
            },
            homeBannerText = manifest.homeBannerText?.take(96),
            iconHex = sanitizeHex(manifest.iconHex, "#319795")
        )
    }

    fun validateTheme(theme: CustomThemeTokens): Result<CustomThemeTokens> = runCatching {
        require(theme.id.isNotBlank()) { "Theme id is required" }
        require(theme.name.isNotBlank() && theme.name.length <= 40) { "Theme name is required (max 40 chars)" }
        theme.copy(
            primaryHex = sanitizeHex(theme.primaryHex, "#2EC46A"),
            secondaryHex = sanitizeHex(theme.secondaryHex, "#319795"),
            bgHex = sanitizeHex(theme.bgHex, "#101214"),
            surfaceHex = sanitizeHex(theme.surfaceHex, "#171A1E"),
            surfaceHighHex = sanitizeHex(theme.surfaceHighHex, "#20242A"),
            textHex = sanitizeHex(theme.textHex, "#F1F3F5"),
            mutedTextHex = sanitizeHex(theme.mutedTextHex, "#949CA8"),
            outlineHex = sanitizeHex(theme.outlineHex, "#2C323B"),
            cornerRadiusDp = theme.cornerRadiusDp.coerceIn(4, 24)
        )
    }

    private fun sanitizeHex(raw: String, fallback: String): String =
        if (HEX_REGEX.matches(raw.trim())) raw.trim().uppercase() else fallback

    fun installFromCatalog(context: Context, manifest: PluginManifest): Result<List<InstalledPlugin>> = runCatching {
        val valid = validateManifest(manifest).getOrThrow()
        val list = loadInstalled(context).toMutableList()
        val idx = list.indexOfFirst { it.manifest.id == valid.id }
        val entry = InstalledPlugin(
            manifest = valid,
            enabled = true,
            grantedPermissions = valid.permissions.toSet(),
            source = "catalog",
            installedAt = System.currentTimeMillis()
        )
        if (idx >= 0) list[idx] = entry else list.add(entry)
        saveInstalled(context, list)
        list
    }

    fun importFromUri(context: Context, uri: Uri): Result<InstalledPlugin> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { ins ->
            val bytes = ins.readBytes()
            require(bytes.size <= 256 * 1024) { "Plugin manifest exceeds 256 KB safety limit" }
            String(bytes, StandardCharsets.UTF_8)
        } ?: throw IllegalStateException("Cannot read selected plugin file")
        val trimmed = raw.trimStart('\uFEFF').trim()
        require(trimmed.startsWith("{")) { "Only declarative JSON plugin manifests (.cornplug / .bclplugin.json / .json) are accepted" }
        val parsed = gson.fromJson(trimmed, PluginManifest::class.java)
            ?: throw IllegalArgumentException("Malformed plugin JSON")
        val valid = validateManifest(parsed).getOrThrow()
        val installed = InstalledPlugin(
            manifest = valid,
            enabled = false, // Disabled by default until user reviews & grants permissions
            grantedPermissions = emptySet(),
            source = "local_import",
            installedAt = System.currentTimeMillis()
        )
        val list = loadInstalled(context).toMutableList()
        val idx = list.indexOfFirst { it.manifest.id == valid.id }
        if (idx >= 0) list[idx] = installed else list.add(installed)
        saveInstalled(context, list)
        installed
    }

    fun toggleEnabled(context: Context, pluginId: String, enabled: Boolean): List<InstalledPlugin> {
        val list = loadInstalled(context).map {
            if (it.manifest.id == pluginId) it.copy(enabled = enabled, safeModeDisabled = false) else it
        }
        saveInstalled(context, list)
        return list
    }

    fun updatePermission(
        context: Context,
        pluginId: String,
        permission: PluginPermission,
        granted: Boolean
    ): List<InstalledPlugin> {
        val list = loadInstalled(context).map { p ->
            if (p.manifest.id == pluginId) {
                val set = p.grantedPermissions.toMutableSet()
                if (granted) set.add(permission) else set.remove(permission)
                p.copy(grantedPermissions = set)
            } else p
        }
        saveInstalled(context, list)
        return list
    }

    fun recordErrorAndDisable(context: Context, pluginId: String, error: String): List<InstalledPlugin> {
        val list = loadInstalled(context).map { p ->
            if (p.manifest.id == pluginId) {
                p.copy(enabled = false, safeModeDisabled = true, lastError = error.take(240))
            } else p
        }
        saveInstalled(context, list)
        return list
    }

    fun uninstall(context: Context, pluginId: String): List<InstalledPlugin> {
        val list = loadInstalled(context).filterNot { it.manifest.id == pluginId }
        saveInstalled(context, list)
        return list
    }

    // ---- Custom Theme Builder Persistence ----

    fun loadCustomThemes(context: Context): List<CustomThemeTokens> {
        val file = File(context.filesDir, CUSTOM_THEMES_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<CustomThemeTokens>>() {}.type
            gson.fromJson<List<CustomThemeTokens>>(file.readText(StandardCharsets.UTF_8), type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun saveCustomTheme(context: Context, theme: CustomThemeTokens): Result<List<CustomThemeTokens>> = runCatching {
        val valid = validateTheme(theme).getOrThrow()
        val list = loadCustomThemes(context).toMutableList()
        val idx = list.indexOfFirst { it.id == valid.id }
        if (idx >= 0) list[idx] = valid else list.add(valid)
        File(context.filesDir, CUSTOM_THEMES_FILE).writeText(gson.toJson(list), StandardCharsets.UTF_8)
        list
    }

    fun deleteCustomTheme(context: Context, themeId: String): List<CustomThemeTokens> {
        val list = loadCustomThemes(context).filterNot { it.id == themeId }
        File(context.filesDir, CUSTOM_THEMES_FILE).writeText(gson.toJson(list), StandardCharsets.UTF_8)
        if (readActiveThemeId(context) == themeId) {
            saveActiveThemeId(context, null)
        }
        return list
    }

    fun readActiveThemeId(context: Context): String? = runCatching {
        val f = File(context.filesDir, ACTIVE_THEME_FILE)
        if (f.exists()) f.readText(StandardCharsets.UTF_8).trim().ifBlank { null } else null
    }.getOrNull()

    fun saveActiveThemeId(context: Context, themeId: String?) {
        val f = File(context.filesDir, ACTIVE_THEME_FILE)
        if (themeId.isNullOrBlank()) {
            f.delete()
        } else {
            f.writeText(themeId.trim(), StandardCharsets.UTF_8)
        }
    }

    fun exportThemeAsPluginJson(theme: CustomThemeTokens): String {
        val manifest = PluginManifest(
            id = "custom.theme.${theme.id.lowercase().replace(Regex("[^a-z0-9_-]"), "_")}",
            name = "${theme.name} Theme",
            version = "1.0.0",
            apiVersion = SUPPORTED_PLUGIN_API_VERSION,
            author = "User",
            description = "Custom BedrockCraft Launcher theme exported from Theme Builder.",
            type = LauncherPluginType.THEME,
            permissions = listOf(PluginPermission.THEME_OVERRIDE),
            iconHex = theme.primaryHex,
            themeTokens = theme
        )
        return gson.toJson(manifest)
    }
}
