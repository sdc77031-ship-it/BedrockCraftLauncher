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
}
