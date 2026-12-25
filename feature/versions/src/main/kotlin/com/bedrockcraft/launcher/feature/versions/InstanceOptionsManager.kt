package com.bedrockcraft.launcher.feature.versions

import com.bedrockcraft.launcher.core.model.InstanceOptions
import com.bedrockcraft.launcher.core.model.RendererMode
import java.io.File

/**
 * Reads and writes Minecraft Bedrock `options.txt` scoped exclusively to one instance.
 */
class InstanceOptionsManager(private val storage: InstanceStorageManager) {
    fun load(instanceId: String): InstanceOptions {
        val file = storage.optionsFile(instanceId)
        if (!file.exists()) return InstanceOptions()
        val map = parse(file)
        return InstanceOptions(
            renderDistanceChunks = map["gfx_viewdistance"]?.toIntOrNull()?.div(16)?.coerceIn(4, 32) ?: 12,
            maxFramerate = map["gfx_max_framerate"]?.toIntOrNull()?.coerceIn(20, 240) ?: 60,
            fov = map["gfx_field_of_view"]?.toFloatOrNull()?.coerceIn(30f, 110f) ?: 60f,
            mainVolume = map["audio_main"]?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1.0f,
            musicVolume = map["audio_music"]?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.5f,
            vsyncEnabled = (map["gfx_vsync"] ?: "1") == "1"
        )
    }

    fun save(instanceId: String, options: InstanceOptions) {
        val file = storage.optionsFile(instanceId)
        val map = if (file.exists()) parse(file).toMutableMap() else linkedMapOf()
        map["gfx_viewdistance"] = (options.renderDistanceChunks.coerceIn(4, 32) * 16).toString()
        map["gfx_max_framerate"] = options.maxFramerate.coerceIn(20, 240).toString()
        map["gfx_field_of_view"] = options.fov.coerceIn(30f, 110f).toString()
        map["audio_main"] = options.mainVolume.coerceIn(0f, 1f).toString()
        map["audio_music"] = options.musicVolume.coerceIn(0f, 1f).toString()
        map["gfx_vsync"] = if (options.vsyncEnabled) "1" else "0"
        file.writeText(map.entries.joinToString("\n") { "${it.key}:${it.value}" } + "\n")
    }

    /**
     * Applies [mode] directly into this instance's isolated `options.txt`.
     * `AUTO` leaves the existing game configuration untouched.
     */
    fun applyRendererMode(instanceId: String, mode: RendererMode): String {
        if (mode == RendererMode.AUTO) return "AUTO (options.txt unchanged)"
        val file = storage.optionsFile(instanceId)
        val map = if (file.exists()) parse(file).toMutableMap() else linkedMapOf()
        val summary = when (mode) {
            RendererMode.AUTO -> "AUTO"
            RendererMode.OPENGL_ES -> {
                map["graphics_api"] = "0"
                map["graphics_mode"] = "1"
                map["graphics_mode_switch"] = "1"
                "OpenGL ES (graphics_api:0, graphics_mode:1)"
            }
            RendererMode.VULKAN -> {
                map["graphics_api"] = "1"
                map["graphics_mode_switch"] = "1"
                "Vulkan Experimental (graphics_api:1)"
            }
            RendererMode.VIBRANT_VISUALS -> {
                map["graphics_mode"] = "2"
                map["graphics_mode_switch"] = "1"
                "Deferred / Vibrant Visuals (graphics_mode:2)"
            }
        }
        file.writeText(map.entries.joinToString("\n") { "${it.key}:${it.value}" } + "\n")
        return summary
    }

    private fun parse(file: File): Map<String, String> = buildMap {
        runCatching {
            file.forEachLine { line ->
                val idx = line.indexOf(':')
                if (idx > 0) put(line.substring(0, idx), line.substring(idx + 1))
            }
        }
    }
}
