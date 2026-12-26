package com.bedrockcraft.launcher.core.common

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.bedrockcraft.launcher.core.model.AppearanceProfile
import com.bedrockcraft.launcher.core.model.BackgroundConfig
import com.bedrockcraft.launcher.core.model.BackgroundMediaType
import com.bedrockcraft.launcher.core.model.BackgroundScaleMode
import com.bedrockcraft.launcher.core.model.GameControlsConfig
import com.bedrockcraft.launcher.core.model.HudFontFamily
import com.bedrockcraft.launcher.core.model.HudShapeType
import com.bedrockcraft.launcher.core.model.HudWidgetConfig
import com.bedrockcraft.launcher.core.model.HudWidgetType
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Shared Appearance & HUD Profile store using `applicationContext.filesDir` so both
 * the launcher UI process and `:minecraft` process (`MinecraftHostActivity`) read
 * the exact same profiles and imported local media files.
 */
object AppearanceStore {
    private const val STORE_FILE = "appearance_profiles_v1.json"
    private const val MEDIA_DIR = "appearance/media"

    const val MAX_IMAGE_BYTES = 20L * 1024L * 1024L       // 20 MB
    const val MAX_VIDEO_BYTES = 80L * 1024L * 1024L       // 80 MB
    const val MAX_VIDEO_DURATION_MS = 180_000L            // 3 minutes

    private val ALLOWED_IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp")
    private val ALLOWED_VIDEO_EXT = setOf("mp4", "webm", "mkv", "mov", "m4v", "3gp")

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    private fun storeFile(context: Context): File =
        File(context.applicationContext.filesDir, STORE_FILE)

    fun mediaDir(context: Context): File =
        File(context.applicationContext.filesDir, MEDIA_DIR).apply { mkdirs() }

    fun presetMinimal(): AppearanceProfile = AppearanceProfile(
        id = "preset_minimal",
        name = "Minimal",
        isActive = true,
        hudWidgets = listOf(
            HudWidgetConfig(
                id = "min_fps",
                type = HudWidgetType.FPS,
                label = "FPS",
                enabled = true,
                xFraction = 0.02f,
                yFraction = 0.04f,
                widthDp = 76,
                heightDp = 28,
                bgAlpha = 0.55f,
                borderWidthDp = 0.5f,
                cornerRadiusDp = 4,
                textSizeSp = 11f
            )
        )
    )

    fun presetPvp(): AppearanceProfile = AppearanceProfile(
        id = "preset_pvp",
        name = "PvP",
        isActive = false,
        hudWidgets = listOf(
            HudWidgetConfig(
                id = "pvp_fps",
                type = HudWidgetType.FPS,
                label = "FPS",
                xFraction = 0.02f,
                yFraction = 0.04f,
                widthDp = 78,
                heightDp = 28,
                borderColorHex = "#2EC46A",
                cornerRadiusDp = 4
            ),
            HudWidgetConfig(
                id = "pvp_cps",
                type = HudWidgetType.CPS,
                label = "CPS",
                xFraction = 0.02f,
                yFraction = 0.13f,
                widthDp = 88,
                heightDp = 28,
                borderColorHex = "#319795",
                cornerRadiusDp = 4
            ),
            HudWidgetConfig(
                id = "pvp_ping",
                type = HudWidgetType.PING,
                label = "PING",
                xFraction = 0.02f,
                yFraction = 0.22f,
                widthDp = 80,
                heightDp = 28,
                borderColorHex = "#5CA8DC",
                cornerRadiusDp = 4
            ),
            HudWidgetConfig(
                id = "pvp_timer",
                type = HudWidgetType.TIMER,
                label = "TIMER",
                xFraction = 0.02f,
                yFraction = 0.31f,
                widthDp = 84,
                heightDp = 28,
                borderColorHex = "#E0A43B",
                cornerRadiusDp = 4
            )
        )
    )

    fun presetSurvival(): AppearanceProfile = AppearanceProfile(
        id = "preset_survival",
        name = "Survival",
        isActive = false,
        hudWidgets = listOf(
            HudWidgetConfig(
                id = "surv_fps",
                type = HudWidgetType.FPS,
                label = "FPS",
                xFraction = 0.02f,
                yFraction = 0.04f,
                widthDp = 76,
                heightDp = 28,
                cornerRadiusDp = 6
            ),
            HudWidgetConfig(
                id = "surv_clock",
                type = HudWidgetType.CLOCK,
                label = "Clock",
                xFraction = 0.02f,
                yFraction = 0.13f,
                widthDp = 88,
                heightDp = 28,
                borderColorHex = "#94A3B8",
                cornerRadiusDp = 6
            ),
            HudWidgetConfig(
                id = "surv_coords",
                type = HudWidgetType.COORDS,
                label = "XYZ",
                xFraction = 0.02f,
                yFraction = 0.22f,
                widthDp = 120,
                heightDp = 28,
                borderColorHex = "#4FB5A8",
                cornerRadiusDp = 6
            ),
            HudWidgetConfig(
                id = "surv_voice",
                type = HudWidgetType.VOICE_INDICATOR,
                label = "Voice",
                xFraction = 0.84f,
                yFraction = 0.84f,
                widthDp = 86,
                heightDp = 28,
                borderColorHex = "#2EC46A",
                cornerRadiusDp = 6
            )
        )
    )

    fun presetMiniGames(): AppearanceProfile = AppearanceProfile(
        id = "preset_minigames",
        name = "Mini Games",
        isActive = false,
        hudWidgets = listOf(
            HudWidgetConfig(id = "mg_fps", type = HudWidgetType.FPS, label = "FPS", xFraction = 0.02f, yFraction = 0.04f, widthDp = 76, heightDp = 26, borderColorHex = "#5CA8DC", cornerRadiusDp = 2),
            HudWidgetConfig(id = "mg_cps", type = HudWidgetType.CPS, label = "CPS", xFraction = 0.02f, yFraction = 0.12f, widthDp = 86, heightDp = 26, borderColorHex = "#2EC46A", cornerRadiusDp = 2),
            HudWidgetConfig(id = "mg_timer", type = HudWidgetType.TIMER, label = "TIMER", xFraction = 0.50f, yFraction = 0.04f, widthDp = 84, heightDp = 26, borderColorHex = "#E0A43B", cornerRadiusDp = 2)
        ),
        virtualControls = GameControlsStore.presetMiniGames()
    )

    fun presetCustom(): AppearanceProfile = AppearanceProfile(
        id = "preset_custom",
        name = "Custom",
        isActive = false,
        hudWidgets = listOf(
            HudWidgetConfig(id = "cust_fps", type = HudWidgetType.FPS, label = "FPS", xFraction = 0.02f, yFraction = 0.04f, widthDp = 76, heightDp = 26, cornerRadiusDp = 2)
        ),
        virtualControls = GameControlsStore.presetMinimal()
    )

    fun defaultProfiles(): List<AppearanceProfile> = listOf(
        presetMinimal().copy(virtualControls = GameControlsStore.presetMinimal()),
        presetPvp().copy(virtualControls = GameControlsStore.presetPvp()),
        presetSurvival().copy(virtualControls = GameControlsStore.presetSurvival()),
        presetMiniGames(),
        presetCustom()
    )

    fun createDefaultWidget(type: HudWidgetType): HudWidgetConfig {
        val id = "hud_${type.name.lowercase()}_${UUID.randomUUID().toString().take(6)}"
        return when (type) {
            HudWidgetType.FPS -> HudWidgetConfig(id = id, type = type, label = "FPS", widthDp = 78, heightDp = 28)
            HudWidgetType.CPS -> HudWidgetConfig(id = id, type = type, label = "CPS", widthDp = 92, heightDp = 28, borderColorHex = "#57A640")
            HudWidgetType.COORDS -> HudWidgetConfig(id = id, type = type, label = "XYZ", widthDp = 122, heightDp = 28, borderColorHex = "#6E7A8A")
            HudWidgetType.PING -> HudWidgetConfig(id = id, type = type, label = "PING", widthDp = 82, heightDp = 28, borderColorHex = "#5CA8DC")
            HudWidgetType.TIMER -> HudWidgetConfig(id = id, type = type, label = "TIMER", widthDp = 88, heightDp = 28, borderColorHex = "#E0A43B")
            HudWidgetType.CLOCK -> HudWidgetConfig(id = id, type = type, label = "CLOCK", widthDp = 88, heightDp = 28, borderColorHex = "#94A3B8")
            HudWidgetType.CUSTOM_TEXT -> HudWidgetConfig(id = id, type = type, label = "Text", widthDp = 120, heightDp = 30, customText = "Кукурузный Лаунчер", fontFamily = HudFontFamily.SANS)
            HudWidgetType.IMAGE_WIDGET -> HudWidgetConfig(id = id, type = type, label = "Image", widthDp = 88, heightDp = 88, bgAlpha = 0.25f, borderWidthDp = 0.5f, cornerRadiusDp = 4, paddingDp = 0)
            HudWidgetType.VIDEO_WIDGET -> HudWidgetConfig(id = id, type = type, label = "Video", widthDp = 128, heightDp = 72, bgAlpha = 0.35f, borderWidthDp = 0.5f, cornerRadiusDp = 4, paddingDp = 0, mediaLoop = true, mediaMuted = true, mediaVolume = 1.0f, mediaAutoPlay = true, mediaPlaying = true)
            HudWidgetType.SHAPE -> HudWidgetConfig(id = id, type = type, label = "Shape", widthDp = 72, heightDp = 36, shapeType = HudShapeType.ROUNDED_RECT, bgColorHex = "#3C8527", bgAlpha = 0.35f, borderColorHex = "#57A640", borderWidthDp = 1.5f, cornerRadiusDp = 4)
            HudWidgetType.VOICE_INDICATOR -> HudWidgetConfig(id = id, type = type, label = "Voice", widthDp = 88, heightDp = 28, borderColorHex = "#57A640")
        }
    }

    private fun sanitizeBackground(raw: BackgroundConfig?): BackgroundConfig {
        if (raw == null) return BackgroundConfig()
        val type: BackgroundMediaType? = raw.type
        val scaleMode: BackgroundScaleMode? = raw.mediaScaleModeSafe()
        val origName: String? = raw.originalName
        return BackgroundConfig(
            type = type ?: BackgroundMediaType.NONE,
            localPath = raw.localPath,
            originalName = origName.orEmpty(),
            fileSizeBytes = raw.fileSizeBytes.coerceAtLeast(0L),
            scaleMode = scaleMode ?: BackgroundScaleMode.CROP,
            zoom = (if (raw.zoom <= 0f) 1.0f else raw.zoom).coerceIn(0.5f, 4.0f),
            panX = raw.panX,
            panY = raw.panY,
            dimAlpha = raw.dimAlpha.coerceIn(0f, 1f),
            blurRadiusDp = raw.blurRadiusDp.coerceIn(0f, 40f),
            opacity = (if (raw.opacity <= 0f && raw.type == BackgroundMediaType.NONE) 1.0f else raw.opacity).coerceIn(0f, 1f),
            brightness = (if (raw.brightness <= 0f) 1.0f else raw.brightness).coerceIn(0.2f, 2.0f),
            videoEnabled = raw.videoEnabled,
            videoMuted = raw.videoMuted,
            videoLoop = raw.videoLoop,
            videoStartMs = raw.videoStartMs.coerceAtLeast(0L),
            videoEndMs = raw.videoEndMs.coerceAtLeast(0L),
            videoDurationMs = raw.videoDurationMs.coerceAtLeast(0L)
        )
    }

    @Suppress("USELESS_CAST")
    private fun BackgroundConfig.mediaScaleModeSafe(): BackgroundScaleMode? = this.scaleMode as BackgroundScaleMode?

    @Suppress("USELESS_ELVIS", "SENSELESS_COMPARISON")
    fun sanitizeWidget(raw: HudWidgetConfig): HudWidgetConfig {
        val safeType = (raw.type as HudWidgetType?) ?: HudWidgetType.CUSTOM_TEXT
        val safeId = (raw.id as String?)?.takeIf { it.isNotBlank() }
            ?: "hud_${safeType.name.lowercase()}_${UUID.randomUUID().toString().take(6)}"
        val safeLabel = (raw.label as String?)?.takeIf { it.isNotBlank() } ?: safeType.label
        val safeTextColor = (raw.textColorHex as String?)?.takeIf { it.isNotBlank() } ?: "#F1F5F9"
        val safeBgColor = (raw.bgColorHex as String?)?.takeIf { it.isNotBlank() } ?: "#10141A"
        val safeBorderColor = (raw.borderColorHex as String?)?.takeIf { it.isNotBlank() } ?: "#2EC46A"
        val safeFont = (raw.fontFamily as HudFontFamily?) ?: HudFontFamily.MONOSPACE
        val safeCustomText = (raw.customText as String?) ?: "Кукурузный Лаунчер"
        val safeShape = (raw.shapeType as HudShapeType?) ?: HudShapeType.ROUNDED_RECT
        val safeScaleMode = (raw.mediaScaleMode as BackgroundScaleMode?) ?: BackgroundScaleMode.CROP
        return HudWidgetConfig(
            id = safeId,
            type = safeType,
            label = safeLabel,
            enabled = raw.enabled,
            xFraction = raw.xFraction.coerceIn(0f, 1f),
            yFraction = raw.yFraction.coerceIn(0f, 1f),
            widthDp = (if (raw.widthDp <= 0) 92 else raw.widthDp).coerceIn(16, 480),
            heightDp = (if (raw.heightDp <= 0) 34 else raw.heightDp).coerceIn(12, 360),
            scale = (if (raw.scale <= 0f) 1.0f else raw.scale).coerceIn(0.4f, 3.0f),
            rotationDeg = raw.rotationDeg,
            opacity = (if (raw.opacity <= 0f) 0.90f else raw.opacity).coerceIn(0.1f, 1.0f),
            textColorHex = safeTextColor,
            bgColorHex = safeBgColor,
            bgAlpha = raw.bgAlpha.coerceIn(0f, 1f),
            borderColorHex = safeBorderColor,
            borderWidthDp = raw.borderWidthDp.coerceIn(0f, 8f),
            cornerRadiusDp = raw.cornerRadiusDp.coerceIn(0, 48),
            paddingDp = raw.paddingDp.coerceIn(0, 24),
            fontFamily = safeFont,
            textSizeSp = (if (raw.textSizeSp <= 0f) 12f else raw.textSizeSp).coerceIn(7f, 36f),
            customText = safeCustomText,
            shapeType = safeShape,
            mediaPath = raw.mediaPath,
            mediaScaleMode = safeScaleMode,
            mediaZoom = (if (raw.mediaZoom <= 0f) 1.0f else raw.mediaZoom).coerceIn(1.0f, 3.0f),
            mediaPanX = raw.mediaPanX,
            mediaPanY = raw.mediaPanY,
            mediaLoop = raw.mediaLoop,
            mediaMuted = raw.mediaMuted,
            mediaVolume = (if (raw.mediaVolume <= 0f && !raw.mediaMuted) 1.0f else raw.mediaVolume).coerceIn(0f, 1f),
            mediaAutoPlay = raw.mediaAutoPlay,
            mediaPlaying = raw.mediaPlaying,
            mediaStartMs = raw.mediaStartMs.coerceAtLeast(0L),
            mediaEndMs = raw.mediaEndMs.coerceAtLeast(0L),
            mediaDurationMs = raw.mediaDurationMs.coerceAtLeast(0L),
            locked = raw.locked
        )
    }

    @Suppress("USELESS_ELVIS", "SENSELESS_COMPARISON")
    fun sanitizeProfile(raw: AppearanceProfile): AppearanceProfile {
        val safeFormat = (raw.format as String?)?.takeIf { it.isNotBlank() } ?: "bcl_hud_profile_v1"
        val safeId = (raw.id as String?)?.takeIf { it.isNotBlank() } ?: "profile_${UUID.randomUUID().toString().take(8)}"
        val safeName = (raw.name as String?)?.takeIf { it.isNotBlank() } ?: "Custom"
        val safeGlobalBg = sanitizeBackground(raw.globalBackground as BackgroundConfig?)
        val safeScreenBgs = (raw.screenBackgrounds as Map<String, BackgroundConfig>?)
            ?.mapValues { (_, v) -> sanitizeBackground(v) }
            ?: emptyMap()
        val safeWidgets = (raw.hudWidgets as List<HudWidgetConfig>?)
            ?.filterNotNull()
            ?.map { sanitizeWidget(it) }
            ?: emptyList()
        val safeControls = raw.virtualControls?.let { GameControlsStore.sanitize(it) }
        return AppearanceProfile(
            format = safeFormat,
            id = safeId,
            name = safeName,
            isActive = raw.isActive,
            updatedAt = if (raw.updatedAt <= 0L) System.currentTimeMillis() else raw.updatedAt,
            globalBackground = safeGlobalBg,
            screenBackgrounds = safeScreenBgs,
            hudWidgets = safeWidgets,
            virtualControls = safeControls,
            showGrid = raw.showGrid,
            snapToGrid = raw.snapToGrid,
            gridSizeDp = (if (raw.gridSizeDp <= 0) 16 else raw.gridSizeDp).coerceIn(4, 64),
            showInGameHud = raw.showInGameHud
        )
    }

    fun loadAll(context: Context): List<AppearanceProfile> {
        val file = storeFile(context)
        if (!file.exists()) {
            val defaults = defaultProfiles()
            persist(context, defaults)
            return defaults
        }
        val parsed = runCatching {
            val type = object : TypeToken<List<AppearanceProfile>>() {}.type
            gson.fromJson<List<AppearanceProfile>>(file.readText(StandardCharsets.UTF_8), type)
                ?.filterNotNull()
                ?.map { sanitizeProfile(it) }
        }.getOrNull()
        return if (parsed.isNullOrEmpty()) {
            val defaults = defaultProfiles()
            persist(context, defaults)
            defaults
        } else {
            if (parsed.none { it.isActive }) {
                parsed.mapIndexed { idx, p -> p.copy(isActive = idx == 0) }
            } else parsed
        }
    }

    fun getActive(context: Context): AppearanceProfile {
        val all = loadAll(context)
        return all.firstOrNull { it.isActive } ?: all.first()
    }

    fun persist(context: Context, profiles: List<AppearanceProfile>) {
        runCatching {
            val tmp = File(storeFile(context).parentFile, "$STORE_FILE.tmp")
            tmp.writeText(gson.toJson(profiles), StandardCharsets.UTF_8)
            if (tmp.exists()) {
                tmp.renameTo(storeFile(context))
            }
        }
    }

    fun saveProfile(context: Context, profile: AppearanceProfile): List<AppearanceProfile> {
        val current = loadAll(context).toMutableList()
        val updated = profile.copy(format = "bcl_hud_profile_v1", updatedAt = System.currentTimeMillis())
        val idx = current.indexOfFirst { it.id == updated.id }
        if (idx >= 0) current[idx] = updated else current.add(updated)
        persist(context, current)
        val vc = updated.virtualControls
        if (updated.isActive && vc != null) {
            GameControlsStore.save(context, vc)
        }
        return current
    }

    fun syncControlsToActiveProfile(context: Context, config: GameControlsConfig): List<AppearanceProfile> {
        val clean = GameControlsStore.sanitize(config)
        val active = getActive(context)
        return saveProfile(context, active.copy(virtualControls = clean))
    }

    fun setActive(context: Context, profileId: String): List<AppearanceProfile> {
        val all = loadAll(context)
        val updated = all.map { it.copy(isActive = it.id == profileId) }
        persist(context, updated)
        val newActive = updated.firstOrNull { it.isActive }
        val linkedControls = newActive?.virtualControls
        if (linkedControls != null) {
            GameControlsStore.save(context, linkedControls)
        }
        return updated
    }

    fun createProfile(context: Context, name: String, cloneFrom: AppearanceProfile? = null): List<AppearanceProfile> {
        val clean = name.trim().ifBlank { "Custom" }
        val base = cloneFrom ?: getActive(context)
        val newProf = base.copy(
            format = "bcl_hud_profile_v1",
            id = "profile_${UUID.randomUUID().toString().take(8)}",
            name = clean,
            isActive = true,
            virtualControls = base.virtualControls ?: GameControlsStore.load(context),
            updatedAt = System.currentTimeMillis()
        )
        val updated = loadAll(context).map { it.copy(isActive = false) } + newProf
        persist(context, updated)
        return updated
    }

    fun duplicateProfile(context: Context, profileId: String): List<AppearanceProfile> {
        val base = loadAll(context).firstOrNull { it.id == profileId } ?: return loadAll(context)
        return createProfile(context, "${base.name} Copy", cloneFrom = base)
    }

    fun renameProfile(context: Context, profileId: String, newName: String): List<AppearanceProfile> {
        val clean = newName.trim().ifBlank { return loadAll(context) }
        val updated = loadAll(context).map {
            if (it.id == profileId) it.copy(name = clean, updatedAt = System.currentTimeMillis()) else it
        }
        persist(context, updated)
        return updated
    }

    fun deleteProfile(context: Context, profileId: String): List<AppearanceProfile> {
        val current = loadAll(context)
        if (current.size <= 1) return current
        val remaining = current.filterNot { it.id == profileId }.toMutableList()
        if (remaining.none { it.isActive }) {
            remaining[0] = remaining[0].copy(isActive = true)
        }
        persist(context, remaining)
        remaining.firstOrNull { it.isActive }?.virtualControls?.let {
            GameControlsStore.save(context, it)
        }
        return remaining
    }

    fun exportProfileToUri(context: Context, profile: AppearanceProfile, uri: Uri): Result<Unit> = runCatching {
        val out = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Unable to open output stream")
        out.use { it.write(gson.toJson(profile).toByteArray(StandardCharsets.UTF_8)) }
    }

    fun importProfileFromUri(context: Context, uri: Uri): Result<AppearanceProfile> = runCatching {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open profile file")
        val text = input.use { it.readBytes().toString(StandardCharsets.UTF_8) }
        val rawParsed = gson.fromJson(text, AppearanceProfile::class.java)
            ?: throw IllegalArgumentException("Invalid appearance profile JSON")
        val parsed = sanitizeProfile(rawParsed)
        val imported = parsed.copy(
            id = "imported_${UUID.randomUUID().toString().take(8)}",
            isActive = true,
            updatedAt = System.currentTimeMillis()
        )
        val updated = loadAll(context).map { it.copy(isActive = false) } + imported
        persist(context, updated)
        imported
    }

    data class ImportedMedia(
        val localPath: String,
        val originalName: String,
        val fileSizeBytes: Long,
        val durationMs: Long = 0L
    )

    fun importImage(context: Context, uri: Uri): Result<ImportedMedia> = runCatching {
        val cr = context.contentResolver
        val info = queryDisplayNameAndSize(context, uri)
        val ext = guessExtension(info.first, cr.getType(uri), fallback = "jpg")
        require(ext in ALLOWED_IMAGE_EXT) { "Unsupported image format .$ext (use JPG, PNG, or WEBP)" }
        if (info.second > MAX_IMAGE_BYTES) {
            throw IllegalArgumentException("Image exceeds 20 MB limit")
        }

        val dest = File(mediaDir(context), "img_${UUID.randomUUID().toString().take(8)}.$ext")
        var copied = 0L
        cr.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { out ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    copied += n
                    if (copied > MAX_IMAGE_BYTES) {
                        dest.delete()
                        throw IllegalArgumentException("Image exceeds 20 MB limit")
                    }
                    out.write(buf, 0, n)
                }
            }
        } ?: throw IllegalStateException("Unable to read selected image")

        ImportedMedia(
            localPath = dest.absolutePath,
            originalName = info.first.ifBlank { dest.name },
            fileSizeBytes = copied
        )
    }

    fun importVideo(context: Context, uri: Uri): Result<ImportedMedia> = runCatching {
        val cr = context.contentResolver
        val info = queryDisplayNameAndSize(context, uri)
        val ext = guessExtension(info.first, cr.getType(uri), fallback = "mp4")
        require(ext in ALLOWED_VIDEO_EXT) { "Unsupported video format .$ext (use MP4, WEBM, MKV, or MOV)" }
        if (info.second > MAX_VIDEO_BYTES) {
            throw IllegalArgumentException("Video exceeds 80 MB limit — pick a shorter/smaller clip")
        }

        val dest = File(mediaDir(context), "vid_${UUID.randomUUID().toString().take(8)}.$ext")
        var copied = 0L
        cr.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { out ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    copied += n
                    if (copied > MAX_VIDEO_BYTES) {
                        dest.delete()
                        throw IllegalArgumentException("Video exceeds 80 MB limit")
                    }
                    out.write(buf, 0, n)
                }
            }
        } ?: throw IllegalStateException("Unable to read selected video")

        val durationMs = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(dest.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally {
                retriever.release()
            }
        }.getOrDefault(0L)

        if (durationMs > MAX_VIDEO_DURATION_MS) {
            dest.delete()
            throw IllegalArgumentException("Video is ${durationMs / 1000}s long (limit: ${MAX_VIDEO_DURATION_MS / 1000}s to save RAM/battery)")
        }

        ImportedMedia(
            localPath = dest.absolutePath,
            originalName = info.first.ifBlank { dest.name },
            fileSizeBytes = copied,
            durationMs = durationMs
        )
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment.orEmpty()
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0 && !c.isNull(nIdx)) name = c.getString(nIdx)
                    if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
                }
            }
        }
        return name to size
    }

    private fun guessExtension(fileName: String, mimeType: String?, fallback: String): String {
        val extFromName = fileName.substringAfterLast('.', "").lowercase()
        if (extFromName in ALLOWED_IMAGE_EXT || extFromName in ALLOWED_VIDEO_EXT) return extFromName
        return when (mimeType?.lowercase()) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"
            "video/quicktime" -> "mov"
            "video/3gpp" -> "3gp"
            else -> fallback
        }
    }

    fun makeBackgroundFromImage(media: ImportedMedia, existing: BackgroundConfig): BackgroundConfig =
        existing.copy(
            type = BackgroundMediaType.IMAGE,
            localPath = media.localPath,
            originalName = media.originalName,
            fileSizeBytes = media.fileSizeBytes,
            zoom = 1.0f,
            panX = 0.0f,
            panY = 0.0f,
            videoStartMs = 0L,
            videoEndMs = 0L,
            videoDurationMs = 0L
        )

    fun makeBackgroundFromVideo(media: ImportedMedia, existing: BackgroundConfig): BackgroundConfig =
        existing.copy(
            type = BackgroundMediaType.VIDEO,
            localPath = media.localPath,
            originalName = media.originalName,
            fileSizeBytes = media.fileSizeBytes,
            videoEnabled = true,
            videoStartMs = 0L,
            videoEndMs = media.durationMs,
            videoDurationMs = media.durationMs,
            zoom = 1.0f,
            panX = 0.0f,
            panY = 0.0f
        )
}
