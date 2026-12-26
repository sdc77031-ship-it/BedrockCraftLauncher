package com.bedrockcraft.launcher.core.model

/**
 * Editable subset of Minecraft Bedrock `level.dat` metadata (Little-Endian NBT with 8-byte header).
 * Unknown tags in `level.dat` are always preserved verbatim on write.
 */
data class WorldMetadata(
    val levelName: String = "World",
    val gameType: Int = 0,          // 0=Survival, 1=Creative, 2=Adventure, 6=Spectator
    val difficulty: Int = 2,        // 0=Peaceful, 1=Easy, 2=Normal, 3=Hard
    val cheatsEnabled: Boolean = false,
    val commandsEnabled: Boolean = false,
    val isHardcore: Boolean = false,
    val generator: Int = 1,         // 0=Old, 1=Infinite, 2=Flat
    val randomSeed: Long = 0L,
    val spawnX: Int = 0,
    val spawnY: Int = 64,
    val spawnZ: Int = 0,
    val flatWorldLayersJson: String = "",
    val storageVersion: Int = 10,
    val hasLevelDat: Boolean = false
)

data class FlatWorldPreset(
    val id: String,
    val label: String,
    val layersJson: String,
    val spawnY: Int
)

/**
 * Summary returned when inspecting a `.mcmodpack` archive before importing.
 */
data class McModpackManifest(
    val formatVersion: Int = 1,
    val packName: String = "Modpack",
    val packVersion: String = "1.0.0",
    val author: String = "",
    val description: String = "",
    val targetMinecraftVersion: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val includesOptions: Boolean = false,
    val worldCount: Int = 0,
    val resourcePackCount: Int = 0,
    val behaviorPackCount: Int = 0,
    val worldNames: List<String> = emptyList(),
    val packNames: List<String> = emptyList()
)

data class McModpackImportResult(
    val instanceId: String,
    val importedWorlds: Int,
    val importedResourcePacks: Int,
    val importedBehaviorPacks: Int,
    val importedOptions: Boolean
)

/**
 * Quick Launch URI action presets compatible with Minecraft Bedrock `minecraft://` scheme.
 */
enum class QuickLaunchActionType {
    CONNECT_SERVER,
    ADD_EXTERNAL_SERVER,
    JOIN_REALM,
    LOAD_WORLD,
    EXECUTE_COMMAND,
    OPEN_SERVERS_TAB,
    OPEN_PROFILE,
    OPEN_STORE,
    OPEN_MINECOINS,
    OPEN_MARKETPLACE_PASS,
    HOW_TO_PLAY,
    CUSTOM_URI
}

/**
 * Multi-account slot entry stored in `filesDir/xal/Xal.Accounts.json`
 * (matched directly by `com.microsoft.xal.androidjava.Storage`).
 */
data class XboxAccountSlot(
    val msUserId: String,
    val displayName: String,
    val gamertag: String = "",
    val xuid: String = "",
    val active: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
    val hasCachedTokens: Boolean = false
)

enum class KeyBehavior(val label: String) {
    TAP("Tap"),
    HOLD("Hold"),
    TOGGLE("Toggle"),
    REPEAT("Repeat")
}

/**
 * Virtual in-game keycap button rendered inside `MinecraftHostActivity` window.
 * Dispatches real Android `KeyEvent` (`ACTION_DOWN` / `ACTION_UP`) to the game Activity.
 */
data class VirtualKeyButton(
    val id: String,
    val label: String,
    val keyCode: Int,
    val xFraction: Float = 0.85f,
    val yFraction: Float = 0.50f,
    val widthDp: Int = 48,
    val heightDp: Int = 44,
    val scale: Float = 1.0f,
    val opacity: Float = 0.72f,
    val toggleMode: Boolean = false,
    val behavior: KeyBehavior? = null,
    val repeatIntervalMs: Int = 120,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val isHideHudAction: Boolean = false,
    val textColorHex: String = "#F2F2F4",
    val bgColorHex: String = "#18181C",
    val borderColorHex: String = "#A0A0AC",
    val borderWidthDp: Float = 1.0f,
    val cornerRadiusDp: Int = 2,
    val textSizeSp: Float = 10.5f,
    val showText: Boolean = true,
    val textAlign: String = "CENTER",
    val iconName: String = "",
    val comboKeyCodes: List<Int> = emptyList()
) {
    fun resolvedBehavior(): KeyBehavior =
        behavior ?: if (toggleMode) KeyBehavior.TOGGLE else KeyBehavior.HOLD
}

data class GameControlsConfig(
    val enabled: Boolean = false,
    val editModeLocked: Boolean = true,
    val unbufferedTouchEnabled: Boolean = false,
    val buttons: List<VirtualKeyButton> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Single diagnostic check result produced by `DiagnosticsRunner`.
 */
enum class DiagnosticStatus { OK, WARN, ERROR }

data class DiagnosticCheckItem(
    val id: String,
    val category: String,
    val title: String,
    val detail: String,
    val status: DiagnosticStatus
)

/**
 * Process entry owned by this app's UID (e.g., launcher main process and `:minecraft` process).
 */
data class AppProcessInfo(
    val pid: Int,
    val processName: String,
    val importance: Int,
    val isGameProcess: Boolean,
    val memoryPssKb: Int = 0
)

/**
 * Download progress state for in-app APK self-updater.
 */
sealed class ApkUpdateDownloadState {
    data object Idle : ApkUpdateDownloadState()
    data class Downloading(val progress: Float, val bytesRead: Long, val totalBytes: Long) : ApkUpdateDownloadState()
    data class ReadyToInstall(val apkPath: String, val sizeBytes: Long) : ApkUpdateDownloadState()
    data class Failed(val error: String) : ApkUpdateDownloadState()
}
