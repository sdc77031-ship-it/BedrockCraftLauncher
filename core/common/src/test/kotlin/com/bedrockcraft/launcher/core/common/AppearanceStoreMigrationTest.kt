package com.bedrockcraft.launcher.core.common

import com.bedrockcraft.launcher.core.model.AppearanceProfile
import com.bedrockcraft.launcher.core.model.BackgroundScaleMode
import com.bedrockcraft.launcher.core.model.ButtonContext
import com.bedrockcraft.launcher.core.model.HudAnchor
import com.bedrockcraft.launcher.core.model.HudWidgetStyle
import com.bedrockcraft.launcher.core.model.HudWidgetType
import com.bedrockcraft.launcher.core.model.KeyBehavior
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        assertEquals(HudAnchor.TOP_LEFT, w.anchor)
        assertEquals(HudWidgetStyle.BADGE, w.widgetStyle)
        assertEquals("#E8EAEE", w.textColorHex)
        assertEquals("#14161A", w.bgColorHex)
        assertEquals("#D4A03E", w.borderColorHex)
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
        assertEquals("#E8EAEE", b.textColorHex)
        assertEquals("#14161A", b.bgColorHex)
        assertEquals("#6E7582", b.borderColorHex)
        assertEquals("CENTER", b.textAlign)
        assertEquals("", b.iconName)
        assertEquals(ButtonContext.ALL, b.context)
        assertEquals(emptyList<Int>(), b.comboKeyCodes)
        assertEquals(emptyList<Int>(), b.macroSequence)
        val copied = b.copy(visible = false)
        assertEquals(false, copied.visible)
    }

    @Test
    fun anchorMathRoundTripsAllNineAnchorsAcrossAspectRatiosAndCutouts() {
        data class ScreenCase(val cw: Float, val ch: Float, val sl: Float, val st: Float, val sr: Float, val sb: Float)
        val screens = listOf(
            ScreenCase(1920f, 1080f, 0f, 0f, 0f, 0f),     // 16:9
            ScreenCase(2400f, 1080f, 88f, 0f, 24f, 40f)   // 20:9 + cutout
        )
        for (s in screens) {
            for (anchor in HudAnchor.entries) {
                val (px, py) = AppearanceStore.resolveWidgetPosition(anchor, 0.12f, 0.25f, s.cw, s.ch, 120f, 60f, s.sl, s.st, s.sr, s.sb)
                assertTrue(px >= s.sl && px <= s.cw - s.sr - 120f)
                assertTrue(py >= s.st && py <= s.ch - s.sb - 60f)
                val (fx, fy) = AppearanceStore.positionToFraction(anchor, px, py, s.cw, s.ch, 120f, 60f, s.sl, s.st, s.sr, s.sb)
                assertEquals(0.12f, fx, 0.002f)
                assertEquals(0.25f, fy, 0.002f)
            }
        }
    }

    @Test
    fun mediaWidgetsDefaultToFitWithoutClippingAndBatteryRamExist() {
        val img = AppearanceStore.createDefaultWidget(HudWidgetType.IMAGE_WIDGET)
        val vid = AppearanceStore.createDefaultWidget(HudWidgetType.VIDEO_WIDGET)
        assertEquals(BackgroundScaleMode.FIT, img.mediaScaleMode)
        assertEquals(0, img.cornerRadiusDp)
        assertTrue(img.lockAspect)
        assertEquals(BackgroundScaleMode.FIT, vid.mediaScaleMode)
        assertEquals(0, vid.cornerRadiusDp)
        assertEquals(HudWidgetType.BATTERY, AppearanceStore.createDefaultWidget(HudWidgetType.BATTERY).type)
        assertEquals(HudWidgetType.RAM, AppearanceStore.createDefaultWidget(HudWidgetType.RAM).type)
    }
}
