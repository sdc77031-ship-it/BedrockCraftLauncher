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
    private var focusEventCount = 0
    private var nativeFocusLogCount = 0
    private var gnsLogCount = 0
    private var keyDispatchLogCount = 0
    private var surfaceLogCount = 0
    private var surfaceCallbackAttached = false
    private val loggedStorageAccessors = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        NativeLoaderBridge.installCrashHandler(CrashLogStore.crashFile(applicationContext).absolutePath)
        CrashLogStore.startSessionLogcatCapture(applicationContext)
        com.microsoft.xbox.idp.interop.Interop.sRegisterWithGnsListener = Runnable {
            if (gnsLogCount < 4) {
                gnsLogCount++
                CrashLogStore.appendTrace(applicationContext, "jni_register_gns #$gnsLogCount")
            }
        }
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
                    val shouldAtomic = (mode == com.bedrockcraft.launcher.core.model.LibraryLoaderMode.AUTO ||
                        mode == com.bedrockcraft.launcher.core.model.LibraryLoaderMode.ATOMIC_NAMESPACE) &&
                        instance.effectiveExcludedLibraries.isEmpty() && nsMatches
                    CrashLogStore.appendTrace(
                        applicationContext,
                        "host_reloader req=$mode actual=${if (shouldAtomic) "ATOMIC_NAMESPACE" else mode.name} matches=$nsMatches"
                    )
                    val loadRes = if (shouldAtomic) {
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

        instance?.let { inst ->
            val intDir = storage.internalDir(inst.id)
            val extDir = storage.externalDir(inst.id)
            val datDir = storage.dataDir(inst.id)
            val cacDir = storage.cacheDir(inst.id)
            val extOpts = storage.externalOptionsFile(inst.id)
            val intOpts = storage.internalOptionsFile(inst.id)
            CrashLogStore.appendTrace(
                applicationContext,
                "host_storage_fs int=${CrashLogStore.detectMountFsType(intDir.absolutePath)} " +
                    "ext=${CrashLogStore.detectMountFsType(extDir.absolutePath)} " +
                    "data=${CrashLogStore.detectMountFsType(datDir.absolutePath)} " +
                    "cache=${CrashLogStore.detectMountFsType(cacDir.absolutePath)} " +
                    "extOpts=${extOpts.isFile} intOpts=${intOpts.isFile} " +
                    "extPath=${extDir.absolutePath} intPath=${intDir.absolutePath}"
            )
            CrashLogStore.appendTrace(
                applicationContext,
                "host_worlds_snapshot int=[${shallowDirStats(File(intDir, "games/com.mojang/minecraftWorlds"))}] " +
                    "ext=[${shallowDirStats(File(extDir, "games/com.mojang/minecraftWorlds"))}]"
            )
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
            setStage("host_overlay_attach_posted")
            observeGameSurfaceReadOnly()
        } catch (t: Throwable) {
            recordCrash(t)
            finish()
        }
    }

    override fun onResume() {
        setStage("host_onResume")
        super.onResume()
        inGameMenuLayer?.onResume()
        observeGameSurfaceReadOnly()
        setStage("host_fgs_start")
        GameForegroundService.start(applicationContext, MinecraftRuntimeHolder.preparedInstance?.versionName ?: "Bedrock")
        setStage("host_onResume_done")
        // Game reached resumed state alive; clear pending breadcrumb
        CrashLogStore.clearStep(applicationContext)
    }

    private fun observeGameSurfaceReadOnly() {
        if (surfaceCallbackAttached) return
        val content = findViewById<android.view.ViewGroup>(android.R.id.content) ?: return
        content.post {
            if (surfaceCallbackAttached || isFinishing || isDestroyed) return@post
            val sv = findGameInputTargetView(content, null) as? android.view.SurfaceView ?: return@post
            surfaceCallbackAttached = true
            runCatching {
                CrashLogStore.appendTrace(
                    applicationContext,
                    "host_surface_found valid=${sv.holder.surface?.isValid == true} size=${sv.width}x${sv.height}"
                )
                sv.holder.addCallback(object : android.view.SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                        if (surfaceLogCount < 4) {
                            surfaceLogCount++
                            CrashLogStore.appendTrace(applicationContext, "host_surface_created valid=${holder.surface?.isValid == true}")
                        }
                    }

                    override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {
                        if (surfaceLogCount < 4) {
                            surfaceLogCount++
                            CrashLogStore.appendTrace(applicationContext, "host_surface_changed ${width}x${height}")
                        }
                    }

                    override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                        if (surfaceLogCount < 4) {
                            surfaceLogCount++
                            CrashLogStore.appendTrace(applicationContext, "host_surface_destroyed")
                        }
                    }
                })
            }
        }
    }

    override fun onPause() {
        setStage("host_onPause")
        inGameMenuLayer?.onPause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        if (focusEventCount < 6) {
            focusEventCount++
            setStage("host_focus:$hasFocus")
        }
        super.onWindowFocusChanged(hasFocus)
        inGameMenuLayer?.onWindowFocusChanged(hasFocus)
    }

    override fun onWindowFocusChangedNative(handle: Long, focused: Boolean) {
        if (nativeFocusLogCount < 8) {
            nativeFocusLogCount++
            CrashLogStore.appendTrace(applicationContext, "jni_focus_native focused=$focused")
        }
        super.onWindowFocusChangedNative(handle, focused)
    }

    override fun onDestroy() {
        setStage("host_onDestroy")
        com.microsoft.xbox.idp.interop.Interop.sRegisterWithGnsListener = null
        CrashLogStore.stopSessionLogcatCapture()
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

    override fun onNativeKeyHandled(event: android.view.KeyEvent, handled: Boolean) {
        if (keyDispatchLogCount < 4) {
            keyDispatchLogCount++
            CrashLogStore.appendTrace(
                applicationContext,
                "jni_native_key code=${event.keyCode} act=${event.action} handled=$handled"
            )
        }
        if (inGameMenuLayer?.isInputDebugLogEnabled == true) {
            val act = if (event.action == android.view.KeyEvent.ACTION_DOWN) "DOWN" else if (event.action == android.view.KeyEvent.ACTION_UP) "UP" else "${event.action}"
            Log.i(
                "BclCtrlInput",
                "[CTRL_NATIVE] nativeKeyHandler(keyCode=${event.keyCode}, action=$act, source=${event.source}, dev=${event.deviceId}, meta=${event.metaState}) -> handled=$handled"
            )
        }
    }

    fun injectGameKeyEvent(
        keyCode: Int,
        action: Int,
        metaState: Int = 0,
        downTime: Long = android.os.SystemClock.uptimeMillis(),
        repeat: Int = 0,
        flags: Int = 0,
        debugLog: Boolean = false
    ): Boolean {
        val eventTime = android.os.SystemClock.uptimeMillis().coerceAtLeast(downTime)
        val ev = android.view.KeyEvent(
            downTime,
            eventTime,
            action,
            keyCode,
            repeat,
            metaState,
            android.view.KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            flags,
            android.view.InputDevice.SOURCE_KEYBOARD
        )
        val result = dispatchKeyEvent(ev)
        if (debugLog) {
            val act = if (action == android.view.KeyEvent.ACTION_DOWN) "DOWN" else if (action == android.view.KeyEvent.ACTION_UP) "UP" else "$action"
            Log.i(
                "BclCtrlInput",
                "[CTRL_DISPATCH] target=MinecraftHostActivity keyCode=$keyCode action=$act source=${ev.source} dev=${ev.deviceId} meta=$metaState repeat=$repeat result=$result"
            )
        }
        return result
    }

    fun injectGameMouseEvent(
        mouseCode: Int,
        keyAction: Int,
        downTime: Long = android.os.SystemClock.uptimeMillis(),
        overlayRoot: android.view.View? = null,
        debugLog: Boolean = false
    ): Boolean {
        val eventTime = android.os.SystemClock.uptimeMillis().coerceAtLeast(downTime)
        val content = findViewById<android.view.ViewGroup>(android.R.id.content)
        val target = findGameInputTargetView(content, overlayRoot) ?: content ?: return false
        val cx = (target.width.takeIf { it > 0 } ?: 1280) / 2f
        val cy = (target.height.takeIf { it > 0 } ?: 720) / 2f
        val props = arrayOf(
            android.view.MotionEvent.PointerProperties().apply {
                id = 0
                toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE
            }
        )
        val result = if (
            mouseCode == com.bedrockcraft.launcher.core.common.GameControlsStore.MOUSE_WHEEL_UP ||
            mouseCode == com.bedrockcraft.launcher.core.common.GameControlsStore.MOUSE_WHEEL_DOWN
        ) {
            if (keyAction != android.view.KeyEvent.ACTION_DOWN) return false
            val vScroll = if (mouseCode == com.bedrockcraft.launcher.core.common.GameControlsStore.MOUSE_WHEEL_UP) 1f else -1f
            val coords = arrayOf(
                android.view.MotionEvent.PointerCoords().apply {
                    x = cx; y = cy
                    setAxisValue(android.view.MotionEvent.AXIS_VSCROLL, vScroll)
                }
            )
            val scrollEv = android.view.MotionEvent.obtain(
                downTime, eventTime, android.view.MotionEvent.ACTION_SCROLL,
                1, props, coords, 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_MOUSE, 0
            )
            val ok = target.dispatchGenericMotionEvent(scrollEv)
            scrollEv.recycle()
            ok
        } else {
            val btnState = when (mouseCode) {
                com.bedrockcraft.launcher.core.common.GameControlsStore.MOUSE_LEFT -> android.view.MotionEvent.BUTTON_PRIMARY
                com.bedrockcraft.launcher.core.common.GameControlsStore.MOUSE_RIGHT -> android.view.MotionEvent.BUTTON_SECONDARY
                else -> android.view.MotionEvent.BUTTON_TERTIARY
            }
            val mAction = if (keyAction == android.view.KeyEvent.ACTION_DOWN) android.view.MotionEvent.ACTION_DOWN else android.view.MotionEvent.ACTION_UP
            val coords = arrayOf(
                android.view.MotionEvent.PointerCoords().apply {
                    x = cx; y = cy
                    pressure = if (keyAction == android.view.KeyEvent.ACTION_DOWN) 1f else 0f
                }
            )
            val ev = android.view.MotionEvent.obtain(
                downTime, eventTime, mAction,
                1, props, coords, 0,
                if (keyAction == android.view.KeyEvent.ACTION_DOWN) btnState else 0,
                1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_MOUSE, 0
            )
            val ok = target.dispatchTouchEvent(ev)
            ev.recycle()
            ok
        }
        if (debugLog) {
            Log.i(
                "BclCtrlInput",
                "[CTRL_DISPATCH] target=${target.javaClass.simpleName} mouseCode=$mouseCode action=$keyAction source=${android.view.InputDevice.SOURCE_MOUSE} result=$result"
            )
        }
        return result
    }

    private fun findGameInputTargetView(root: android.view.View?, exclude: android.view.View?): android.view.View? {
        if (root == null || root === exclude) return null
        if (root is android.view.SurfaceView) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                val child = root.getChildAt(i)
                if (child === exclude) continue
                val found = findGameInputTargetView(child, exclude)
                if (found != null) return found
            }
            for (i in 0 until root.childCount) {
                val child = root.getChildAt(i)
                if (child !== exclude) return child
            }
        }
        return null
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

    override fun getFilesDir(): File = resolveExtraDir(EXTRA_ISOLATED_INTERNAL, "filesDir") { super.getFilesDir() }
    override fun getNoBackupFilesDir(): File = File(getFilesDir(), "no_backup").apply { mkdirs() }
    override fun getDataDir(): File = resolveExtraDir(EXTRA_ISOLATED_DATA, "dataDir") { super.getDataDir() }
    override fun getCacheDir(): File = resolveExtraDir(EXTRA_ISOLATED_CACHE, "cacheDir") { super.getCacheDir() }

    override fun getExternalFilesDir(type: String?): File? {
        val base = resolveExtraDir(EXTRA_ISOLATED_EXTERNAL, "externalFilesDir") { super.getExternalFilesDir(null) ?: super.getFilesDir() }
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
        val result = File(dbDir, name)
        logStorageAccessorOnce("db:$name", result.absolutePath)
        return result
    }

    override fun getInternalStoragePath(): String {
        val p = getFilesDir().absolutePath
        logStorageAccessorOnce("getInternalStoragePath", p)
        return p
    }

    override fun getExternalStoragePath(): String {
        val p = (getExternalFilesDir(null) ?: getFilesDir()).absolutePath
        logStorageAccessorOnce("getExternalStoragePath", p)
        return p
    }

    private fun logStorageAccessorOnce(name: String, path: String) {
        if (baseContext == null || loggedStorageAccessors.size >= 10) return
        if (loggedStorageAccessors.add(name)) {
            runCatching {
                CrashLogStore.appendTrace(applicationContext, "jni_storage_$name=$path")
            }
        }
    }

    private fun shallowDirStats(dir: File): String = runCatching {
        if (!dir.isDirectory) return "missing"
        val worlds = dir.listFiles()?.filter { it.isDirectory }.orEmpty()
        var dbFiles = 0
        var dbBytes = 0L
        var capped = false
        val sampleEntries = mutableListOf<String>()
        for (w in worlds.take(20)) {
            val dbDir = File(w, "db")
            if (dbDir.isDirectory) {
                for (f in dbDir.listFiles().orEmpty().sortedBy { it.name }) {
                    if (dbFiles >= 500) {
                        capped = true
                        break
                    }
                    if (f.isFile) {
                        dbFiles++
                        dbBytes += f.length()
                        if (sampleEntries.size < 10) {
                            sampleEntries.add("${f.name}:${f.length()}")
                        }
                    }
                }
            }
            if (capped) break
        }
        val filesStr = if (sampleEntries.isNotEmpty()) ",files=[${sampleEntries.joinToString(",")}]" else ""
        "worlds=${worlds.size},dbFiles=$dbFiles${if (capped) "+" else ""},dbBytes=$dbBytes$filesStr"
    }.getOrDefault("err")

    private fun resolveExtraDir(key: String, label: String, fallback: () -> File): File {
        val path = intent?.getStringExtra(key)
        val resolved = if (!path.isNullOrBlank()) File(path).apply { mkdirs() } else fallback()
        logStorageAccessorOnce(label, resolved.absolutePath)
        return resolved
    }
}
