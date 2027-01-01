package com.bedrockcraft.launcher.feature.versions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.bedrockcraft.launcher.core.common.CrashLogStore
import com.bedrockcraft.launcher.core.model.GameInstance
import com.bedrockcraft.launcher.core.model.MinecraftVersionParser
import java.io.File
import java.util.concurrent.Executors

/**
 * Crash-safe launch trampoline running inside the `:minecraft` process.
 *
 * Installs the native POSIX signal handler (`libbcl_loader.so`) and writes synchronous
 * `fsync`-ed breadcrumbs before every extraction & `System.load(...)` call so even a
 * hard `SIGSEGV`/`SIGABRT`/`SIGKILL` leaves the exact failing library and PC/LR offset.
 */
class MinecraftLaunchActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_INSTANCE_ID = "bcl.extra.INSTANCE_ID"

        fun createIntent(context: Context, instance: GameInstance): Intent =
            Intent(context, MinecraftLaunchActivity::class.java).apply {
                putExtra(EXTRA_INSTANCE_ID, instance.id)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
    }

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var statusView: TextView
    private lateinit var logView: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var buttonRow: LinearLayout
    private val logBuffer = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()

        val crashPath = CrashLogStore.crashFile(applicationContext).absolutePath
        val nativeHandlerOk = NativeLoaderBridge.installCrashHandler(crashPath)
        CrashLogStore.startSessionLogcatCapture(applicationContext)
        setStage("launch_onCreate")

        val instanceId = intent.getStringExtra(EXTRA_INSTANCE_ID)
        if (instanceId.isNullOrBlank()) {
            showFailure("Missing instance ID in launch intent.")
            return
        }

        appendLog("Process: ${CrashLogStore.currentProcessName(this)}")
        val activeAbi = if (Process.is64Bit()) {
            Build.SUPPORTED_64_BIT_ABIS.firstOrNull() ?: "64-bit"
        } else {
            Build.SUPPORTED_32_BIT_ABIS.firstOrNull() ?: "32-bit"
        }
        appendLog("Native signal handler: ${if (nativeHandlerOk) "$activeAbi ACTIVE" else "unavailable"}")
        appendLog("64-bit process: ${Process.is64Bit()} | ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLog("Device: ${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})")

        executor.execute {
            prepareAndStart(instanceId)
        }
    }

    private fun setStage(stage: String) {
        NativeLoaderBridge.setCrashStage(stage)
        CrashLogStore.recordStep(applicationContext, stage)
    }

    private fun prepareAndStart(instanceId: String) {
        try {
            LaunchSession.reset(instanceId)
            setStage("load_instance:$instanceId")
            val storage = InstanceStorageManager(applicationContext)
            val instance = storage.loadAllInstances().firstOrNull { it.id == instanceId }
                ?: return showFailure("Instance '$instanceId' not found on disk.")

            updateStatus("Preparing ${instance.displayName}…")
            appendLog("Instance: ${instance.displayName} (v${instance.versionName}, pkg=${instance.packageName})")
            appendLog("APK ABIs: ${instance.abiList.ifEmpty { listOf("none") }.joinToString()}")

            if (instance.compatibility.level == com.bedrockcraft.launcher.core.model.CompatibilityLevel.UNSUPPORTED) {
                return showFailure(
                    "Cannot launch: ${instance.compatibility.summary}\n\n" +
                        instance.compatibility.reasons.joinToString("\n• ", prefix = "• ")
                )
            }

            val vulkanSupported = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
            val optionsManager = InstanceOptionsManager(storage)
            val extOptsFile = storage.externalOptionsFile(instance.id)
            val intOptsFile = storage.internalOptionsFile(instance.id)
            val extBefore = InstanceOptionsManager.snapshotOptions(extOptsFile, "ext")
            val intBefore = InstanceOptionsManager.snapshotOptions(intOptsFile, "int")
            CrashLogStore.appendTrace(
                applicationContext,
                "opts_before ${extBefore.toTraceString()} ${intBefore.toTraceString()}"
            )

            val applyResult = optionsManager.applyRendererModeDetailed(instance.id, instance.effectiveRendererMode)
            val extAfter = InstanceOptionsManager.snapshotOptions(extOptsFile, "ext")
            val intAfter = InstanceOptionsManager.snapshotOptions(intOptsFile, "int")
            val outcomesStr = applyResult.outcomes.joinToString("; ")
            CrashLogStore.appendTrace(
                applicationContext,
                "resolved_render req=${instance.effectiveRendererMode} vulkan=$vulkanSupported outcomes=[$outcomesStr] " +
                    "${extAfter.toTraceString()} ${intAfter.toTraceString()}"
            )
            CrashLogStore.recordSessionOptionsMeta(
                context = applicationContext,
                instanceId = instance.id,
                versionName = instance.versionName,
                extPath = extOptsFile.absolutePath,
                intPath = intOptsFile.absolutePath,
                extPreTrace = extAfter.toTraceString(),
                intPreTrace = intAfter.toTraceString()
            )
            appendLog("Renderer: ${applyResult.summary} | Device Vulkan: ${if (vulkanSupported) "supported" else "unavailable"}")
            appendLog("Options outcomes: [$outcomesStr]")
            appendLog("Options after: ${extAfter.toTraceString()} | ${intAfter.toTraceString()}")
            appendLog("Library Loader: ${instance.effectiveLoaderMode} | Preferred ABI: ${instance.preferredAbi ?: "auto"}")

            setStage("extract_libs:${instance.versionName}")
            val extractStartMs = android.os.SystemClock.elapsedRealtime()
            val gpm = GamePackageManager(applicationContext, storage, instance)
            val orderedLibs = gpm.prepareAndExtract { entry ->
                LaunchSession.log(entry.stage, entry.detail, entry.isError)
                appendLog("[${entry.stage}] ${entry.detail}")
            }
            val extractDtMs = android.os.SystemClock.elapsedRealtime() - extractStartMs
            CrashLogStore.appendTrace(applicationContext, "extract_libs_done count=${orderedLibs.size} dt=${extractDtMs}ms")

            MinecraftRuntimeHolder.preparedGpm = gpm
            MinecraftRuntimeHolder.preparedInstance = instance

            updateStatus("Loading ${orderedLibs.size} native libraries (${instance.effectiveLoaderMode})…")
            val targetMcSo = File(gpm.nativeLibDir, "libminecraftpe.so").absolutePath
            val mode = instance.effectiveLoaderMode
            val nsResolved = NativeLoaderBridge.resolveNamespaceLibraryPath("minecraftpe", classLoader)
            val nsMatches = nsResolved != null &&
                runCatching { File(nsResolved).canonicalPath == File(targetMcSo).canonicalPath }.getOrDefault(false)
            val shouldTryAtomic = (mode == com.bedrockcraft.launcher.core.model.LibraryLoaderMode.AUTO ||
                mode == com.bedrockcraft.launcher.core.model.LibraryLoaderMode.ATOMIC_NAMESPACE) &&
                instance.effectiveExcludedLibraries.isEmpty() &&
                nsMatches
            val actualLoader = if (shouldTryAtomic) {
                "ATOMIC_NAMESPACE"
            } else if (mode == com.bedrockcraft.launcher.core.model.LibraryLoaderMode.AUTO) {
                "GRAPH_MALLOC_FIRST"
            } else {
                mode.name
            }
            CrashLogStore.appendTrace(
                applicationContext,
                "resolved_loader req=$mode actual=$actualLoader ns_lookup=${nsResolved ?: "none"} matches=$nsMatches excluded=${instance.effectiveExcludedLibraries.size}"
            )
            appendLog("Namespace lookup(minecraftpe): ${nsResolved ?: "none"} (matches=$nsMatches) | actual=$actualLoader")

            val nativeLoadStartMs = android.os.SystemClock.elapsedRealtime()
            val loadRes = if (shouldTryAtomic) {
                appendLog("Using ATOMIC Bionic namespace load (Play Store-identical DT_NEEDED BFS).")
                NativeLoaderBridge.loadAtomicFromNamespace(targetMcSo) { step ->
                    setStage(step)
                    appendLog("→ $step")
                }
            } else {
                if (mode == com.bedrockcraft.launcher.core.model.LibraryLoaderMode.ATOMIC_NAMESPACE && !nsMatches) {
                    appendLog("WARN: :minecraft namespace does not point to this instance yet; falling back to graph loader.")
                }
                NativeLoaderBridge.loadRuntimeGraph(
                    orderedLibs,
                    targetMcSo,
                    loaderMode = mode
                ) { step ->
                    setStage(step)
                    appendLog("→ $step")
                }
            }
            val nativeLoadDtMs = android.os.SystemClock.elapsedRealtime() - nativeLoadStartMs

            val detail = loadRes.getOrElse { err ->
                val hint = buildString {
                    append("\n\n")
                    if (instance.compatibility.requiresGxCoreClosedRuntime) {
                        append("Note: Bedrock >= 1.26.70 may require closed-source libgxcore.so / libMallocRedirect.so hooks not bundled in this open-source build.")
                    } else if (MinecraftVersionParser.isLessThan(instance.versionName, "1.21.0")) {
                        append("Note: Legacy Minecraft v${instance.versionName} may use older NativeActivity/JNI APIs than the modern GameActivity shim.")
                    }
                }
                return showFailure("${err.message}$hint")
            }
            CrashLogStore.appendTrace(applicationContext, "native_load_done actual=$actualLoader dt=${nativeLoadDtMs}ms")
            appendLog("Native runtime ready: $detail")
            LaunchSession.log("native", detail)

            setStage("check_symbols")
            val hasAndroidMain = NativeLoaderBridge.hasSymbol("android_main")
            val hasGameActivityInit = NativeLoaderBridge.hasSymbol(
                "Java_com_google_androidgamesdk_GameActivity_initializeNativeCode"
            )
            appendLog("Symbols: android_main=$hasAndroidMain, GameActivity_initializeNativeCode=$hasGameActivityInit")

            if (!hasAndroidMain && !hasGameActivityInit) {
                return showFailure(
                    "libminecraftpe.so loaded, but does NOT export android_main or GameActivity_initializeNativeCode.\n" +
                        "This usually means the APK is an incompatible/corrupted build or an older pre-GameActivity NativeActivity APK."
                )
            }

            if (!hasGameActivityInit) {
                appendLog("WARN: GameActivity_initializeNativeCode not exported directly (may fail in GameActivity.onCreate).")
            }

            storage.markLaunched(instance.id)
            setStage("start_host_activity:${instance.versionName}")
            updateStatus("Starting Minecraft…")
            runOnUiThread {
                val hostIntent = MinecraftHostActivity.createIntent(this, storage, instance)
                startActivity(hostIntent)
                finish()
            }
        } catch (t: Throwable) {
            val stack = android.util.Log.getStackTraceString(t)
            CrashLogStore.saveText(applicationContext, CrashLogStore.currentProcessName(this), stack)
            showFailure("${t.javaClass.simpleName}: ${t.message}\n\n$stack")
        }
    }

    private fun buildUi() {
        val density = resources.displayMetrics.density
        val pad = (20 * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0A1011"))
            setPadding(pad, pad * 2, pad, pad)
        }

        val title = TextView(this).apply {
            text = "BEDROCKCRAFT • ARM64 LAUNCHER"
            setTextColor(Color.parseColor("#2ECC71"))
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        statusView = TextView(this).apply {
            text = "Initializing…"
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(0, (12 * density).toInt(), 0, (10 * density).toInt())
        }
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
        }
        logView = TextView(this).apply {
            setTextColor(Color.parseColor("#A7F3C4"))
            textSize = 12f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(0, (14 * density).toInt(), 0, (14 * density).toInt())
        }
        val scroll = ScrollView(this).apply {
            addView(logView)
        }
        buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            visibility = View.GONE
            val copyBtn = Button(context).apply {
                text = "Copy Log"
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("BclLaunchLog", logBuffer.toString()))
                }
            }
            val closeBtn = Button(context).apply {
                text = "Close"
                setOnClickListener {
                    CrashLogStore.clearStep(applicationContext)
                    finish()
                }
            }
            addView(copyBtn)
            addView(closeBtn)
        }

        root.addView(title)
        root.addView(statusView)
        root.addView(progressBar)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(buttonRow)
        setContentView(root)
    }

    private fun updateStatus(text: String) {
        runOnUiThread { statusView.text = text }
    }

    private fun appendLog(line: String) {
        synchronized(logBuffer) {
            logBuffer.append(line).append('\n')
        }
        runOnUiThread {
            logView.text = logBuffer.toString()
        }
    }

    private fun showFailure(reason: String) {
        LaunchSession.log("error", reason, isError = true)
        appendLog("\n=== LAUNCH FAILED ===\n$reason")
        CrashLogStore.saveText(applicationContext, CrashLogStore.currentProcessName(this), logBuffer.toString())
        sendBroadcast(Intent(MinecraftHostActivity.ACTION_LAUNCH_FAILED).apply {
            setPackage(packageName)
            putExtra(MinecraftHostActivity.EXTRA_FAILURE_REASON, reason.take(2000))
        })
        runOnUiThread {
            statusView.text = "Launch failed"
            statusView.setTextColor(Color.parseColor("#EF4444"))
            progressBar.visibility = View.GONE
            buttonRow.visibility = View.VISIBLE
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}

internal object MinecraftRuntimeHolder {
    @Volatile
    var preparedGpm: GamePackageManager? = null

    @Volatile
    var preparedInstance: GameInstance? = null
}
