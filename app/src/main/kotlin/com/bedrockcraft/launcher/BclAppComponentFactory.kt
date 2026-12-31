package com.bedrockcraft.launcher

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.core.app.CoreComponentFactory
import dalvik.system.PathClassLoader
import java.io.File

/**
 * Custom [CoreComponentFactory] that configures the `:minecraft` process's `PathClassLoader`
 * native library search path BEFORE `Application.onCreate()` or any Activity initializes.
 *
 * This lets Bionic's dynamic linker load `libminecraftpe.so` and ALL its `DT_NEEDED` siblings
 * (`libMallocRedirect.so`, `libc++_shared.so`, `libfmod.so`, etc.) in ONE atomic
 * `System.loadLibrary("minecraftpe")` BFS `local_group` — identical to a Play Store install,
 * preventing `mimalloc` / `je_free` cross-allocator crashes on Bedrock 1.26.70+.
 *
 * The main launcher process is completely untouched.
 */
class BclAppComponentFactory : CoreComponentFactory() {
    override fun instantiateClassLoader(cl: ClassLoader, aInfo: ApplicationInfo): ClassLoader {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val procName = runCatching { Application.getProcessName() }.getOrNull().orEmpty()
            if (procName.endsWith(":minecraft")) {
                val filesDir = aInfo.dataDir?.let { File(it, "files") }
                if (filesDir != null) {
                    com.bedrockcraft.launcher.core.common.CrashLogStore.appendTraceToDir(
                        filesDir,
                        "factory_enter proc=$procName"
                    )
                }
                val activeDir = readValidatedActiveLibDir(aInfo)
                if (activeDir != null) {
                    val dexPath = buildDexPath(aInfo)
                    val libPath = buildLibrarySearchPath(activeDir, aInfo)
                    Log.i("BclAppFactory", "Configuring :minecraft namespace with $activeDir")
                    if (filesDir != null) {
                        com.bedrockcraft.launcher.core.common.CrashLogStore.appendTraceToDir(
                            filesDir,
                            "factory_active_dir=${activeDir.absolutePath} libPath=$libPath"
                        )
                    }
                    return runCatching {
                        val customCl = PathClassLoader(dexPath, libPath, cl.parent)
                        if (filesDir != null) {
                            com.bedrockcraft.launcher.core.common.CrashLogStore.appendTraceToDir(
                                filesDir,
                                "factory_custom_cl_ok"
                            )
                        }
                        customCl
                    }.getOrElse { err ->
                        Log.e("BclAppFactory", "Failed creating custom PathClassLoader: ${err.message}")
                        if (filesDir != null) {
                            com.bedrockcraft.launcher.core.common.CrashLogStore.appendTraceToDir(
                                filesDir,
                                "factory_custom_cl_err=${err.javaClass.simpleName}: ${err.message}"
                            )
                        }
                        super.instantiateClassLoader(cl, aInfo)
                    }
                } else if (filesDir != null) {
                    com.bedrockcraft.launcher.core.common.CrashLogStore.appendTraceToDir(
                        filesDir,
                        "factory_no_active_dir"
                    )
                }
            }
        }
        return super.instantiateClassLoader(cl, aInfo)
    }

    private fun readValidatedActiveLibDir(aInfo: ApplicationInfo): File? = runCatching {
        val dataDir = aInfo.dataDir?.let { File(it) } ?: return null
        val marker = File(dataDir, "files/active_minecraft_lib_dir.txt")
        if (!marker.isFile) return null
        val rawPath = marker.readText().trim()
        if (rawPath.isBlank()) return null
        val candidate = File(rawPath)
        val canonicalData = dataDir.canonicalPath
        val canonicalCandidate = candidate.canonicalPath
        if (!canonicalCandidate.startsWith(canonicalData)) return null
        val mcSo = File(candidate, "libminecraftpe.so")
        if (candidate.isDirectory && mcSo.isFile && mcSo.length() > 0L) candidate else null
    }.getOrNull()

    private fun buildDexPath(aInfo: ApplicationInfo): String =
        (listOfNotNull(aInfo.sourceDir) + aInfo.splitSourceDirs.orEmpty())
            .distinct()
            .joinToString(File.pathSeparator)

    private fun buildLibrarySearchPath(activeDir: File, aInfo: ApplicationInfo): String {
        val abi = if (Process.is64Bit()) {
            Build.SUPPORTED_64_BIT_ABIS.firstOrNull() ?: "arm64-v8a"
        } else {
            Build.SUPPORTED_32_BIT_ABIS.firstOrNull() ?: "armeabi-v7a"
        }
        return buildList {
            add(activeDir.absolutePath)
            if (!aInfo.nativeLibraryDir.isNullOrBlank()) {
                add(aInfo.nativeLibraryDir)
            }
            if (!aInfo.sourceDir.isNullOrBlank()) {
                add("${aInfo.sourceDir}!/lib/$abi")
            }
            aInfo.splitSourceDirs?.forEach { split ->
                if (!split.isNullOrBlank()) add("$split!/lib/$abi")
            }
        }.distinct().joinToString(File.pathSeparator)
    }
}
