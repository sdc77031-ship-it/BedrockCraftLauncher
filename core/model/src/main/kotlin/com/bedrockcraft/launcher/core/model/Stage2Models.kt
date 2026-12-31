package com.bedrockcraft.launcher.core.model

data class LaunchHistoryEntry(
    val id: String,
    val instanceId: String,
    val displayName: String,
    val versionName: String,
    val loaderMode: String,
    val rendererMode: String,
    val launchedAt: Long,
    val source: String = "IMPORTED_APK"
)

data class PerformanceProfile(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val renderDistanceChunks: Int = 12,
    val maxFramerate: Int = 60,
    val fov: Float = 60f,
    val vsyncEnabled: Boolean = true,
    val lowMemoryMode: Boolean = false,
    val animationsEnabled: Boolean = true,
    val rendererMode: RendererMode = RendererMode.AUTO,
    val fancyGraphics: Boolean = true,
    val smoothLighting: Boolean = true,
    val renderClouds: Boolean = true,
    val fancySkies: Boolean = true,
    val bubbleParticles: Boolean = false,
    val msaaSamples: Int = 1,
    val texelAa: Boolean = false,
    val upscaling: Boolean = false,
    val asyncTextureLoads: Boolean = true,
    val maxDequeuedTexturesPerFrame: Int = 16,
    val screenAnimations: Boolean = true
)

data class SystemMetricsSnapshot(
    val totalRamMb: Long = 0L,
    val availRamMb: Long = 0L,
    val usedRamMb: Long = 0L,
    val ramPercent: Int = 0,
    val cpuCores: Int = 1,
    val cpuLoadPercent: Float? = null,
    val cpuScope: String = "unavailable",
    val appHeapUsedMb: Long = 0L,
    val appHeapMaxMb: Long = 0L,
    val thermalStatus: String = "UNKNOWN",
    val batteryTempC: Float? = null,
    val batteryPercent: Int? = null,
    val hardwareName: String = "",
    val abiSummary: String = ""
)

data class ScreenshotEntry(
    val id: String,
    val name: String,
    val pathOrUri: String,
    val isAppOwned: Boolean,
    val isContentUri: Boolean,
    val sizeBytes: Long,
    val timestampMs: Long,
    val sourceLabel: String
)

data class CrossInstanceWorldEntry(
    val instanceId: String,
    val instanceName: String,
    val versionName: String,
    val world: WorldEntry
)

data class CrossInstanceBackupEntry(
    val instanceId: String,
    val instanceName: String,
    val versionName: String,
    val backup: WorldBackupEntry
)

sealed class UpdateCheckResult {
    data object Idle : UpdateCheckResult()
    data object Checking : UpdateCheckResult()
    data object NotConfigured : UpdateCheckResult()
    data class UpToDate(val currentVersion: String, val checkedTag: String?) : UpdateCheckResult()
    data class UpdateAvailable(
        val latestVersion: String,
        val notes: String,
        val downloadUrl: String?
    ) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}
