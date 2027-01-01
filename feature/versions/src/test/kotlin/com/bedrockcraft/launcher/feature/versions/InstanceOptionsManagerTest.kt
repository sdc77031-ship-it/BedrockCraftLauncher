package com.bedrockcraft.launcher.feature.versions

import com.bedrockcraft.launcher.core.model.InstanceOptions
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class InstanceOptionsManagerTest {

    @Test
    fun roundTripsExtendedOptionsAndPreservesUnknownKeys() {
        val tmp = File.createTempFile("bcl_options_", ".txt")
        try {
            tmp.writeText(
                """
                mp_username:Steve
                gfx_viewdistance:160
                custom_future_flag:42
                gfx_max_framerate:60
                """.trimIndent() + "\n"
            )
            val parsed = InstanceOptionsManager.parse(tmp)
            assertEquals("Steve", parsed["mp_username"])
            assertEquals("42", parsed["custom_future_flag"])

            val updated = InstanceOptions(
                renderDistanceChunks = 18,
                maxFramerate = 0, // unlimited FPS
                fov = 90f,
                gamma = 4.5f,
                guiScale = -2,
                mainVolume = 0.8f,
                musicVolume = 0.1f,
                vsyncEnabled = false,
                fancyGraphics = false,
                viewBobbing = false,
                smoothLighting = true,
                multithreadedRendering = true,
                showCoordinates = true,
                sensitivity = 0.72f,
                invertMouse = true
            )
            InstanceOptionsManager.writeOptionsToFile(tmp, updated)

            val reRead = InstanceOptionsManager.parse(tmp)
            assertEquals("Steve", reRead["mp_username"])
            assertEquals("42", reRead["custom_future_flag"])
            assertEquals("288", reRead["gfx_viewdistance"])
            assertEquals("0", reRead["gfx_max_framerate"])
            assertEquals("90.0", reRead["gfx_field_of_view"])
            assertEquals("4.5", reRead["gfx_gamma"])
            assertEquals("-2", reRead["gfx_guiscale"])
            assertEquals("0", reRead["gfx_vsync"])
            assertEquals("0", reRead["gfx_fancygraphics"])
            assertEquals("0", reRead["gfx_viewbobbing"])
            assertEquals("1", reRead["gfx_smoothlighting"])
            assertEquals("1", reRead["gfx_multithreaded_rendering"])
            assertEquals("1", reRead["dev_showcoordinates"])
            assertEquals("1", reRead["ctrl_invertmouse"])

            val loaded = InstanceOptionsManager.readOptionsFromFile(tmp)
            assertEquals(18, loaded.renderDistanceChunks)
            assertEquals(0, loaded.maxFramerate)
            assertEquals(4.5f, loaded.gamma, 0.01f)
            assertEquals(-2, loaded.guiScale)
            assertEquals(true, loaded.showCoordinates)
            assertEquals(false, loaded.vsyncEnabled)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun roundTripsWeakDeviceGraphicsOptions() {
        val tmp = File.createTempFile("bcl_low_opts_", ".txt")
        try {
            val low = InstanceOptions(
                renderDistanceChunks = 4,
                maxFramerate = 30,
                fancyGraphics = false,
                smoothLighting = false,
                multithreadedRendering = true,
                renderClouds = false,
                fancySkies = false,
                bubbleParticles = false,
                msaaSamples = 1,
                texelAa = false,
                upscaling = true,
                asyncTextureLoads = true,
                maxDequeuedTexturesPerFrame = 4,
                screenAnimations = false
            )
            InstanceOptionsManager.writeOptionsToFile(tmp, low)
            val raw = InstanceOptionsManager.parse(tmp)
            assertEquals("0", raw["gfx_toggleclouds"])
            assertEquals("0", raw["gfx_fancyskies"])
            assertEquals("0", raw["gfx_bubble_particles"])
            assertEquals("1", raw["gfx_msaa"])
            assertEquals("0", raw["gfx_texel_aa_2"])
            assertEquals("1", raw["gfx_upscaling"])
            assertEquals("1", raw["gfx_async_texture_loads"])
            assertEquals("4", raw["gfx_max_dequed_textures_per_frame"])
            assertEquals("0", raw["screen_animations"])
            assertEquals("1", raw["gfx_multithreaded_renderer"])
            assertEquals("1", raw["gfx_multithreaded_rendering"])

            val loaded = InstanceOptionsManager.readOptionsFromFile(tmp)
            assertEquals(false, loaded.renderClouds)
            assertEquals(false, loaded.fancySkies)
            assertEquals(false, loaded.bubbleParticles)
            assertEquals(1, loaded.msaaSamples)
            assertEquals(false, loaded.texelAa)
            assertEquals(true, loaded.upscaling)
            assertEquals(true, loaded.asyncTextureLoads)
            assertEquals(4, loaded.maxDequeuedTexturesPerFrame)
            assertEquals(false, loaded.screenAnimations)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun appliesAllRendererModesWithoutClobberingRenderDistance() {
        val map = linkedMapOf("gfx_viewdistance" to "96", "gfx_max_framerate" to "60", "gfx_raytracing" to "1")
        InstanceOptionsManager.applyRendererModeToMap(map, com.bedrockcraft.launcher.core.model.RendererMode.OPENGL_ES_POTATO)
        assertEquals("0", map["graphics_api"])
        assertEquals("0", map["graphics_mode"])
        assertEquals("0", map["gfx_raytracing"])
        assertEquals("0", map["gfx_toggleclouds"])
        assertEquals("1", map["gfx_upscaling"])
        assertEquals("4", map["gfx_max_dequed_textures_per_frame"])
        assertEquals("96", map["gfx_viewdistance"])
        assertEquals("60", map["gfx_max_framerate"])

        InstanceOptionsManager.applyRendererModeToMap(map, com.bedrockcraft.launcher.core.model.RendererMode.OPENGL_ES_SIMPLE)
        assertEquals("0", map["graphics_api"])
        assertEquals("0", map["graphics_mode"])

        InstanceOptionsManager.applyRendererModeToMap(map, com.bedrockcraft.launcher.core.model.RendererMode.VULKAN_SIMPLE)
        assertEquals("1", map["graphics_api"])
        assertEquals("0", map["graphics_mode"])
        assertEquals("1", map["gfx_msaa"])

        InstanceOptionsManager.applyRendererModeToMap(map, com.bedrockcraft.launcher.core.model.RendererMode.RAY_TRACED)
        assertEquals("3", map["graphics_mode"])
        assertEquals("1", map["gfx_raytracing"])

        InstanceOptionsManager.applyRendererModeToMap(map, com.bedrockcraft.launcher.core.model.RendererMode.VULKAN)
        assertEquals("1", map["graphics_api"])
        assertEquals("1", map["graphics_mode"])
        assertEquals("0", map["gfx_raytracing"])

        InstanceOptionsManager.applyRendererModeToMap(map, com.bedrockcraft.launcher.core.model.RendererMode.VIBRANT_VISUALS)
        assertEquals("2", map["graphics_mode"])
        assertEquals("0", map["gfx_raytracing"])
    }

    @Test
    fun updatesOptionsFileAtomicallyPreservingOtherKeysAndLfFormat() {
        val dir = java.nio.file.Files.createTempDirectory("bcl_opts_dual_").toFile()
        try {
            val file = File(dir, "options.txt")
            file.writeText(
                "mp_username:Player\r\ngfx_viewdistance:192\r\ngfx_max_framerate:120\r\ngraphics_api:0\r\ngraphics_mode:1\r\n"
            )
            val originalBefore = file.readText()
            // AUTO must not modify the file
            val autoRes = InstanceOptionsManager.applyRendererModeToFile(
                file,
                com.bedrockcraft.launcher.core.model.RendererMode.AUTO
            )
            org.junit.Assert.assertTrue(autoRes.isSuccess)
            assertEquals(originalBefore, file.readText())

            // VULKAN updates only renderer keys and preserves others with key:value\n format
            val vkRes = InstanceOptionsManager.applyRendererModeToFile(
                file,
                com.bedrockcraft.launcher.core.model.RendererMode.VULKAN
            )
            org.junit.Assert.assertTrue(vkRes.isSuccess)
            val text = file.readText()
            org.junit.Assert.assertFalse("Expected LF newlines only", text.contains("\r"))
            org.junit.Assert.assertTrue(text.contains("graphics_api:1\n"))
            org.junit.Assert.assertTrue(text.contains("graphics_mode:1\n"))
            org.junit.Assert.assertTrue(text.contains("gfx_raytracing:0\n"))
            org.junit.Assert.assertTrue(text.contains("graphics_mode_switch:1\n"))
            org.junit.Assert.assertTrue(text.contains("mp_username:Player\n"))
            org.junit.Assert.assertTrue(text.contains("gfx_viewdistance:192\n"))
            org.junit.Assert.assertTrue(text.contains("gfx_max_framerate:120\n"))

            val snap = InstanceOptionsManager.snapshotOptions(file, "int")
            assertEquals(true, snap.exists)
            assertEquals("1", snap.graphicsApi)
            assertEquals("1", snap.graphicsMode)
            assertEquals("0", snap.raytracing)
            assertEquals("1", snap.modeSwitch)
            org.junit.Assert.assertTrue(snap.sizeBytes > 0L)
            org.junit.Assert.assertTrue(snap.mtimeMs > 0L)
            org.junit.Assert.assertTrue(snap.toTraceString().contains("int=[exists=true,"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
