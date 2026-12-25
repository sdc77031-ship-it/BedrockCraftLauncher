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
            id = "preset_battery",
            name = "Battery Saver",
            isBuiltIn = true,
            renderDistanceChunks = 6,
            maxFramerate = 30,
            fov = 60f,
            vsyncEnabled = true,
            lowMemoryMode = true,
            animationsEnabled = false,
            rendererMode = RendererMode.OPENGL_ES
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
                        }.getOrDefault(RendererMode.AUTO)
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
