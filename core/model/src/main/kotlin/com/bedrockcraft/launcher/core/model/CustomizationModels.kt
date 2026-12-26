package com.bedrockcraft.launcher.core.model

enum class BackgroundMediaType {
    NONE,
    IMAGE,
    VIDEO
}

enum class BackgroundScaleMode {
    CROP,
    FIT,
    STRETCH
}

enum class ScreenBackgroundTarget(val key: String, val label: String) {
    GLOBAL("GLOBAL", "Global"),
    HOME("HOME", "Home"),
    VERSIONS("VERSIONS", "Versions"),
    FORGE("FORGE", "Forge"),
    ADDONS("ADDONS", "Addons"),
    PLUGINS("PLUGINS", "Plugins"),
    VOICE("VOICE", "Voice"),
    SETTINGS("SETTINGS", "Settings")
}

data class BackgroundConfig(
    val type: BackgroundMediaType = BackgroundMediaType.NONE,
    val localPath: String? = null,
    val originalName: String = "",
    val fileSizeBytes: Long = 0L,
    val scaleMode: BackgroundScaleMode = BackgroundScaleMode.CROP,
    val zoom: Float = 1.0f,
    val panX: Float = 0.0f,
    val panY: Float = 0.0f,
    val dimAlpha: Float = 0.48f,
    val blurRadiusDp: Float = 0.0f,
    val opacity: Float = 1.0f,
    val brightness: Float = 1.0f,
    val videoEnabled: Boolean = true,
    val videoMuted: Boolean = true,
    val videoLoop: Boolean = true,
    val videoStartMs: Long = 0L,
    val videoEndMs: Long = 0L,
    val videoDurationMs: Long = 0L
)

enum class HudFontFamily(val label: String) {
    DEFAULT("Default"),
    SANS("Sans"),
    MONOSPACE("Mono"),
    SERIF("Serif")
}

enum class HudShapeType(val label: String) {
    ROUNDED_RECT("Rect"),
    PILL("Pill"),
    CIRCLE("Circle"),
    DIAMOND("Diamond"),
    LINE("Line")
}

enum class HudWidgetType(val label: String, val shortTag: String) {
    FPS("FPS Counter", "FPS"),
    CPS("CPS Counter", "CPS"),
    COORDS("Coordinates", "XYZ"),
    PING("Ping Monitor", "PING"),
    TIMER("Timer", "TIME"),
    CLOCK("Clock", "CLK"),
    CUSTOM_TEXT("Custom Text", "TXT"),
    IMAGE_WIDGET("Image Widget", "IMG"),
    VIDEO_WIDGET("Video Widget", "VID"),
    SHAPE("Decorative Shape", "SHP"),
    VOICE_INDICATOR("Voice Indicator", "MIC")
}

data class HudWidgetConfig(
    val id: String,
    val type: HudWidgetType,
    val label: String,
    val enabled: Boolean = true,
    val xFraction: Float = 0.04f,
    val yFraction: Float = 0.08f,
    val widthDp: Int = 92,
    val heightDp: Int = 34,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0.0f,
    val opacity: Float = 0.90f,
    val textColorHex: String = "#F1F5F9",
    val bgColorHex: String = "#10141A",
    val bgAlpha: Float = 0.72f,
    val borderColorHex: String = "#2EC46A",
    val borderWidthDp: Float = 1.0f,
    val cornerRadiusDp: Int = 6,
    val paddingDp: Int = 6,
    val fontFamily: HudFontFamily = HudFontFamily.MONOSPACE,
    val textSizeSp: Float = 12f,
    val customText: String = "BedrockCraft",
    val shapeType: HudShapeType = HudShapeType.ROUNDED_RECT,
    val mediaPath: String? = null,
    val mediaScaleMode: BackgroundScaleMode = BackgroundScaleMode.CROP,
    val mediaZoom: Float = 1.0f,
    val mediaPanX: Float = 0.0f,
    val mediaPanY: Float = 0.0f,
    val mediaLoop: Boolean = true,
    val mediaMuted: Boolean = true,
    val mediaVolume: Float = 1.0f,
    val mediaAutoPlay: Boolean = true,
    val mediaPlaying: Boolean = true,
    val mediaStartMs: Long = 0L,
    val mediaEndMs: Long = 0L,
    val mediaDurationMs: Long = 0L,
    val locked: Boolean = false
)

data class AppearanceProfile(
    val format: String = "bcl_hud_profile_v1",
    val id: String,
    val name: String,
    val isActive: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val globalBackground: BackgroundConfig = BackgroundConfig(),
    val screenBackgrounds: Map<String, BackgroundConfig> = emptyMap(),
    val hudWidgets: List<HudWidgetConfig> = emptyList(),
    val virtualControls: GameControlsConfig? = null,
    val showGrid: Boolean = true,
    val snapToGrid: Boolean = true,
    val gridSizeDp: Int = 16,
    val showInGameHud: Boolean = true
) {
    fun resolveBackground(target: ScreenBackgroundTarget): BackgroundConfig {
        val specific = screenBackgrounds[target.key]
        return if (specific != null && specific.type != BackgroundMediaType.NONE) {
            specific
        } else {
            globalBackground
        }
    }
}
