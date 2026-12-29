package com.bedrockcraft.launcher.core.model

const val SUPPORTED_PLUGIN_API_VERSION = 1

enum class ForgeCategory {
    ALL,
    MODS_ADDONS,
    RESOURCE_PACKS,
    TEXTURE_PACKS,
    SHADERS,
    BEHAVIOR_PACKS,
    SKINS,
    MAPS,
    UI_PACKS,
    SOUNDS,
    OTHER
}

enum class ForgeSortOrder {
    POPULAR,
    RECENT,
    NAME_ASC,
    SIZE_ASC
}

data class ForgeItem(
    val id: String,
    val title: String,
    val summary: String,
    val description: String,
    val author: String,
    val version: String,
    val mcCompatibility: String,
    val fileSizeBytes: Long,
    val updatedDate: String,
    val category: ForgeCategory,
    val coverUrl: String? = null,
    val screenshots: List<String> = emptyList(),
    val downloadUrl: String? = null,
    val assetFileName: String? = null,
    val pageUrl: String,
    val sourceName: String,
    val githubRepo: String? = null,
    val isFeatured: Boolean = false,
    val downloadCount: Long = 0L,
    val licenseNote: String = "See source repository license",
    val isFavorite: Boolean = false,
    val isInstalled: Boolean = false,
    val installedVersion: String? = null,
    val hasUpdate: Boolean = false
)

enum class PackManagerTab {
    INSTALLED,
    AVAILABLE,
    UPDATES,
    FAVORITES
}

enum class PackSubCategory {
    ALL,
    TEXTURES,
    SOUNDS,
    UI,
    SHADERS,
    BEHAVIOR,
    ADDONS,
    WORLDS,
    SKINS
}

// ---- In-Game Menu, CPS Counter, Custom Buttons & HUD ----

enum class HudElementType {
    FPS,
    CPS,
    COORDS,
    FACING,
    TIMER,
    PING,
    CONNECTION,
    VOICE,
    CUSTOM_TEXT
}

data class HudElementConfig(
    val id: String,
    val type: HudElementType,
    val label: String,
    val customText: String = "",
    val xFraction: Float = 0.04f,
    val yFraction: Float = 0.12f,
    val scale: Float = 1.0f,
    val opacity: Float = 0.88f,
    val enabled: Boolean = true
)

enum class CustomButtonAction {
    TOGGLE_MENU,
    PTT_HOLD,
    MUTE_VOICE,
    RESET_CPS,
    TOGGLE_TIMER,
    TOGGLE_VOICE_OVERLAY,
    PING_NOW,
    OPEN_LAUNCHER
}

data class CustomButtonConfig(
    val id: String,
    val label: String,
    val action: CustomButtonAction,
    val xFraction: Float = 0.82f,
    val yFraction: Float = 0.45f,
    val widthDp: Int = 62,
    val heightDp: Int = 46,
    val opacity: Float = 0.85f,
    val colorHex: String = "#1D9E75",
    val visible: Boolean = true,
    val showBorder: Boolean = true
)

data class ControlProfile(
    val id: String,
    val name: String,
    val buttons: List<CustomButtonConfig>,
    val hudElements: List<HudElementConfig>,
    val cpsEnabled: Boolean = true,
    val cpsXFraction: Float = 0.04f,
    val cpsYFraction: Float = 0.24f,
    val cpsScale: Float = 1.0f,
    val cpsOpacity: Float = 0.88f,
    val menuButtonXFraction: Float = 0.90f,
    val menuButtonYFraction: Float = 0.16f,
    val menuButtonOpacity: Float = 0.92f,
    val menuButtonScale: Float = 1.0f,
    val isActive: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

data class CpsStats(
    val currentCps: Int = 0,
    val maxCps: Int = 0,
    val avgCps: Float = 0f,
    val totalClicks: Long = 0L,
    val sessionSeconds: Long = 0L
)

// ---- Safe Declarative Launcher Plugin System (API v1) ----

enum class LauncherPluginType {
    UI,
    THEME,
    MENU,
    UTILITY,
    INTEGRATION,
    WIDGET
}

enum class PluginPermission {
    THEME_OVERRIDE,
    HOME_WIDGET,
    QUICK_MENU,
    HUD_PRESET,
    CATALOG_FEED,
    VOICE_STATUS,
    READ_SYSTEM_METRICS
}

data class CustomThemeTokens(
    val id: String = "default_dark",
    val name: String = "Bedrock Graphite",
    val primaryHex: String = "#2EC46A",
    val secondaryHex: String = "#319795",
    val bgHex: String = "#101214",
    val surfaceHex: String = "#171A1E",
    val surfaceHighHex: String = "#20242A",
    val textHex: String = "#F1F3F5",
    val mutedTextHex: String = "#949CA8",
    val outlineHex: String = "#2C323B",
    val cornerRadiusDp: Int = 14,
    val isDark: Boolean = true
)

data class PluginWidgetSpec(
    val id: String,
    val title: String,
    val body: String,
    val accentHex: String = "#2EC46A",
    val targetRoute: String? = null // "versions", "forge", "addons", "plugins", "voice", "settings", "performance"
)

data class PluginMenuActionSpec(
    val id: String,
    val label: String,
    val action: String // "open_forge", "open_voice", "toggle_mute", "reset_cps", "toggle_timer", "open_settings"
)

data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val apiVersion: Int = SUPPORTED_PLUGIN_API_VERSION,
    val author: String,
    val description: String,
    val type: LauncherPluginType,
    val permissions: List<PluginPermission> = emptyList(),
    val iconHex: String = "#319795",
    val minLauncherVersion: String = "2.2.0",
    val homepageUrl: String? = null,
    val themeTokens: CustomThemeTokens? = null,
    val homeBannerText: String? = null,
    val extraWidgets: List<PluginWidgetSpec> = emptyList(),
    val quickMenuActions: List<PluginMenuActionSpec> = emptyList(),
    val catalogFeedUrl: String? = null,
    val hudPresetName: String? = null,
    val entryPoint: String? = null,
    val dependencies: List<String> = emptyList()
)

data class InstalledPlugin(
    val manifest: PluginManifest,
    val enabled: Boolean = false,
    val grantedPermissions: Set<PluginPermission> = emptySet(),
    val source: String = "catalog",
    val installedAt: Long = System.currentTimeMillis(),
    val lastError: String? = null,
    val crashCount: Int = 0,
    val safeModeDisabled: Boolean = false,
    val latestVersion: String? = null
) {
    val isCompatible: Boolean
        get() = manifest.apiVersion == SUPPORTED_PLUGIN_API_VERSION
    val hasUpdate: Boolean
        get() = !latestVersion.isNullOrBlank() && latestVersion != manifest.version
}

data class PluginCatalogItem(
    val manifest: PluginManifest,
    val sizeLabel: String,
    val isInstalled: Boolean = false,
    val hasUpdate: Boolean = false
)
