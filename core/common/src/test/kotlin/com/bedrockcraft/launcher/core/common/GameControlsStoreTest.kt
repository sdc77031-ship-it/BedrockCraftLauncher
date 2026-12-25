package com.bedrockcraft.launcher.core.common

import android.view.KeyEvent
import com.bedrockcraft.launcher.core.model.GameControlsConfig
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
                    label = "VERYLONGLABEL",
                    keyCode = KeyEvent.KEYCODE_Q,
                    xFraction = 1.9f,
                    yFraction = -0.5f,
                    widthDp = 500,
                    heightDp = 10,
                    opacity = 0.01f
                )
            )
        )
        val json = GameControlsStore.encodeJson(raw)
        val decoded = GameControlsStore.decodeJson(json)
        assertTrue(decoded.enabled)
        assertTrue(decoded.unbufferedTouchEnabled)
        val b = decoded.buttons.single()
        assertEquals("VERYLONG", b.label)
        assertEquals(0.96f, b.xFraction, 0.001f)
        assertEquals(0.04f, b.yFraction, 0.001f)
        assertEquals(120, b.widthDp)
        assertEquals(28, b.heightDp)
        assertEquals(0.15f, b.opacity, 0.001f)
    }

    @Test
    fun presetsContainValidNonEmptyButtons() {
        assertTrue(GameControlsStore.presetMinimal().buttons.isNotEmpty())
        assertTrue(GameControlsStore.presetPvp().buttons.size >= 6)
        assertTrue(GameControlsStore.presetSurvival().buttons.isNotEmpty())
    }
}
