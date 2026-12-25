package com.bedrockcraft.launcher.feature.versions

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.res.AssetManager
import android.os.Bundle
import android.util.Log
import com.bedrockcraft.launcher.core.common.CrashLogStore
import com.bedrockcraft.launcher.core.model.GameInstance
import com.bedrockcraft.launcher.core.model.LaunchTraceEntry
import com.mojang.minecraftpe.MainActivity
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

object GameAssetBridge {
    @Volatile
    var activeAssets: AssetManager? = null
}

object LaunchSession {
    val trace = CopyOnWriteArrayList<LaunchTraceEntry>()

    @Volatile
    var lastError: String? = null

    @Volatile
    var lastInstanceId: String? = null

    fun reset(instanceId: String) {
        trace.clear()
        lastError = null
        lastInstanceId = instanceId
    }

    fun log(stage: String, detail: String, isError: Boolean = false) {
        trace.add(LaunchTraceEntry(stage = stage, detail = detail, isError = isError))
        if (isError) {
            lastError = "$stage: $detail"
            Log.e("BclLaunchSession", "$stage — $detail")
        } else {
            Log.i("BclLaunchSession", "$stage — $detail")
        }
    }
}

/**
 * Dedicated in-launcher host Activity (runs in `:minecraft` process) extending
 * Mojang/Apache-2.0 `com.mojang.minecraftpe.MainActivity` (`GameActivity`).
 *
 * Guarantees:
 * - Always calls `super.onCreate(...)` (never triggers `SuperNotCalledException`).
 * - Overrides ALL Android storage accessors (including `getExternalFilesDirs()`, which
 *   `GameActivity.onCreate()` directly passes to `initializeNativeCode`).
 * - Expects `MinecraftLaunchActivity` to have extracted & `System.load()`-ed libraries;
 *   if recreated directly by Android, recovers cleanly by re-preparing or closing back to launcher.
 */
class MinecraftHostActivity : MainActivity() {
    companion object {
        const val EXTRA_INSTANCE_ID = "bcl.extra.INSTANCE_ID"
        const val EXTRA_ISOLATED_INTERNAL = "bcl.extra.ISOLATED_INTERNAL"
        const val EXTRA_ISOLATED_EXTERNAL = "bcl.extra.ISOLATED_EXTERNAL"
        const val EXTRA_ISOLATED_DATA = "bcl.extra.ISOLATED_DATA"
        const val EXTRA_ISOLATED_CACHE = "bcl.extra.ISOLATED_CACHE"
        const val EXTRA_VERTICAL = "bcl.extra.VERTICAL"
        const val ACTION_LAUNCH_FAILED = "com.bedrockcraft.launcher.ACTION_LAUNCH_FAILED"
        const val EXTRA_FAILURE_REASON = "bcl.extra.FAILURE_REASON"

        fun createIntent(context: Context, storage: InstanceStorageManager, instance: GameInstance): Intent =
            Intent(context, MinecraftHostActivity::class.java).apply {
                putExtra(EXTRA_INSTANCE_ID, instance.id)
                putExtra(EXTRA_ISOLATED_INTERNAL, storage.internalDir(instance.id).absolutePath)
                putExtra(EXTRA_ISOLATED_EXTERNAL, storage.externalDir(instance.id).absolutePath)
                putExtra(EXTRA_ISOLATED_DATA, storage.dataDir(instance.id).absolutePath)
                putExtra(EXTRA_ISOLATED_CACHE, storage.cacheDir(instance.id).absolutePath)
                putExtra(EXTRA_VERTICAL, instance.launchVertically)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
    }

    private var gamePackageManager: GamePackageManager? = null
    private var inGameMenuLayer: InGameMenuLayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        NativeLoaderBridge.installCrashHandler(CrashLogStore.crashFile(applicationContext).absolutePath)
        setStage("host_onCreate_enter")

        val instanceId = intent?.getStringExtra(EXTRA_INSTANCE_ID)
        val storage = InstanceStorageManager(applicationContext)

        var gpm = MinecraftRuntimeHolder.preparedGpm
        var instance = MinecraftRuntimeHolder.preparedInstance

        if (gpm == null || instance == null || (instanceId != null && instance.id != instanceId)) {
            instance = instanceId?.let { id -> storage.loadAllInstances().firstOrNull { it.id == id } }
            if (instance != null) {
                runCatching {
                    setStage("host_reextract:${instance.versionName}")
                    val prepared = GamePackageManager(applicationContext, storage, instance)
                    val libs = prepared.prepareAndExtract { entry ->
                        LaunchSession.log(entry.stage, entry.detail, entry.isError)
                    }
                    val target = File(prepared.nativeLibDir, "libminecraftpe.so").absolutePath
                    val mode = instance.effectiveLoaderMode
                    val nsResolved = NativeLoaderBridge.resolveNamespaceLibraryPath("minecraftpe", classLoader)
                    val nsMatches = nsResolved != null &&
                        runCatching { File(nsResolved).canonicalPath == File(target).canonicalPath }.getOrDefault(false)
                    val loadRes = if ((mode == com.bedrockcraft.launcher.core.model.LibraryLoaderMode.AUTO ||
                            mode == com.bedrockcraft.launcher.core.model.LibraryLoaderMode.ATOMIC_NAMESPACE) &&
                        instance.effectiveExcludedLibraries.isEmpty() && nsMatches
                    ) {
                        NativeLoaderBridge.loadAtomicFromNamespace(target) { step -> setStage("host_$step") }
                    } else {
                        NativeLoaderBridge.loadRuntimeGraph(libs, target, loaderMode = mode) { step -> setStage("host_$step") }
                    }
                    loadRes.getOrThrow()
                    gpm = prepared
                    MinecraftRuntimeHolder.preparedGpm = prepared
                    MinecraftRuntimeHolder.preparedInstance = instance
                }.onFailure { err ->
                    recordCrash(err)
                }
            }
        }

        gamePackageManager = gpm
        if (gpm != null) {
            GameAssetBridge.activeAssets = gpm.customAssets
        }
        if (instance?.launchVertically == true) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        try {
            setStage("host_super_onCreate:${instance?.versionName ?: "unknown"}")
            // ALWAYS call super.onCreate to avoid Android SuperNotCalledException.
            // Pass null if restoring after process death so GameActivity doesn't read stale native state.
            super.onCreate(if (savedInstanceState != null) null else savedInstanceState)
            setStage("host_after_super_onCreate")
            // Attach LeviLauncher-style in-window button & panel directly inside game Activity window
            inGameMenuLayer = InGameMenuLayer(this, instance?.versionName ?: "Bedrock").also { it.attach() }
        } catch (t: Throwable) {
            recordCrash(t)
            finish()
        }
    }

    override fun onResume() {
        setStage("host_onResume")
        super.onResume()
        inGameMenuLayer?.onResume()
        GameForegroundService.start(applicationContext, MinecraftRuntimeHolder.preparedInstance?.versionName ?: "Bedrock")
        // Game reached resumed state alive; clear pending breadcrumb
        CrashLogStore.clearStep(applicationContext)
    }

    override fun onPause() {
        inGameMenuLayer?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        GameForegroundService.stop(applicationContext)
        inGameMenuLayer?.detach()
        inGameMenuLayer = null
        super.onDestroy()
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        inGameMenuLayer?.maybeRequestUnbufferedTouch(ev)
        inGameMenuLayer?.onGameTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK && inGameMenuLayer?.isPanelOpen == true) {
            if (event.action == android.view.KeyEvent.ACTION_UP) {
                inGameMenuLayer?.closePanel()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun setStage(stage: String) {
        NativeLoaderBridge.setCrashStage(stage)
        CrashLogStore.recordStep(applicationContext, stage)
    }

    private fun recordCrash(t: Throwable) {
        val msg = "${t.javaClass.simpleName}: ${t.message}"
        LaunchSession.log("host_crash", msg, isError = true)
        CrashLogStore.save(applicationContext, CrashLogStore.currentProcessName(this), "MinecraftHostActivity error", t)
        sendBroadcast(Intent(ACTION_LAUNCH_FAILED).apply {
            setPackage(packageName)
            putExtra(EXTRA_FAILURE_REASON, "$msg\n\n${Log.getStackTraceString(t).take(1500)}")
        })
    }

    override fun getAssets(): AssetManager =
        gamePackageManager?.customAssets ?: super.getAssets()

    override fun getApplicationInfo(): ApplicationInfo =
        gamePackageManager?.syntheticApplicationInfo ?: super.getApplicationInfo()

    override fun getFilesDir(): File = resolveExtraDir(EXTRA_ISOLATED_INTERNAL) { super.getFilesDir() }
    override fun getNoBackupFilesDir(): File = File(getFilesDir(), "no_backup").apply { mkdirs() }
    override fun getDataDir(): File = resolveExtraDir(EXTRA_ISOLATED_DATA) { super.getDataDir() }
    override fun getCacheDir(): File = resolveExtraDir(EXTRA_ISOLATED_CACHE) { super.getCacheDir() }

    override fun getExternalFilesDir(type: String?): File? {
        val base = resolveExtraDir(EXTRA_ISOLATED_EXTERNAL) { super.getExternalFilesDir(null) ?: super.getFilesDir() }
        return if (type.isNullOrBlank()) base else File(base, type).apply { mkdirs() }
    }

    // Critical: GameActivity.onCreate() calls getExternalFilesDirs(null), NOT getExternalFilesDir(null)!
    override fun getExternalFilesDirs(type: String?): Array<File> {
        val dir = getExternalFilesDir(type) ?: getFilesDir()
        return arrayOf(dir)
    }

    override fun getExternalCacheDir(): File? = File(getCacheDir(), "external_cache").apply { mkdirs() }
    override fun getExternalCacheDirs(): Array<File> = arrayOf(getExternalCacheDir() ?: getCacheDir())
    override fun getObbDir(): File = File(getExternalFilesDir(null) ?: getFilesDir(), "obb").apply { mkdirs() }

    override fun getDatabasePath(name: String): File {
        val dbDir = File(getDataDir(), "databases").apply { mkdirs() }
        return File(dbDir, name)
    }

    override fun getInternalStoragePath(): String = getFilesDir().absolutePath
    override fun getExternalStoragePath(): String = (getExternalFilesDir(null) ?: getFilesDir()).absolutePath

    private fun resolveExtraDir(key: String, fallback: () -> File): File {
        val path = intent?.getStringExtra(key)
        return if (!path.isNullOrBlank()) File(path).apply { mkdirs() } else fallback()
    }
}
