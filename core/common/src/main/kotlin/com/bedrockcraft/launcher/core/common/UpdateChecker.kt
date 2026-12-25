package com.bedrockcraft.launcher.core.common

import com.bedrockcraft.launcher.core.model.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks for launcher updates against a real user-configured JSON endpoint
 * (either a GitHub Releases API URL like `https://api.github.com/repos/<owner>/<repo>/releases/latest`
 * or a custom JSON manifest with `latestVersion`, `downloadUrl`, `notes`).
 *
 * Returns [UpdateCheckResult.NotConfigured] if no feed URL is set — never fakes "Up to date".
 */
object UpdateChecker {
    suspend fun check(feedUrl: String, currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanUrl = feedUrl.trim()
        if (cleanUrl.isBlank()) return@withContext UpdateCheckResult.NotConfigured
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return@withContext UpdateCheckResult.Error("Invalid URL scheme (expected https://)")
        }
        runCatching {
            val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "BedrockCraftLauncher/$currentVersion")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error("HTTP $code from update server")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                // Support GitHub Releases API schema & simple custom manifest schema
                val rawTag = json.optString("tag_name")
                    .ifBlank { json.optString("latestVersion") }
                    .ifBlank { json.optString("version") }
                if (rawTag.isBlank()) {
                    return@withContext UpdateCheckResult.Error("Response missing tag_name / latestVersion")
                }
                val notes = json.optString("body")
                    .ifBlank { json.optString("notes") }
                    .ifBlank { json.optString("changelog") }
                    .take(1500)
                val downloadUrl = extractApkUrl(json)
                    ?: extractApkUrlFromText(notes)
                    ?: json.optString("downloadUrl").takeIf { it.isNotBlank() }
                    ?: json.optString("html_url").takeIf { it.isNotBlank() }

                val normLatest = normalizeVersion(rawTag)
                val normCurrent = normalizeVersion(currentVersion)
                if (compareSemver(normLatest, normCurrent) > 0) {
                    UpdateCheckResult.UpdateAvailable(
                        latestVersion = rawTag,
                        notes = notes,
                        downloadUrl = downloadUrl
                    )
                } else {
                    UpdateCheckResult.UpToDate(currentVersion = currentVersion, checkedTag = rawTag)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.localizedMessage ?: err.javaClass.simpleName)
        }
    }

    const val DEFAULT_FEED_URL = "https://api.github.com/repos/sdc77031-ship-it/BedrockCraftLauncher/releases/latest"

    fun extractApkUrlFromText(text: String): String? {
        val regex = Regex("""https://[^\s\)\]"']+\.apk\b""", RegexOption.IGNORE_CASE)
        return regex.find(text)?.value
    }

    private fun extractApkUrl(json: JSONObject): String? {
        val assets = json.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name").lowercase()
            if (name.endsWith(".apk")) {
                return a.optString("browser_download_url").takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun normalizeVersion(v: String): String =
        v.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')

    private fun compareSemver(a: String, b: String): Int {
        val pa = a.split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
        val len = maxOf(pa.size, pb.size)
        for (i in 0 until len) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
