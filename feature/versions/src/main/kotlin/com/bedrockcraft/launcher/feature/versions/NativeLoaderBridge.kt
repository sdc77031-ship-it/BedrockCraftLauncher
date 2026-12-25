package com.bedrockcraft.launcher.feature.versions

import com.bedrockcraft.launcher.core.model.LibraryLoaderMode
import java.io.File

/**
 * Loads an imported Minecraft Bedrock instance's extracted ARM64 `.so` graph.
 *
 * `libminecraftpe.so` is always loaded via Java `System.load(absolutePath)` so ART binds
 * all `Java_*` JNI symbols directly to the host Activity's ClassLoader (required for
 * `GameActivity` & Mojang `MainActivity`).
 *
 * Dependencies such as `libMallocRedirect.so` can optionally be loaded with
 * `dlopen(RTLD_NOW | RTLD_GLOBAL)` via `libbcl_loader.so` BEFORE `libc++_shared.so` so
 * both libraries share a single allocator namespace instead of mixing `mimalloc`/`je_free`.
 */
object NativeLoaderBridge {
    @Volatile
    private var loadedBridge = false

    @Volatile
    private var loadedMinecraftPath: String? = null

    @Volatile
    private var bridgeError: String? = null

    private val loadedLibraryPaths = linkedSetOf<String>()

    fun ensureLoaded(): Boolean {
        if (loadedBridge) return true
        synchronized(this) {
            if (loadedBridge) return true
            return try {
                System.loadLibrary("bcl_loader")
                loadedBridge = true
                bridgeError = null
                true
            } catch (t: Throwable) {
                bridgeError = t.message ?: t.javaClass.simpleName
                false
            }
        }
    }

    fun isMinecraftLoaded(path: String): Boolean = loadedMinecraftPath == path

    /**
     * Returns the resolved path for [shortLibName] (e.g., `"minecraftpe"`) inside [classLoader]'s
     * native library search path, or null if not configured by `BclAppComponentFactory`.
     */
    fun resolveNamespaceLibraryPath(shortLibName: String, classLoader: ClassLoader?): String? = runCatching {
        val base = classLoader as? dalvik.system.BaseDexClassLoader ?: return null
        val method = dalvik.system.BaseDexClassLoader::class.java.getMethod("findLibrary", String::class.java)
        method.invoke(base, shortLibName) as? String
    }.getOrNull()

    /**
     * Loads `libminecraftpe.so` and ALL its `DT_NEEDED` siblings (`libMallocRedirect.so`,
     * `libc++_shared.so`, `libfmod.so`, ...) in ONE atomic `System.loadLibrary("minecraftpe")`
     * BFS `local_group` — identical to a Play Store install.
     */
    @Synchronized
    fun loadAtomicFromNamespace(
        targetMinecraftSo: String,
        onStep: (String) -> Unit = {}
    ): Result<String> {
        val current = loadedMinecraftPath
        if (current != null && current == targetMinecraftSo) {
            return Result.success("reused-atomic|$targetMinecraftSo")
        }
        if (current != null && current != targetMinecraftSo) {
            return Result.failure(
                IllegalStateException(
                    "Another Minecraft version is already loaded in this process. Close the game task to switch versions."
                )
            )
        }
        return try {
            onStep("System.loadLibrary(minecraftpe) [ATOMIC]")
            System.loadLibrary("minecraftpe")
            loadedLibraryPaths.add(targetMinecraftSo)
            loadedMinecraftPath = targetMinecraftSo
            val hasAndroidMain = hasSymbolInFile(targetMinecraftSo, "android_main")
            val hasGameActivityInit = hasSymbolInFile(
                targetMinecraftSo,
                "Java_com_google_androidgamesdk_GameActivity_initializeNativeCode"
            )
            Result.success("atomic|android_main=$hasAndroidMain|game_activity=$hasGameActivityInit")
        } catch (t: Throwable) {
            Result.failure(UnsatisfiedLinkError("Atomic loadLibrary(minecraftpe) failed: ${t.message ?: t.javaClass.simpleName}"))
        }
    }

    /**
     * Loads libraries according to [loaderMode].
     * Fails honestly with the exact failing library name and linker error message.
     */
    @Synchronized
    fun loadRuntimeGraph(
        libraryPaths: List<String>,
        targetMinecraftSo: String,
        loaderMode: LibraryLoaderMode = LibraryLoaderMode.AUTO,
        onStep: (String) -> Unit = {}
    ): Result<String> {
        val current = loadedMinecraftPath
        if (current != null && current == targetMinecraftSo) {
            return Result.success("reused|$targetMinecraftSo")
        }
        if (current != null && current != targetMinecraftSo) {
            return Result.failure(
                IllegalStateException(
                    "Another Minecraft version is already loaded in this process. Close the game task to switch versions."
                )
            )
        }

        val log = StringBuilder("mode=$loaderMode\n")
        for (path in libraryPaths) {
            if (path in loadedLibraryPaths) continue
            val file = File(path)
            if (!file.exists() || file.length() == 0L) {
                return Result.failure(UnsatisfiedLinkError("Missing or empty library: ${file.name}"))
            }
            // Android 14+ W^X enforcement: dynamically loaded .so files must be read-only
            if (file.canWrite()) {
                file.setReadOnly()
            }

            val isTarget = file.absolutePath == targetMinecraftSo
            val useGlobal = !isTarget && when (loaderMode) {
                LibraryLoaderMode.AUTO, LibraryLoaderMode.ATOMIC_NAMESPACE, LibraryLoaderMode.MALLOC_REDIRECT_FIRST ->
                    file.name == "libMallocRedirect.so"
                LibraryLoaderMode.GLOBAL_DEPS -> true
                LibraryLoaderMode.MINECRAFT_ONLY, LibraryLoaderMode.LEGACY_SYSTEM_LOAD -> false
            }

            if (useGlobal && ensureLoaded()) {
                onStep("dlopen(RTLD_GLOBAL, ${file.name})")
                val ok = runCatching { nativeLoadGlobal(file.absolutePath) }.getOrDefault(false)
                if (ok) {
                    loadedLibraryPaths.add(path)
                    log.append("Loaded[GLOBAL] ").append(file.name).append('\n')
                    continue
                }
                val err = lastError()
                log.append("Fallback[System.load] ").append(file.name).append(" (global err: ").append(err).append(")\n")
            }

            onStep("System.load(${file.name})")
            try {
                System.load(file.absolutePath)
                loadedLibraryPaths.add(path)
                log.append("Loaded ").append(file.name).append('\n')
                if (isTarget) {
                    loadedMinecraftPath = targetMinecraftSo
                }
            } catch (t: Throwable) {
                val msg = "Failed loading ${file.name}: ${t.message ?: t.javaClass.simpleName}"
                return Result.failure(UnsatisfiedLinkError(msg))
            }
        }

        if (loadedMinecraftPath == null) {
            val mcFile = File(targetMinecraftSo)
            onStep("System.load(${mcFile.name})")
            try {
                if (mcFile.canWrite()) mcFile.setReadOnly()
                System.load(mcFile.absolutePath)
                loadedLibraryPaths.add(mcFile.absolutePath)
                loadedMinecraftPath = mcFile.absolutePath
                log.append("Loaded ").append(mcFile.name).append('\n')
            } catch (t: Throwable) {
                return Result.failure(
                    UnsatisfiedLinkError("Failed loading ${mcFile.name}: ${t.message ?: t.javaClass.simpleName}")
                )
            }
        }

        val hasAndroidMain = hasSymbolInFile(targetMinecraftSo, "android_main")
        val hasGameActivityInit = hasSymbolInFile(
            targetMinecraftSo,
            "Java_com_google_androidgamesdk_GameActivity_initializeNativeCode"
        )
        return Result.success("android_main=$hasAndroidMain|game_activity=$hasGameActivityInit|$log")
    }

    fun installCrashHandler(crashFilePath: String): Boolean =
        if (ensureLoaded()) runCatching { nativeInstallCrashHandler(crashFilePath) }.getOrDefault(false) else false

    fun setCrashStage(stage: String) {
        if (ensureLoaded()) runCatching { nativeSetCrashStage(stage) }
    }

    fun hasSymbol(symbol: String): Boolean {
        val path = loadedMinecraftPath ?: return false
        return hasSymbolInFile(path, symbol)
    }

    fun hasSymbolInFile(libraryPath: String, symbol: String): Boolean =
        if (ensureLoaded()) runCatching { nativeHasSymbolInFile(libraryPath, symbol) }.getOrDefault(false) else false

    fun lastError(): String = if (ensureLoaded()) nativeGetLastError() else (bridgeError ?: "")

    @JvmStatic
    private external fun nativeInstallCrashHandler(crashFilePath: String): Boolean

    @JvmStatic
    private external fun nativeSetCrashStage(stage: String)

    @JvmStatic
    private external fun nativeHasSymbolInFile(libraryPath: String, symbolName: String): Boolean

    @JvmStatic
    private external fun nativeLoadGlobal(libraryPath: String): Boolean

    @JvmStatic
    private external fun nativeGetLastError(): String
}
