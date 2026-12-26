package com.bedrockcraft.launcher.core.common

import com.bedrockcraft.launcher.core.model.LauncherPluginType
import com.bedrockcraft.launcher.core.model.PluginManifest
import com.bedrockcraft.launcher.core.model.PluginPermission
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

class PluginStoreTest {
    @Test
    fun sampleCornplugFileIsValidAndPassesManifestValidation() {
        val candidates = listOf(
            File("../../samples/corn_demo.cornplug"),
            File("samples/corn_demo.cornplug")
        )
        val file = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected samples/corn_demo.cornplug to exist", file)

        val raw = file!!.readText(StandardCharsets.UTF_8)
        val parsed = Gson().fromJson(raw, PluginManifest::class.java)
        val result = PluginStore.validateManifest(parsed)
        assertTrue("Manifest validation failed: ${result.exceptionOrNull()}", result.isSuccess)

        val valid = result.getOrThrow()
        assertEquals("corn.sample.welcome", valid.id)
        assertEquals(LauncherPluginType.WIDGET, valid.type)
        assertEquals(1, valid.apiVersion)
        assertTrue(valid.permissions.contains(PluginPermission.HOME_WIDGET))
        assertTrue(valid.permissions.contains(PluginPermission.THEME_OVERRIDE))
        assertTrue(valid.permissions.contains(PluginPermission.QUICK_MENU))
        assertEquals(2, valid.extraWidgets.size)
        assertEquals(3, valid.quickMenuActions.size)
        assertNotNull(valid.themeTokens)
        assertEquals("#E0A43B", valid.themeTokens!!.primaryHex)
    }
}
