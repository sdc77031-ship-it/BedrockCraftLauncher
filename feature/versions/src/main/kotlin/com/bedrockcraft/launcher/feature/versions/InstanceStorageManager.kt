package com.bedrockcraft.launcher.feature.versions

import android.content.Context
import com.bedrockcraft.launcher.core.model.GameInstance
import com.google.gson.GsonBuilder
import java.io.File

/**
 * Manages strictly isolated directory trees for every imported Minecraft Bedrock instance.
 *
 * Layout (under `Android/media/<launcher_pkg>/minecraft/<instanceId>/` with internal fallback):
 * - `apk/base.apk.bcl` and `apk/splits/<idx>_<name>.bcl` (immutable read-only imported APK bundle)
 * - `metadata/instance.json` and `metadata/icon.png`
 * - `internal/` (isolated `getFilesDir()`)
 * - `external/games/com.mojang/` (`minecraftWorlds`, `resource_packs`, `behavior_packs`, `minecraftpe/options.txt`)
 * - `data/` (`databases/`, isolated `getDataDir()`)
 * - `cache/` (isolated `getCacheDir()`)
 * - `backups/worlds/` (per-instance `.mcworld` ZIP backups)
 *
 * Executable ARM64 `.so` cache lives separately in `filesDir/minecraft_libs/<instanceId>/arm64/`
 * (app-private internal storage required for Android 14+ W^X dynamic linking).
 */
class InstanceStorageManager(private val context: Context) {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun instancesRoot(): File {
        val mediaDirs = context.externalMediaDirs
        val base = mediaDirs?.firstOrNull { it != null && (it.exists() || it.mkdirs()) }
            ?: context.filesDir
        return File(base, "minecraft").apply { mkdirs() }
    }

    fun instanceDir(instanceId: String): File =
        File(instancesRoot(), sanitizeId(instanceId)).apply { mkdirs() }

    fun apkDir(instanceId: String): File = File(instanceDir(instanceId), "apk").apply { mkdirs() }
    fun splitsDir(instanceId: String): File = File(apkDir(instanceId), "splits").apply { mkdirs() }
    fun metadataDir(instanceId: String): File = File(instanceDir(instanceId), "metadata").apply { mkdirs() }
    fun internalDir(instanceId: String): File = File(instanceDir(instanceId), "internal").apply { mkdirs() }
    fun externalDir(instanceId: String): File = File(instanceDir(instanceId), "external").apply { mkdirs() }
    fun gameDataDir(instanceId: String): File = File(externalDir(instanceId), "games/com.mojang").apply { mkdirs() }
    fun worldsDir(instanceId: String): File = File(gameDataDir(instanceId), "minecraftWorlds").apply { mkdirs() }
    fun optionsFile(instanceId: String): File = File(gameDataDir(instanceId), "minecraftpe/options.txt").apply {
        parentFile?.mkdirs()
    }
    fun externalOptionsFile(instanceId: String): File = optionsFile(instanceId)
    fun internalOptionsFile(instanceId: String): File =
        File(internalDir(instanceId), "games/com.mojang/minecraftpe/options.txt")
    fun dataDir(instanceId: String): File = File(instanceDir(instanceId), "data").apply { mkdirs() }
    fun cacheDir(instanceId: String): File = File(instanceDir(instanceId), "cache").apply { mkdirs() }
    fun worldBackupsDir(instanceId: String): File = File(instanceDir(instanceId), "backups/worlds").apply { mkdirs() }

    fun defaultProcessAbi(): String =
        if (android.os.Process.is64Bit()) {
            android.os.Build.SUPPORTED_64_BIT_ABIS.firstOrNull() ?: "arm64-v8a"
        } else {
            android.os.Build.SUPPORTED_32_BIT_ABIS.firstOrNull() ?: "armeabi-v7a"
        }

    private fun abiDirSegment(abi: String): String =
        if (abi == "arm64-v8a") "arm64" else sanitizeId(abi)

    fun runtimeNativeLibDir(instanceId: String, abi: String = defaultProcessAbi()): File =
        File(context.filesDir, "minecraft_libs/${sanitizeId(instanceId)}/${abiDirSegment(abi)}").apply { mkdirs() }

    fun activeNamespaceMarkerFile(): File =
        File(context.filesDir, "active_minecraft_lib_dir.txt")

    fun writeActiveNativeLibDir(dir: File) {
        val marker = activeNamespaceMarkerFile()
        marker.parentFile?.mkdirs()
        marker.writeText(dir.absolutePath)
    }

    fun readActiveNativeLibDir(): String? = runCatching {
        val f = activeNamespaceMarkerFile()
        if (f.isFile) f.readText().trim().takeIf { it.isNotBlank() } else null
    }.getOrNull()

    fun metadataFile(instanceId: String): File = File(metadataDir(instanceId), "instance.json")

    fun saveInstance(instance: GameInstance) {
        val file = metadataFile(instance.id)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(gson.toJson(instance))
        if (!tmp.renameTo(file)) {
            file.writeText(gson.toJson(instance))
            tmp.delete()
        }
    }

    fun loadAllInstances(): List<GameInstance> {
        val root = instancesRoot()
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val meta = File(dir, "metadata/instance.json")
            if (!meta.exists()) return@mapNotNull null
            runCatching {
                val parsed = gson.fromJson(meta.readText(), GameInstance::class.java)
                val apkBytes = directorySize(File(dir, "apk"))
                val dataBytes = directorySize(File(dir, "internal")) +
                    directorySize(File(dir, "external")) +
                    directorySize(File(dir, "data")) +
                    directorySize(File(dir, "backups"))
                parsed.copy(
                    rootDirPath = dir.absolutePath,
                    apkSizeBytes = if (apkBytes > 0) apkBytes else parsed.apkSizeBytes,
                    dataSizeBytes = dataBytes
                )
            }.getOrNull()
        }.sortedWith(compareByDescending<GameInstance> { it.isPrimary }.thenByDescending { it.lastPlayedAt ?: it.createdAt })
    }

    fun deleteInstance(instanceId: String): Boolean {
        val dir = File(instancesRoot(), sanitizeId(instanceId))
        val libsDir = File(context.filesDir, "minecraft_libs/${sanitizeId(instanceId)}")
        val okData = if (dir.exists()) dir.deleteRecursively() else true
        val okLibs = if (libsDir.exists()) libsDir.deleteRecursively() else true
        return okData && okLibs
    }

    fun setPrimary(instanceId: String) {
        loadAllInstances().forEach { inst ->
            val shouldBePrimary = inst.id == instanceId
            if (inst.isPrimary != shouldBePrimary) {
                saveInstance(inst.copy(isPrimary = shouldBePrimary))
            }
        }
    }

    fun markLaunched(instanceId: String) {
        val inst = loadAllInstances().firstOrNull { it.id == instanceId } ?: return
        saveInstance(inst.copy(lastPlayedAt = System.currentTimeMillis()))
    }

    fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }

    fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80).ifBlank { "instance" }
}
