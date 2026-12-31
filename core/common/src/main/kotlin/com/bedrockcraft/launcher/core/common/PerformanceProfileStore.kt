package com.bedrockcraft.launcher.core.common

import android.content.Context
import com.bedrockcraft.launcher.core.model.PerformanceProfile
import com.bedrockcraft.launcher.core.model.RendererMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Manages built-in presets and user-saved performance/graphics configuration profiles.
 * Profiles map strictly to real Minecraft `options.txt` keys and real launcher toggles
 * (never fake "FPS booster" flags).
 */
object PerformanceProfileStore {
    private const val FILE_NAME = "perf_profiles.json"

    val builtInPresets: List<PerformanceProfile> = listOf(
        PerformanceProfile(
            id = "preset_ultra_low",
            name = "Ultra Low (Weak Device)",
            isBuiltIn = true,
            renderDistanceChunks = 4,
            maxFramerate = 30,
            fov = 60f,
            vsyncEnabled = true,
            lowMemoryMode = true,
            animationsEnabled = false,
            rendererMode = RendererMode.OPENGL_ES_POTATO,
            fancyGraphics = false,
            smoothLighting = false,
            renderClouds = false,
            fancySkies = false,
            bubbleParticles = false,
            msaaSamples = 1,
            texelAa = false,
            upscaling = true,
            asyncTextureLoads = true,
            maxDequeuedTexturesPerFrame = 4,
            screenAnimations = false
        ),
        PerformanceProfile(
            id = "preset_low_60",
            name = "Low-End 60 FPS",
            isBuiltIn = true,
            renderDistanceChunks = 6,
            maxFramerate = 60,
            fov = 60f,
            vsyncEnabled = false,
            lowMemoryMode = true,
            animationsEnabled = false,
            rendererMode = RendererMode.OPENGL_ES_POTATO,
            fancyGraphics = false,
            smoothLighting = false,
            renderClouds = false,
            fancySkies = false,
            bubbleParticles = false,
            msaaSamples = 1,
            texelAa = false,
            upscaling = true,
            asyncTextureLoads = true,
            maxDequeuedTexturesPerFrame = 6,
            screenAnimations = false
        ),
        PerformanceProfile(
            id = "preset_battery",
            name = "Battery Saver",
            isBuiltIn = true,
            renderDistanceChunks = 6,
            maxFramerate = 30,
            fov = 60f,
            vsyncEnabled = true,
            lowMemoryMode = true,
            animationsEnabled = false,
            rendererMode = RendererMode.OPENGL_ES_SIMPLE,
            fancyGraphics = false,
            smoothLighting = false,
            renderClouds = false,
            fancySkies = false,
            bubbleParticles = false,
            msaaSamples = 1,
            texelAa = false,
            upscaling = false,
            asyncTextureLoads = true,
            maxDequeuedTexturesPerFrame = 8,
            screenAnimations = false
        ),
        PerformanceProfile(
            id = "preset_vulkan_lite",
            name = "Vulkan Lite",
            isBuiltIn = true,
            renderDistanceChunks = 8,
            maxFramerate = 60,
            fov = 65f,
            vsyncEnabled = false,
            lowMemoryMode = false,
            animationsEnabled = true,
            rendererMode = RendererMode.VULKAN_SIMPLE,
            fancyGraphics = false,
            smoothLighting = false,
            renderClouds = false,
            fancySkies = false,
            bubbleParticles = false,
            msaaSamples = 1,
            texelAa = false,
            upscaling = false,
            asyncTextureLoads = true,
            maxDequeuedTexturesPerFrame = 12,
            screenAnimations = true
        ),
        PerformanceProfile(
            id = "preset_balanced",
            name = "Balanced",
            isBuiltIn = true,
            renderDistanceChunks = 12,
            maxFramerate = 60,
            fov = 65f,
            vsyncEnabled = true,
            lowMemoryMode = false,
            animationsEnabled = true,
            rendererMode = RendererMode.AUTO
        ),
        PerformanceProfile(
            id = "preset_quality",
            name = "Quality",
            isBuiltIn = true,
            renderDistanceChunks = 18,
            maxFramerate = 120,
            fov = 75f,
            vsyncEnabled = false,
            lowMemoryMode = false,
            animationsEnabled = true,
            rendererMode = RendererMode.AUTO
        )
    )

    private fun file(context: Context): File = File(context.applicationContext.filesDir, FILE_NAME)

    @Synchronized
    fun loadAll(context: Context): List<PerformanceProfile> = builtInPresets + loadCustom(context)

    @Synchronized
    fun loadCustom(context: Context): List<PerformanceProfile> = runCatching {
        val f = file(context)
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    PerformanceProfile(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        name = obj.optString("name", "Custom"),
                        isBuiltIn = false,
                        renderDistanceChunks = obj.optInt("renderDistanceChunks", 12).coerceIn(4, 32),
                        maxFramerate = obj.optInt("maxFramerate", 60).coerceIn(20, 240),
                        fov = obj.optDouble("fov", 60.0).toFloat().coerceIn(30f, 110f),
                        vsyncEnabled = obj.optBoolean("vsyncEnabled", true),
                        lowMemoryMode = obj.optBoolean("lowMemoryMode", false),
                        animationsEnabled = obj.optBoolean("animationsEnabled", true),
                        rendererMode = runCatching {
                            RendererMode.valueOf(obj.optString("rendererMode", "AUTO"))
                        }.getOrDefault(RendererMode.AUTO),
                        fancyGraphics = obj.optBoolean("fancyGraphics", true),
                        smoothLighting = obj.optBoolean("smoothLighting", true),
                        renderClouds = obj.optBoolean("renderClouds", true),
                        fancySkies = obj.optBoolean("fancySkies", true),
                        bubbleParticles = obj.optBoolean("bubbleParticles", false),
                        msaaSamples = obj.optInt("msaaSamples", 1).coerceIn(1, 4),
                        texelAa = obj.optBoolean("texelAa", false),
                        upscaling = obj.optBoolean("upscaling", false),
                        asyncTextureLoads = obj.optBoolean("asyncTextureLoads", true),
                        maxDequeuedTexturesPerFrame = obj.optInt("maxDequeuedTexturesPerFrame", 16).coerceIn(2, 32),
                        screenAnimations = obj.optBoolean("screenAnimations", true)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun saveCustom(context: Context, profile: PerformanceProfile): List<PerformanceProfile> {
        val clean = profile.copy(
            id = if (profile.id.isBlank() || profile.isBuiltIn) UUID.randomUUID().toString() else profile.id,
            name = profile.name.trim().ifBlank { "Custom Profile" },
            isBuiltIn = false
        )
        val updated = loadCustom(context).filterNot { it.id == clean.id } + clean
        persistCustom(context, updated)
        return builtInPresets + updated
    }

    @Synchronized
    fun deleteCustom(context: Context, profileId: String): List<PerformanceProfile> {
        val updated = loadCustom(context).filterNot { it.id == profileId }
        persistCustom(context, updated)
        return builtInPresets + updated
    }

    private fun persistCustom(context: Context, profiles: List<PerformanceProfile>) {
        runCatching {
            val arr = JSONArray()
            profiles.forEach { p ->
                arr.put(
                    JSONObject()
                        .put("id", p.id)
                        .put("name", p.name)
                        .put("renderDistanceChunks", p.renderDistanceChunks)
                        .put("maxFramerate", p.maxFramerate)
                        .put("fov", p.fov.toDouble())
                        .put("vsyncEnabled", p.vsyncEnabled)
                        .put("lowMemoryMode", p.lowMemoryMode)
                        .put("animationsEnabled", p.animationsEnabled)
                        .put("rendererMode", p.rendererMode.name)
                        .put("fancyGraphics", p.fancyGraphics)
                        .put("smoothLighting", p.smoothLighting)
                        .put("renderClouds", p.renderClouds)
                        .put("fancySkies", p.fancySkies)
                        .put("bubbleParticles", p.bubbleParticles)
                        .put("msaaSamples", p.msaaSamples)
                        .put("texelAa", p.texelAa)
                        .put("upscaling", p.upscaling)
                        .put("asyncTextureLoads", p.asyncTextureLoads)
                        .put("maxDequeuedTexturesPerFrame", p.maxDequeuedTexturesPerFrame)
                        .put("screenAnimations", p.screenAnimations)
                )
            }
            val target = file(context)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(arr.toString())
                tmp.delete()
            }
        }
    }
}
