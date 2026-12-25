package com.bedrockcraft.launcher.feature.settings

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object CacheManager {
    suspend fun calculateCacheSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        dirSize(context.cacheDir) + (context.externalCacheDir?.let { dirSize(it) } ?: 0L)
    }

    suspend fun clearCache(context: Context): Long = withContext(Dispatchers.IO) {
        val before = calculateCacheSizeBytes(context)
        runCatching { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
        runCatching { context.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
        before
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach { if (it.isFile) sum += it.length() }
        return sum
    }
}
