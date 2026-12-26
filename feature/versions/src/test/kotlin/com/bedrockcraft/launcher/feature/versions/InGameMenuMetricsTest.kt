package com.bedrockcraft.launcher.feature.versions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InGameMenuMetricsTest {
    @Test
    fun computePanelSpec_landscapeUsesCompactTwoPaneRail() {
        val spec = InGameMenuMetrics.computePanelSpec(usableWidthPx = 2400, usableHeightPx = 1080, density = 3.0f)
        assertFalse(spec.useTopTabs)
        assertTrue(spec.sidebarWidthPx >= (140 * 3.0f).toInt())
        assertTrue(spec.widthPx < 2400)
        assertTrue(spec.heightPx < 1080)
    }

    @Test
    fun computePanelSpec_narrowPortraitSwitchesToTopTabs() {
        val spec = InGameMenuMetrics.computePanelSpec(usableWidthPx = 1080, usableHeightPx = 2200, density = 3.0f)
        assertTrue(spec.useTopTabs)
        assertEquals(0, spec.sidebarWidthPx)
        assertTrue(spec.widthPx <= 1080)
    }

    @Test
    fun computePanelSpec_smallWindowNeverExceedsUsableBounds() {
        val spec = InGameMenuMetrics.computePanelSpec(usableWidthPx = 640, usableHeightPx = 480, density = 2.0f)
        assertTrue(spec.widthPx <= 640)
        assertTrue(spec.heightPx <= 480)
    }

    @Test
    fun formatTimer_formatsMinutesAndHours() {
        assertEquals("00:00", InGameMenuMetrics.formatTimer(-5))
        assertEquals("01:09", InGameMenuMetrics.formatTimer(69))
        assertEquals("1:02:03", InGameMenuMetrics.formatTimer(3723))
    }

    @Test
    fun formatCps_andClampFraction() {
        assertEquals("7 | 12", InGameMenuMetrics.formatCps(7, 12))
        assertEquals("0 | 0", InGameMenuMetrics.formatCps(-1, -4))
        assertEquals(0.02f, InGameMenuMetrics.clampFraction(-1f, 0.02f, 0.96f), 0.0001f)
        assertEquals(0.96f, InGameMenuMetrics.clampFraction(2f, 0.02f, 0.96f), 0.0001f)
    }
}
