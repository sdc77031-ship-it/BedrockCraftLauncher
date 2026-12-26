package com.bedrockcraft.launcher.feature.versions

import kotlin.math.roundToInt

/**
 * Pure JVM layout and formatting helpers for [InGameMenuLayer].
 * Keeping sizing math and formatters here allows unit-testing across aspect ratios
 * without requiring an Android runtime.
 */
internal object InGameMenuMetrics {
    data class PanelSpec(
        val widthPx: Int,
        val heightPx: Int,
        val useTopTabs: Boolean,
        val sidebarWidthPx: Int
    )

    fun computePanelSpec(usableWidthPx: Int, usableHeightPx: Int, density: Float): PanelSpec {
        val d = density.coerceAtLeast(1f)
        fun dp(v: Int): Int = (v * d).roundToInt()

        val safeW = usableWidthPx.coerceAtLeast(dp(260))
        val safeH = usableHeightPx.coerceAtLeast(dp(220))
        val useTopTabs = safeW < dp(470)

        val targetW = if (useTopTabs) {
            (safeW * 0.92f).roundToInt().coerceIn(dp(248), dp(440))
        } else {
            (safeW * 0.72f).roundToInt().coerceIn(dp(430), dp(560))
        }.coerceAtMost((safeW - dp(12)).coerceAtLeast(dp(240)))

        val targetH = if (useTopTabs) {
            (safeH * 0.68f).roundToInt().coerceIn(dp(240), dp(420))
        } else {
            (safeH * 0.80f).roundToInt().coerceIn(dp(230), dp(350))
        }.coerceAtMost((safeH - dp(12)).coerceAtLeast(dp(200)))

        val sidebarW = if (useTopTabs) 0 else dp(156).coerceAtMost((targetW * 0.34f).roundToInt())

        return PanelSpec(
            widthPx = targetW,
            heightPx = targetH,
            useTopTabs = useTopTabs,
            sidebarWidthPx = sidebarW
        )
    }

    fun formatTimer(elapsedSeconds: Long): String {
        val safe = elapsedSeconds.coerceAtLeast(0L)
        val hrs = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return if (hrs > 0L) "%d:%02d:%02d".format(hrs, mins, secs)
        else "%02d:%02d".format(mins, secs)
    }

    fun formatCps(current: Int, max: Int): String = "${current.coerceAtLeast(0)} | ${max.coerceAtLeast(0)}"

    fun clampFraction(value: Float, min: Float = 0f, max: Float = 1f): Float = value.coerceIn(min, max)
}
