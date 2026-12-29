package com.bedrockcraft.launcher.core.common

import android.content.Context
import android.view.KeyEvent
import com.bedrockcraft.launcher.core.model.ButtonContext
import com.bedrockcraft.launcher.core.model.GameControlsConfig
import com.bedrockcraft.launcher.core.model.KeyBehavior
import com.bedrockcraft.launcher.core.model.VirtualKeyButton
import com.google.gson.GsonBuilder
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Persists virtual in-game keycap layouts and unbuffered touch preference
 * inside `applicationContext.filesDir/game_controls_v1.json` so both the main launcher process
 * and the isolated `:minecraft` process share the exact same config.
 */
object GameControlsStore {
    private const val FILE_NAME = "game_controls_v1.json"
    // Technical memory/layout safety guard only (well above any practical HUD; no artificial 9-button cap)
    const val MAX_BUTTONS = 128
    private val gson = GsonBuilder().setPrettyPrinting().create()

    // Reserved negative codes dispatched as Android MotionEvent mouse/scroll events
    const val MOUSE_LEFT = -101
    const val MOUSE_RIGHT = -102
    const val MOUSE_MIDDLE = -103
    const val MOUSE_WHEEL_UP = -104
    const val MOUSE_WHEEL_DOWN = -105

    fun isMouseCode(keyCode: Int): Boolean = keyCode in MOUSE_WHEEL_DOWN..MOUSE_LEFT

    enum class KeyCategory(val label: String) {
        POPULAR("Popular"),
        LETTERS("A–Z"),
        DIGITS("0–9"),
        PUNCTUATION("Symbols"),
        FUNCTION("F1–F12"),
        MODIFIERS("Modifiers"),
        MOUSE("Mouse"),
        CORE("Core"),
        NAVIGATION("Navigation"),
        NUMPAD("NumPad")
    }

    data class KeyOption(
        val label: String,
        val shortLabel: String,
        val keyCode: Int,
        val category: KeyCategory,
        val defaultToggle: Boolean = false,
        val bedrockNote: String = ""
    )

    val AVAILABLE_ICONS: List<Pair<String, String>> = listOf(
        "" to "None",
        "jump" to "Jump",
        "sprint" to "Sprint",
        "sneak" to "Sneak",
        "drop" to "Drop",
        "eye" to "Camera",
        "hud" to "HUD",
        "chat" to "Chat",
        "bag" to "Inv",
        "sword" to "Attack",
        "pause" to "Pause",
        "star" to "Star",
        "arrow_up" to "Up",
        "arrow_down" to "Down",
        "arrow_left" to "Left",
        "arrow_right" to "Right"
    )

    val AVAILABLE_KEYS: List<KeyOption> = buildList {
        // Popular quick-access entries (also appear in their respective categories)
        add(KeyOption("Q (Drop item)", "Q", KeyEvent.KEYCODE_Q, KeyCategory.POPULAR, bedrockNote = "Works in Bedrock"))
        add(KeyOption("E (Inventory)", "E", KeyEvent.KEYCODE_E, KeyCategory.POPULAR, bedrockNote = "Works in Bedrock"))
        add(KeyOption("F5 (Camera)", "F5", KeyEvent.KEYCODE_F5, KeyCategory.POPULAR, bedrockNote = "Works in Bedrock"))
        add(KeyOption("F1 (Toggle HUD)", "HUD", KeyEvent.KEYCODE_F1, KeyCategory.POPULAR, bedrockNote = "Also toggles launcher HUD"))
        add(KeyOption("SHIFT (Sneak)", "SNK", KeyEvent.KEYCODE_SHIFT_LEFT, KeyCategory.POPULAR, defaultToggle = true, bedrockNote = "Works in Bedrock"))
        add(KeyOption("CTRL (Sprint)", "SPR", KeyEvent.KEYCODE_CTRL_LEFT, KeyCategory.POPULAR, defaultToggle = true, bedrockNote = "Works in Bedrock"))
        add(KeyOption("SPACE (Jump)", "JMP", KeyEvent.KEYCODE_SPACE, KeyCategory.POPULAR, bedrockNote = "Works in Bedrock"))
        add(KeyOption("T (Chat)", "T", KeyEvent.KEYCODE_T, KeyCategory.POPULAR, bedrockNote = "Works in Bedrock"))
        add(KeyOption("TAB (Players)", "TAB", KeyEvent.KEYCODE_TAB, KeyCategory.POPULAR, bedrockNote = "Works in Bedrock"))
        add(KeyOption("ESC (Pause)", "ESC", KeyEvent.KEYCODE_ESCAPE, KeyCategory.POPULAR, bedrockNote = "Works in Bedrock"))

        // Letters A-Z
        val letters = listOf(
            'A' to KeyEvent.KEYCODE_A, 'B' to KeyEvent.KEYCODE_B, 'C' to KeyEvent.KEYCODE_C,
            'D' to KeyEvent.KEYCODE_D, 'E' to KeyEvent.KEYCODE_E, 'F' to KeyEvent.KEYCODE_F,
            'G' to KeyEvent.KEYCODE_G, 'H' to KeyEvent.KEYCODE_H, 'I' to KeyEvent.KEYCODE_I,
            'J' to KeyEvent.KEYCODE_J, 'K' to KeyEvent.KEYCODE_K, 'L' to KeyEvent.KEYCODE_L,
            'M' to KeyEvent.KEYCODE_M, 'N' to KeyEvent.KEYCODE_N, 'O' to KeyEvent.KEYCODE_O,
            'P' to KeyEvent.KEYCODE_P, 'Q' to KeyEvent.KEYCODE_Q, 'R' to KeyEvent.KEYCODE_R,
            'S' to KeyEvent.KEYCODE_S, 'T' to KeyEvent.KEYCODE_T, 'U' to KeyEvent.KEYCODE_U,
            'V' to KeyEvent.KEYCODE_V, 'W' to KeyEvent.KEYCODE_W, 'X' to KeyEvent.KEYCODE_X,
            'Y' to KeyEvent.KEYCODE_Y, 'Z' to KeyEvent.KEYCODE_Z
        )
        letters.forEach { (ch, code) ->
            add(KeyOption("$ch Key", ch.toString(), code, KeyCategory.LETTERS))
        }

        // Digits 0-9
        val digits = listOf(
            '1' to KeyEvent.KEYCODE_1, '2' to KeyEvent.KEYCODE_2, '3' to KeyEvent.KEYCODE_3,
            '4' to KeyEvent.KEYCODE_4, '5' to KeyEvent.KEYCODE_5, '6' to KeyEvent.KEYCODE_6,
            '7' to KeyEvent.KEYCODE_7, '8' to KeyEvent.KEYCODE_8, '9' to KeyEvent.KEYCODE_9,
            '0' to KeyEvent.KEYCODE_0
        )
        digits.forEach { (ch, code) ->
            val note = if (ch in '1'..'9') "Hotbar slot $ch" else ""
            add(KeyOption("Digit $ch", ch.toString(), code, KeyCategory.DIGITS, bedrockNote = note))
        }

        // Punctuation & Symbols
        add(KeyOption("Grave (`)", "`", KeyEvent.KEYCODE_GRAVE, KeyCategory.PUNCTUATION))
        add(KeyOption("Minus (-)", "-", KeyEvent.KEYCODE_MINUS, KeyCategory.PUNCTUATION))
        add(KeyOption("Equals (=)", "=", KeyEvent.KEYCODE_EQUALS, KeyCategory.PUNCTUATION))
        add(KeyOption("Left Bracket ([)", "[", KeyEvent.KEYCODE_LEFT_BRACKET, KeyCategory.PUNCTUATION))
        add(KeyOption("Right Bracket (])", "]", KeyEvent.KEYCODE_RIGHT_BRACKET, KeyCategory.PUNCTUATION))
        add(KeyOption("Backslash (\\)", "\\", KeyEvent.KEYCODE_BACKSLASH, KeyCategory.PUNCTUATION))
        add(KeyOption("Semicolon (;)", ";", KeyEvent.KEYCODE_SEMICOLON, KeyCategory.PUNCTUATION))
        add(KeyOption("Apostrophe (')", "'", KeyEvent.KEYCODE_APOSTROPHE, KeyCategory.PUNCTUATION))
        add(KeyOption("Comma (,)", ",", KeyEvent.KEYCODE_COMMA, KeyCategory.PUNCTUATION))
        add(KeyOption("Period (.)", ".", KeyEvent.KEYCODE_PERIOD, KeyCategory.PUNCTUATION))
        add(KeyOption("Slash (/)", "/", KeyEvent.KEYCODE_SLASH, KeyCategory.PUNCTUATION, bedrockNote = "Opens command chat in Bedrock"))

        // Function F1-F12
        val fKeys = listOf(
            1 to KeyEvent.KEYCODE_F1, 2 to KeyEvent.KEYCODE_F2, 3 to KeyEvent.KEYCODE_F3,
            4 to KeyEvent.KEYCODE_F4, 5 to KeyEvent.KEYCODE_F5, 6 to KeyEvent.KEYCODE_F6,
            7 to KeyEvent.KEYCODE_F7, 8 to KeyEvent.KEYCODE_F8, 9 to KeyEvent.KEYCODE_F9,
            10 to KeyEvent.KEYCODE_F10, 11 to KeyEvent.KEYCODE_F11, 12 to KeyEvent.KEYCODE_F12
        )
        fKeys.forEach { (n, code) ->
            val note = when (n) {
                1 -> "Toggle HUD"
                5 -> "Switch camera"
                3 -> "No native F3 debug overlay on Android Bedrock"
                else -> "Depends on Bedrock keymap"
            }
            add(KeyOption("F$n", "F$n", code, KeyCategory.FUNCTION, bedrockNote = note))
        }

        // Modifiers
        add(KeyOption("Shift Left", "LSH", KeyEvent.KEYCODE_SHIFT_LEFT, KeyCategory.MODIFIERS, defaultToggle = true))
        add(KeyOption("Shift Right", "RSH", KeyEvent.KEYCODE_SHIFT_RIGHT, KeyCategory.MODIFIERS, defaultToggle = true))
        add(KeyOption("Ctrl Left", "LCT", KeyEvent.KEYCODE_CTRL_LEFT, KeyCategory.MODIFIERS, defaultToggle = true))
        add(KeyOption("Ctrl Right", "RCT", KeyEvent.KEYCODE_CTRL_RIGHT, KeyCategory.MODIFIERS, defaultToggle = true))
        add(KeyOption("Alt Left", "LAL", KeyEvent.KEYCODE_ALT_LEFT, KeyCategory.MODIFIERS))
        add(KeyOption("Alt Right", "RAL", KeyEvent.KEYCODE_ALT_RIGHT, KeyCategory.MODIFIERS))
        add(KeyOption("Caps Lock", "CAP", KeyEvent.KEYCODE_CAPS_LOCK, KeyCategory.MODIFIERS, defaultToggle = true))
        add(KeyOption("Meta Left", "LMT", KeyEvent.KEYCODE_META_LEFT, KeyCategory.MODIFIERS, bedrockNote = "Often intercepted by OS"))
        add(KeyOption("Meta Right", "RMT", KeyEvent.KEYCODE_META_RIGHT, KeyCategory.MODIFIERS, bedrockNote = "Often intercepted by OS"))

        // Mouse & Wheel (dispatched as MotionEvent; Bedrock support varies by input mode)
        add(KeyOption("Mouse Left (LMB)", "LMB", MOUSE_LEFT, KeyCategory.MOUSE, bedrockNote = "Requires pointer/mouse input in Bedrock"))
        add(KeyOption("Mouse Right (RMB)", "RMB", MOUSE_RIGHT, KeyCategory.MOUSE, bedrockNote = "Requires pointer/mouse input in Bedrock"))
        add(KeyOption("Mouse Middle (MMB)", "MMB", MOUSE_MIDDLE, KeyCategory.MOUSE, bedrockNote = "Pick block in Creative if supported"))
        add(KeyOption("Wheel Up", "WH↑", MOUSE_WHEEL_UP, KeyCategory.MOUSE, bedrockNote = "Scroll hotbar prev"))
        add(KeyOption("Wheel Down", "WH↓", MOUSE_WHEEL_DOWN, KeyCategory.MOUSE, bedrockNote = "Scroll hotbar next"))

        // Core
        add(KeyOption("Space", "SPC", KeyEvent.KEYCODE_SPACE, KeyCategory.CORE))
        add(KeyOption("Enter", "ENT", KeyEvent.KEYCODE_ENTER, KeyCategory.CORE))
        add(KeyOption("Escape", "ESC", KeyEvent.KEYCODE_ESCAPE, KeyCategory.CORE))
        add(KeyOption("Tab", "TAB", KeyEvent.KEYCODE_TAB, KeyCategory.CORE))
        add(KeyOption("Backspace", "BSP", KeyEvent.KEYCODE_DEL, KeyCategory.CORE))

        // Navigation
        add(KeyOption("Arrow Up", "UP", KeyEvent.KEYCODE_DPAD_UP, KeyCategory.NAVIGATION))
        add(KeyOption("Arrow Down", "DN", KeyEvent.KEYCODE_DPAD_DOWN, KeyCategory.NAVIGATION))
        add(KeyOption("Arrow Left", "LF", KeyEvent.KEYCODE_DPAD_LEFT, KeyCategory.NAVIGATION))
        add(KeyOption("Arrow Right", "RT", KeyEvent.KEYCODE_DPAD_RIGHT, KeyCategory.NAVIGATION))
        add(KeyOption("Home", "HOM", KeyEvent.KEYCODE_MOVE_HOME, KeyCategory.NAVIGATION))
        add(KeyOption("End", "END", KeyEvent.KEYCODE_MOVE_END, KeyCategory.NAVIGATION))
        add(KeyOption("Insert", "INS", KeyEvent.KEYCODE_INSERT, KeyCategory.NAVIGATION, bedrockNote = "Unbound by default in Bedrock"))
        add(KeyOption("Delete", "DEL", KeyEvent.KEYCODE_FORWARD_DEL, KeyCategory.NAVIGATION))
        add(KeyOption("Page Up", "PGU", KeyEvent.KEYCODE_PAGE_UP, KeyCategory.NAVIGATION, bedrockNote = "Unbound by default in Bedrock"))
        add(KeyOption("Page Down", "PGD", KeyEvent.KEYCODE_PAGE_DOWN, KeyCategory.NAVIGATION, bedrockNote = "Unbound by default in Bedrock"))

        // NumPad
        val numDigits = listOf(
            0 to KeyEvent.KEYCODE_NUMPAD_0, 1 to KeyEvent.KEYCODE_NUMPAD_1, 2 to KeyEvent.KEYCODE_NUMPAD_2,
            3 to KeyEvent.KEYCODE_NUMPAD_3, 4 to KeyEvent.KEYCODE_NUMPAD_4, 5 to KeyEvent.KEYCODE_NUMPAD_5,
            6 to KeyEvent.KEYCODE_NUMPAD_6, 7 to KeyEvent.KEYCODE_NUMPAD_7, 8 to KeyEvent.KEYCODE_NUMPAD_8,
            9 to KeyEvent.KEYCODE_NUMPAD_9
        )
        numDigits.forEach { (n, code) ->
            add(KeyOption("NumPad $n", "N$n", code, KeyCategory.NUMPAD))
        }
        add(KeyOption("NumPad +", "N+", KeyEvent.KEYCODE_NUMPAD_ADD, KeyCategory.NUMPAD))
        add(KeyOption("NumPad -", "N-", KeyEvent.KEYCODE_NUMPAD_SUBTRACT, KeyCategory.NUMPAD))
        add(KeyOption("NumPad *", "N*", KeyEvent.KEYCODE_NUMPAD_MULTIPLY, KeyCategory.NUMPAD))
        add(KeyOption("NumPad /", "N/", KeyEvent.KEYCODE_NUMPAD_DIVIDE, KeyCategory.NUMPAD))
        add(KeyOption("NumPad .", "N.", KeyEvent.KEYCODE_NUMPAD_DOT, KeyCategory.NUMPAD))
        add(KeyOption("NumPad Enter", "NEN", KeyEvent.KEYCODE_NUMPAD_ENTER, KeyCategory.NUMPAD))
    }

    fun keysByCategory(category: KeyCategory): List<KeyOption> =
        AVAILABLE_KEYS.filter { it.category == category }

    fun searchKeys(query: String): List<KeyOption> {
        val q = query.trim()
        if (q.isEmpty()) return AVAILABLE_KEYS
        return AVAILABLE_KEYS.filter {
            it.label.contains(q, ignoreCase = true) || it.shortLabel.contains(q, ignoreCase = true)
        }.distinctBy { "${it.keyCode}_${it.shortLabel}" }
    }

    fun keyNameForCode(keyCode: Int): String =
        AVAILABLE_KEYS.firstOrNull { it.keyCode == keyCode }?.shortLabel ?: "K$keyCode"

    fun presetMinimal(): GameControlsConfig = GameControlsConfig(
        enabled = false,
        editModeLocked = true,
        unbufferedTouchEnabled = false,
        buttons = listOf(
            VirtualKeyButton("k_q", "Q", KeyEvent.KEYCODE_Q, xFraction = 0.08f, yFraction = 0.42f, widthDp = 46, heightDp = 42, opacity = 0.68f, behavior = KeyBehavior.TAP, iconName = "drop"),
            VirtualKeyButton("k_f5", "F5", KeyEvent.KEYCODE_F5, xFraction = 0.08f, yFraction = 0.28f, widthDp = 46, heightDp = 42, opacity = 0.68f, behavior = KeyBehavior.TAP, iconName = "eye"),
            VirtualKeyButton("k_f1", "HUD", KeyEvent.KEYCODE_F1, xFraction = 0.88f, yFraction = 0.22f, widthDp = 48, heightDp = 38, opacity = 0.62f, behavior = KeyBehavior.TAP, isHideHudAction = true, iconName = "hud")
        )
    )

    fun presetPvp(): GameControlsConfig = GameControlsConfig(
        enabled = true,
        editModeLocked = true,
        unbufferedTouchEnabled = true,
        buttons = listOf(
            VirtualKeyButton("k_q", "Q", KeyEvent.KEYCODE_Q, xFraction = 0.08f, yFraction = 0.36f, widthDp = 46, heightDp = 42, opacity = 0.72f, behavior = KeyBehavior.TAP, iconName = "drop"),
            VirtualKeyButton("k_f5", "F5", KeyEvent.KEYCODE_F5, xFraction = 0.08f, yFraction = 0.22f, widthDp = 46, heightDp = 42, opacity = 0.72f, behavior = KeyBehavior.TAP, iconName = "eye"),
            VirtualKeyButton("k_ctrl", "SPR", KeyEvent.KEYCODE_CTRL_LEFT, xFraction = 0.16f, yFraction = 0.50f, widthDp = 50, heightDp = 42, opacity = 0.72f, toggleMode = true, behavior = KeyBehavior.TOGGLE, iconName = "sprint"),
            VirtualKeyButton("k_shift", "SNK", KeyEvent.KEYCODE_SHIFT_LEFT, xFraction = 0.08f, yFraction = 0.50f, widthDp = 50, heightDp = 42, opacity = 0.72f, toggleMode = true, behavior = KeyBehavior.TOGGLE, iconName = "sneak"),
            VirtualKeyButton("k_1", "1", KeyEvent.KEYCODE_1, xFraction = 0.32f, yFraction = 0.84f, widthDp = 38, heightDp = 36, opacity = 0.65f, behavior = KeyBehavior.TAP),
            VirtualKeyButton("k_2", "2", KeyEvent.KEYCODE_2, xFraction = 0.40f, yFraction = 0.84f, widthDp = 38, heightDp = 36, opacity = 0.65f, behavior = KeyBehavior.TAP),
            VirtualKeyButton("k_3", "3", KeyEvent.KEYCODE_3, xFraction = 0.48f, yFraction = 0.84f, widthDp = 38, heightDp = 36, opacity = 0.65f, behavior = KeyBehavior.TAP),
            VirtualKeyButton("k_tab", "TAB", KeyEvent.KEYCODE_TAB, xFraction = 0.88f, yFraction = 0.22f, widthDp = 48, heightDp = 38, opacity = 0.68f, behavior = KeyBehavior.HOLD),
            VirtualKeyButton("k_f1", "HUD", KeyEvent.KEYCODE_F1, xFraction = 0.88f, yFraction = 0.34f, widthDp = 48, heightDp = 38, opacity = 0.60f, behavior = KeyBehavior.TAP, isHideHudAction = true, iconName = "hud")
        )
    )

    fun presetSurvival(): GameControlsConfig = GameControlsConfig(
        enabled = true,
        editModeLocked = true,
        unbufferedTouchEnabled = false,
        buttons = listOf(
            VirtualKeyButton("k_q", "Q", KeyEvent.KEYCODE_Q, xFraction = 0.08f, yFraction = 0.40f, widthDp = 46, heightDp = 42, opacity = 0.70f, behavior = KeyBehavior.TAP, iconName = "drop"),
            VirtualKeyButton("k_f5", "F5", KeyEvent.KEYCODE_F5, xFraction = 0.08f, yFraction = 0.26f, widthDp = 46, heightDp = 42, opacity = 0.70f, behavior = KeyBehavior.TAP, iconName = "eye"),
            VirtualKeyButton("k_t", "T", KeyEvent.KEYCODE_T, xFraction = 0.88f, yFraction = 0.20f, widthDp = 44, heightDp = 40, opacity = 0.68f, behavior = KeyBehavior.TAP, iconName = "chat"),
            VirtualKeyButton("k_f1", "HUD", KeyEvent.KEYCODE_F1, xFraction = 0.88f, yFraction = 0.33f, widthDp = 48, heightDp = 38, opacity = 0.62f, behavior = KeyBehavior.TAP, isHideHudAction = true, iconName = "hud"),
            VirtualKeyButton("k_esc", "ESC", KeyEvent.KEYCODE_ESCAPE, xFraction = 0.16f, yFraction = 0.26f, widthDp = 46, heightDp = 42, opacity = 0.68f, behavior = KeyBehavior.TAP, iconName = "pause")
        )
    )

    fun presetMiniGames(): GameControlsConfig = GameControlsConfig(
        enabled = true,
        editModeLocked = true,
        unbufferedTouchEnabled = true,
        buttons = listOf(
            VirtualKeyButton("k_space", "JMP", KeyEvent.KEYCODE_SPACE, xFraction = 0.90f, yFraction = 0.66f, widthDp = 52, heightDp = 48, opacity = 0.72f, behavior = KeyBehavior.HOLD, iconName = "jump"),
            VirtualKeyButton("k_ctrl", "SPR", KeyEvent.KEYCODE_CTRL_LEFT, xFraction = 0.08f, yFraction = 0.48f, widthDp = 48, heightDp = 40, opacity = 0.70f, toggleMode = true, behavior = KeyBehavior.TOGGLE, iconName = "sprint"),
            VirtualKeyButton("k_tab", "TAB", KeyEvent.KEYCODE_TAB, xFraction = 0.88f, yFraction = 0.20f, widthDp = 48, heightDp = 36, opacity = 0.65f, behavior = KeyBehavior.HOLD),
            VirtualKeyButton("k_f5", "F5", KeyEvent.KEYCODE_F5, xFraction = 0.08f, yFraction = 0.30f, widthDp = 46, heightDp = 40, opacity = 0.68f, behavior = KeyBehavior.TAP, iconName = "eye"),
            VirtualKeyButton("k_q", "Q", KeyEvent.KEYCODE_Q, xFraction = 0.08f, yFraction = 0.62f, widthDp = 44, heightDp = 40, opacity = 0.68f, behavior = KeyBehavior.TAP, iconName = "drop")
        )
    )

    private fun storeFile(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    private fun backupFile(context: Context): File =
        File(context.applicationContext.filesDir, "$FILE_NAME.bak")

    @Synchronized
    fun load(context: Context): GameControlsConfig {
        val file = storeFile(context)
        val bak = backupFile(context)
        if (!file.exists() && !bak.exists()) {
            val def = presetMinimal()
            save(context, def)
            return def
        }
        fun parse(target: File): GameControlsConfig? {
            if (!target.exists()) return null
            return runCatching {
                val parsed = gson.fromJson(target.readText(StandardCharsets.UTF_8), GameControlsConfig::class.java)
                parsed?.let { sanitize(it) }
            }.getOrNull()
        }
        return parse(file) ?: parse(bak) ?: presetMinimal()
    }

    @Synchronized
    fun save(context: Context, config: GameControlsConfig): GameControlsConfig {
        val clean = sanitize(config.copy(updatedAt = System.currentTimeMillis()))
        val file = storeFile(context)
        val parent = file.parentFile ?: return clean
        parent.mkdirs()
        val payload = gson.toJson(clean)
        val tmp = File(parent, "$FILE_NAME.tmp")
        tmp.writeText(payload, StandardCharsets.UTF_8)
        if (file.exists() && file.length() > 2L) {
            runCatching { file.copyTo(backupFile(context), overwrite = true) }
        }
        if (!tmp.renameTo(file)) {
            file.writeText(payload, StandardCharsets.UTF_8)
            tmp.delete()
        }
        return clean
    }

    @Suppress("USELESS_ELVIS", "SENSELESS_COMPARISON")
    fun sanitize(config: GameControlsConfig): GameControlsConfig {
        val rawButtons = (config.buttons as List<VirtualKeyButton>?) ?: emptyList()
        return GameControlsConfig(
            enabled = config.enabled,
            editModeLocked = config.editModeLocked,
            unbufferedTouchEnabled = config.unbufferedTouchEnabled,
            inputDebugLogEnabled = config.inputDebugLogEnabled,
            buttons = rawButtons.filterNotNull().take(MAX_BUTTONS).map { b ->
                val resolvedBehavior = (b.behavior as KeyBehavior?)
                    ?: if (b.toggleMode) KeyBehavior.TOGGLE else KeyBehavior.HOLD
                val rawId = b.id as String?
                val rawLabel = b.label as String?
                val rawTextColor = b.textColorHex as String?
                val rawBgColor = b.bgColorHex as String?
                val rawBorderColor = b.borderColorHex as String?
                val rawTextAlign = b.textAlign as String?
                val rawIconName = b.iconName as String?
                val rawCombos = b.comboKeyCodes as List<Int>?
                val rawContext = b.context as ButtonContext?
                val rawGroupId = b.groupId as String?
                val rawMacro = b.macroSequence as List<Int>?
                VirtualKeyButton(
                    id = if (rawId.isNullOrBlank()) "btn_${b.keyCode}" else rawId,
                    label = if (rawLabel.isNullOrBlank()) "KEY" else rawLabel.trim().take(12).ifBlank { "KEY" },
                    keyCode = b.keyCode,
                    xFraction = b.xFraction.coerceIn(0f, 1f),
                    yFraction = b.yFraction.coerceIn(0f, 1f),
                    widthDp = b.widthDp.coerceIn(28, 160),
                    heightDp = b.heightDp.coerceIn(26, 120),
                    scale = (if (b.scale <= 0f) 1f else b.scale).coerceIn(0.5f, 2.2f),
                    opacity = b.opacity.coerceIn(0.12f, 1.0f),
                    toggleMode = resolvedBehavior == KeyBehavior.TOGGLE,
                    behavior = resolvedBehavior,
                    repeatIntervalMs = b.repeatIntervalMs.coerceIn(30, 1000),
                    visible = b.visible,
                    locked = b.locked,
                    isHideHudAction = b.isHideHudAction,
                    textColorHex = if (rawTextColor.isNullOrBlank()) "#E8EAEE" else rawTextColor,
                    bgColorHex = if (rawBgColor.isNullOrBlank()) "#14161A" else rawBgColor,
                    borderColorHex = if (rawBorderColor.isNullOrBlank()) "#6E7582" else rawBorderColor,
                    borderWidthDp = b.borderWidthDp.coerceIn(0f, 6f),
                    cornerRadiusDp = b.cornerRadiusDp.coerceIn(0, 36),
                    textSizeSp = (if (b.textSizeSp <= 0f) 10.5f else b.textSizeSp).coerceIn(7f, 24f),
                    showText = b.showText,
                    textAlign = if (rawTextAlign.isNullOrBlank()) "CENTER" else rawTextAlign,
                    iconName = rawIconName.orEmpty(),
                    comboKeyCodes = rawCombos?.distinct()?.take(4) ?: emptyList(),
                    context = rawContext ?: ButtonContext.ALL,
                    passThrough = b.passThrough,
                    groupId = rawGroupId.orEmpty().trim().take(20),
                    isDrawerToggle = b.isDrawerToggle,
                    macroSequence = rawMacro?.take(8) ?: emptyList()
                )
            },
            updatedAt = if (config.updatedAt <= 0L) System.currentTimeMillis() else config.updatedAt
        )
    }

    fun encodeJson(config: GameControlsConfig): String = gson.toJson(sanitize(config))
    fun decodeJson(raw: String): GameControlsConfig = sanitize(gson.fromJson(raw, GameControlsConfig::class.java))
}
