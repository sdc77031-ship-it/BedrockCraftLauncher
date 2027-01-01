package com.bedrockcraft.launcher.core.common

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Multi-layer crash recorder shared between the main launcher process and `:minecraft`:
 * 1. JVM `UncaughtExceptionHandler` -> `filesDir/last_crash.txt`
 * 2. Native POSIX signal handler (`libbcl_loader.so`) -> writes directly to `filesDir/last_crash.txt`
 * 3. Synchronous launch breadcrumb -> `filesDir/last_launch_step.txt` (with `fsync`)
 * 4. Android 11+ `ActivityManager.getHistoricalProcessExitReasons()` -> captures OS-level
 *    `SIGSEGV`/`SIGABRT`/OOM/ANR deaths and native tombstone traces even when the process dies instantly.
 */
object CrashLogStore {
    private const val CRASH_FILE = "last_crash.txt"
    private const val STEP_FILE = "last_launch_step.txt"
    private const val TRACE_FILE = "last_trace_log.txt"
    private const val SESSION_LOG_FILE = "last_session_logcat.txt"
    private const val SESSION_META_FILE = "last_session_meta.txt"
    private const val SESSION_RING_CAP = 260
    private const val PREFS_NAME = "bcl_crash_store"
    private const val KEY_LAST_EXIT_TS = "last_seen_exit_ts"

    @Volatile
    private var captureThreadStarted = false

    @Volatile
    private var captureProcess: Process? = null

    fun crashFile(context: Context): File = File(context.applicationContext.filesDir, CRASH_FILE)
    private fun stepFile(context: Context): File = File(context.applicationContext.filesDir, STEP_FILE)
    fun traceFile(filesDir: File): File = File(filesDir, TRACE_FILE)
    private fun sessionLogFile(context: Context): File = File(context.applicationContext.filesDir, SESSION_LOG_FILE)
    private fun sessionMetaFile(context: Context): File = File(context.applicationContext.filesDir, SESSION_META_FILE)

    fun resetTrace(context: Context) {
        val appCtx = context.applicationContext
        runCatching { traceFile(appCtx.filesDir).delete() }
        runCatching { sessionLogFile(appCtx).delete() }
        runCatching { sessionMetaFile(appCtx).delete() }
    }

    fun appendTraceToDir(filesDir: File, line: String) {
        runCatching {
            filesDir.mkdirs()
            val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            val content = "[$ts] $line\n"
            FileOutputStream(traceFile(filesDir), true).use { fos ->
                fos.write(content.toByteArray(StandardCharsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
        }
    }

    fun appendTrace(context: Context, line: String) {
        appendTraceToDir(context.applicationContext.filesDir, line)
    }

    fun readTrace(context: Context): String? = runCatching {
        val f = traceFile(context.applicationContext.filesDir)
        if (f.exists() && f.length() > 0) f.readText().trim().takeLast(9000) else null
    }.getOrNull()

    fun detectMountFsType(path: String): String = runCatching {
        val target = File(path).canonicalPath
        var bestMount = ""
        var bestFs = "unknown"
        File("/proc/mounts").forEachLine { line ->
            val parts = line.split(' ')
            if (parts.size >= 3) {
                val mountPoint = parts[1]
                val fsType = parts[2]
                if ((target == mountPoint || target.startsWith(if (mountPoint == "/") "/" else "$mountPoint/")) &&
                    mountPoint.length >= bestMount.length
                ) {
                    bestMount = mountPoint
                    bestFs = fsType
                }
            }
        }
        "$bestFs@$bestMount"
    }.getOrDefault("unknown")

    fun currentProcessName(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return Application.getProcessName() ?: context.packageName
        }
        return runCatching { File("/proc/self/cmdline").readText().trim('\u0000', ' ', '\n') }
            .getOrDefault(context.packageName)
    }

    fun install(context: Context) {
        val appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            save(appCtx, currentProcessName(appCtx), "Thread: ${thread.name}", throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun recordStep(context: Context, step: String) {
        appendTrace(context, step)
        runCatching {
            val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            val content = "[$ts] $step\n"
            FileOutputStream(stepFile(context), false).use { fos ->
                fos.write(content.toByteArray(StandardCharsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
        }
    }

    fun readStep(context: Context): String? = runCatching {
        val f = stepFile(context)
        if (f.exists() && f.length() > 0) f.readText().trim() else null
    }.getOrNull()

    fun clearStep(context: Context) {
        runCatching { stepFile(context).delete() }
    }

    fun save(context: Context, processName: String, header: String, throwable: Throwable) {
        runCatching {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            saveText(context, processName, "$header\n$sw")
        }
    }

    fun saveText(context: Context, processName: String, body: String) {
        runCatching {
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val abis = Build.SUPPORTED_ABIS.joinToString()
            val text = buildString {
                appendLine("Time: $ts")
                appendLine("Process: $processName")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                appendLine("Supported ABIs: $abis")
                appendLine("---")
                append(body)
            }
            FileOutputStream(crashFile(context), false).use { fos ->
                fos.write(text.toByteArray(StandardCharsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
        }
    }

    fun read(context: Context): String? = runCatching {
        val f = crashFile(context)
        if (f.exists() && f.length() > 0) f.readText() else null
    }.getOrNull()

    /**
     * Builds a combined diagnostic report from:
     * 1. Saved JVM or native `sigaction` crash log (`last_crash.txt`)
     * 2. New Android 11+ OS process exit reasons (`REASON_CRASH_NATIVE`, `REASON_CRASH`, `REASON_SIGNALED`, etc.)
     * 3. Synchronous launch trace (`last_trace_log.txt`) & last step (`last_launch_step.txt`)
     * 4. Recent own-UID `logcat` lines (for `linker`, `nativeloader`, `BclAppFactory`, `DEBUG`, `Minecraft`)
     */
    fun collectPendingReport(context: Context): String? {
        val appCtx = context.applicationContext
        val savedCrash = read(appCtx)
        val osExit = readLatestAbnormalExitReason(appCtx)
        val lastStep = readStep(appCtx)

        if (savedCrash == null && osExit == null && lastStep == null) return null
        val traceLog = readTrace(appCtx)
        val sessionMeta = readSessionMeta(appCtx)
        val optionsDiff = buildOptionsComparison(sessionMeta)
        val logcat = if (osExit != null || savedCrash != null) readOwnLogcatTail(appCtx, sessionMeta?.get("pid")?.toIntOrNull()) else null
        val appVersion = runCatching {
            val pi = appCtx.packageManager.getPackageInfo(appCtx.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
            "${pi.versionName ?: "?"} ($code)"
        }.getOrDefault("?")
        return buildString {
            appendLine("=== LAUNCHER BUILD: $appVersion ===")
            appendLine()
            if (savedCrash != null) {
                appendLine(savedCrash.trim())
                appendLine()
            }
            if (osExit != null) {
                appendLine("=== ANDROID OS EXIT REASON ===")
                appendLine(osExit.trim())
                appendLine()
            }
            if (!lastStep.isNullOrBlank()) {
                appendLine("=== LAST LAUNCH STEP ===")
                appendLine(lastStep)
                appendLine()
            }
            if (!optionsDiff.isNullOrBlank()) {
                appendLine("=== OPTIONS.TXT BEFORE -> AFTER ===")
                appendLine(optionsDiff)
                appendLine()
            }
            if (!traceLog.isNullOrBlank()) {
                appendLine("=== FULL LAUNCH TRACE ===")
                appendLine(traceLog)
                appendLine()
            }
            if (!logcat.isNullOrBlank()) {
                appendLine("=== LOGCAT (OWN UID) ===")
                append(logcat)
            }
        }.trim()
    }

    private fun runLogcat(vararg args: String): String? = runCatching {
        val proc = ProcessBuilder(args.toList())
            .redirectErrorStream(true)
            .start()
        val raw = proc.inputStream.bufferedReader().use { it.readText() }
        proc.waitFor()
        raw.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun readOwnLogcatTail(context: Context, sessionPid: Int?): String? = runCatching {
        val sections = mutableListOf<String>()
        val emitted = HashSet<String>()
        fun addUnique(header: String, candidates: List<String>) {
            val fresh = candidates.filter { it.isNotBlank() && emitted.add(it) }
            if (fresh.isNotEmpty()) {
                sections.add(header)
                sections.addAll(fresh)
            }
        }

        // 0. Prefer the live streaming session ring buffer captured inside :minecraft (perf_hint dropped live!)
        val streamed = runCatching {
            val f = sessionLogFile(context)
            if (f.isFile && f.length() > 0L) f.readText(StandardCharsets.UTF_8).trim() else null
        }.getOrNull()
        if (!streamed.isNullOrBlank()) {
            sections.add("--- [SESSION LOGCAT STREAM (CURRENT RUN)] ---")
            sections.add(streamed.takeLast(14000))
        }

        val raw = runLogcat("logcat", "-d", "-b", "main,crash", "-t", "12000", "-v", "time")
            ?: runLogcat("logcat", "-d", "-t", "6000", "-v", "time")
            ?: return@runCatching sections.joinToString("\n").take(26000).ifBlank { null }
        val lines = raw.lines()

        // 1. Identify the CURRENT crashing :minecraft PID (prefer session metadata PID)
        val pidFromCrashLine = Regex("pid\\s+(\\d+)\\s*\\([^)]*:minecraft").findAll(raw).lastOrNull()?.groupValues?.getOrNull(1)
            ?: Regex("pid:\\s*(\\d+),.*>>>\\s*[^\\s]+:minecraft").findAll(raw).lastOrNull()?.groupValues?.getOrNull(1)
        val pidFromTag = lines.asReversed().firstNotNullOfOrNull { line ->
            Regex(":minecraft\\(\\s*(\\d+)\\)").find(line)?.groupValues?.getOrNull(1)
        }
        val currentPidStr = sessionPid?.toString() ?: pidFromCrashLine ?: pidFromTag
        val pidTag = currentPidStr?.let { Regex("\\(\\s*$it\\):") }
        val pidLines = if (pidTag != null) lines.filter { pidTag.containsMatchIn(it) } else lines

        if (currentPidStr != null) {
            sections.add("Current :minecraft PID: $currentPidStr (logcat -d lines=${pidLines.size})")
        }

        // 2. Fallback context only when streaming file wasn't populated with enough lines
        if (streamed.isNullOrBlank() || streamed.lineSequence().count() < 5) {
            val filteredCtx = collapseLogcatContext(pidLines, maxLines = 120)
            if (filteredCtx.suppressedPerfHintCount > 0) {
                sections.add("perf_hint_dropped=${filteredCtx.suppressedPerfHintCount}")
            }
            if (filteredCtx.lines.isNotEmpty()) {
                addUnique("--- [LAST :MINECRAFT LOGS BEFORE CRASH] ---", filteredCtx.lines)
            }
        }

        // 3. Targeted abort / signal / DEBUG reason strictly partitioned into CURRENT RUN vs PREVIOUS RUN
        val exactReasonRegex = Regex(
            "JNI DETECTED ERROR|check_jni\\.cc|java_vm_ext\\.cc|Abort message|Check failed|" +
                "Pending exception|FORTIFY:|Fatal signal|NoSuchMethodError|NoSuchFieldError|" +
                "ClassNotFoundException|UnsatisfiedLinkError|FATAL EXCEPTION",
            RegexOption.IGNORE_CASE
        )
        val globalFatalRegex = Regex(
            "Fatal signal|F/DEBUG|F/libc|SIGTRAP|SIGSEGV|SIGABRT|SIGBUS|SIGILL|Breakpad|" +
                "JNI DETECTED ERROR|FATAL EXCEPTION|java_vm_ext\\.cc|crashpad",
            RegexOption.IGNORE_CASE
        )
        val currentFatal = mutableListOf<String>()
        val prevRunFatal = mutableListOf<String>()
        val tombstonePidRegex = Regex("pid:\\s*(\\d+),|pid\\s+(\\d+)\\s*\\(")
        var inCurrentTombstone = false
        for (line in lines) {
            if (!globalFatalRegex.containsMatchIn(line) || line.contains("runtime.cc:769")) continue
            if (currentPidStr == null) {
                currentFatal.add(line)
                continue
            }
            val matchesDirectPid = pidTag != null && pidTag.containsMatchIn(line)
            val mentionedPid = tombstonePidRegex.find(line)?.let { m ->
                m.groupValues[1].ifBlank { m.groupValues[2] }
            }
            if (line.contains("F/DEBUG")) {
                if (mentionedPid != null) {
                    inCurrentTombstone = (mentionedPid == currentPidStr)
                }
                if (inCurrentTombstone) currentFatal.add(line) else prevRunFatal.add(line)
            } else if (matchesDirectPid || mentionedPid == currentPidStr) {
                currentFatal.add(line)
            } else {
                prevRunFatal.add(line)
            }
        }
        addUnique("--- [CURRENT RUN FATAL SIGNALS (PID=${currentPidStr ?: "?"})] ---", currentFatal.takeLast(55))
        if (currentFatal.isEmpty() && prevRunFatal.isNotEmpty()) {
            addUnique("--- [PREVIOUS RUN FATAL SIGNALS (NOT CURRENT PID)] ---", prevRunFatal.takeLast(12))
        }

        // 4. First exact JNI/abort lines from current PID
        val exactPidLines = mutableListOf<String>()
        for (i in pidLines.indices) {
            if (exactReasonRegex.containsMatchIn(pidLines[i])) {
                val end = minOf(pidLines.size, i + 6)
                for (j in i until end) exactPidLines.add(pidLines[j])
                if (exactPidLines.size >= 40) break
            }
        }
        addUnique("--- [EXACT ABORT / JNI REASON (CURRENT PID)] ---", exactPidLines)

        // 5. Recent E/ & W/Bedrock lines from current PID (excluding perf_hint)
        val specificErrors = pidLines.filter { line ->
            !line.contains("perf_hint") &&
                (line.contains(" E/") || line.contains(" W/Bedrock") || line.contains(" W/Minecraft") ||
                    line.contains(" E/Minecraft") || line.contains("Breakpad", ignoreCase = true)) &&
                !line.contains("runtime.cc:769")
        }
        addUnique("--- [PID ERRORS & WARNINGS] ---", specificErrors.takeLast(40))

        sections.joinToString("\n").take(26000).ifBlank { null }
    }.getOrNull()

    /**
     * Reads recent own-UID `main` logcat lines from the latest `:minecraft` session,
     * excluding stale `crash` buffer tombstones and strictly redacting secrets/tokens.
     */
    fun readOwnAuthLogcat(): String? = runCatching {
        val raw = runLogcat("logcat", "-d", "-b", "main", "-t", "10000", "-v", "time")
            ?: runLogcat("logcat", "-d", "-b", "main", "-t", "4000", "-v", "time")
            ?: return@runCatching null
        val allLines = raw.lines()
        val noiseRegex = Regex(
            "Oplus|DynamicFramerate|SchedAssist|VRI\\[|InteractionJankMonitor|PowerHal|Hwui|" +
                "RenderThread|Choreographer|BlastBufferQueue|SurfaceComposer|BufferQueue|" +
                "AudioTrack|AudioFlinger|MediaCodec|BclXalAuth|ViewRootImpl|InsetsController|" +
                "InputTransport|ScrollToTop|GraphicBuffer|libEGL|mali|gralloc",
            RegexOption.IGNORE_CASE
        )
        val authRegex = Regex(
            "XAL|Xbox|PlayFab|Minecraft|Bedrock|EventsSDK|MATSDK|Auth|SignIn|Sign-?In|" +
                "Identity|Entitlement|Persona|StubStore|Realms|XSAPI|HttpClient|WebSocket|" +
                "NetherNet|Signaling|JniHelper|XALJAVA|BclOneDS|MCToken|Session|Account|" +
                "Multiplayer|License|Error|Fail|Warn|Exception|UnsatisfiedLink|NoSuchMethod|" +
                "ClassNotFound|Invalid|Denied|Expired|Timeout|Reject|Retry",
            RegexOption.IGNORE_CASE
        )
        val secretRedact = Regex(
            "(?i)(Bearer\\s+|XBL3\\.0\\s+|Authorization\\s*[:=]\\s*|Cookie\\s*[:=]\\s*|Set-Cookie\\s*[:=]\\s*|" +
                "(?:access_token|refresh_token|id_token|token|code|password|secret|sig|sessionTicket|entityToken|mcToken|proof)[\"']?\\s*[:=]\\s*[\"']?)[^\\s&\",;'}]+"
        )
        val jwtRedact = Regex("eyJ[A-Za-z0-9_-]{12,}\\.[A-Za-z0-9_-]{12,}(?:\\.[A-Za-z0-9_-]+)?")
        val queryRedact = Regex("\\?[^\\s\"'<>]+")
        val today = SimpleDateFormat("MM-dd", Locale.US).format(Date())

        val todayLines = allLines.filter { it.startsWith(today) }.ifEmpty { allLines }
        val mcPidRegex = Regex("(?::minecraft|MinecraftPE|Bedrock|JniHelper|EventsSDK|MATSDK|XALJAVA|BclOneDS)\\s*\\(\\s*(\\d+)\\)")
        val latestPid = todayLines.asReversed().firstNotNullOfOrNull { line ->
            mcPidRegex.find(line)?.groupValues?.getOrNull(1)
        }
        val pidTag = latestPid?.let { Regex("\\(\\s*$it\\):") }
        val scoped = if (pidTag != null) todayLines.filter { pidTag.containsMatchIn(it) } else todayLines

        val filtered = scoped
            .filter { line ->
                !noiseRegex.containsMatchIn(line) &&
                    (authRegex.containsMatchIn(line) || line.contains(" E/") || line.contains(" W/"))
            }
            .map { line ->
                var s = line.trim()
                s = queryRedact.replace(s, "?[REDACTED]")
                s = jwtRedact.replace(s, "[JWT_REDACTED]")
                s = secretRedact.replace(s) { m -> m.groupValues[1] + "[REDACTED]" }
                if (s.length > 220) s.take(220) + "…" else s
            }
            .takeLast(90)

        val header = buildString {
            append("--- [MC MAIN LOGCAT (REDACTED)")
            if (latestPid != null) append(" pid=$latestPid")
            append(" lines=${filtered.size}/scoped=${scoped.size}] ---")
        }
        if (filtered.isEmpty()) return@runCatching "$header\n(empty — no matching lines in main buffer)"
        (listOf(header) + filtered).joinToString("\n").take(9500)
    }.getOrNull()

    fun clearAll(context: Context) {
        val appCtx = context.applicationContext
        runCatching { crashFile(appCtx).delete() }
        clearStep(appCtx)
        resetTrace(appCtx)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val latest = am?.getHistoricalProcessExitReasons(appCtx.packageName, 0, 1)?.firstOrNull()
                if (latest != null) {
                    appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putLong(KEY_LAST_EXIT_TS, latest.timestamp)
                        .apply()
                }
            }
        }
    }

    fun clear(context: Context) = clearAll(context)

    private fun readLatestAbnormalExitReason(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastSeenTs = prefs.getLong(KEY_LAST_EXIT_TS, 0L)
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
            val reasons = am.getHistoricalProcessExitReasons(context.packageName, 0, 10)
            val abnormal = reasons.firstOrNull { info ->
                info.timestamp > lastSeenTs && info.reason in setOf(
                    ApplicationExitInfo.REASON_CRASH,
                    ApplicationExitInfo.REASON_CRASH_NATIVE,
                    ApplicationExitInfo.REASON_ANR,
                    ApplicationExitInfo.REASON_LOW_MEMORY,
                    ApplicationExitInfo.REASON_SIGNALED,
                    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
                    ApplicationExitInfo.REASON_UNKNOWN
                )
            } ?: return null

            val reasonName = when (abnormal.reason) {
                ApplicationExitInfo.REASON_CRASH -> "JAVA CRASH"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE CRASH (SIGSEGV/SIGABRT/etc.)"
                ApplicationExitInfo.REASON_ANR -> "ANR (App Not Responding)"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW MEMORY (OOM Killed)"
                ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED (Killed by signal)"
                ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE RESOURCE USAGE"
                else -> "UNKNOWN (${abnormal.reason})"
            }
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(abnormal.timestamp))
            val traceSnippet = runCatching {
                abnormal.traceInputStream?.use { stream ->
                    val raw = ByteArray(256 * 1024)
                    var total = 0
                    while (total < raw.size) {
                        val read = stream.read(raw, total, raw.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    if (total <= 0) return@use null
                    // Android 12+ native exit traces are binary Tombstone protobufs;
                    // extract readable diagnostic strings, prioritizing the crashing frames.
                    val runs = mutableListOf<String>()
                    val sb = StringBuilder()
                    for (i in 0 until total) {
                        val c = raw[i].toInt() and 0xFF
                        if (c in 32..126) {
                            sb.append(c.toChar())
                        } else {
                            if (sb.length >= 6) runs.add(sb.toString())
                            sb.setLength(0)
                        }
                    }
                    if (sb.length >= 6) runs.add(sb.toString())

                    val keyIdx = runs.indexOfFirst { line ->
                        line.contains("je_free") ||
                            line.contains("je_arena") ||
                            line.contains("libminecraftpe") ||
                            line.contains("libMallocRedirect") ||
                            line.contains("libc++_shared") ||
                            line.contains("Pointer tag") ||
                            line.contains("abort") ||
                            line.contains("crashSignalHandler") ||
                            line.contains("scudo")
                    }
                    val focused = if (keyIdx >= 0) {
                        val start = maxOf(0, keyIdx - 10)
                        val header = runs.take(10)
                        (header + listOf("--- [crashing thread excerpt] ---") + runs.subList(start, minOf(runs.size, start + 120))).distinct()
                    } else {
                        runs.take(140)
                    }
                    focused.joinToString("\n")
                }
            }.getOrNull()

            buildString {
                appendLine("Time: $ts")
                appendLine("Process: ${abnormal.processName}")
                appendLine("Reason: $reasonName")
                appendLine("Status/Signal: ${abnormal.status}")
                appendLine("Memory: PSS=${abnormal.pss}KB RSS=${abnormal.rss}KB")
                if (!abnormal.description.isNullOrBlank()) {
                    appendLine("Description: ${abnormal.description}")
                }
                if (!traceSnippet.isNullOrBlank()) {
                    appendLine("--- Trace ---")
                    append(traceSnippet)
                }
            }
        }.getOrNull()
    }

    internal data class CollapsedLogcatContext(
        val lines: List<String>,
        val suppressedPerfHintCount: Int
    )

    internal fun collapseLogcatContext(
        pidLines: List<String>,
        maxLines: Int = 80
    ): CollapsedLogcatContext {
        var perfHintCount = 0
        val rawContext = pidLines.filter { line ->
            when {
                line.contains("F/DEBUG") ||
                    line.contains("runtime.cc:769") ||
                    line.startsWith("--------- beginning") -> false
                line.contains("perf_hint") -> {
                    perfHintCount++
                    false
                }
                else -> true
            }
        }
        val collapsed = mutableListOf<String>()
        var lastKey = ""
        var lastLine = ""
        var repeatCount = 0
        fun flushCollapsed() {
            if (repeatCount == 0) return
            collapsed.add(if (repeatCount > 1) "$lastLine (×$repeatCount)" else lastLine)
            repeatCount = 0
        }
        val tsRegex = Regex("^\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}\\.\\d+\\s+")
        for (line in rawContext) {
            val msgKey = line.replaceFirst(tsRegex, "")
            if (msgKey == lastKey && repeatCount > 0) {
                repeatCount++
            } else {
                flushCollapsed()
                lastKey = msgKey
                lastLine = line
                repeatCount = 1
            }
        }
        flushCollapsed()
        return CollapsedLogcatContext(
            lines = collapsed.takeLast(maxLines),
            suppressedPerfHintCount = perfHintCount
        )
    }

    /**
     * Starts a lightweight daemon thread inside `:minecraft` that streams `logcat`
     * for the current PID into a bounded ring buffer (`last_session_logcat.txt`),
     * dropping `perf_hint` lines immediately at read time.
     */
    fun startSessionLogcatCapture(context: Context) {
        val appCtx = context.applicationContext
        if (captureThreadStarted) return
        synchronized(this) {
            if (captureThreadStarted) return
            captureThreadStarted = true
        }
        val myPid = android.os.Process.myPid()
        val pidTag = Regex("\\(\\s*$myPid\\):")
        val urgentRegex = Regex(
            "Minecraft|BclXalAuth|EventsSDK|XSAPI|Gameface|Bedrock|libc\\+\\+abi|" +
                "libbcl_loader|StubStore|FMOD|Fatal signal|SIGABRT|SIGSEGV|SIGBUS|SIGILL|" +
                "F/DEBUG|F/libc|Abort message|AndroidRuntime|\\s[EF]/",
            RegexOption.IGNORE_CASE
        )
        val tsRegex = Regex("^\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}\\.\\d+\\s+")
        val targetFile = sessionLogFile(appCtx)

        val worker = Thread({
            val ring = ArrayDeque<String>(SESSION_RING_CAP + 8)
            var perfHintDropped = 0L
            var lastKey = ""
            var repeatCount = 0
            var lastFlushMs = 0L

            fun flushToDisk(force: Boolean) {
                val now = System.currentTimeMillis()
                if (!force && now - lastFlushMs < 1000L) return
                lastFlushMs = now
                runCatching {
                    val payload = buildString {
                        append("pid=").append(myPid)
                        append(" perf_hint_dropped=").append(perfHintDropped)
                        append(" lines=").append(ring.size).append('\n')
                        for (line in ring) {
                            append(line).append('\n')
                        }
                    }.toByteArray(StandardCharsets.UTF_8)
                    val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
                    FileOutputStream(tmp, false).use { fos ->
                        fos.write(payload)
                        fos.flush()
                    }
                    if (!tmp.renameTo(targetFile)) {
                        FileOutputStream(targetFile, false).use { fos ->
                            fos.write(payload)
                            fos.flush()
                        }
                        tmp.delete()
                    }
                }
            }

            fun ingest(rawLine: String, filterByPid: Boolean) {
                if (rawLine.isBlank() || rawLine.startsWith("--------- beginning")) return
                if (filterByPid && !pidTag.containsMatchIn(rawLine)) return
                if (rawLine.contains("perf_hint")) {
                    perfHintDropped++
                    flushToDisk(force = false)
                    return
                }
                val line = if (rawLine.length > 360) rawLine.take(360) + "…" else rawLine
                val msgKey = line.replaceFirst(tsRegex, "")
                if (msgKey == lastKey && ring.isNotEmpty()) {
                    repeatCount++
                    val base = ring.removeLast().substringBefore(" (×")
                    ring.addLast("$base (×$repeatCount)")
                } else {
                    lastKey = msgKey
                    repeatCount = 1
                    ring.addLast(line)
                    while (ring.size > SESSION_RING_CAP) {
                        ring.removeFirst()
                    }
                }
                flushToDisk(force = urgentRegex.containsMatchIn(line))
            }

            val commands = listOf(
                listOf("logcat", "-v", "time", "-b", "main,crash", "--pid=$myPid"),
                listOf("logcat", "-v", "time", "-b", "main,crash")
            )
            for ((idx, cmd) in commands.withIndex()) {
                val filterByPid = (idx == 1)
                var readAny = false
                runCatching {
                    val proc = ProcessBuilder(cmd)
                        .redirectErrorStream(true)
                        .start()
                    captureProcess = proc
                    proc.inputStream.bufferedReader().useLines { seq ->
                        for (line in seq) {
                            readAny = true
                            ingest(line, filterByPid = filterByPid)
                        }
                    }
                    proc.waitFor()
                }
                captureProcess = null
                flushToDisk(force = true)
                if (readAny) break
            }
        }, "bcl-logcat-cap").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
        worker.start()
    }

    fun recordSessionOptionsMeta(
        context: Context,
        instanceId: String,
        versionName: String,
        extPath: String,
        intPath: String,
        extPreTrace: String,
        intPreTrace: String
    ) {
        runCatching {
            val f = sessionMetaFile(context.applicationContext)
            f.parentFile?.mkdirs()
            val text = buildString {
                appendLine("pid=${android.os.Process.myPid()}")
                appendLine("instanceId=$instanceId")
                appendLine("versionName=$versionName")
                appendLine("startedAtMs=${System.currentTimeMillis()}")
                appendLine("extPath=$extPath")
                appendLine("intPath=$intPath")
                appendLine("extPre=$extPreTrace")
                appendLine("intPre=$intPreTrace")
            }
            FileOutputStream(f, false).use { fos ->
                fos.write(text.toByteArray(StandardCharsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
        }
    }

    private fun readSessionMeta(context: Context): Map<String, String>? = runCatching {
        val f = sessionMetaFile(context)
        if (!f.isFile || f.length() == 0L) return@runCatching null
        linkedMapOf<String, String>().apply {
            f.forEachLine { line ->
                val idx = line.indexOf('=')
                if (idx > 0) put(line.substring(0, idx), line.substring(idx + 1))
            }
        }.ifEmpty { null }
    }.getOrNull()

    private fun readOptionsSnapshotTrace(path: String, label: String): String = runCatching {
        val file = File(path)
        val exists = file.isFile
        val size = if (exists) file.length() else 0L
        val mtime = if (exists) file.lastModified() else 0L
        val map = linkedMapOf<String, String>()
        if (exists) {
            file.forEachLine { raw ->
                val line = raw.trimEnd('\r')
                val idx = line.indexOf(':')
                if (idx > 0) map[line.substring(0, idx)] = line.substring(idx + 1)
            }
        }
        "$label=[exists=$exists, size=$size, mtime=$mtime, " +
            "graphics_api=${map["graphics_api"] ?: "-"}, graphics_mode=${map["graphics_mode"] ?: "-"}, " +
            "gfx_raytracing=${map["gfx_raytracing"] ?: "-"}, graphics_mode_switch=${map["graphics_mode_switch"] ?: "-"}]"
    }.getOrElse { err -> "$label=[error=${err.javaClass.simpleName}:${err.message}]" }

    private fun buildOptionsComparison(meta: Map<String, String>?): String? {
        if (meta == null) return null
        val extPath = meta["extPath"]
        val intPath = meta["intPath"]
        if (extPath.isNullOrBlank() && intPath.isNullOrBlank()) return null
        return buildString {
            meta["extPre"]?.let { appendLine("BEFORE $it") }
            if (!extPath.isNullOrBlank()) {
                appendLine("AFTER  ${readOptionsSnapshotTrace(extPath, "ext")}")
            }
            meta["intPre"]?.let { appendLine("BEFORE $it") }
            if (!intPath.isNullOrBlank()) {
                appendLine("AFTER  ${readOptionsSnapshotTrace(intPath, "int")}")
            }
        }.trim()
    }
}
