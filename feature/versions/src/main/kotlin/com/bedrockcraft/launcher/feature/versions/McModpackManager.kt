package com.bedrockcraft.launcher.feature.versions

import android.content.Context
import android.net.Uri
import com.bedrockcraft.launcher.core.model.GameInstance
import com.bedrockcraft.launcher.core.model.McModpackImportResult
import com.bedrockcraft.launcher.core.model.McModpackManifest
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exports and imports `.mcmodpack` instance bundles containing:
 * - `modpack_manifest.json` (version metadata, counts, target MC version)
 * - `options.txt` (instance graphics/controls config)
 * - `worlds/` (selected or all isolated `minecraftWorlds/`)
 * - `resource_packs/` and `behavior_packs/` (isolated instance packs)
 * - `minecraftpe/` (`global_resource_packs.json`, `global_behavior_packs.json`, etc.)
 *
 * Strictly never includes raw Minecraft APKs or user authentication tokens (XAL/OAuth).
 */
class McModpackManager(
    private val context: Context,
    private val storage: InstanceStorageManager
) {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    companion object {
        const val MANIFEST_ENTRY = "modpack_manifest.json"
        private const val MAX_ENTRIES = 15_000
    }

    suspend fun exportInstance(
        instance: GameInstance,
        packName: String,
        author: String,
        description: String,
        includeWorlds: Boolean,
        includePacks: Boolean,
        includeOptions: Boolean,
        destUri: Uri,
        onProgress: (String) -> Unit = {}
    ): Result<McModpackManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val gameDir = storage.gameDataDir(instance.id)
            val worldsDir = File(gameDir, "minecraftWorlds")
            val rpDir = File(gameDir, "resource_packs")
            val bpDir = File(gameDir, "behavior_packs")
            val mcpeDir = File(gameDir, "minecraftpe")
            val optionsFile = File(mcpeDir, "options.txt")

            val worldFolders = if (includeWorlds && worldsDir.isDirectory) {
                worldsDir.listFiles()?.filter { it.isDirectory }.orEmpty()
            } else emptyList()
            val rpFolders = if (includePacks && rpDir.isDirectory) {
                rpDir.listFiles()?.filter { it.isDirectory }.orEmpty()
            } else emptyList()
            val bpFolders = if (includePacks && bpDir.isDirectory) {
                bpDir.listFiles()?.filter { it.isDirectory }.orEmpty()
            } else emptyList()

            val manifest = McModpackManifest(
                formatVersion = 1,
                packName = packName.trim().ifBlank { instance.displayName },
                packVersion = "1.0.0",
                author = author.trim(),
                description = description.trim(),
                targetMinecraftVersion = instance.versionName,
                createdAt = System.currentTimeMillis(),
                includesOptions = includeOptions && optionsFile.exists(),
                worldCount = worldFolders.size,
                resourcePackCount = rpFolders.size,
                behaviorPackCount = bpFolders.size,
                worldNames = worldFolders.map { w ->
                    File(w, "levelname.txt").takeIf { it.exists() }?.readText()?.trim().orEmpty().ifBlank { w.name }
                },
                packNames = (rpFolders + bpFolders).map { it.name }
            )

            context.contentResolver.openOutputStream(destUri)?.use { out ->
                ZipOutputStream(out.buffered()).use { zos ->
                    zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                    zos.write(gson.toJson(manifest).toByteArray(StandardCharsets.UTF_8))
                    zos.closeEntry()

                    if (includeOptions && optionsFile.exists()) {
                        onProgress("options.txt")
                        writeFile(zos, "options.txt", optionsFile)
                    }

                    // Global pack order files (non-secret)
                    if (includePacks && mcpeDir.isDirectory) {
                        listOf("global_resource_packs.json", "global_behavior_packs.json").forEach { name ->
                            val f = File(mcpeDir, name)
                            if (f.exists()) writeFile(zos, "minecraftpe/$name", f)
                        }
                    }

                    if (includeWorlds) {
                        for (w in worldFolders) {
                            onProgress("world: ${w.name}")
                            writeDirRecursive(zos, w, "worlds/${w.name}")
                        }
                    }
                    if (includePacks) {
                        for (p in rpFolders) {
                            onProgress("resource_pack: ${p.name}")
                            writeDirRecursive(zos, p, "resource_packs/${p.name}")
                        }
                        for (p in bpFolders) {
                            onProgress("behavior_pack: ${p.name}")
                            writeDirRecursive(zos, p, "behavior_packs/${p.name}")
                        }
                    }
                }
            } ?: throw IllegalStateException("Unable to open destination file")

            manifest
        }
    }

    suspend fun inspectArchive(srcUri: Uri): Result<McModpackManifest> = withContext(Dispatchers.IO) {
        runCatching {
            var manifest: McModpackManifest? = null
            var worlds = mutableSetOf<String>()
            var rps = mutableSetOf<String>()
            var bps = mutableSetOf<String>()
            var hasOptions = false

            context.contentResolver.openInputStream(srcUri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    var count = 0
                    while (entry != null && count < MAX_ENTRIES) {
                        count++
                        val clean = entry.name.replace('\\', '/').trimStart('/')
                        when {
                            clean == MANIFEST_ENTRY -> {
                                val text = zis.readBytes().toString(StandardCharsets.UTF_8)
                                manifest = runCatching { gson.fromJson(text, McModpackManifest::class.java) }.getOrNull()
                            }
                            clean == "options.txt" -> hasOptions = true
                            clean.startsWith("worlds/") -> clean.removePrefix("worlds/").substringBefore('/').takeIf { it.isNotBlank() }?.let(worlds::add)
                            clean.startsWith("resource_packs/") -> clean.removePrefix("resource_packs/").substringBefore('/').takeIf { it.isNotBlank() }?.let(rps::add)
                            clean.startsWith("behavior_packs/") -> clean.removePrefix("behavior_packs/").substringBefore('/').takeIf { it.isNotBlank() }?.let(bps::add)
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Unable to read .mcmodpack")

            manifest ?: McModpackManifest(
                packName = "Imported Pack",
                includesOptions = hasOptions,
                worldCount = worlds.size,
                resourcePackCount = rps.size,
                behaviorPackCount = bps.size,
                worldNames = worlds.toList(),
                packNames = (rps + bps).toList()
            )
        }
    }

    suspend fun importIntoInstance(
        targetInstanceId: String,
        srcUri: Uri,
        overwriteOptions: Boolean = true
    ): Result<McModpackImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val gameDir = storage.gameDataDir(targetInstanceId)
            val worldsDir = File(gameDir, "minecraftWorlds").apply { mkdirs() }
            val rpDir = File(gameDir, "resource_packs").apply { mkdirs() }
            val bpDir = File(gameDir, "behavior_packs").apply { mkdirs() }
            val mcpeDir = File(gameDir, "minecraftpe").apply { mkdirs() }

            val worldsImported = mutableSetOf<String>()
            val rpsImported = mutableSetOf<String>()
            val bpsImported = mutableSetOf<String>()
            var optionsImported = false

            val gameCanonical = gameDir.canonicalPath + File.separator

            context.contentResolver.openInputStream(srcUri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    var count = 0
                    while (entry != null && count < MAX_ENTRIES) {
                        count++
                        val clean = entry.name.replace('\\', '/').trimStart('/')
                        if (clean.isNotBlank() && !clean.contains("..") && !entry.isDirectory) {
                            val target: File? = when {
                                clean == "options.txt" && overwriteOptions -> {
                                    optionsImported = true
                                    File(mcpeDir, "options.txt")
                                }
                                clean.startsWith("minecraftpe/") -> {
                                    val name = clean.removePrefix("minecraftpe/")
                                    if (name == "global_resource_packs.json" || name == "global_behavior_packs.json") {
                                        File(mcpeDir, name)
                                    } else null
                                }
                                clean.startsWith("worlds/") -> {
                                    val rel = clean.removePrefix("worlds/")
                                    rel.substringBefore('/').takeIf { it.isNotBlank() }?.let(worldsImported::add)
                                    File(worldsDir, rel)
                                }
                                clean.startsWith("resource_packs/") -> {
                                    val rel = clean.removePrefix("resource_packs/")
                                    rel.substringBefore('/').takeIf { it.isNotBlank() }?.let(rpsImported::add)
                                    File(rpDir, rel)
                                }
                                clean.startsWith("behavior_packs/") -> {
                                    val rel = clean.removePrefix("behavior_packs/")
                                    rel.substringBefore('/').takeIf { it.isNotBlank() }?.let(bpsImported::add)
                                    File(bpDir, rel)
                                }
                                else -> null
                            }
                            if (target != null && target.canonicalPath.startsWith(gameCanonical)) {
                                target.parentFile?.mkdirs()
                                FileOutputStream(target).use { fos -> zis.copyTo(fos, 32768) }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Unable to read .mcmodpack archive")

            McModpackImportResult(
                instanceId = targetInstanceId,
                importedWorlds = worldsImported.size,
                importedResourcePacks = rpsImported.size,
                importedBehaviorPacks = bpsImported.size,
                importedOptions = optionsImported
            )
        }
    }

    private fun writeFile(zos: ZipOutputStream, entryName: String, file: File) {
        zos.putNextEntry(ZipEntry(entryName))
        file.inputStream().use { it.copyTo(zos, 32768) }
        zos.closeEntry()
    }

    private fun writeDirRecursive(zos: ZipOutputStream, root: File, prefix: String) {
        root.walkTopDown().forEach { f ->
            if (f.isFile && !f.name.endsWith(".tmp")) {
                val rel = f.relativeTo(root).path.replace('\\', '/')
                writeFile(zos, "$prefix/$rel", f)
            }
        }
    }
}
