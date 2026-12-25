package com.bedrockcraft.launcher.core.common

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.bedrockcraft.launcher.core.model.ScreenshotEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Manages launcher-stored screenshots (`filesDir/screenshots`), scans isolated Minecraft
 * instance folders for `screenshots/`, and optionally reads device MediaStore screenshots
 * when permission is granted (read-only).
 */
class ScreenshotsRepository(private val context: Context) {
    private val appDir: File
        get() = File(context.filesDir, "screenshots").apply { mkdirs() }

    suspend fun loadAll(instanceRoots: List<Pair<String, String>>): List<ScreenshotEntry> = withContext(Dispatchers.IO) {
        val result = mutableListOf<ScreenshotEntry>()

        // 1. Launcher-owned imported screenshots
        appDir.listFiles()?.filter { it.isFile && isImage(it.name) }?.forEach { f ->
            result.add(
                ScreenshotEntry(
                    id = "app_${f.name}",
                    name = f.name.substringAfter('_', f.name),
                    pathOrUri = f.absolutePath,
                    isAppOwned = true,
                    isContentUri = false,
                    sizeBytes = f.length(),
                    timestampMs = f.lastModified(),
                    sourceLabel = "Launcher"
                )
            )
        }

        // 2. Isolated Minecraft instance screenshot folders (if any exist)
        instanceRoots.forEach { (label, rootPath) ->
            val root = File(rootPath)
            val candidates = listOf(
                File(root, "external/games/com.mojang/minecraftpe/screenshots"),
                File(root, "external/games/com.mojang/screenshots"),
                File(root, "external/Pictures/Screenshots")
            )
            candidates.forEach { dir ->
                if (dir.isDirectory) {
                    dir.listFiles()?.filter { it.isFile && isImage(it.name) }?.forEach { f ->
                        result.add(
                            ScreenshotEntry(
                                id = "inst_${f.absolutePath.hashCode()}",
                                name = f.name,
                                pathOrUri = f.absolutePath,
                                isAppOwned = true,
                                isContentUri = false,
                                sizeBytes = f.length(),
                                timestampMs = f.lastModified(),
                                sourceLabel = label
                            )
                        )
                    }
                }
            }
        }

        // 3. Optional MediaStore Minecraft/device screenshots (read-only; works without broad storage perm on own entries)
        runCatching {
            val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val proj = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.RELATIVE_PATH
            )
            val sort = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            context.contentResolver.query(collection, proj, null, null, sort)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                val relIdx = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                var count = 0
                while (cursor.moveToNext() && count < 60) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val rel = if (relIdx >= 0) cursor.getString(relIdx).orEmpty() else ""
                    val looksRelevant = rel.contains("Screenshot", ignoreCase = true) ||
                        rel.contains("Minecraft", ignoreCase = true) ||
                        name.contains("minecraft", ignoreCase = true) ||
                        name.contains("screenshot", ignoreCase = true)
                    if (!looksRelevant) continue
                    val id = cursor.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(collection, id)
                    result.add(
                        ScreenshotEntry(
                            id = "ms_$id",
                            name = name,
                            pathOrUri = uri.toString(),
                            isAppOwned = false,
                            isContentUri = true,
                            sizeBytes = cursor.getLong(sizeIdx),
                            timestampMs = cursor.getLong(dateIdx) * 1000L,
                            sourceLabel = if (rel.contains("Minecraft", ignoreCase = true)) "Minecraft" else "Gallery"
                        )
                    )
                    count++
                }
            }
        }

        result.sortedByDescending { it.timestampMs }
    }

    suspend fun importFromUri(uri: Uri): Result<ScreenshotEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayName(uri) ?: "screenshot_${System.currentTimeMillis()}.png"
            val clean = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dest = File(appDir, "${UUID.randomUUID().toString().take(8)}_$clean")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out, 32768) }
            } ?: throw IllegalStateException("Cannot open image")
            ScreenshotEntry(
                id = "app_${dest.name}",
                name = clean,
                pathOrUri = dest.absolutePath,
                isAppOwned = true,
                isContentUri = false,
                sizeBytes = dest.length(),
                timestampMs = dest.lastModified(),
                sourceLabel = "Launcher"
            )
        }
    }

    suspend fun delete(entry: ScreenshotEntry): Boolean = withContext(Dispatchers.IO) {
        if (!entry.isAppOwned || entry.isContentUri) return@withContext false
        runCatching { File(entry.pathOrUri).delete() }.getOrDefault(false)
    }

    fun share(entry: ScreenshotEntry): Result<Unit> = runCatching {
        val shareUri = if (entry.isContentUri) {
            Uri.parse(entry.pathOrUri)
        } else {
            val file = File(entry.pathOrUri)
            require(file.exists()) { "Screenshot file missing" }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, entry.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun isImage(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp")
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
