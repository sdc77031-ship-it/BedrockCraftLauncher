package com.bedrockcraft.launcher.core.common

import android.os.SystemClock
import com.bedrockcraft.launcher.core.model.CpsStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque

/**
 * Shared real-time state for the In-Game Menu, CPS Counter (real user taps only),
 * session timer, and ping telemetry. No automated clicks or fabricated metrics.
 */
object InGameSessionState {
    private val clickTimestampsMs = ArrayDeque<Long>()
    private var maxCps = 0
    private var totalClicks = 0L
    private var firstClickMs = 0L

    private val _cpsStats = MutableStateFlow(CpsStats())
    val cpsStats: StateFlow<CpsStats> = _cpsStats.asStateFlow()

    private val _timerRunning = MutableStateFlow(false)
    val timerRunning: StateFlow<Boolean> = _timerRunning.asStateFlow()

    private val _timerElapsedSec = MutableStateFlow(0L)
    val timerElapsedSec: StateFlow<Long> = _timerElapsedSec.asStateFlow()

    private val _lastPingMs = MutableStateFlow<Long?>(null)
    val lastPingMs: StateFlow<Long?> = _lastPingMs.asStateFlow()

    private val _lastPingLabel = MutableStateFlow("—")
    val lastPingLabel: StateFlow<String> = _lastPingLabel.asStateFlow()

    private val _overlayRunning = MutableStateFlow(false)
    val overlayRunning: StateFlow<Boolean> = _overlayRunning.asStateFlow()

    private var timerAnchorMs = 0L
    private var timerAccumulatedMs = 0L

    @Synchronized
    fun recordRealTap() {
        val now = SystemClock.elapsedRealtime()
        if (firstClickMs == 0L) firstClickMs = now
        totalClicks++
        clickTimestampsMs.addLast(now)
        pruneOldLocked(now)
        val cur = clickTimestampsMs.size
        if (cur > maxCps) maxCps = cur
        val sec = ((now - firstClickMs) / 1000L).coerceAtLeast(1L)
        val avg = totalClicks.toFloat() / sec.toFloat()
        _cpsStats.value = CpsStats(
            currentCps = cur,
            maxCps = maxCps,
            avgCps = avg,
            totalClicks = totalClicks,
            sessionSeconds = sec
        )
    }

    @Synchronized
    fun tickCpsWindow() {
        if (totalClicks == 0L) return
        val now = SystemClock.elapsedRealtime()
        pruneOldLocked(now)
        val sec = ((now - firstClickMs) / 1000L).coerceAtLeast(1L)
        val avg = totalClicks.toFloat() / sec.toFloat()
        _cpsStats.value = CpsStats(
            currentCps = clickTimestampsMs.size,
            maxCps = maxCps,
            avgCps = avg,
            totalClicks = totalClicks,
            sessionSeconds = sec
        )
    }

    @Synchronized
    fun resetCps() {
        clickTimestampsMs.clear()
        maxCps = 0
        totalClicks = 0L
        firstClickMs = 0L
        _cpsStats.value = CpsStats()
    }

    private fun pruneOldLocked(nowMs: Long) {
        val cutoff = nowMs - 1000L
        while (clickTimestampsMs.isNotEmpty() && clickTimestampsMs.first() < cutoff) {
            clickTimestampsMs.removeFirst()
        }
    }

    @Synchronized
    fun toggleTimer() {
        val now = SystemClock.elapsedRealtime()
        if (_timerRunning.value) {
            timerAccumulatedMs += (now - timerAnchorMs).coerceAtLeast(0L)
            _timerRunning.value = false
        } else {
            timerAnchorMs = now
            _timerRunning.value = true
        }
        _timerElapsedSec.value = timerAccumulatedMs / 1000L
    }

    @Synchronized
    fun tickTimer() {
        if (!_timerRunning.value) return
        val now = SystemClock.elapsedRealtime()
        _timerElapsedSec.value = (timerAccumulatedMs + (now - timerAnchorMs).coerceAtLeast(0L)) / 1000L
    }

    @Synchronized
    fun resetTimer() {
        timerRunning.let { _timerRunning.value = false }
        timerAnchorMs = 0L
        timerAccumulatedMs = 0L
        _timerElapsedSec.value = 0L
    }

    fun updatePing(ms: Long?, label: String) {
        _lastPingMs.value = ms
        _lastPingLabel.value = label
    }

    fun setOverlayRunning(running: Boolean) {
        _overlayRunning.value = running
    }

    fun formatDuration(seconds: Long): String {
        val h = seconds / 3600L
        val m = (seconds % 3600L) / 60L
        val s = seconds % 60L
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }
}
