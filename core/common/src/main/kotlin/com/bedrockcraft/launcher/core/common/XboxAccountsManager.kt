package com.bedrockcraft.launcher.core.common

import android.content.Context
import android.util.Base64
import com.bedrockcraft.launcher.core.model.XboxAccountSlot
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Manages multiple isolated Xbox/Microsoft account slots stored in
 * `applicationContext.filesDir/xal/Xal.Accounts.json` — the EXACT schema read by
 * `com.microsoft.xal.androidjava.Storage.getStoragePath(context)` inside `:minecraft`.
 *
 * Security:
 * - Never collects passwords, never fakes OAuth tokens, never bypasses Xbox sign-in.
 * - Switching the active slot simply routes Minecraft's XAL token storage to that slot's
 *   isolated directory (`filesDir/xal/<base64url(msUserId)>/`), so players sign in officially
 *   via Microsoft OAuth inside Minecraft for each slot.
 */
object XboxAccountsManager {
    private const val PREFS_FEATURE = "feature_settings"
    private const val KEY_SETTINGS_JSON = "settings_json"
    private const val KEY_TAKEOVER = "launcherManagedMcLoginEnabled"
    private const val ACCOUNTS_FILE = "Xal.Accounts.json"

    fun xalRootDir(context: Context): File =
        File(context.applicationContext.filesDir, "xal").apply { mkdirs() }

    fun accountsFile(context: Context): File = File(xalRootDir(context), ACCOUNTS_FILE)

    fun isMultiAccountEnabled(context: Context): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREFS_FEATURE, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_SETTINGS_JSON, null) ?: return false
        return runCatching { JSONObject(raw).optBoolean(KEY_TAKEOVER, false) }.getOrDefault(false)
    }

    fun setMultiAccountEnabled(context: Context, enabled: Boolean) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_FEATURE, Context.MODE_PRIVATE)
        val existing = sp.getString(KEY_SETTINGS_JSON, null)
        val obj = runCatching { if (existing != null) JSONObject(existing) else JSONObject() }.getOrElse { JSONObject() }
        obj.put(KEY_TAKEOVER, enabled)
        sp.edit().putString(KEY_SETTINGS_JSON, obj.toString()).apply()
    }

    fun tokenDirName(msUserId: String): String =
        Base64.encodeToString(
            msUserId.toByteArray(StandardCharsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )

    fun slotTokenDir(context: Context, msUserId: String): File =
        File(xalRootDir(context), tokenDirName(msUserId))

    fun loadSlots(context: Context): List<XboxAccountSlot> {
        val file = accountsFile(context)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(StandardCharsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("msUserId").takeIf { it.isNotBlank() } ?: continue
                    val dir = slotTokenDir(context, id)
                    val hasFiles = dir.isDirectory && (dir.listFiles()?.isNotEmpty() == true)
                    add(
                        XboxAccountSlot(
                            msUserId = id,
                            displayName = obj.optString("displayName").ifBlank { obj.optString("gamertag").ifBlank { "Account ${i + 1}" } },
                            gamertag = obj.optString("gamertag"),
                            xuid = obj.optString("xuid"),
                            active = obj.optBoolean("active", false),
                            addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
                            hasCachedTokens = hasFiles
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveSlots(context: Context, slots: List<XboxAccountSlot>) {
        val arr = JSONArray()
        for (s in slots) {
            arr.put(
                JSONObject().apply {
                    put("msUserId", s.msUserId)
                    put("displayName", s.displayName)
                    put("gamertag", s.gamertag)
                    put("xuid", s.xuid)
                    put("active", s.active)
                    put("addedAt", s.addedAt)
                }
            )
        }
        val file = accountsFile(context)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(arr.toString(2), StandardCharsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(arr.toString(2), StandardCharsets.UTF_8)
            tmp.delete()
        }
    }

    fun addSlot(context: Context, displayName: String, gamertag: String = ""): List<XboxAccountSlot> {
        val current = loadSlots(context)
        val cleanName = displayName.trim().ifBlank { "Xbox Account ${current.size + 1}" }
        val newId = "bcl_slot_${UUID.randomUUID().toString().take(12)}"
        val makeActive = current.isEmpty()
        val updated = current + XboxAccountSlot(
            msUserId = newId,
            displayName = cleanName,
            gamertag = gamertag.trim(),
            active = makeActive,
            addedAt = System.currentTimeMillis()
        )
        slotTokenDir(context, newId).mkdirs()
        saveSlots(context, updated)
        if (!isMultiAccountEnabled(context)) {
            setMultiAccountEnabled(context, true)
        }
        return loadSlots(context)
    }

    fun setActive(context: Context, msUserId: String): List<XboxAccountSlot> {
        val updated = loadSlots(context).map { it.copy(active = it.msUserId == msUserId) }
        saveSlots(context, updated)
        return loadSlots(context)
    }

    fun renameSlot(context: Context, msUserId: String, displayName: String, gamertag: String): List<XboxAccountSlot> {
        val updated = loadSlots(context).map {
            if (it.msUserId == msUserId) {
                it.copy(
                    displayName = displayName.trim().ifBlank { it.displayName },
                    gamertag = gamertag.trim()
                )
            } else it
        }
        saveSlots(context, updated)
        return loadSlots(context)
    }

    fun clearSlotTokens(context: Context, msUserId: String): List<XboxAccountSlot> {
        val dir = slotTokenDir(context, msUserId)
        if (dir.exists()) {
            dir.deleteRecursively()
            dir.mkdirs()
        }
        return loadSlots(context)
    }

    fun deleteSlot(context: Context, msUserId: String): List<XboxAccountSlot> {
        val dir = slotTokenDir(context, msUserId)
        if (dir.exists()) dir.deleteRecursively()
        val remaining = loadSlots(context).filterNot { it.msUserId == msUserId }
        val normalized = if (remaining.isNotEmpty() && remaining.none { it.active }) {
            remaining.mapIndexed { idx, s -> s.copy(active = idx == 0) }
        } else remaining
        saveSlots(context, normalized)
        return loadSlots(context)
    }

    /**
     * Pure helper for unit testing JSON formatting without Android Context.
     */
    fun encodeSlotsJson(slots: List<XboxAccountSlot>): String {
        val arr = JSONArray()
        for (s in slots) {
            arr.put(
                JSONObject().apply {
                    put("msUserId", s.msUserId)
                    put("displayName", s.displayName)
                    put("gamertag", s.gamertag)
                    put("xuid", s.xuid)
                    put("active", s.active)
                    put("addedAt", s.addedAt)
                }
            )
        }
        return arr.toString()
    }
}
