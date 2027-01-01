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

    data class OptionsSnapshot(
        val label: String,
        val path: String,
        val exists: Boolean,
        val sizeBytes: Long,
        val mtimeMs: Long,
        val graphicsApi: String?,
        val graphicsMode: String?,
        val raytracing: String?,
        val modeSwitch: String?
    ) {
        fun toTraceString(): String =
            "$label=[exists=$exists, size=$sizeBytes, mtime=$mtimeMs, " +
                "graphics_api=${graphicsApi ?: "-"}, graphics_mode=${graphicsMode ?: "-"}, " +
                "gfx_raytracing=${raytracing ?: "-"}, graphics_mode_switch=${modeSwitch ?: "-"}]"
    }

    data class ApplyRendererResult(
        val mode: RendererMode,
        val summary: String,
        val outcomes: List<String>
    )

    /**
     * Applies [mode] directly into this instance's isolated `options.txt` files.
     * `AUTO` leaves both files untouched.
     */
    fun applyRendererMode(instanceId: String, mode: RendererMode): String {
        val detailed = applyRendererModeDetailed(instanceId, mode)
        return detailed.summary
    }

    /**
     * Applies [mode] to `external/.../options.txt`, and also to `internal/.../options.txt`
     * if that file or its parent directory `internal/games/com.mojang/minecraftpe/` already exists.
     * Only renderer-related keys are modified; all other keys (including `gfx_viewdistance` and
     * `gfx_max_framerate`) are preserved verbatim.
     */
    fun applyRendererModeDetailed(instanceId: String, mode: RendererMode): ApplyRendererResult {
        if (mode == RendererMode.AUTO) {
            return ApplyRendererResult(
                mode = mode,
                summary = "AUTO (options.txt unchanged)",
                outcomes = listOf("ext=unchanged(AUTO)", "int=unchanged(AUTO)")
            )
        }
        val extFile = storage.externalOptionsFile(instanceId)
        val intFile = storage.internalOptionsFile(instanceId)
        val outcomes = mutableListOf<String>()
        var lastSummary = mode.name

        val extResult = applyRendererModeToFile(extFile, mode)
        extResult.onSuccess { s ->
            lastSummary = s
            outcomes.add("ext=written(${extFile.absolutePath})")
        }.onFailure { err ->
            outcomes.add("ext=error(${err.javaClass.simpleName}:${err.message})")
        }

        val shouldUpdateInternal = intFile.exists() || intFile.parentFile?.isDirectory == true
        if (shouldUpdateInternal) {
            val intResult = applyRendererModeToFile(intFile, mode)
            intResult.onSuccess { s ->
                lastSummary = s
                outcomes.add("int=written(${intFile.absolutePath})")
            }.onFailure { err ->
                outcomes.add("int=error(${err.javaClass.simpleName}:${err.message})")
            }
        } else {
            outcomes.add("int=skipped(missing)")
        }

        return ApplyRendererResult(
            mode = mode,
            summary = lastSummary,
            outcomes = outcomes
        )
    }

    companion object {
        fun snapshotOptions(file: File, label: String): OptionsSnapshot {
            val exists = file.isFile
            val size = if (exists) runCatching { file.length() }.getOrDefault(-1L) else 0L
            val mtime = if (exists) runCatching { file.lastModified() }.getOrDefault(0L) else 0L
            val map = if (exists) parse(file) else emptyMap()
            return OptionsSnapshot(
                label = label,
                path = file.absolutePath,
                exists = exists,
                sizeBytes = size,
                mtimeMs = mtime,
                graphicsApi = map["graphics_api"],
                graphicsMode = map["graphics_mode"],
                raytracing = map["gfx_raytracing"],
                modeSwitch = map["graphics_mode_switch"]
            )
        }

        fun applyRendererModeToFile(file: File, mode: RendererMode): Result<String> = runCatching {
            if (mode == RendererMode.AUTO) return@runCatching "AUTO (options.txt unchanged)"
            val map = if (file.exists()) parse(file).toMutableMap() else linkedMapOf()
            val summary = applyRendererModeToMap(map, mode)
            writeMapAtomically(file, map)
            summary
        }

        private fun writeMapAtomically(file: File, map: Map<String, String>) {
            val parent = file.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            val payload = buildString {
                for ((k, v) in map) {
                    append(k).append(':').append(v).append('\n')
                }
            }.toByteArray(Charsets.UTF_8)
            val tmp = File(parent ?: File("."), "${file.name}.bcl.tmp")
            try {
                java.io.FileOutputStream(tmp, false).use { fos ->
                    fos.write(payload)
                    fos.flush()
                    runCatching { fos.fd.sync() }
                }
                if (!tmp.renameTo(file)) {
                    // Fallback on filesystems where renameTo over an existing file returns false
                    java.io.FileOutputStream(file, false).use { fos ->
                        fos.write(payload)
                        fos.flush()
                        runCatching { fos.fd.sync() }
                    }
                    tmp.delete()
                }
            } catch (t: Throwable) {
                runCatching { tmp.delete() }
                throw t
            }
        }

        fun applyRendererModeToMap(map: MutableMap<String, String>, mode: RendererMode): String = when (mode) {
            RendererMode.AUTO -> "AUTO (options.txt unchanged)"
            RendererMode.OPENGL_ES_POTATO -> {
                map["graphics_api"] = "0"
                map["graphics_mode"] = "0"
                map["graphics_mode_switch"] = "1"
                map["gfx_raytracing"] = "0"
                map["gfx_fancygraphics"] = "0"
                map["gfx_smoothlighting"] = "0"
                map["gfx_fancyskies"] = "0"
                map["gfx_toggleclouds"] = "0"
                map["gfx_bubble_particles"] = "0"
                map["gfx_msaa"] = "1"
                map["gfx_texel_aa_2"] = "0"
                map["gfx_upscaling"] = "1"
                map["gfx_async_texture_loads"] = "1"
                map["gfx_max_dequed_textures_per_frame"] = "4"
                map["gfx_multithreaded_renderer"] = "1"
                map["gfx_multithreaded_rendering"] = "1"
                map["screen_animations"] = "0"
                "OpenGL ES Lite / Potato (graphics_api:0, graphics_mode:0, MSAA:1, texQ:4)"
            }
            RendererMode.OPENGL_ES_SIMPLE -> {
                map["graphics_api"] = "0"
                map["graphics_mode"] = "0"
                map["graphics_mode_switch"] = "1"
                map["gfx_raytracing"] = "0"
                map["gfx_fancygraphics"] = "0"
                map["gfx_smoothlighting"] = "0"
                map["gfx_fancyskies"] = "0"
                map["gfx_toggleclouds"] = "0"
                map["gfx_msaa"] = "1"
                "OpenGL ES Simple (graphics_api:0, graphics_mode:0, MSAA:1)"
            }
            RendererMode.OPENGL_ES -> {
                map["graphics_api"] = "0"
                map["graphics_mode"] = "1"
                map["graphics_mode_switch"] = "1"
                map["gfx_raytracing"] = "0"
                "OpenGL ES Fancy (graphics_api:0, graphics_mode:1)"
            }
            RendererMode.VULKAN_SIMPLE -> {
                map["graphics_api"] = "1"
                map["graphics_mode"] = "0"
                map["graphics_mode_switch"] = "1"
                map["gfx_raytracing"] = "0"
                map["gfx_fancygraphics"] = "0"
                map["gfx_smoothlighting"] = "0"
                map["gfx_fancyskies"] = "0"
                map["gfx_toggleclouds"] = "0"
                map["gfx_msaa"] = "1"
                "Vulkan Simple (graphics_api:1, graphics_mode:0, MSAA:1)"
            }
            RendererMode.VULKAN -> {
                map["graphics_api"] = "1"
                map["graphics_mode"] = "1"
                map["graphics_mode_switch"] = "1"
                map["gfx_raytracing"] = "0"
                "Vulkan Experimental (graphics_api:1, graphics_mode:1)"
            }
            RendererMode.VIBRANT_VISUALS -> {
                map["graphics_mode"] = "2"
                map["graphics_mode_switch"] = "1"
                map["gfx_raytracing"] = "0"
                "Deferred / Vibrant Visuals (graphics_mode:2)"
            }
            RendererMode.RAY_TRACED -> {
                map["graphics_mode"] = "3"
                map["graphics_mode_switch"] = "1"
                map["gfx_raytracing"] = "1"
                "Ray Traced Experimental (graphics_mode:3, gfx_raytracing:1)"
            }
        }

        fun readOptionsFromFile(file: File): InstanceOptions {
            if (!file.exists()) return InstanceOptions()
            val map = parse(file)
            val rawFps = map["gfx_max_framerate"]?.toIntOrNull()
            val rawMsaa = map["gfx_msaa"]?.toIntOrNull() ?: 1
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
                multithreadedRendering = (map["gfx_multithreaded_renderer"] ?: map["gfx_multithreaded_rendering"] ?: "1") == "1",
                showCoordinates = (map["dev_showcoordinates"] ?: map["game_showcoordinates"] ?: "0") == "1",
                sensitivity = map["ctrl_sensitivity"]?.toFloatOrNull()?.coerceIn(0.01f, 1f) ?: 0.5f,
                invertMouse = (map["ctrl_invertmouse"] ?: "0") == "1",
                renderClouds = (map["gfx_toggleclouds"] ?: "1") == "1",
                fancySkies = (map["gfx_fancyskies"] ?: "1") == "1",
                bubbleParticles = (map["gfx_bubble_particles"] ?: "0") == "1",
                msaaSamples = when {
                    rawMsaa >= 4 -> 4
                    rawMsaa >= 2 -> 2
                    else -> 1
                },
                texelAa = (map["gfx_texel_aa_2"] ?: "0") == "1",
                upscaling = (map["gfx_upscaling"] ?: "0") == "1",
                asyncTextureLoads = (map["gfx_async_texture_loads"] ?: "1") == "1",
                maxDequeuedTexturesPerFrame = map["gfx_max_dequed_textures_per_frame"]?.toIntOrNull()?.coerceIn(2, 32) ?: 16,
                screenAnimations = (map["screen_animations"] ?: "1") == "1"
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
            val mtVal = if (options.multithreadedRendering) "1" else "0"
            map["gfx_multithreaded_rendering"] = mtVal
            map["gfx_multithreaded_renderer"] = mtVal
            map["dev_showcoordinates"] = if (options.showCoordinates) "1" else "0"
            map["ctrl_sensitivity"] = options.sensitivity.coerceIn(0.01f, 1f).toString()
            map["ctrl_invertmouse"] = if (options.invertMouse) "1" else "0"
            map["gfx_toggleclouds"] = if (options.renderClouds) "1" else "0"
            map["gfx_fancyskies"] = if (options.fancySkies) "1" else "0"
            map["gfx_bubble_particles"] = if (options.bubbleParticles) "1" else "0"
            map["gfx_msaa"] = when {
                options.msaaSamples >= 4 -> "4"
                options.msaaSamples >= 2 -> "2"
                else -> "1"
            }
            map["gfx_texel_aa_2"] = if (options.texelAa) "1" else "0"
            map["gfx_upscaling"] = if (options.upscaling) "1" else "0"
            map["gfx_async_texture_loads"] = if (options.asyncTextureLoads) "1" else "0"
            map["gfx_max_dequed_textures_per_frame"] = options.maxDequeuedTexturesPerFrame.coerceIn(2, 32).toString()
            map["screen_animations"] = if (options.screenAnimations) "1" else "0"
            file.writeText(map.entries.joinToString("\n") { "${it.key}:${it.value}" } + "\n")
        }

        fun parse(file: File): Map<String, String> = linkedMapOf<String, String>().apply {
            if (!file.exists()) return@apply
            runCatching {
                file.forEachLine { rawLine ->
                    val line = rawLine.trimEnd('\r')
                    val idx = line.indexOf(':')
                    if (idx > 0) put(line.substring(0, idx), line.substring(idx + 1))
                }
            }
        }
    }
}
