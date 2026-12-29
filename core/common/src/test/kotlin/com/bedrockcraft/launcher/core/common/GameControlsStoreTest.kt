package com.bedrockcraft.launcher.core.common

import android.view.KeyEvent
import com.bedrockcraft.launcher.core.model.ButtonContext
import com.bedrockcraft.launcher.core.model.GameControlsConfig
import com.bedrockcraft.launcher.core.model.KeyBehavior
import com.bedrockcraft.launcher.core.model.VirtualKeyButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameControlsStoreTest {

    @Test
    fun sanitizesOutOfBoundsButtonsAndRoundTripsJson() {
        val raw = GameControlsConfig(
            enabled = true,
            unbufferedTouchEnabled = true,
            buttons = listOf(
                VirtualKeyButton(
                    id = "",
                    label = "VERYLONGLABEL1234",
                    keyCode = KeyEvent.KEYCODE_Q,
                    xFraction = 1.9f,
                    yFraction = -0.5f,
                    widthDp = 500,
                    heightDp = 10,
                    opacity = 0.01f,
                    behavior = KeyBehavior.REPEAT,
                    repeatIntervalMs = 5,
                    comboKeyCodes = listOf(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_W),
                    context = ButtonContext.GAMEPLAY,
                    passThrough = true,
                    groupId = "hotbar_drawer",
                    isDrawerToggle = true,
                    macroSequence = (1..12).toList()
                )
            )
        )
        val json = GameControlsStore.encodeJson(raw)
        val decoded = GameControlsStore.decodeJson(json)
        assertTrue(decoded.enabled)
        assertTrue(decoded.unbufferedTouchEnabled)
        val b = decoded.buttons.single()
        assertEquals("VERYLONGLABE", b.label)
        assertEquals(1.0f, b.xFraction, 0.001f)
        assertEquals(0.0f, b.yFraction, 0.001f)
        assertEquals(160, b.widthDp)
        assertEquals(26, b.heightDp)
        assertEquals(0.12f, b.opacity, 0.001f)
        assertEquals(KeyBehavior.REPEAT, b.resolvedBehavior())
        assertEquals(30, b.repeatIntervalMs)
        assertEquals(listOf(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_W), b.comboKeyCodes)
        assertEquals(ButtonContext.GAMEPLAY, b.context)
        assertTrue(b.passThrough)
        assertEquals("hotbar_drawer", b.groupId)
        assertTrue(b.isDrawerToggle)
        assertEquals(8, b.macroSequence.size)
    }

    @Test
    fun presetsAndFullKeyCatalogAreValid() {
        assertTrue(GameControlsStore.presetMinimal().buttons.isNotEmpty())
        assertTrue(GameControlsStore.presetPvp().buttons.size >= 6)
        assertTrue(GameControlsStore.presetSurvival().buttons.isNotEmpty())
        assertTrue(GameControlsStore.presetMiniGames().buttons.size >= 4)
        assertEquals(26, GameControlsStore.keysByCategory(GameControlsStore.KeyCategory.LETTERS).size)
        assertEquals(10, GameControlsStore.keysByCategory(GameControlsStore.KeyCategory.DIGITS).size)
        assertEquals(11, GameControlsStore.keysByCategory(GameControlsStore.KeyCategory.PUNCTUATION).size)
        assertEquals(12, GameControlsStore.keysByCategory(GameControlsStore.KeyCategory.FUNCTION).size)
        assertEquals(5, GameControlsStore.keysByCategory(GameControlsStore.KeyCategory.MOUSE).size)
        assertTrue(GameControlsStore.keysByCategory(GameControlsStore.KeyCategory.NUMPAD).size >= 15)
        assertTrue(GameControlsStore.isMouseCode(GameControlsStore.MOUSE_LEFT))
        assertTrue(GameControlsStore.isMouseCode(GameControlsStore.MOUSE_WHEEL_DOWN))
        assertTrue(GameControlsStore.searchKeys("F5").isNotEmpty())
        assertTrue(GameControlsStore.searchKeys("Caps").isNotEmpty())
    }

    @Test
    fun supportsSixtyPlusButtonsWithoutTruncation() {
        val sixty = (1..60).map { idx ->
            VirtualKeyButton(
                id = "btn_$idx",
                label = "K$idx",
                keyCode = KeyEvent.KEYCODE_A + (idx % 26),
                xFraction = (idx % 10) * 0.09f,
                yFraction = (idx / 10) * 0.14f,
                behavior = KeyBehavior.HOLD
            )
        }
        val cfg = GameControlsConfig(
            enabled = true,
            inputDebugLogEnabled = true,
            buttons = sixty
        )
        val decoded = GameControlsStore.decodeJson(GameControlsStore.encodeJson(cfg))
        assertEquals(60, decoded.buttons.size)
        assertEquals("btn_60", decoded.buttons.last().id)
        assertEquals("K60", decoded.buttons.last().label)
        assertTrue(decoded.inputDebugLogEnabled)
        assertTrue(GameControlsStore.MAX_BUTTONS >= 100)
    }
}
