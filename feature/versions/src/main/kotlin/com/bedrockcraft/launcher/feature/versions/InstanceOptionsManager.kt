package com.bedrockcraft.launcher.feature.versions

import com.bedrockcraft.launcher.core.model.InstanceOptions
import com.bedrockcraft.launcher.core.model.RendererMode
import java.io.File

/**
 * Reads and writes Minecraft Bedrock `options.txt` scoped exclusively to one instance.
 * Preserves every unknown Bedrock key verbatim.
 */
class InstanceOptionsManager(private val storage: InstanceStorageManager) {
    fun load(instanceId: String): InstanceOptions =
        loadFromFile(storage.optionsFile(instanceId))

    fun save(instanceId: String, options: InstanceOptions) {
        saveToFile(storage.optionsFile(instanceId), options)
    }

    fun loadRaw(instanceId: String): Map<String, String> =
        parse(storage.optionsFile(instanceId))

    fun saveRaw(instanceId: String, map: Map<String, String>) {
        val file = storage.optionsFile(instanceId)
        file.parentFile?.mkdirs()
        file.writeText(map.entries.joinToString("\n") { "${it.key}:${it.value}" } + "\n")
    }

    fun loadFromFile(file: File): InstanceOptions = readOptionsFromFile(file)
    fun saveToFile(file: File, options: InstanceOptions) = writeOptionsToFile(file, options)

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

    companion object {
        fun readOptionsFromFile(file: File): InstanceOptions {
            if (!file.exists()) return InstanceOptions()
            val map = parse(file)
            val rawFps = map["gfx_max_framerate"]?.toIntOrNull()
            return InstanceOptions(
                renderDistanceChunks = map["gfx_viewdistance"]?.toIntOrNull()?.div(16)?.coerceIn(4, 32) ?: 12,
                maxFramerate = when {
                    rawFps == null -> 60
                    rawFps == 0 -> 0
                    else -> rawFps.coerceIn(20, 240)
                },
                fov = map["gfx_field_of_view"]?.toFloatOrNull()?.coerceIn(30f, 110f) ?: 60f,
                gamma = map["gfx_gamma"]?.toFloatOrNull()?.coerceIn(0f, 5f) ?: 0.5f,
                guiScale = map["gfx_guiscale"]?.toIntOrNull()?.coerceIn(-2, 2) ?: -1,
                mainVolume = map["audio_main"]?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1.0f,
                musicVolume = map["audio_music"]?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.5f,
                vsyncEnabled = (map["gfx_vsync"] ?: "1") == "1",
                fancyGraphics = (map["gfx_fancygraphics"] ?: "1") == "1",
                viewBobbing = (map["gfx_viewbobbing"] ?: "1") == "1",
                smoothLighting = (map["gfx_smoothlighting"] ?: "1") == "1",
                multithreadedRendering = (map["gfx_multithreaded_rendering"] ?: "1") == "1",
                showCoordinates = (map["dev_showcoordinates"] ?: map["game_showcoordinates"] ?: "0") == "1",
                sensitivity = map["ctrl_sensitivity"]?.toFloatOrNull()?.coerceIn(0.01f, 1f) ?: 0.5f,
                invertMouse = (map["ctrl_invertmouse"] ?: "0") == "1"
            )
        }

        fun writeOptionsToFile(file: File, options: InstanceOptions) {
            file.parentFile?.mkdirs()
            val map = if (file.exists()) parse(file).toMutableMap() else linkedMapOf()
            map["gfx_viewdistance"] = (options.renderDistanceChunks.coerceIn(4, 32) * 16).toString()
            map["gfx_max_framerate"] = if (options.maxFramerate <= 0) "0" else options.maxFramerate.coerceIn(20, 240).toString()
            map["gfx_field_of_view"] = options.fov.coerceIn(30f, 110f).toString()
            map["gfx_gamma"] = options.gamma.coerceIn(0f, 5f).toString()
            map["gfx_guiscale"] = options.guiScale.coerceIn(-2, 2).toString()
            map["audio_main"] = options.mainVolume.coerceIn(0f, 1f).toString()
            map["audio_music"] = options.musicVolume.coerceIn(0f, 1f).toString()
            map["gfx_vsync"] = if (options.vsyncEnabled) "1" else "0"
            map["gfx_fancygraphics"] = if (options.fancyGraphics) "1" else "0"
            map["gfx_viewbobbing"] = if (options.viewBobbing) "1" else "0"
            map["gfx_smoothlighting"] = if (options.smoothLighting) "1" else "0"
            map["gfx_multithreaded_rendering"] = if (options.multithreadedRendering) "1" else "0"
            map["dev_showcoordinates"] = if (options.showCoordinates) "1" else "0"
            map["ctrl_sensitivity"] = options.sensitivity.coerceIn(0.01f, 1f).toString()
            map["ctrl_invertmouse"] = if (options.invertMouse) "1" else "0"
            file.writeText(map.entries.joinToString("\n") { "${it.key}:${it.value}" } + "\n")
        }

        fun parse(file: File): Map<String, String> = linkedMapOf<String, String>().apply {
            if (!file.exists()) return@apply
            runCatching {
                file.forEachLine { line ->
                    val idx = line.indexOf(':')
                    if (idx > 0) put(line.substring(0, idx), line.substring(idx + 1))
                }
            }
        }
    }
}
