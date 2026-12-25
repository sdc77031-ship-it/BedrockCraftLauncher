package com.bedrockcraft.launcher.core.common

import android.content.Context
import android.view.KeyEvent
import com.bedrockcraft.launcher.core.model.GameControlsConfig
import com.bedrockcraft.launcher.core.model.VirtualKeyButton
import com.google.gson.GsonBuilder
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Persists PojavControls-style virtual in-game keycap layouts and unbuffered touch preference
 * inside `applicationContext.filesDir/game_controls_v1.json` so both the main launcher process
 * and the isolated `:minecraft` process share the exact same config.
 */
object GameControlsStore {
    private const val FILE_NAME = "game_controls_v1.json"
    private val gson = GsonBuilder().setPrettyPrinting().create()

    data class KeyOption(val label: String, val keyCode: Int, val defaultToggle: Boolean = false)

    val AVAILABLE_KEYS: List<KeyOption> = listOf(
        KeyOption("Q (Drop)", KeyEvent.KEYCODE_Q),
        KeyOption("F5 (Cam)", KeyEvent.KEYCODE_F5),
        KeyOption("F1 (HUD)", KeyEvent.KEYCODE_F1),
        KeyOption("SHIFT (Sneak)", KeyEvent.KEYCODE_SHIFT_LEFT, defaultToggle = true),
        KeyOption("CTRL (Sprint)", KeyEvent.KEYCODE_CTRL_LEFT, defaultToggle = true),
        KeyOption("T (Chat)", KeyEvent.KEYCODE_T),
        KeyOption("E (Inv)", KeyEvent.KEYCODE_E),
        KeyOption("TAB (List)", KeyEvent.KEYCODE_TAB),
        KeyOption("ESC (Pause)", KeyEvent.KEYCODE_ESCAPE),
        KeyOption("SPACE (Jump)", KeyEvent.KEYCODE_SPACE),
        KeyOption("F3 (Debug)", KeyEvent.KEYCODE_F3),
        KeyOption("1", KeyEvent.KEYCODE_1),
        KeyOption("2", KeyEvent.KEYCODE_2),
        KeyOption("3", KeyEvent.KEYCODE_3),
        KeyOption("4", KeyEvent.KEYCODE_4),
        KeyOption("5", KeyEvent.KEYCODE_5),
        KeyOption("6", KeyEvent.KEYCODE_6),
        KeyOption("7", KeyEvent.KEYCODE_7),
        KeyOption("8", KeyEvent.KEYCODE_8),
        KeyOption("9", KeyEvent.KEYCODE_9)
    )

    fun presetMinimal(): GameControlsConfig = GameControlsConfig(
        enabled = false,
        editModeLocked = true,
        unbufferedTouchEnabled = false,
        buttons = listOf(
            VirtualKeyButton("k_q", "Q", KeyEvent.KEYCODE_Q, xFraction = 0.08f, yFraction = 0.42f, widthDp = 46, heightDp = 42, opacity = 0.68f),
            VirtualKeyButton("k_f5", "F5", KeyEvent.KEYCODE_F5, xFraction = 0.08f, yFraction = 0.28f, widthDp = 46, heightDp = 42, opacity = 0.68f),
            VirtualKeyButton("k_f1", "HUD", KeyEvent.KEYCODE_F1, xFraction = 0.88f, yFraction = 0.22f, widthDp = 48, heightDp = 38, opacity = 0.62f, isHideHudAction = true)
        )
    )

    fun presetPvp(): GameControlsConfig = GameControlsConfig(
        enabled = true,
        editModeLocked = true,
        unbufferedTouchEnabled = true,
        buttons = listOf(
            VirtualKeyButton("k_q", "Q", KeyEvent.KEYCODE_Q, xFraction = 0.08f, yFraction = 0.36f, widthDp = 46, heightDp = 42, opacity = 0.72f),
            VirtualKeyButton("k_f5", "F5", KeyEvent.KEYCODE_F5, xFraction = 0.08f, yFraction = 0.22f, widthDp = 46, heightDp = 42, opacity = 0.72f),
            VirtualKeyButton("k_ctrl", "SPR", KeyEvent.KEYCODE_CTRL_LEFT, xFraction = 0.16f, yFraction = 0.50f, widthDp = 50, heightDp = 42, opacity = 0.72f, toggleMode = true),
            VirtualKeyButton("k_shift", "SNK", KeyEvent.KEYCODE_SHIFT_LEFT, xFraction = 0.08f, yFraction = 0.50f, widthDp = 50, heightDp = 42, opacity = 0.72f, toggleMode = true),
            VirtualKeyButton("k_1", "1", KeyEvent.KEYCODE_1, xFraction = 0.32f, yFraction = 0.84f, widthDp = 38, heightDp = 36, opacity = 0.65f),
            VirtualKeyButton("k_2", "2", KeyEvent.KEYCODE_2, xFraction = 0.40f, yFraction = 0.84f, widthDp = 38, heightDp = 36, opacity = 0.65f),
            VirtualKeyButton("k_3", "3", KeyEvent.KEYCODE_3, xFraction = 0.48f, yFraction = 0.84f, widthDp = 38, heightDp = 36, opacity = 0.65f),
            VirtualKeyButton("k_tab", "TAB", KeyEvent.KEYCODE_TAB, xFraction = 0.88f, yFraction = 0.22f, widthDp = 48, heightDp = 38, opacity = 0.68f),
            VirtualKeyButton("k_f1", "HUD", KeyEvent.KEYCODE_F1, xFraction = 0.88f, yFraction = 0.34f, widthDp = 48, heightDp = 38, opacity = 0.60f, isHideHudAction = true)
        )
    )

    fun presetSurvival(): GameControlsConfig = GameControlsConfig(
        enabled = true,
        editModeLocked = true,
        unbufferedTouchEnabled = false,
        buttons = listOf(
            VirtualKeyButton("k_q", "Q", KeyEvent.KEYCODE_Q, xFraction = 0.08f, yFraction = 0.40f, widthDp = 46, heightDp = 42, opacity = 0.70f),
            VirtualKeyButton("k_f5", "F5", KeyEvent.KEYCODE_F5, xFraction = 0.08f, yFraction = 0.26f, widthDp = 46, heightDp = 42, opacity = 0.70f),
            VirtualKeyButton("k_t", "T", KeyEvent.KEYCODE_T, xFraction = 0.88f, yFraction = 0.20f, widthDp = 44, heightDp = 40, opacity = 0.68f),
            VirtualKeyButton("k_f1", "HUD", KeyEvent.KEYCODE_F1, xFraction = 0.88f, yFraction = 0.33f, widthDp = 48, heightDp = 38, opacity = 0.62f, isHideHudAction = true),
            VirtualKeyButton("k_esc", "ESC", KeyEvent.KEYCODE_ESCAPE, xFraction = 0.16f, yFraction = 0.26f, widthDp = 46, heightDp = 42, opacity = 0.68f)
        )
    )

    private fun storeFile(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    fun load(context: Context): GameControlsConfig {
        val file = storeFile(context)
        if (!file.exists()) {
            val def = presetMinimal()
            save(context, def)
            return def
        }
        return runCatching {
            val parsed = gson.fromJson(file.readText(StandardCharsets.UTF_8), GameControlsConfig::class.java)
            sanitize(parsed ?: presetMinimal())
        }.getOrElse { presetMinimal() }
    }

    fun save(context: Context, config: GameControlsConfig): GameControlsConfig {
        val clean = sanitize(config.copy(updatedAt = System.currentTimeMillis()))
        val file = storeFile(context)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(gson.toJson(clean), StandardCharsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(gson.toJson(clean), StandardCharsets.UTF_8)
            tmp.delete()
        }
        return clean
    }

    fun sanitize(config: GameControlsConfig): GameControlsConfig =
        config.copy(
            buttons = config.buttons.take(24).map { b ->
                b.copy(
                    id = b.id.ifBlank { "btn_${b.keyCode}" },
                    label = b.label.trim().take(8).ifBlank { "KEY" },
                    xFraction = b.xFraction.coerceIn(0.02f, 0.96f),
                    yFraction = b.yFraction.coerceIn(0.04f, 0.94f),
                    widthDp = b.widthDp.coerceIn(30, 120),
                    heightDp = b.heightDp.coerceIn(28, 96),
                    opacity = b.opacity.coerceIn(0.15f, 1.0f)
                )
            }
        )

    fun encodeJson(config: GameControlsConfig): String = gson.toJson(sanitize(config))
    fun decodeJson(raw: String): GameControlsConfig = sanitize(gson.fromJson(raw, GameControlsConfig::class.java))
}
