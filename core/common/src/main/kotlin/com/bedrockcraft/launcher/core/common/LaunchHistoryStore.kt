package com.bedrockcraft.launcher.core.common

import android.content.Context
import com.bedrockcraft.launcher.core.model.LaunchHistoryEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Persists real Minecraft instance launch history inside `filesDir/launch_history.json`.
 * Never touches or modifies instance worlds or APK bundles.
 */
object LaunchHistoryStore {
    private const val FILE_NAME = "launch_history.json"
    private const val MAX_ENTRIES = 100

    private fun file(context: Context): File = File(context.applicationContext.filesDir, FILE_NAME)

    @Synchronized
    fun recordLaunch(
        context: Context,
        instanceId: String,
        displayName: String,
        versionName: String,
        loaderMode: String,
        rendererMode: String,
        source: String
    ) {
        val current = loadAll(context).toMutableList()
        current.add(
            0,
            LaunchHistoryEntry(
                id = UUID.randomUUID().toString(),
                instanceId = instanceId,
                displayName = displayName,
                versionName = versionName,
                loaderMode = loaderMode,
                rendererMode = rendererMode,
                launchedAt = System.currentTimeMillis(),
                source = source
            )
        )
        saveAll(context, current.take(MAX_ENTRIES))
    }

    @Synchronized
    fun loadAll(context: Context): List<LaunchHistoryEntry> = runCatching {
        val f = file(context)
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    LaunchHistoryEntry(
                        id = obj.optString("id", "$i"),
                        instanceId = obj.optString("instanceId"),
                        displayName = obj.optString("displayName"),
                        versionName = obj.optString("versionName"),
                        loaderMode = obj.optString("loaderMode", "AUTO"),
                        rendererMode = obj.optString("rendererMode", "AUTO"),
                        launchedAt = obj.optLong("launchedAt", 0L),
                        source = obj.optString("source", "IMPORTED_APK")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }

    private fun saveAll(context: Context, entries: List<LaunchHistoryEntry>) {
        runCatching {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(
                    JSONObject()
                        .put("id", e.id)
                        .put("instanceId", e.instanceId)
                        .put("displayName", e.displayName)
                        .put("versionName", e.versionName)
                        .put("loaderMode", e.loaderMode)
                        .put("rendererMode", e.rendererMode)
                        .put("launchedAt", e.launchedAt)
                        .put("source", e.source)
                )
            }
            val target = file(context)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(arr.toString())
                tmp.delete()
            }
        }
    }
}
