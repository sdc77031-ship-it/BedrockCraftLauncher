package com.bedrockcraft.launcher.core.common

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.os.StatFs
import androidx.core.content.FileProvider
import com.bedrockcraft.launcher.core.model.ApkUpdateDownloadState
import com.bedrockcraft.launcher.core.model.AppProcessInfo
import com.bedrockcraft.launcher.core.model.DiagnosticCheckItem
import com.bedrockcraft.launcher.core.model.DiagnosticStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object SystemToolsHelper {

    fun listAppProcesses(context: Context): List<AppProcessInfo> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return emptyList()
        val myUid = Process.myUid()
        val procs = am.runningAppProcesses?.filter { it.uid == myUid }.orEmpty()
        val pids = procs.map { it.pid }.toIntArray()
        val memInfos = runCatching { if (pids.isNotEmpty()) am.getProcessMemoryInfo(pids) else emptyArray() }.getOrDefault(emptyArray())
        return procs.mapIndexed { idx, p ->
            AppProcessInfo(
                pid = p.pid,
                processName = p.processName,
                importance = p.importance,
                isGameProcess = p.processName.endsWith(":minecraft"),
                memoryPssKb = memInfos.getOrNull(idx)?.totalPss ?: 0
            )
        }.sortedByDescending { it.isGameProcess }
    }

    fun killAppOwnedProcess(context: Context, pid: Int): Boolean {
        val own = listAppProcesses(context).firstOrNull { it.pid == pid } ?: return false
        if (pid == Process.myPid()) return false // Never kill launcher UI unexpectedly here
        return runCatching {
            Process.killProcess(own.pid)
            true
        }.getOrDefault(false)
    }

    suspend fun runDiagnostics(
        context: Context,
        instanceCount: Int,
        githubProxyUrl: String
    ): List<DiagnosticCheckItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<DiagnosticCheckItem>()

        // 1. CPU & active ABI runtime
        val abis = Build.SUPPORTED_ABIS.joinToString(", ")
        val is64 = Process.is64Bit()
        val primaryAbi = if (is64) {
            Build.SUPPORTED_64_BIT_ABIS.firstOrNull() ?: "unknown-64"
        } else {
            Build.SUPPORTED_32_BIT_ABIS.firstOrNull() ?: "unknown-32"
        }
        val supported = primaryAbi in setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        results += DiagnosticCheckItem(
            id = "abi",
            category = "Runtime",
            title = if (is64) "64-bit Process ($primaryAbi)" else "32-bit Process ($primaryAbi)",
            detail = "active=$primaryAbi • is64Bit=$is64 • Device ABIs: $abis • API ${Build.VERSION.SDK_INT}",
            status = when {
                !supported -> DiagnosticStatus.ERROR
                !is64 -> DiagnosticStatus.WARN
                else -> DiagnosticStatus.OK
            }
        )

        // 2. RAM headroom
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val availMb = mi.availMem / (1024L * 1024L)
            val totalMb = mi.totalMem / (1024L * 1024L)
            results += DiagnosticCheckItem(
                id = "ram",
                category = "Memory",
                title = "Available RAM",
                detail = "$availMb MB free / $totalMb MB total (lowMemory=${mi.lowMemory})",
                status = when {
                    mi.lowMemory || availMb < 600 -> DiagnosticStatus.ERROR
                    availMb < 1400 -> DiagnosticStatus.WARN
                    else -> DiagnosticStatus.OK
                }
            )
        }

        // 3. Free storage
        runCatching {
            val sf = StatFs(context.filesDir.absolutePath)
            val freeMb = (sf.availableBlocksLong * sf.blockSizeLong) / (1024L * 1024L)
            results += DiagnosticCheckItem(
                id = "storage",
                category = "Storage",
                title = "Internal Free Space",
                detail = "$freeMb MB free",
                status = when {
                    freeMb < 500 -> DiagnosticStatus.ERROR
                    freeMb < 2000 -> DiagnosticStatus.WARN
                    else -> DiagnosticStatus.OK
                }
            )
        }

        // 4. Permissions
        val perm = PermissionHelper.snapshot(context)
        results += DiagnosticCheckItem(
            id = "perm_notif",
            category = "Permissions",
            title = "Notifications",
            detail = if (perm.notificationsGranted) "Granted (Foreground Service ready)" else "Missing (game background guard may be hidden)",
            status = if (perm.notificationsGranted) DiagnosticStatus.OK else DiagnosticStatus.WARN
        )

        // 5. Instances & Xbox multi-account
        results += DiagnosticCheckItem(
            id = "instances",
            category = "Instances",
            title = "Imported Instances",
            detail = "$instanceCount instance(s) configured",
            status = if (instanceCount > 0) DiagnosticStatus.OK else DiagnosticStatus.WARN
        )
        val slots = XboxAccountsManager.loadSlots(context)
        results += DiagnosticCheckItem(
            id = "xal",
            category = "Accounts",
            title = "Xbox Multi-Account",
            detail = "enabled=${XboxAccountsManager.isMultiAccountEnabled(context)} • ${slots.size} slot(s)",
            status = DiagnosticStatus.OK
        )

        // 6. GitHub API reachability
        val ghStatus = probeHttp("https://api.github.com/repos/sdc77031-ship-it/BedrockCraftLauncher/releases/latest")
        results += DiagnosticCheckItem(
            id = "net_github",
            category = "Network",
            title = "GitHub Releases API",
            detail = ghStatus.second,
            status = if (ghStatus.first) DiagnosticStatus.OK else DiagnosticStatus.WARN
        )

        // 7. GitHub Proxy (if configured)
        if (githubProxyUrl.isNotBlank()) {
            val proxyCheck = probeHttp(githubProxyUrl.trim())
            results += DiagnosticCheckItem(
                id = "net_proxy",
                category = "Network",
                title = "GitHub Proxy",
                detail = "${githubProxyUrl.trim()} -> ${proxyCheck.second}",
                status = if (proxyCheck.first) DiagnosticStatus.OK else DiagnosticStatus.WARN
            )
        }

        results
    }

    private fun probeHttp(url: String): Pair<Boolean, String> = runCatching {
        val t0 = System.currentTimeMillis()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 4500
            readTimeout = 4500
            setRequestProperty("User-Agent", "BedrockCraftLauncher")
        }
        try {
            val code = conn.responseCode
            val dt = System.currentTimeMillis() - t0
            (code in 200..399 || code == 405) to "HTTP $code (${dt}ms)"
        } finally {
            conn.disconnect()
        }
    }.getOrElse { err ->
        false to (err.localizedMessage ?: err.javaClass.simpleName)
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onState: (ApkUpdateDownloadState) -> Unit
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val dest = File(dir, "update.apk")
            if (dest.exists()) dest.delete()
            onState(ApkUpdateDownloadState.Downloading(0f, 0L, 0L))

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "BedrockCraftLauncher")
            }
            try {
                val code = conn.responseCode
                require(code in 200..299) { "HTTP $code while downloading APK" }
                val total = conn.contentLengthLong.coerceAtLeast(0L)
                var readTotal = 0L
                val buf = ByteArray(32768)
                conn.inputStream.use { inp ->
                    FileOutputStream(dest).use { out ->
                        while (true) {
                            val n = inp.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            readTotal += n
                            val pct = if (total > 0) (readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            onState(ApkUpdateDownloadState.Downloading(pct, readTotal, total))
                        }
                    }
                }
                // Verify ZIP/APK magic header (PK\x03\x04)
                val hdr = ByteArray(4)
                dest.inputStream().use { it.read(hdr) }
                require(hdr[0] == 0x50.toByte() && hdr[1] == 0x4B.toByte() && hdr[2] == 0x03.toByte() && hdr[3] == 0x04.toByte()) {
                    "Downloaded file is not a valid APK archive"
                }
                onState(ApkUpdateDownloadState.ReadyToInstall(dest.absolutePath, dest.length()))
            } finally {
                conn.disconnect()
            }
        }.onFailure { err ->
            onState(ApkUpdateDownloadState.Failed(err.localizedMessage ?: err.javaClass.simpleName))
        }
    }

    fun launchApkInstaller(context: Context, apkPath: String): Result<Unit> = runCatching {
        val file = File(apkPath)
        require(file.exists()) { "APK file missing" }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
