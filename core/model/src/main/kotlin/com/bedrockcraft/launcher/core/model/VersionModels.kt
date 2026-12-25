package com.bedrockcraft.launcher.core.model

enum class InstanceSource {
    IMPORTED_APK,
    SYSTEM_INSTALLED
}

enum class CompatibilityLevel {
    SUPPORTED,
    WARNING,
    UNSUPPORTED
}

data class ElfBinaryInfo(
    val fileName: String,
    val isValidElf: Boolean,
    val is64Bit: Boolean,
    val machine: Int,
    val abiName: String,
    val pageAlignmentBytes: Long,
    val is16KbAligned: Boolean,
    val error: String? = null
)

data class InstanceCompatibility(
    val level: CompatibilityLevel,
    val summary: String,
    val reasons: List<String> = emptyList(),
    val requiredLibraries: List<String> = emptyList(),
    val missingLibraries: List<String> = emptyList(),
    val requiresGxCoreClosedRuntime: Boolean = false
)

enum class LibraryLoaderMode {
    /** Atomic System.loadLibrary("minecraftpe") via :minecraft namespace when available; falls back to DT_NEEDED graph. */
    AUTO,
    /** Force atomic single-dlopen load via :minecraft ClassLoader namespace (exact Play Store linker BFS). */
    ATOMIC_NAMESPACE,
    /** Load libMallocRedirect.so with RTLD_GLOBAL before libc++_shared.so when possible. */
    MALLOC_REDIRECT_FIRST,
    /** Load all DT_NEEDED dependencies with RTLD_GLOBAL, then System.load(libminecraftpe.so) for ART JNI binding. */
    GLOBAL_DEPS,
    /** Load only libminecraftpe.so (plus explicitly enabled libs) without preloading unrelated .so files. */
    MINECRAFT_ONLY,
    /** Legacy sequential System.load order (libc++_shared.so -> libfmod.so -> ... -> libminecraftpe.so). */
    LEGACY_SYSTEM_LOAD
}

enum class RendererMode {
    /** Let Minecraft Bedrock pick its default graphics API and mode. */
    AUTO,
    /** OpenGL ES 3.0 (writes graphics_api:0, graphics_mode:1 / Fancy). */
    OPENGL_ES,
    /** Experimental Vulkan backend (writes graphics_api:1; only effective if device & build support Vulkan). */
    VULKAN,
    /** Deferred / Vibrant Visuals mode (writes graphics_mode:2, graphics_mode_switch:1). */
    VIBRANT_VISUALS
}

data class NativeLibraryEntry(
    val fileName: String,
    val sizeBytes: Long,
    val abi: String,
    val isNeededByMinecraft: Boolean,
    val isCore: Boolean
)

data class GameInstance(
    val id: String,
    val displayName: String,
    val profileName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val source: InstanceSource,
    val isPrimary: Boolean = false,
    val isIsolated: Boolean = true,
    val launchVertically: Boolean = false,
    val enableVoiceOverlay: Boolean = true,
    val abiList: List<String> = emptyList(),
    val splitCount: Int = 0,
    val apkSizeBytes: Long = 0L,
    val dataSizeBytes: Long = 0L,
    val rootDirPath: String = "",
    val baseApkPath: String = "",
    val splitApkPaths: List<String> = emptyList(),
    val iconPath: String? = null,
    val compatibility: InstanceCompatibility = InstanceCompatibility(
        level = CompatibilityLevel.WARNING,
        summary = "Unchecked"
    ),
    val elfInfo: ElfBinaryInfo? = null,
    val libraryLoaderMode: LibraryLoaderMode? = LibraryLoaderMode.AUTO,
    val rendererMode: RendererMode? = RendererMode.AUTO,
    val preferredAbi: String? = null,
    val excludedLibraries: List<String>? = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long? = null
) {
    val totalSizeBytes: Long get() = apkSizeBytes + dataSizeBytes
    val effectiveLoaderMode: LibraryLoaderMode get() = libraryLoaderMode ?: LibraryLoaderMode.AUTO
    val effectiveRendererMode: RendererMode get() = rendererMode ?: RendererMode.AUTO
    val effectiveExcludedLibraries: Set<String> get() = excludedLibraries?.toSet().orEmpty()
}

data class WorldEntry(
    val folderName: String,
    val worldName: String,
    val folderPath: String,
    val iconPath: String?,
    val sizeBytes: Long,
    val lastModified: Long
)

data class WorldBackupEntry(
    val fileName: String,
    val worldName: String,
    val filePath: String,
    val sizeBytes: Long,
    val createdAt: Long
)

data class InstanceOptions(
    val renderDistanceChunks: Int = 12,
    val maxFramerate: Int = 60,        // 0 = Unlimited (FPS Unlocker via options.txt)
    val fov: Float = 60f,
    val gamma: Float = 0.5f,           // 0.0..1.0 (or up to 5.0 fullbright boost in options.txt)
    val guiScale: Int = -1,            // -1 = Auto, -2..2
    val mainVolume: Float = 1.0f,
    val musicVolume: Float = 0.5f,
    val vsyncEnabled: Boolean = true,
    val fancyGraphics: Boolean = true,
    val viewBobbing: Boolean = true,
    val smoothLighting: Boolean = true,
    val multithreadedRendering: Boolean = true,
    val showCoordinates: Boolean = false,
    val sensitivity: Float = 0.5f,
    val invertMouse: Boolean = false
)

data class PlayStoreLicenseStatus(
    val isInstalled: Boolean,
    val isFromPlayStore: Boolean,
    val installerPackage: String?,
    val installedVersion: String?,
    val installedSourceDir: String? = null,
    val installedSplitDirs: List<String> = emptyList()
)

data class LaunchTraceEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val stage: String,
    val detail: String,
    val isError: Boolean = false
)

data class ImportProgress(
    val percent: Int,
    val status: String
)
