package com.bedrockcraft.launcher.feature.versions

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.OpenableColumns
import com.bedrockcraft.launcher.core.model.CompatibilityLevel
import com.bedrockcraft.launcher.core.model.ElfBinaryInfo
import com.bedrockcraft.launcher.core.model.ElfHeaderParser
import com.bedrockcraft.launcher.core.model.GameInstance
import com.bedrockcraft.launcher.core.model.ImportProgress
import com.bedrockcraft.launcher.core.model.InstanceCompatibility
import com.bedrockcraft.launcher.core.model.InstanceSource
import com.bedrockcraft.launcher.core.model.MinecraftVersionParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipFile

/**
 * Imports ANY Minecraft Bedrock APK / APKS / XAPK / APKM / ZIP bundle (any version:
 * 0.x, 1.12–1.20, 1.21.x, 26.x, Release, Beta, Preview, Trial, Edu, or renamed clones)
 * into isolated in-launcher instances WITHOUT requiring system installation.
 *
 * File type detection inspects ZIP/APK contents rather than relying on file extensions.
 * Compatibility warnings never block importing legitimate Minecraft APKs; hard launch blocks
 * occur only when `libminecraftpe.so` is absent or cannot execute on the host process ABI.
 */
class ApkInstanceImporter(
    private val context: Context,
    private val storage: InstanceStorageManager
) {
    companion object {
        private const val MAX_ARCHIVE_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB safety cap
        private val ABI_INSPECT_ORDER = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
    }

    suspend fun importFromUri(
        uri: Uri,
        customDisplayName: String? = null,
        onProgress: (ImportProgress) -> Unit = {}
    ): Result<GameInstance> = withContext(Dispatchers.IO) {
        val tempId = "import_${UUID.randomUUID().toString().take(8)}"
        val stagingFile = File(context.cacheDir, "$tempId.bin")
        var createdInstanceId: String? = null

        try {
            onProgress(ImportProgress(5, "Reading selected package…"))
            val displayName = queryDisplayName(uri) ?: "minecraft.apk"

            copyUriToFile(uri, stagingFile) { pct ->
                onProgress(ImportProgress(5 + (pct * 0.35f).toInt(), "Copying archive…"))
            }

            onProgress(ImportProgress(42, "Inspecting archive contents…"))
            require(isZipArchive(stagingFile)) {
                "Selected file ('$displayName') is not a valid ZIP/APK archive."
            }

            val isSplitBundle = looksLikeSplitBundle(stagingFile)
            val tempApkDir = File(context.cacheDir, "${tempId}_extracted").apply { mkdirs() }
            val extractedBase: File
            val extractedSplits: List<File>

            if (isSplitBundle) {
                val (base, splits) = unpackSplitBundle(stagingFile, tempApkDir)
                extractedBase = base
                extractedSplits = splits
            } else {
                extractedBase = File(tempApkDir, "base.apk")
                stagingFile.copyTo(extractedBase, overwrite = true)
                extractedSplits = emptyList()
            }

            onProgress(ImportProgress(60, "Detecting Minecraft package, version & binaries…"))
            val instance = finalizeInstanceFromApks(
                baseApk = extractedBase,
                splitApks = extractedSplits,
                source = InstanceSource.IMPORTED_APK,
                customName = customDisplayName,
                originalFileName = displayName,
                onProgress = onProgress
            )
            createdInstanceId = instance.id
            tempApkDir.deleteRecursively()
            stagingFile.delete()
            onProgress(ImportProgress(100, "Ready"))
            Result.success(instance)
        } catch (t: Throwable) {
            stagingFile.delete()
            File(context.cacheDir, "${tempId}_extracted").deleteRecursively()
            createdInstanceId?.let { storage.deleteInstance(it) }
            Result.failure(t)
        }
    }

    suspend fun importFromSystemInstalled(
        onProgress: (ImportProgress) -> Unit = {}
    ): Result<GameInstance> = withContext(Dispatchers.IO) {
        runCatching {
            val status = PlayStoreValidator.check(context)
            require(status.isInstalled && !status.installedSourceDir.isNullOrBlank()) {
                "Minecraft Bedrock is not installed on this device."
            }
            onProgress(ImportProgress(20, "Reading installed Minecraft APK…"))
            val base = File(status.installedSourceDir!!)
            val splits = status.installedSplitDirs.map { File(it) }.filter { it.exists() }
            finalizeInstanceFromApks(
                baseApk = base,
                splitApks = splits,
                source = InstanceSource.SYSTEM_INSTALLED,
                customName = "Minecraft ${status.installedVersion ?: "Installed"}",
                originalFileName = base.name,
                onProgress = onProgress
            ).also {
                onProgress(ImportProgress(100, "Ready"))
            }
        }
    }

    private fun finalizeInstanceFromApks(
        baseApk: File,
        splitApks: List<File>,
        source: InstanceSource,
        customName: String?,
        originalFileName: String,
        onProgress: (ImportProgress) -> Unit
    ): GameInstance {
        val pm = context.packageManager
        val pkgInfo: PackageInfo? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(baseApk.absolutePath, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(baseApk.absolutePath, 0)
            }
        }.getOrNull()

        val allApks = listOf(baseApk) + splitApks
        val abiToLibs = scanNativeLibraries(allApks)
        val hasMinecraftNativeLib = abiToLibs.values.any { "libminecraftpe.so" in it }
        val hasMinecraftAssets = hasMinecraftAssetsSignature(allApks)
        val rawPkgName = pkgInfo?.packageName?.trim().orEmpty()
        val isOfficialPkg = MinecraftVersionParser.isOfficialMinecraftPackage(rawPkgName)

        // Accept ANY APK that is genuinely Minecraft Bedrock (official, beta, preview, trial, edu, or renamed clone)
        require(isOfficialPkg || hasMinecraftNativeLib || hasMinecraftAssets) {
            if (rawPkgName.isNotBlank()) {
                "This APK ('$rawPkgName') does not appear to be Minecraft Bedrock (no libminecraftpe.so or Minecraft vanilla assets found)."
            } else {
                "Selected archive ('$originalFileName') does not appear to be a valid Minecraft Bedrock APK."
            }
        }

        val pkgName = rawPkgName.ifBlank { "minecraft.imported.clone" }
        val versionName = pkgInfo?.versionName?.takeIf { it.isNotBlank() }
            ?: MinecraftVersionParser.extractVersionHint(originalFileName)
            ?: "unknown"
        val versionCode = if (pkgInfo != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
            else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
        } else 0L

        val elfInfo = inspectMinecraftElf(allApks)
        val compatibility = evaluateCompatibility(
            packageName = pkgName,
            versionName = versionName,
            manifestParsed = pkgInfo != null,
            abiToLibs = abiToLibs,
            elfInfo = elfInfo
        )

        val safeVer = versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val instanceId = storage.sanitizeId("mc_${safeVer}_${UUID.randomUUID().toString().take(6)}")

        onProgress(ImportProgress(72, "Creating isolated storage for v$versionName…"))
        val dstApkDir = storage.apkDir(instanceId)
        val dstSplitsDir = storage.splitsDir(instanceId)
        storage.internalDir(instanceId)
        storage.gameDataDir(instanceId)
        storage.worldsDir(instanceId)
        storage.dataDir(instanceId)
        storage.cacheDir(instanceId)
        storage.worldBackupsDir(instanceId)

        val dstBase = File(dstApkDir, "base.apk.bcl")
        baseApk.copyTo(dstBase, overwrite = true)
        dstBase.setReadOnly()

        val dstSplits = splitApks.sortedBy { it.name }.mapIndexed { idx, f ->
            val cleanName = f.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(dstSplitsDir, "${idx}_$cleanName.bcl")
            f.copyTo(target, overwrite = true)
            target.setReadOnly()
            target.absolutePath
        }

        onProgress(ImportProgress(88, "Extracting app icon & metadata…"))
        val iconPath = if (pkgInfo != null) extractIcon(baseApk, pkgInfo, instanceId) else null

        val existingInstances = storage.loadAllInstances()
        val shouldBePrimary = existingInstances.isEmpty()

        val label = customName?.trim()?.ifBlank { null }
            ?: if (versionName != "unknown") "Minecraft $versionName" else originalFileName.substringBeforeLast('.')

        val instance = GameInstance(
            id = instanceId,
            displayName = label,
            profileName = "Profile $versionName",
            packageName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            source = source,
            isPrimary = shouldBePrimary,
            isIsolated = true,
            abiList = abiToLibs.keys.sorted(),
            splitCount = dstSplits.size,
            apkSizeBytes = dstBase.length() + dstSplits.sumOf { File(it).length() },
            dataSizeBytes = 0L,
            rootDirPath = storage.instanceDir(instanceId).absolutePath,
            baseApkPath = dstBase.absolutePath,
            splitApkPaths = dstSplits,
            iconPath = iconPath,
            compatibility = compatibility,
            elfInfo = elfInfo,
            createdAt = System.currentTimeMillis()
        )
        storage.saveInstance(instance)
        return instance
    }

    private fun scanNativeLibraries(apks: List<File>): Map<String, Set<String>> {
        val result = mutableMapOf<String, MutableSet<String>>()
        for (apk in apks) {
            if (!apk.exists()) continue
            runCatching {
                ZipFile(apk).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val e = entries.nextElement()
                        if (e.isDirectory) continue
                        val parts = e.name.split('/')
                        if (parts.size == 3 && parts[0] == "lib" && parts[2].endsWith(".so")) {
                            result.getOrPut(parts[1]) { mutableSetOf() }.add(parts[2])
                        }
                    }
                }
            }
        }
        return result
    }

    private fun hasMinecraftAssetsSignature(apks: List<File>): Boolean {
        for (apk in apks) {
            if (!apk.exists()) continue
            val found = runCatching {
                ZipFile(apk).use { zip ->
                    val e = zip.entries()
                    while (e.hasMoreElements()) {
                        val name = e.nextElement().name.lowercase()
                        if (name.startsWith("assets/resource_packs/vanilla/") ||
                            name.startsWith("assets/behavior_packs/vanilla/") ||
                            name == "assets/gui/dist/hbui/index.html"
                        ) {
                            return@use true
                        }
                    }
                    false
                }
            }.getOrDefault(false)
            if (found) return true
        }
        return false
    }

    private fun inspectMinecraftElf(apks: List<File>): ElfBinaryInfo? {
        val preferredOrder = currentProcessAbis() + ABI_INSPECT_ORDER
        for (abi in preferredOrder.distinct()) {
            val targetPath = "lib/$abi/libminecraftpe.so"
            for (apk in apks) {
                if (!apk.exists()) continue
                val info = runCatching {
                    ZipFile(apk).use { zip ->
                        val entry = zip.getEntry(targetPath) ?: return@use null
                        zip.getInputStream(entry).use { ins ->
                            val buf = ByteArray(8192)
                            var offset = 0
                            while (offset < buf.size) {
                                val r = ins.read(buf, offset, buf.size - offset)
                                if (r <= 0) break
                                offset += r
                            }
                            ElfHeaderParser.parse(entry.name, buf.copyOf(offset))
                        }
                    }
                }.getOrNull()
                if (info != null) return info
            }
        }
        return null
    }

    private fun currentProcessAbis(): List<String> =
        if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS.toList()
        else Build.SUPPORTED_32_BIT_ABIS.toList()

    private fun evaluateCompatibility(
        packageName: String,
        versionName: String,
        manifestParsed: Boolean,
        abiToLibs: Map<String, Set<String>>,
        elfInfo: ElfBinaryInfo?
    ): InstanceCompatibility {
        val processAbis = currentProcessAbis()
        val matchingAbi = processAbis.firstOrNull { abiToLibs[it]?.contains("libminecraftpe.so") == true }
            ?: abiToLibs.entries.firstOrNull { "libminecraftpe.so" in it.value }?.key
        val abiLibs = if (matchingAbi != null) abiToLibs[matchingAbi].orEmpty() else emptySet()
        val required = MinecraftVersionParser.requiredLibrariesFor(versionName)
        val missing = required.filterNot { it in abiLibs }
        val reasons = mutableListOf<String>()
        val requiresGxCore = MinecraftVersionParser.requiresGxCoreClosedRuntime(versionName)

        val anyMcLib = abiToLibs.values.any { "libminecraftpe.so" in it }
        if (!anyMcLib) {
            return InstanceCompatibility(
                level = CompatibilityLevel.UNSUPPORTED,
                summary = "Missing libminecraftpe.so",
                reasons = listOf(
                    if (abiToLibs.isEmpty()) "No native libraries found. If this is a split APK, import the full .apks/.xapk/.apkm bundle."
                    else "Found ABIs (${abiToLibs.keys.joinToString()}) without libminecraftpe.so."
                ),
                requiredLibraries = required,
                missingLibraries = missing,
                requiresGxCoreClosedRuntime = requiresGxCore
            )
        }

        if (!manifestParsed) {
            reasons.add("AndroidManifest.xml could not be parsed by system PackageManager; imported via Minecraft binary/asset signature.")
        }

        if (!MinecraftVersionParser.isOfficialMinecraftPackage(packageName)) {
            reasons.add("Custom/cloned package name '$packageName' accepted (contains Minecraft Bedrock engine).")
        }

        val hasRunnableAbi = processAbis.any { abiToLibs[it]?.contains("libminecraftpe.so") == true }
        if (!hasRunnableAbi) {
            val found = abiToLibs.keys.sorted().joinToString()
            return InstanceCompatibility(
                level = CompatibilityLevel.UNSUPPORTED,
                summary = "ABI mismatch ($found)",
                reasons = listOf(
                    "Imported successfully for storage/backups, but cannot launch inside this ${if (Process.is64Bit()) "64-bit" else "32-bit"} process (${processAbis.joinToString()})."
                ) + reasons,
                requiredLibraries = required,
                missingLibraries = missing,
                requiresGxCoreClosedRuntime = requiresGxCore
            )
        }

        if (elfInfo != null && !elfInfo.isValidElf) {
            reasons.add("Warning: libminecraftpe.so ELF header issue (${elfInfo.error ?: "unknown"}).")
        }

        if (versionName == "unknown") {
            reasons.add("Version string missing from manifest; imported using experimental compatibility mode.")
        } else if (MinecraftVersionParser.isLessThan(versionName, "1.21.0")) {
            reasons.add("Legacy version ($versionName < 1.21.0): imported & launchable experimentally; older JNI/Activity layouts may differ on Android 14+.")
        } else if (MinecraftVersionParser.isLessThan(versionName, "1.21.80")) {
            reasons.add("Versions 1.21.0–1.21.79 may hit JNI/GameActivity mismatches on Android 14+; 1.21.80+ is recommended.")
        }

        if (missing.isNotEmpty()) {
            reasons.add("Missing optional/versioned libs for $matchingAbi: ${missing.joinToString()}")
        }

        if (elfInfo != null && elfInfo.is64Bit && !elfInfo.is16KbAligned && elfInfo.pageAlignmentBytes > 0) {
            reasons.add("4KB ELF alignment (${elfInfo.pageAlignmentBytes}B) — fine on 4KB kernels, may warn on strict 16KB Android 15+ devices.")
        }

        if (requiresGxCore) {
            reasons.add("Version >= 1.26.70 uses libMallocRedirect.so / closed-source runtime hooks not bundled in this open-source launcher.")
        }

        val level = if (reasons.isEmpty()) CompatibilityLevel.SUPPORTED else CompatibilityLevel.WARNING
        val summary = when {
            level == CompatibilityLevel.SUPPORTED -> "$matchingAbi compatible (ready)"
            requiresGxCore -> "Needs closed runtime hook (1.26.70+)"
            versionName != "unknown" && MinecraftVersionParser.isLessThan(versionName, "1.21.0") -> "Legacy v$versionName (experimental)"
            else -> "Accepted with notes ($matchingAbi)"
        }
        return InstanceCompatibility(
            level = level,
            summary = summary,
            reasons = reasons,
            requiredLibraries = required,
            missingLibraries = missing,
            requiresGxCoreClosedRuntime = requiresGxCore
        )
    }

    private fun isZipArchive(file: File): Boolean = runCatching {
        if (file.length() < 4) return@runCatching false
        file.inputStream().use { ins ->
            val magic = ByteArray(4)
            if (ins.read(magic) != 4) return@use false
            magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte() &&
                ((magic[2] == 0x03.toByte() && magic[3] == 0x04.toByte()) ||
                    (magic[2] == 0x05.toByte() && magic[3] == 0x06.toByte()))
        }
    }.getOrDefault(false)

    private fun looksLikeSplitBundle(file: File): Boolean = runCatching {
        ZipFile(file).use { zip ->
            val e = zip.entries()
            while (e.hasMoreElements()) {
                val n = e.nextElement().name.lowercase()
                if (n.endsWith(".apk")) return@use true
            }
            false
        }
    }.getOrDefault(false)

    private fun unpackSplitBundle(bundle: File, outDir: File): Pair<File, List<File>> {
        val apks = mutableListOf<File>()
        ZipFile(bundle).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val clean = entry.name.replace('\\', '/')
                if (clean.contains("..")) continue
                if (clean.lowercase().endsWith(".apk")) {
                    val fileName = clean.substringAfterLast('/')
                    val out = File(outDir, if (File(outDir, fileName).exists()) "${apks.size}_$fileName" else fileName)
                    zip.getInputStream(entry).use { ins ->
                        FileOutputStream(out).use { fos -> ins.copyTo(fos, 65536) }
                    }
                    apks.add(out)
                }
            }
        }
        require(apks.isNotEmpty()) { "Bundle archive contains no .apk files." }
        val base = apks.firstOrNull { it.name.equals("base.apk", ignoreCase = true) }
            ?: apks.firstOrNull { it.name.lowercase().endsWith("com.mojang.minecraftpe.apk") }
            ?: apks.firstOrNull { !it.name.startsWith("split_", ignoreCase = true) && !it.name.contains("config.", ignoreCase = true) }
            ?: apks.maxBy { it.length() }
        val splits = apks.filterNot { it.absolutePath == base.absolutePath }
        return base to splits
    }

    private fun extractIcon(baseApk: File, pkgInfo: PackageInfo, instanceId: String): String? = runCatching {
        val appInfo = pkgInfo.applicationInfo ?: return@runCatching null
        appInfo.sourceDir = baseApk.absolutePath
        appInfo.publicSourceDir = baseApk.absolutePath
        val drawable: Drawable = appInfo.loadIcon(context.packageManager)
        val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null) {
            drawable.bitmap
        } else {
            val w = drawable.intrinsicWidth.coerceIn(64, 256)
            val h = drawable.intrinsicHeight.coerceIn(64, 256)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                val canvas = Canvas(it)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
            }
        }
        val out = File(storage.metadataDir(instanceId), "icon.png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        out.absolutePath
    }.getOrNull()

    private fun copyUriToFile(uri: Uri, dest: File, onPct: (Int) -> Unit) {
        val totalSize = querySize(uri)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output ->
                val buf = ByteArray(128 * 1024)
                var copied = 0L
                var lastPct = -1
                while (true) {
                    val n = input.read(buf)
                    if (n == -1) break
                    copied += n
                    require(copied <= MAX_ARCHIVE_BYTES) { "Archive exceeds 2 GB safety limit." }
                    output.write(buf, 0, n)
                    if (totalSize > 0) {
                        val pct = ((copied * 100L) / totalSize).toInt().coerceIn(0, 100)
                        if (pct != lastPct && pct % 5 == 0) {
                            lastPct = pct
                            onPct(pct)
                        }
                    }
                }
            }
        } ?: throw IllegalStateException("Cannot open selected APK URI.")
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun querySize(uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
        } ?: -1L
    }.getOrDefault(-1L)
}
