package com.bedrockcraft.launcher.core.common

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import com.bedrockcraft.launcher.core.model.SystemMetricsSnapshot
import java.io.File

/**
 * Reads genuine device RAM, launcher heap, thermal status, battery temp, and CPU load.
 *
 * Honesty note for Android 8+ (API 26+):
 * SELinux blocks untrusted apps from reading `/proc/stat`. When system-wide CPU load
 * cannot be read, we fall back to measuring this launcher process CPU usage via
 * `/proc/self/stat` and explicitly label `cpuScope = "app_process"` rather than fabricating
 * fake device-wide CPU numbers.
 */
class SystemMonitor(private val context: Context) {
    private var prevSysTotal: Long = -1L
    private var prevSysIdle: Long = -1L
    private var prevProcCpuMs: Long = -1L
    private var prevWallMs: Long = -1L

    fun snapshot(): SystemMetricsSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)

        val totalMb = (mi.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availMb = (mi.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        val ramPct = ((usedMb * 100L) / totalMb).toInt().coerceIn(0, 100)

        val rt = Runtime.getRuntime()
        val heapUsedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(0L)
        val heapMaxMb = (rt.maxMemory() / (1024L * 1024L)).coerceAtLeast(1L)
        val cores = rt.availableProcessors().coerceAtLeast(1)

        val (cpuPct, cpuScope) = readCpuLoad(cores)

        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (pm?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "NONE"
                PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
                PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
                PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
                PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
                else -> "UNKNOWN"
            }
        } else "N/A"

        var battTemp: Float? = null
        var battPct: Int? = null
        runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val tempRaw = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                if (tempRaw != Int.MIN_VALUE) battTemp = tempRaw / 10f
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (level >= 0 && scale > 0) battPct = (level * 100) / scale
            }
        }

        return SystemMetricsSnapshot(
            totalRamMb = totalMb,
            availRamMb = availMb,
            usedRamMb = usedMb,
            ramPercent = ramPct,
            cpuCores = cores,
            cpuLoadPercent = cpuPct,
            cpuScope = cpuScope,
            appHeapUsedMb = heapUsedMb,
            appHeapMaxMb = heapMaxMb,
            thermalStatus = thermal,
            batteryTempC = battTemp,
            batteryPercent = battPct,
            hardwareName = "${Build.MANUFACTURER} ${Build.MODEL}",
            abiSummary = Build.SUPPORTED_ABIS.joinToString()
        )
    }

    private fun readCpuLoad(cores: Int): Pair<Float?, String> {
        // Attempt system-wide /proc/stat first (works on API < 26 or permissive kernels)
        val sys = runCatching {
            val line = File("/proc/stat").bufferedReader().use { it.readLine() } ?: return@runCatching null
            if (!line.startsWith("cpu ")) return@runCatching null
            val parts = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
            if (parts.size < 4) return@runCatching null
            val idle = parts[3] + parts.getOrElse(4) { 0L }
            val total = parts.sum()
            total to idle
        }.getOrNull()

        if (sys != null) {
            val (total, idle) = sys
            val pct = if (prevSysTotal in 1 until total) {
                val dt = (total - prevSysTotal).coerceAtLeast(1L)
                val di = (idle - prevSysIdle).coerceIn(0L, dt)
                ((dt - di) * 100f / dt).coerceIn(0f, 100f)
            } else null
            prevSysTotal = total
            prevSysIdle = idle
            return pct to "system"
        }

        // Honest Android 8+ fallback: launcher process CPU time via Process.getElapsedCpuTime()
        val nowWall = SystemClock.elapsedRealtime()
        val nowCpu = Process.getElapsedCpuTime()
        val pct = if (prevWallMs > 0 && nowWall > prevWallMs && prevProcCpuMs >= 0) {
            val dWall = (nowWall - prevWallMs).coerceAtLeast(1L)
            val dCpu = (nowCpu - prevProcCpuMs).coerceAtLeast(0L)
            (dCpu * 100f / (dWall * cores)).coerceIn(0f, 100f)
        } else null
        prevWallMs = nowWall
        prevProcCpuMs = nowCpu
        return pct to "app_process"
    }
}
