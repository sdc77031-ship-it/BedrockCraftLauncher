package com.bedrockcraft.launcher.core.common

import com.bedrockcraft.launcher.core.model.AppearanceProfile
import com.bedrockcraft.launcher.core.model.GameControlsConfig
import com.bedrockcraft.launcher.core.model.HudWidgetType
import com.bedrockcraft.launcher.core.model.KeyBehavior
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AppearanceStoreMigrationTest {
    @Test
    fun legacyProfileWithoutFormatOrNewFieldsSanitizesAndCopiesSafely() {
        val legacyProfileJson = """
            {
              "id": "preset_minimal",
              "name": "Minimal",
              "isActive": true,
              "hudWidgets": [
                {
                  "id": "min_fps",
                  "type": "FPS",
                  "label": "FPS",
                  "enabled": true
                }
              ]
            }
        """.trimIndent()
        val raw = Gson().fromJson(legacyProfileJson, AppearanceProfile::class.java)
        val clean = AppearanceStore.sanitizeProfile(raw)
        assertEquals("bcl_hud_profile_v1", clean.format)
        assertEquals(1, clean.hudWidgets.size)
        val w = clean.hudWidgets.single()
        assertEquals(HudWidgetType.FPS, w.type)
        assertEquals("#F1F5F9", w.textColorHex)
        assertEquals("#10141A", w.bgColorHex)
        assertEquals("#2EC46A", w.borderColorHex)
        assertEquals(1.0f, w.mediaVolume, 0.001f)
        // Exact operation that crashed in v3.5.1 (syncControlsToActiveProfile)
        val copied = clean.copy(virtualControls = GameControlsStore.presetMinimal())
        assertNotNull(copied.virtualControls)
    }

    @Test
    fun legacyControlsWithoutStylingFieldsSanitizesSafely() {
        val legacyControlsJson = """
            {
              "enabled": true,
              "buttons": [
                {
                  "id": "k_q",
                  "label": "Q",
                  "keyCode": 45,
                  "xFraction": 0.1,
                  "yFraction": 0.4,
                  "widthDp": 46,
                  "heightDp": 42,
                  "opacity": 0.7,
                  "toggleMode": false,
                  "visible": true
                }
              ]
            }
        """.trimIndent()
        val clean = GameControlsStore.decodeJson(legacyControlsJson)
        val b = clean.buttons.single()
        assertEquals(KeyBehavior.HOLD, b.behavior)
        assertEquals("#F2F2F4", b.textColorHex)
        assertEquals("#18181C", b.bgColorHex)
        assertEquals("#A0A0AC", b.borderColorHex)
        assertEquals("CENTER", b.textAlign)
        assertEquals("", b.iconName)
        assertEquals(emptyList<Int>(), b.comboKeyCodes)
        // Verify copy() also succeeds with zero NPE
        val copied = b.copy(visible = false)
        assertEquals(false, copied.visible)
    }
}
