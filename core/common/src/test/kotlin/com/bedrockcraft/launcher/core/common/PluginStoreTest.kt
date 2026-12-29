package com.bedrockcraft.launcher.core.common

import com.bedrockcraft.launcher.core.model.LauncherPluginType
import com.bedrockcraft.launcher.core.model.PluginManifest
import com.bedrockcraft.launcher.core.model.PluginPermission
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

class PluginStoreTest {
    private fun findSample(name: String): File {
        val candidates = listOf(File("../../samples/$name"), File("samples/$name"))
        val file = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected samples/$name to exist", file)
        return file!!
    }

    @Test
    fun sampleCornplugFileIsValidAndPassesManifestValidation() {
        val raw = findSample("corn_demo.cornplug").readText(StandardCharsets.UTF_8)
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

    @Test
    fun secondSamplePvpHudCornplugIsValid() {
        val raw = findSample("corn_pvp_hud.cornplug").readText(StandardCharsets.UTF_8)
        val parsed = Gson().fromJson(raw, PluginManifest::class.java)
        val result = PluginStore.validateManifest(parsed)
        assertTrue("PvP HUD manifest validation failed: ${result.exceptionOrNull()}", result.isSuccess)
        val valid = result.getOrThrow()
        assertEquals("corn.preset.pvp_compact", valid.id)
        assertEquals(1, valid.apiVersion)
        assertTrue(valid.extraWidgets.isNotEmpty())
        assertTrue(valid.quickMenuActions.isNotEmpty())
    }

    @Test
    fun rejectsPathTraversalAndUnsupportedApiVersion() {
        val traversal = PluginManifest(
            id = "evil.plugin",
            name = "Evil",
            version = "1.0.0",
            author = "x",
            description = "d",
            apiVersion = 1,
            type = LauncherPluginType.WIDGET,
            entryPoint = "../secret/payload.dex"
        )
        assertTrue(PluginStore.validateManifest(traversal).isFailure)

        val badApi = traversal.copy(entryPoint = "", apiVersion = 99)
        assertTrue(PluginStore.validateManifest(badApi).isFailure)
    }

    @Test
    fun sanitizesLegacyMinimalManifestWithNullListsAndTheme() {
        val minimalJson = """
            {
              "id": "legacy.theme",
              "name": "Legacy Theme",
              "version": "1.0",
              "apiVersion": 1,
              "type": "THEME",
              "themeTokens": {
                "id": "leg_t",
                "name": "Legacy",
                "primaryHex": "not-a-color"
              }
            }
        """.trimIndent()
        val raw = Gson().fromJson(minimalJson, PluginManifest::class.java)
        val res = PluginStore.validateManifest(raw)
        assertTrue("Expected legacy manifest to sanitize cleanly: ${res.exceptionOrNull()}", res.isSuccess)
        val clean = res.getOrThrow()
        assertEquals(emptyList<PluginPermission>(), clean.permissions)
        assertEquals(emptyList<String>(), clean.dependencies)
        assertNotNull(clean.themeTokens)
        assertFalse(clean.themeTokens!!.primaryHex == "not-a-color")
    }
}
