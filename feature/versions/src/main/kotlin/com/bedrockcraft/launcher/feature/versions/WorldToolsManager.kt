package com.bedrockcraft.launcher.feature.versions

import android.content.Context
import android.net.Uri
import com.bedrockcraft.launcher.core.model.FlatWorldPreset
import com.bedrockcraft.launcher.core.model.WorldEntry
import com.bedrockcraft.launcher.core.model.WorldMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Real Bedrock World Tools:
 * - Read / edit / write `level.dat` (Little-Endian NBT, preserving unknown tags)
 * - Sync `levelname.txt` on rename
 * - Create custom flat worlds with valid Bedrock `FlatWorldLayers` JSON
 * - Export any world folder to `.mcworld`
 * - Import `.mcworld` into an isolated instance
 */
class WorldToolsManager(
    private val context: Context,
    private val storage: InstanceStorageManager
) {
    companion object {
        val FLAT_PRESETS: List<FlatWorldPreset> = listOf(
            FlatWorldPreset(
                id = "classic",
                label = "Classic Flat",
                layersJson = """{"biome_id":1,"block_layers":[{"block_name":"minecraft:bedrock","count":1},{"block_name":"minecraft:dirt","count":2},{"block_name":"minecraft:grass_block","count":1}],"encoding_version":6,"structure_options":null,"world_version":"version.post_1_18"}""",
                spawnY = -60
            ),
            FlatWorldPreset(
                id = "overworld",
                label = "Overworld (Deep)",
                layersJson = """{"biome_id":1,"block_layers":[{"block_name":"minecraft:bedrock","count":1},{"block_name":"minecraft:stone","count":59},{"block_name":"minecraft:dirt","count":3},{"block_name":"minecraft:grass_block","count":1}],"encoding_version":6,"structure_options":null,"world_version":"version.post_1_18"}""",
                spawnY = 0
            ),
            FlatWorldPreset(
                id = "redstone",
                label = "Redstone Ready",
                layersJson = """{"biome_id":2,"block_layers":[{"block_name":"minecraft:bedrock","count":1},{"block_name":"minecraft:stone","count":3},{"block_name":"minecraft:sandstone","count":52}],"encoding_version":6,"structure_options":null,"world_version":"version.post_1_18"}""",
                spawnY = -8
            ),
            FlatWorldPreset(
                id = "void",
                label = "Void (Air + Platform)",
                layersJson = """{"biome_id":1,"block_layers":[{"block_name":"minecraft:air","count":1}],"encoding_version":6,"structure_options":null,"world_version":"version.post_1_18"}""",
                spawnY = 64
            )
        )
    }

    suspend fun readMetadata(worldFolder: File): Result<WorldMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val levelNameFile = File(worldFolder, "levelname.txt")
            val fallbackName = levelNameFile.takeIf { it.exists() }?.readText()?.trim().orEmpty().ifBlank { worldFolder.name }
            val levelDat = File(worldFolder, "level.dat")
            if (!levelDat.exists()) {
                return@runCatching WorldMetadata(levelName = fallbackName, hasLevelDat = false)
            }
            val parsed = BedrockNbt.readLevelDat(levelDat)
            val r = parsed.root
            WorldMetadata(
                levelName = r.getString("LevelName")?.ifBlank { fallbackName } ?: fallbackName,
                gameType = r.getInt("GameType") ?: 0,
                difficulty = r.getInt("Difficulty") ?: 2,
                cheatsEnabled = r.getBool("cheatsEnabled") ?: false,
                commandsEnabled = r.getBool("commandsEnabled") ?: (r.getBool("cheatsEnabled") ?: false),
                isHardcore = r.getBool("IsHardcore") ?: false,
                generator = r.getInt("Generator") ?: 1,
                randomSeed = r.getLong("RandomSeed") ?: 0L,
                spawnX = r.getInt("SpawnX") ?: 0,
                spawnY = r.getInt("SpawnY") ?: 64,
                spawnZ = r.getInt("SpawnZ") ?: 0,
                flatWorldLayersJson = r.getString("FlatWorldLayers").orEmpty(),
                storageVersion = parsed.storageVersion,
                hasLevelDat = true
            )
        }
    }

    suspend fun saveMetadata(worldFolder: File, meta: WorldMetadata): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val levelDat = File(worldFolder, "level.dat")
            val existing = if (levelDat.exists()) {
                // Keep safety backup of original level.dat before mutating
                val bak = File(worldFolder, "level.dat_bcl_bak")
                if (!bak.exists()) runCatching { levelDat.copyTo(bak, overwrite = false) }
                BedrockNbt.readLevelDat(levelDat)
            } else {
                buildBaseLevelDat(meta)
            }
            val r = existing.root
            val cleanName = meta.levelName.trim().ifBlank { worldFolder.name }
            r.putString("LevelName", cleanName)
            r.putInt("GameType", meta.gameType.coerceIn(0, 6))
            r.putInt("Difficulty", meta.difficulty.coerceIn(0, 3))
            r.putBool("cheatsEnabled", meta.cheatsEnabled)
            r.putBool("commandsEnabled", meta.commandsEnabled || meta.cheatsEnabled)
            r.putBool("IsHardcore", meta.isHardcore)
            r.putInt("Generator", meta.generator.coerceIn(0, 2))
            r.putLong("RandomSeed", meta.randomSeed)
            r.putInt("SpawnX", meta.spawnX)
            r.putInt("SpawnY", meta.spawnY)
            r.putInt("SpawnZ", meta.spawnZ)
            if (meta.flatWorldLayersJson.isNotBlank()) {
                r.putString("FlatWorldLayers", meta.flatWorldLayersJson)
            }
            BedrockNbt.writeLevelDatAtomic(levelDat, existing)
            File(worldFolder, "levelname.txt").writeText(cleanName)
        }
    }

    suspend fun renameWorld(worldFolder: File, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = newName.trim()
            require(clean.isNotBlank()) { "World name cannot be empty" }
            File(worldFolder, "levelname.txt").writeText(clean)
            val levelDat = File(worldFolder, "level.dat")
            if (levelDat.exists()) {
                val bak = File(worldFolder, "level.dat_bcl_bak")
                if (!bak.exists()) runCatching { levelDat.copyTo(bak, overwrite = false) }
                val parsed = BedrockNbt.readLevelDat(levelDat)
                parsed.root.putString("LevelName", clean)
                BedrockNbt.writeLevelDatAtomic(levelDat, parsed)
            }
        }
    }

    suspend fun createFlatWorld(
        instanceId: String,
        worldName: String,
        gameType: Int,
        difficulty: Int,
        cheatsEnabled: Boolean,
        customLayersJson: String,
        spawnY: Int = 64
    ): Result<WorldEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = worldName.trim().ifBlank { "Flat World" }
            val folderId = "flat_${UUID.randomUUID().toString().take(8)}"
            val worldDir = File(storage.worldsDir(instanceId), folderId).apply { mkdirs() }
            File(worldDir, "db").mkdirs()

            val meta = WorldMetadata(
                levelName = cleanName,
                gameType = gameType.coerceIn(0, 6),
                difficulty = difficulty.coerceIn(0, 3),
                cheatsEnabled = cheatsEnabled,
                commandsEnabled = cheatsEnabled,
                isHardcore = false,
                generator = 2, // Flat
                randomSeed = System.currentTimeMillis(),
                spawnX = 0,
                spawnY = spawnY,
                spawnZ = 0,
                flatWorldLayersJson = customLayersJson.ifBlank { FLAT_PRESETS.first().layersJson },
                storageVersion = 10,
                hasLevelDat = true
            )
            val dat = buildBaseLevelDat(meta)
            BedrockNbt.writeLevelDatAtomic(File(worldDir, "level.dat"), dat)
            File(worldDir, "levelname.txt").writeText(cleanName)

            WorldEntry(
                folderName = worldDir.name,
                worldName = cleanName,
                folderPath = worldDir.absolutePath,
                iconPath = null,
                sizeBytes = storage.directorySize(worldDir),
                lastModified = worldDir.lastModified()
            )
        }
    }

    suspend fun exportWorldAsMcWorld(worldFolder: File, destUri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(worldFolder.exists() && worldFolder.isDirectory) { "World folder missing" }
            var totalBytes = 0L
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                ZipOutputStream(out.buffered()).use { zos ->
                    worldFolder.walkTopDown().forEach { file ->
                        if (file.isFile && !file.name.endsWith(".tmp")) {
                            val rel = file.relativeTo(worldFolder).path.replace('\\', '/')
                            zos.putNextEntry(ZipEntry(rel))
                            file.inputStream().use { inp -> totalBytes += inp.copyTo(zos, 32768) }
                            zos.closeEntry()
                        }
                    }
                }
            } ?: throw IllegalStateException("Cannot open destination URI")
            totalBytes
        }
    }

    suspend fun importMcWorld(instanceId: String, srcUri: Uri): Result<WorldEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val targetDir = File(storage.worldsDir(instanceId), "imp_${UUID.randomUUID().toString().take(8)}")
            targetDir.mkdirs()
            val canonicalRoot = targetDir.canonicalPath + File.separator
            var extracted = 0
            context.contentResolver.openInputStream(srcUri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val clean = entry.name.replace('\\', '/').trimStart('/')
                        if (clean.isNotBlank() && !clean.contains("..")) {
                            val out = File(targetDir, clean)
                            if (out.canonicalPath.startsWith(canonicalRoot) || out.canonicalPath == targetDir.canonicalPath) {
                                if (entry.isDirectory) {
                                    out.mkdirs()
                                } else {
                                    out.parentFile?.mkdirs()
                                    FileOutputStream(out).use { fos -> zis.copyTo(fos, 32768) }
                                    extracted++
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Cannot open .mcworld archive")
            require(extracted > 0) { "Archive is empty or invalid" }

            // Handle archives that wrap the world inside a single top-level folder
            val levelNameFile = File(targetDir, "levelname.txt")
            val effectiveRoot = if (!levelNameFile.exists() && !File(targetDir, "level.dat").exists()) {
                val sub = targetDir.listFiles()?.singleOrNull { it.isDirectory }
                if (sub != null && (File(sub, "level.dat").exists() || File(sub, "levelname.txt").exists())) {
                    sub.listFiles()?.forEach { child ->
                        child.renameTo(File(targetDir, child.name))
                    }
                    sub.deleteRecursively()
                }
                targetDir
            } else {
                targetDir
            }

            val worldName = File(effectiveRoot, "levelname.txt").takeIf { it.exists() }?.readText()?.trim().orEmpty()
                .ifBlank { effectiveRoot.name }
            WorldEntry(
                folderName = effectiveRoot.name,
                worldName = worldName,
                folderPath = effectiveRoot.absolutePath,
                iconPath = File(effectiveRoot, "world_icon.jpeg").takeIf { it.exists() }?.absolutePath,
                sizeBytes = storage.directorySize(effectiveRoot),
                lastModified = System.currentTimeMillis()
            )
        }
    }

    private fun buildBaseLevelDat(meta: WorldMetadata): BedrockNbt.LevelDat {
        val root = BedrockNbt.NbtTag.CompoundTag()
        root.putString("LevelName", meta.levelName)
        root.putInt("GameType", meta.gameType)
        root.putInt("Difficulty", meta.difficulty)
        root.putBool("cheatsEnabled", meta.cheatsEnabled)
        root.putBool("commandsEnabled", meta.commandsEnabled || meta.cheatsEnabled)
        root.putBool("IsHardcore", meta.isHardcore)
        root.putInt("Generator", meta.generator)
        root.putLong("RandomSeed", meta.randomSeed)
        root.putInt("SpawnX", meta.spawnX)
        root.putInt("SpawnY", meta.spawnY)
        root.putInt("SpawnZ", meta.spawnZ)
        root.putInt("StorageVersion", meta.storageVersion)
        root.putInt("NetworkVersion", 766)
        root.putBool("hasBeenLoadedInCreative", meta.gameType == 1)
        root.putBool("spawnMobs", true)
        root.putBool("doDayLightCycle", true)
        root.putBool("doWeatherCycle", true)
        root.putBool("showcoordinates", true)
        if (meta.flatWorldLayersJson.isNotBlank()) {
            root.putString("FlatWorldLayers", meta.flatWorldLayersJson)
        }
        return BedrockNbt.LevelDat(storageVersion = meta.storageVersion, rootName = "", root = root)
    }
}
