package com.bedrockcraft.launcher.feature.versions

import android.content.Context
import android.net.Uri
import com.bedrockcraft.launcher.core.model.WorldBackupEntry
import com.bedrockcraft.launcher.core.model.WorldEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Manages per-instance Minecraft worlds & `.mcworld` backups in complete isolation.
 * Operating on Instance A never touches worlds belonging to Instance B.
 */
class WorldBackupManager(
    private val context: Context,
    private val storage: InstanceStorageManager
) {
    suspend fun listWorlds(instanceId: String): List<WorldEntry> = withContext(Dispatchers.IO) {
        val dir = storage.worldsDir(instanceId)
        dir.listFiles()?.filter { it.isDirectory }?.map { wDir ->
            val nameFile = File(wDir, "levelname.txt")
            val worldName = if (nameFile.exists()) runCatching { nameFile.readText().trim() }.getOrNull().orEmpty() else ""
            val icon = File(wDir, "world_icon.jpeg").takeIf { it.exists() }
                ?: File(wDir, "world_icon.png").takeIf { it.exists() }
            WorldEntry(
                folderName = wDir.name,
                worldName = worldName.ifBlank { wDir.name },
                folderPath = wDir.absolutePath,
                iconPath = icon?.absolutePath,
                sizeBytes = storage.directorySize(wDir),
                lastModified = wDir.lastModified()
            )
        }?.sortedByDescending { it.lastModified }.orEmpty()
    }

    suspend fun listBackups(instanceId: String): List<WorldBackupEntry> = withContext(Dispatchers.IO) {
        val dir = storage.worldBackupsDir(instanceId)
        dir.listFiles()?.filter { it.isFile && (it.name.endsWith(".mcworld") || it.name.endsWith(".zip")) }?.map { f ->
            val label = f.nameWithoutExtension.substringBeforeLast("_bkp_")
            WorldBackupEntry(
                fileName = f.name,
                worldName = label.replace('_', ' '),
                filePath = f.absolutePath,
                sizeBytes = f.length(),
                createdAt = f.lastModified()
            )
        }?.sortedByDescending { it.createdAt }.orEmpty()
    }

    suspend fun backupWorld(instanceId: String, world: WorldEntry): Result<WorldBackupEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val srcDir = File(world.folderPath)
            require(srcDir.exists() && srcDir.isDirectory) { "World folder no longer exists" }
            val safeName = world.worldName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(40).ifBlank { "world" }
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(storage.worldBackupsDir(instanceId), "${safeName}_bkp_${ts}.mcworld")

            ZipOutputStream(FileOutputStream(outFile).buffered()).use { zos ->
                srcDir.walkTopDown().forEach { file ->
                    if (file.isFile) {
                        val rel = file.relativeTo(srcDir).path.replace('\\', '/')
                        zos.putNextEntry(ZipEntry(rel))
                        file.inputStream().use { it.copyTo(zos, 32768) }
                        zos.closeEntry()
                    }
                }
            }
            WorldBackupEntry(
                fileName = outFile.name,
                worldName = world.worldName,
                filePath = outFile.absolutePath,
                sizeBytes = outFile.length(),
                createdAt = outFile.lastModified()
            )
        }
    }

    suspend fun restoreBackup(instanceId: String, backup: WorldBackupEntry): Result<WorldEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val srcZip = File(backup.filePath)
            require(srcZip.exists()) { "Backup archive missing" }
            val targetDir = File(storage.worldsDir(instanceId), "restored_${UUID.randomUUID().toString().take(8)}")
            targetDir.mkdirs()

            ZipInputStream(srcZip.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val clean = entry.name.replace('\\', '/')
                    if (!clean.contains("..")) {
                        val out = File(targetDir, clean)
                        if (out.canonicalPath.startsWith(targetDir.canonicalPath)) {
                            if (entry.isDirectory) {
                                out.mkdirs()
                            } else {
                                out.parentFile?.mkdirs()
                                FileOutputStream(out).use { fos -> zis.copyTo(fos, 32768) }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            val levelName = File(targetDir, "levelname.txt").takeIf { it.exists() }?.readText()?.trim().orEmpty()
            WorldEntry(
                folderName = targetDir.name,
                worldName = levelName.ifBlank { backup.worldName },
                folderPath = targetDir.absolutePath,
                iconPath = File(targetDir, "world_icon.jpeg").takeIf { it.exists() }?.absolutePath,
                sizeBytes = storage.directorySize(targetDir),
                lastModified = System.currentTimeMillis()
            )
        }
    }

    suspend fun exportBackupToUri(backup: WorldBackupEntry, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(backup.filePath)
            require(src.exists()) { "Backup file missing" }
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                src.inputStream().use { it.copyTo(out, 65536) }
            } ?: throw IllegalStateException("Unable to open destination file")
            Unit
        }
    }

    suspend fun deleteBackup(backup: WorldBackupEntry): Boolean = withContext(Dispatchers.IO) {
        File(backup.filePath).delete()
    }
}
