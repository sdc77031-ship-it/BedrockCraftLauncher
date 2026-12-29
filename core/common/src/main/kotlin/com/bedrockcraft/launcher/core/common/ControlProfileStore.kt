package com.bedrockcraft.launcher.core.common

import android.content.Context
import android.net.Uri
import com.bedrockcraft.launcher.core.model.ControlProfile
import com.bedrockcraft.launcher.core.model.CustomButtonAction
import com.bedrockcraft.launcher.core.model.CustomButtonConfig
import com.bedrockcraft.launcher.core.model.HudElementConfig
import com.bedrockcraft.launcher.core.model.HudElementType
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID

object ControlProfileStore {
    private const val FILE_NAME = "control_profiles_v1.json"
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    fun defaultProfile(id: String = "default_profile", name: String = "Default Layout"): ControlProfile =
        ControlProfile(
            id = id,
            name = name,
            buttons = listOf(
                CustomButtonConfig(
                    id = "btn_menu",
                    label = "MENU",
                    action = CustomButtonAction.TOGGLE_MENU,
                    xFraction = 0.88f,
                    yFraction = 0.14f,
                    widthDp = 64,
                    heightDp = 42,
                    opacity = 0.90f,
                    colorHex = "#319795"
                ),
                CustomButtonConfig(
                    id = "btn_ptt",
                    label = "PTT",
                    action = CustomButtonAction.PTT_HOLD,
                    xFraction = 0.86f,
                    yFraction = 0.56f,
                    widthDp = 66,
                    heightDp = 50,
                    opacity = 0.85f,
                    colorHex = "#22A959"
                ),
                CustomButtonConfig(
                    id = "btn_mute",
                    label = "MIC",
                    action = CustomButtonAction.MUTE_VOICE,
                    xFraction = 0.86f,
                    yFraction = 0.72f,
                    widthDp = 58,
                    heightDp = 42,
                    opacity = 0.80f,
                    colorHex = "#20242A"
                )
            ),
            hudElements = listOf(
                HudElementConfig(
                    id = "hud_fps",
                    type = HudElementType.FPS,
                    label = "FPS",
                    xFraction = 0.03f,
                    yFraction = 0.06f,
                    scale = 1.0f,
                    opacity = 0.88f,
                    enabled = true
                ),
                HudElementConfig(
                    id = "hud_cps",
                    type = HudElementType.CPS,
                    label = "CPS",
                    xFraction = 0.03f,
                    yFraction = 0.15f,
                    scale = 1.0f,
                    opacity = 0.88f,
                    enabled = true
                ),
                HudElementConfig(
                    id = "hud_ping",
                    type = HudElementType.PING,
                    label = "PING",
                    xFraction = 0.03f,
                    yFraction = 0.24f,
                    scale = 0.95f,
                    opacity = 0.85f,
                    enabled = true
                ),
                HudElementConfig(
                    id = "hud_coords",
                    type = HudElementType.COORDS,
                    label = "XYZ",
                    xFraction = 0.03f,
                    yFraction = 0.33f,
                    scale = 0.95f,
                    opacity = 0.85f,
                    enabled = false
                ),
                HudElementConfig(
                    id = "hud_timer",
                    type = HudElementType.TIMER,
                    label = "TIME",
                    xFraction = 0.03f,
                    yFraction = 0.42f,
                    scale = 0.95f,
                    opacity = 0.85f,
                    enabled = false
                ),
                HudElementConfig(
                    id = "hud_voice",
                    type = HudElementType.VOICE,
                    label = "VOICE",
                    xFraction = 0.03f,
                    yFraction = 0.51f,
                    scale = 0.95f,
                    opacity = 0.88f,
                    enabled = true
                )
            ),
            isActive = true
        )

    fun loadAll(context: Context): List<ControlProfile> {
        val file = storeFile(context)
        if (!file.exists()) {
            val initial = listOf(defaultProfile())
            saveAll(context, initial)
            return initial
        }
        return runCatching {
            val type = object : TypeToken<List<ControlProfile>>() {}.type
            val list: List<ControlProfile> = gson.fromJson(file.readText(StandardCharsets.UTF_8), type)
            if (list.isEmpty()) listOf(defaultProfile()) else list
        }.getOrElse {
            listOf(defaultProfile())
        }
    }

    fun saveAll(context: Context, profiles: List<ControlProfile>) {
        val file = storeFile(context)
        val tmp = File(file.parentFile, "${FILE_NAME}.tmp")
        tmp.writeText(gson.toJson(profiles), StandardCharsets.UTF_8)
        tmp.renameTo(file)
    }

    fun saveProfile(context: Context, profile: ControlProfile): List<ControlProfile> {
        val current = loadAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == profile.id }
        val updated = profile.copy(updatedAt = System.currentTimeMillis())
        if (idx >= 0) {
            current[idx] = updated
        } else {
            current.add(updated)
        }
        saveAll(context, current)
        return current
    }

    fun setActive(context: Context, profileId: String): List<ControlProfile> {
        val updated = loadAll(context).map { it.copy(isActive = it.id == profileId) }
        saveAll(context, updated)
        return updated
    }

    fun deleteProfile(context: Context, profileId: String): List<ControlProfile> {
        val remaining = loadAll(context).filterNot { it.id == profileId }
        val normalized = if (remaining.isEmpty()) {
            listOf(defaultProfile())
        } else if (remaining.none { it.isActive }) {
            remaining.mapIndexed { i, p -> p.copy(isActive = i == 0) }
        } else {
            remaining
        }
        saveAll(context, normalized)
        return normalized
    }

    fun resetProfileToDefault(context: Context, profileId: String): List<ControlProfile> {
        val existing = loadAll(context).firstOrNull { it.id == profileId }
        val reset = defaultProfile(
            id = profileId,
            name = existing?.name ?: "Default Layout"
        ).copy(isActive = existing?.isActive ?: true)
        return saveProfile(context, reset)
    }

    fun exportProfileToUri(context: Context, profile: ControlProfile, destUri: Uri): Result<Unit> = runCatching {
        val json = gson.toJson(profile)
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            out.write(json.toByteArray(StandardCharsets.UTF_8))
        } ?: throw IllegalStateException("Cannot open destination URI")
    }

    fun importProfileFromUri(context: Context, uri: Uri): Result<ControlProfile> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { ins ->
            val buf = ins.readBytes()
            require(buf.size <= 512 * 1024) { "Profile JSON exceeds 512 KB limit" }
            String(buf, StandardCharsets.UTF_8)
        } ?: throw IllegalStateException("Cannot read selected file")
        val parsed = gson.fromJson(raw, ControlProfile::class.java)
            ?: throw IllegalArgumentException("Invalid control profile JSON")
        require(parsed.name.isNotBlank()) { "Profile name is required" }
        val safeButtons = parsed.buttons.take(GameControlsStore.MAX_BUTTONS).map { b ->
            b.copy(
                id = b.id.ifBlank { UUID.randomUUID().toString() },
                label = b.label.take(16).ifBlank { "BTN" },
                xFraction = b.xFraction.coerceIn(0f, 0.96f),
                yFraction = b.yFraction.coerceIn(0f, 0.96f),
                widthDp = b.widthDp.coerceIn(36, 160),
                heightDp = b.heightDp.coerceIn(32, 120),
                opacity = b.opacity.coerceIn(0.15f, 1f)
            )
        }
        val safeHud = parsed.hudElements.take(64).map { h ->
            h.copy(
                id = h.id.ifBlank { UUID.randomUUID().toString() },
                label = h.label.take(16),
                customText = h.customText.take(64),
                xFraction = h.xFraction.coerceIn(0f, 0.95f),
                yFraction = h.yFraction.coerceIn(0f, 0.95f),
                scale = h.scale.coerceIn(0.6f, 2.0f),
                opacity = h.opacity.coerceIn(0.15f, 1f)
            )
        }
        val sanitized = parsed.copy(
            id = "imported_${UUID.randomUUID().toString().take(8)}",
            buttons = safeButtons,
            hudElements = safeHud,
            cpsScale = parsed.cpsScale.coerceIn(0.6f, 2.0f),
            cpsOpacity = parsed.cpsOpacity.coerceIn(0.15f, 1f),
            menuButtonOpacity = parsed.menuButtonOpacity.coerceIn(0.2f, 1f),
            menuButtonScale = parsed.menuButtonScale.coerceIn(0.7f, 1.8f),
            isActive = false,
            updatedAt = System.currentTimeMillis()
        )
        saveProfile(context, sanitized)
        sanitized
    }
}
