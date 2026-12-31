package com.bedrockcraft.launcher.feature.versions

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.AssetManager
import com.bedrockcraft.launcher.core.model.ElfDependencyGraph
import com.bedrockcraft.launcher.core.model.GameInstance
import com.bedrockcraft.launcher.core.model.LaunchTraceEntry
import com.bedrockcraft.launcher.core.model.LibraryLoaderMode
import com.bedrockcraft.launcher.core.model.MinecraftVersionParser
import com.bedrockcraft.launcher.core.model.NativeLibraryEntry
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

/**
 * Prepares an imported Minecraft Bedrock instance for in-process execution:
 * 1. Extracts native `.so` libraries from the instance's base + split APKs into read-only
 *    W^X app-private cache (`filesDir/minecraft_libs/<instanceId>/arm64/`).
 * 2. Resolves the real ELF `DT_NEEDED` dependency graph using [ElfDependencyGraph] and
 *    applies the user's selected [LibraryLoaderMode] and excluded libraries.
 * 3. Builds a dedicated `AssetManager` pointing exclusively at this version's APK + splits
 *    (+ launcher resources) via `addAssetPath`.
 * 4. Builds an isolated `ApplicationInfo` pointing `sourceDir`, `splitSourceDirs`,
 *    `nativeLibraryDir`, and `dataDir` to the instance's isolated paths.
 */
class GamePackageManager(
    private val context: Context,
    private val storage: InstanceStorageManager,
    val instance: GameInstance
) {
    val apkFiles: List<File> = buildList {
        val base = File(instance.baseApkPath)
        if (base.exists()) add(base)
        instance.splitApkPaths.map { File(it) }.filter { it.exists() }.sortedBy { it.name }.forEach { add(it) }
    }

    val nativeLibDir: File by lazy {
        val abi = resolveTargetAbi() ?: resolveAvailableAbis().firstOrNull() ?: storage.defaultProcessAbi()
        storage.runtimeNativeLibDir(instance.id, abi)
    }

    lateinit var customAssets: AssetManager
        private set

    lateinit var syntheticApplicationInfo: ApplicationInfo
        private set

    private fun resolveAvailableAbis(): Set<String> {
        val available = linkedSetOf<String>()
        for (apk in apkFiles) {
            runCatching {
                ZipFile(apk).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val e = entries.nextElement()
                        val parts = e.name.split('/')
                        if (parts.size == 3 && parts[0] == "lib" && parts[2] == "libminecraftpe.so") {
                            available.add(parts[1])
                        }
                    }
                }
            }
        }
        return available
    }

    private fun resolveTargetAbi(): String? {
        val processAbis = if (android.os.Process.is64Bit()) {
            android.os.Build.SUPPORTED_64_BIT_ABIS.toList()
        } else {
            android.os.Build.SUPPORTED_32_BIT_ABIS.toList()
        }
        val available = resolveAvailableAbis()
        val preferred = instance.preferredAbi?.takeIf { it.isNotBlank() && it != "auto" }
        if (preferred != null && preferred in available && preferred in processAbis) {
            return preferred
        }
        return processAbis.firstOrNull { it in available }
    }

    /**
     * Lists every `.so` library packaged for the instance's target ABI along with
     * its real size and whether `libminecraftpe.so` references it via `DT_NEEDED`.
     */
    fun listAvailableLibraries(): List<NativeLibraryEntry> {
        val targetAbi = resolveTargetAbi() ?: resolveAvailableAbis().firstOrNull() ?: return emptyList()
        val cachedFiles = nativeLibDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".so") && it.length() > 0 }
            ?.associateBy { it.name }
            .orEmpty()

        val neededByMc: Set<String> = cachedFiles["libminecraftpe.so"]
            ?.let { ElfDependencyGraph.parseDynamic(it).needed.map { dep -> dep.substringAfterLast('/') }.toSet() }
            .orEmpty()

        val entriesMap = linkedMapOf<String, NativeLibraryEntry>()
        if (cachedFiles.isNotEmpty()) {
            cachedFiles.values.sortedBy { it.name }.forEach { f ->
                entriesMap[f.name] = NativeLibraryEntry(
                    fileName = f.name,
                    sizeBytes = f.length(),
                    abi = targetAbi,
                    isNeededByMinecraft = f.name in neededByMc,
                    isCore = f.name == "libminecraftpe.so"
                )
            }
        } else {
            val prefix = "lib/$targetAbi/"
            for (apk in apkFiles) {
                runCatching {
                    ZipFile(apk).use { zip ->
                        val entries = zip.entries()
                        while (entries.hasMoreElements()) {
                            val e = entries.nextElement()
                            if (e.isDirectory || !e.name.startsWith(prefix) || !e.name.endsWith(".so")) continue
                            val name = e.name.substringAfterLast('/')
                            if (name in entriesMap) continue
                            entriesMap[name] = NativeLibraryEntry(
                                fileName = name,
                                sizeBytes = e.size.coerceAtLeast(0L),
                                abi = targetAbi,
                                isNeededByMinecraft = false,
                                isCore = name == "libminecraftpe.so"
                            )
                        }
                    }
                }
            }
        }
        return entriesMap.values.sortedWith(
            compareByDescending<NativeLibraryEntry> { it.isCore }
                .thenByDescending { it.fileName == "libMallocRedirect.so" }
                .thenByDescending { it.fileName == "libc++_shared.so" }
                .thenByDescending { it.isNeededByMinecraft }
                .thenBy { it.fileName }
        )
    }

    fun prepareAndExtract(onLog: (LaunchTraceEntry) -> Unit): List<String> {
        require(apkFiles.isNotEmpty()) {
            "Imported APK files are missing for ${instance.displayName}. Re-import this version."
        }

        val targetAbi = resolveTargetAbi()
            ?: throw IllegalStateException(
                "No runnable libminecraftpe.so ABI found for this ${if (android.os.Process.is64Bit()) "64-bit" else "32-bit"} process. " +
                    "APK contains ABIs: ${instance.abiList.ifEmpty { listOf("none") }.joinToString()}."
            )

        val manifestFile = File(nativeLibDir, ".extraction_manifest")
        val expectedManifest = buildManifestSignature() + "abi=$targetAbi\n"
        val cachedMatches = manifestFile.exists() && manifestFile.readText() == expectedManifest

        if (!cachedMatches) {
            onLog(LaunchTraceEntry(stage = "extract", detail = "Extracting $targetAbi native libraries for ${instance.versionName}…"))
            nativeLibDir.listFiles()?.forEach { it.setWritable(true); it.delete() }
            extractLibrariesForAbi(targetAbi)
            manifestFile.writeText(expectedManifest)
            onLog(LaunchTraceEntry(stage = "extract", detail = "Library cache verified and marked read-only (W^X)."))
        } else {
            onLog(LaunchTraceEntry(stage = "extract", detail = "Using cached read-only $targetAbi libraries."))
        }

        val required = MinecraftVersionParser.requiredLibrariesFor(instance.versionName)
        val extractedFiles = nativeLibDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".so") && it.length() > 0 }
            ?.associateBy { it.name }
            .orEmpty()
        val extracted = extractedFiles.keys

        if ("libminecraftpe.so" !in extracted) {
            throw IllegalStateException("Missing libminecraftpe.so in extracted $targetAbi cache for ${instance.versionName}.")
        }

        val excluded = instance.effectiveExcludedLibraries - "libminecraftpe.so"
        val activeLibs = extracted - excluded
        val loaderMode = instance.effectiveLoaderMode

        val parsedMap = activeLibs.associateWith { name ->
            extractedFiles[name]?.let { ElfDependencyGraph.parseDynamic(it) }
        }
        val graph = parsedMap.mapValues { (_, info) ->
            info?.needed?.map { d -> d.substringAfterLast('/') }.orEmpty()
        }
        val mcInfo = parsedMap["libminecraftpe.so"]
        val mcNeeded = graph["libminecraftpe.so"].orEmpty()
        onLog(
            LaunchTraceEntry(
                stage = "elf",
                detail = "Loader=$loaderMode • ABI=$targetAbi • DT_NEEDED(${mcNeeded.size}): ${mcNeeded.joinToString().ifBlank { "none" }}" +
                    (mcInfo?.error?.let { " [parseErr: $it]" } ?: "")
            )
        )
        if ("libMallocRedirect.so" in activeLibs) {
            val mrNeeded = graph["libMallocRedirect.so"].orEmpty()
            val mrErr = parsedMap["libMallocRedirect.so"]?.error
            onLog(
                LaunchTraceEntry(
                    stage = "elf",
                    detail = "libMallocRedirect.so DT_NEEDED(${mrNeeded.size}): ${mrNeeded.joinToString().ifBlank { "none" }}" +
                        (mrErr?.let { " [parseErr: $it]" } ?: "")
                )
            )
        }
        if (excluded.isNotEmpty()) {
            onLog(LaunchTraceEntry(stage = "elf", detail = "User-excluded libs: ${excluded.sorted().joinToString()}"))
        }

        val orderedNames = buildLoadOrder(loaderMode, activeLibs, graph)
        val ordered = orderedNames.mapNotNull { extractedFiles[it]?.absolutePath }

        onLog(LaunchTraceEntry(stage = "assets", detail = "Mounting ${apkFiles.size} APK asset archive(s)…"))
        customAssets = createIsolatedAssetManager()
        syntheticApplicationInfo = buildApplicationInfo()

        val missingRequired = required.filterNot { it in extracted }
        if (missingRequired.isNotEmpty()) {
            onLog(
                LaunchTraceEntry(
                    stage = "compat",
                    detail = "Missing expected libraries: ${missingRequired.joinToString()}",
                    isError = false
                )
            )
        }
        return ordered
    }

    private fun buildLoadOrder(
        mode: LibraryLoaderMode,
        activeLibs: Set<String>,
        graph: Map<String, List<String>>
    ): List<String> {
        val result = linkedSetOf<String>()
        when (mode) {
            LibraryLoaderMode.AUTO,
            LibraryLoaderMode.ATOMIC_NAMESPACE,
            LibraryLoaderMode.MALLOC_REDIRECT_FIRST,
            LibraryLoaderMode.GLOBAL_DEPS -> {
                // Only hoist libMallocRedirect.so before libc++_shared.so if it does NOT itself depend on libc++_shared.so.
                val mallocDeps = graph["libMallocRedirect.so"].orEmpty()
                val canHoistMallocRedirect = "libMallocRedirect.so" in activeLibs && "libc++_shared.so" !in mallocDeps
                if (canHoistMallocRedirect) {
                    result.add("libMallocRedirect.so")
                }
                if ("libgnustl_shared.so" in activeLibs) result.add("libgnustl_shared.so")
                val topo = ElfDependencyGraph.resolveLoadOrder("libminecraftpe.so", activeLibs, graph)
                topo.filter { it != "libminecraftpe.so" }.forEach { result.add(it) }
                // Fallback companion order: ALWAYS keep libc++_shared.so BEFORE libMallocRedirect.so!
                listOf(
                    "libc++_shared.so",
                    "libfmod.so",
                    "libHttpClient.Android.so",
                    "libMediaDecoders_Android.so",
                    "libMallocRedirect.so",
                    "libPlayFabMultiplayer.so",
                    "libmaesdk.so"
                )
                    .filter { it in activeLibs }
                    .forEach { result.add(it) }
                result.add("libminecraftpe.so")
            }
            LibraryLoaderMode.MINECRAFT_ONLY -> {
                result.add("libminecraftpe.so")
            }
            LibraryLoaderMode.LEGACY_SYSTEM_LOAD -> {
                val priorityOrder = listOf(
                    "libgnustl_shared.so",
                    "libc++_shared.so",
                    "libfmod.so",
                    "libHttpClient.Android.so",
                    "libMediaDecoders_Android.so",
                    "libMallocRedirect.so",
                    "libPlayFabMultiplayer.so",
                    "libmaesdk.so"
                )
                priorityOrder.filter { it in activeLibs }.forEach { result.add(it) }
                activeLibs.sorted().filter { it != "libminecraftpe.so" && it !in priorityOrder }.forEach { result.add(it) }
                result.add("libminecraftpe.so")
            }
        }
        return result.toList()
    }

    private fun extractLibrariesForAbi(abi: String) {
        val prefix = "lib/$abi/"
        val seen = mutableSetOf<String>()
        for (apk in apkFiles) {
            ZipFile(apk).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (!name.startsWith(prefix) || !name.endsWith(".so")) continue
                    val fileName = name.substringAfterLast('/')
                    if (!seen.add(fileName)) continue
                    val out = File(nativeLibDir, fileName)
                    if (out.exists()) out.setWritable(true)
                    zip.getInputStream(entry).use { ins ->
                        FileOutputStream(out).use { fos -> ins.copyTo(fos, 65536) }
                    }
                    // Android 14+ requires dynamically loaded .so files to be non-writable
                    out.setReadOnly()
                }
            }
        }
    }

    private fun createIsolatedAssetManager(): AssetManager {
        val manager = AssetManager::class.java.getDeclaredConstructor().newInstance()
        val addAssetPath = AssetManager::class.java.getMethod("addAssetPath", String::class.java)
        val paths = apkFiles.map { it.absolutePath } + context.packageResourcePath
        for (path in paths.distinct()) {
            runCatching { addAssetPath.invoke(manager, path) }
        }
        return manager
    }

    private fun buildApplicationInfo(): ApplicationInfo = ApplicationInfo(context.applicationInfo).apply {
        sourceDir = instance.baseApkPath
        publicSourceDir = instance.baseApkPath
        if (instance.splitApkPaths.isNotEmpty()) {
            splitSourceDirs = instance.splitApkPaths.toTypedArray()
            splitPublicSourceDirs = instance.splitApkPaths.toTypedArray()
        }
        nativeLibraryDir = this@GamePackageManager.nativeLibDir.absolutePath
        dataDir = storage.dataDir(instance.id).absolutePath
        packageName = instance.packageName
    }

    private fun buildManifestSignature(): String = buildString {
        append("id=").append(instance.id).append('\n')
        append("ver=").append(instance.versionName).append('\n')
        for (f in apkFiles) {
            append(f.name).append('|').append(f.length()).append('|').append(f.lastModified()).append('\n')
        }
    }
}
