package com.bedrockcraft.launcher.feature.versions

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import com.bedrockcraft.launcher.core.common.AppearanceStore
import com.bedrockcraft.launcher.core.common.GameControlsStore
import com.bedrockcraft.launcher.core.model.AppearanceProfile
import com.bedrockcraft.launcher.core.model.BackgroundScaleMode
import com.bedrockcraft.launcher.core.model.GameControlsConfig
import com.bedrockcraft.launcher.core.model.HudAnchor
import com.bedrockcraft.launcher.core.model.HudFontFamily
import com.bedrockcraft.launcher.core.model.HudShapeType
import com.bedrockcraft.launcher.core.model.HudWidgetConfig
import com.bedrockcraft.launcher.core.model.HudWidgetStyle
import com.bedrockcraft.launcher.core.model.HudWidgetType
import com.bedrockcraft.launcher.core.model.KeyBehavior
import com.bedrockcraft.launcher.core.model.VirtualKeyButton
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * In-window game menu, custom HUD/media renderer, and real virtual keyboard controller
 * for Кукурузный Лаунчер (BedrockCraftLauncher).
 * - Attached directly to `MinecraftHostActivity`'s `android.R.id.content` FrameLayout
 *   (zero `TYPE_APPLICATION_OVERLAY`, zero `SYSTEM_ALERT_WINDOW`).
 * - Supports Images, Video playback (volume/loop/mute/trim/pause), Tap/Hold/Toggle/Repeat keys,
 *   multi-key combos, anti-stuck key release on pause/menu/detach, and drag-to-move edit modes.
 */
class InGameMenuLayer(
    private val activity: Activity,
    private val versionLabel: String
) {
    companion object {
        private const val TAG = "BclInGameMenu"
        private const val PREFS_NAME = "bcl_ingame_menu_v1"
        private const val KEY_X_FRACTION = "btn_x_fraction"
        private const val KEY_Y_FRACTION = "btn_y_fraction"
        private const val KEY_SIZE_DP = "btn_size_dp"
        private const val KEY_OPACITY = "btn_opacity"

        private const val DEFAULT_X = 0.96f
        private const val DEFAULT_Y = 0.06f
        private const val DEFAULT_SIZE_DP = 38
        private const val MIN_SIZE_DP = 32
        private const val MAX_SIZE_DP = 68
        private const val DEFAULT_OPACITY = 0.85f
        private const val MIN_OPACITY = 0.25f

        private const val DRAG_THRESHOLD_DP = 10f
        private const val TAP_MAX_MS = 350L

        private const val VOICE_SERVICE_CLASS = "com.bedrockcraft.launcher.feature.voice.VoiceForegroundService"
        private const val VOICE_ACTION_TOGGLE_MUTE = "com.bedrockcraft.voice.TOGGLE_MUTE"
        private const val VOICE_ACTION_TOGGLE_OVERLAY = "com.bedrockcraft.voice.TOGGLE_OVERLAY"
        private const val VOICE_ACTION_STOP = "com.bedrockcraft.voice.STOP"
        private const val VOICE_EXTRA_SHOW_OVERLAY = "show_overlay"

        private const val AUTHOR_HANDLE = "SeamedCorn17140"
        private const val AUTHOR_TG_NAME = "Рюсэй Канэко"
        private const val AUTHOR_TG_USERNAME = "@SeamedCorn17140"

        private const val CTRL_LOG_TAG = "BclCtrlInput"
        private const val TAP_HOLD_MS = 45L

        // Flat dark neutral palette (zero neon, zero glow, single restrained accent #D49B35)
        private const val COLOR_BACKDROP = 0x5A000000.toInt()
        private const val COLOR_PANEL_BG = 0xF517191C.toInt()
        private const val COLOR_HEADER_BG = 0xFF0F1012.toInt()
        private const val COLOR_SIDEBAR_BG = 0xFF0F1012.toInt()
        private const val COLOR_SURFACE_BTN = 0xFF202328.toInt()
        private const val COLOR_SURFACE_ACTIVE = 0xFF202328.toInt()
        private const val COLOR_DIVIDER = 0xFF24272D.toInt()
        private const val COLOR_BORDER = 0xFF2C3037.toInt()
        private const val COLOR_BORDER_STRONG = 0xFF2C3037.toInt()
        private const val COLOR_TEXT_MAIN = 0xFFE8EAED.toInt()
        private const val COLOR_TEXT_SUB = 0xFF9AA0A6.toInt()
        private const val COLOR_TEXT_DIM = 0xFF6E747E.toInt()
        private const val COLOR_ACCENT = 0xFFD49B35.toInt()
        private const val COLOR_ACCENT_TEXT = 0xFF12100A.toInt()
        private const val COLOR_MC_GREEN = 0xFFD49B35.toInt()
        private const val COLOR_MC_GREEN_LIGHT = 0xFFD49B35.toInt()
        private const val COLOR_SUCCESS = 0xFF4FA36B.toInt()
        private const val COLOR_AMBER = 0xFFC9923B.toInt()
        private const val COLOR_DANGER = 0xFFC95B5B.toInt()
        private const val COLOR_FAB_BG = 0xE617191C.toInt()
    }

    private enum class MenuTab {
        HUD,
        BUTTONS,
        IMAGES,
        VIDEOS,
        WIDGETS,
        VOICE,
        SETTINGS
    }

    private sealed class DetailPage {
        data object HudProfiles : DetailPage()
        data class HudWidgetSettings(val widgetId: String, val backTab: MenuTab) : DetailPage()
        data object FeatureFps : DetailPage()
        data object FeatureCps : DetailPage()
        data object FeatureTimer : DetailPage()
        data object FeatureClock : DetailPage()
        data class FeatureHookInfo(val type: HudWidgetType) : DetailPage()
        data object MenuButtonSettings : DetailPage()
        data object KeyPresets : DetailPage()
        data object KeyList : DetailPage()
        data class KeySettings(val keyId: String) : DetailPage()
        data object About : DetailPage()
    }

    private enum class IconKind {
        HUD,
        BUTTONS,
        IMAGES,
        VIDEOS,
        WIDGETS,
        VOICE,
        SETTINGS,
        CLOSE,
        BACK,
        CHEVRON,
        MOVE
    }

    private data class ActiveVideoEntry(
        val widgetId: String,
        val player: MediaPlayer,
        val startMs: Long,
        val endMs: Long
    )

    private val prefs by lazy {
        activity.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val appVersionName: String by lazy {
        runCatching {
            activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "3.5.0" }
    }
    private val handler = Handler(Looper.getMainLooper())
    private val density: Float
        get() = activity.resources.displayMetrics.density

    private val isRu: Boolean
        get() {
            val appLang = runCatching { AppCompatDelegate.getApplicationLocales().get(0)?.language }.getOrNull()
            val cfgLang = runCatching { activity.resources.configuration.locales.get(0)?.language }.getOrNull()
            val resolved = (appLang?.takeIf { it.isNotBlank() }
                ?: cfgLang?.takeIf { it.isNotBlank() }
                ?: Locale.getDefault().language)
            return resolved.equals("ru", ignoreCase = true)
        }

    private fun tr(ru: String, en: String): String = if (isRu) ru else en

    private var rootLayer: FrameLayout? = null
    private var hudLayer: FrameLayout? = null
    private var keysLayer: FrameLayout? = null
    private var menuButton: MenuFabView? = null
    private var editBanner: LinearLayout? = null
    private var editBannerText: TextView? = null
    private var panelBackdrop: FrameLayout? = null
    private var panelShell: LinearLayout? = null
    private var panelBodyHost: LinearLayout? = null

    private var selectedTab: MenuTab = MenuTab.HUD
    private var detailPage: DetailPage? = null
    private var lastUseTopTabs: Boolean? = null
    private var voiceFeedbackText: String? = null
    private var voiceOverlayRequested: Boolean = false

    private val liveFpsViews = mutableListOf<TextView>()
    private val liveCpsViews = mutableListOf<TextView>()
    private val liveClicksViews = mutableListOf<TextView>()
    private val liveTimerViews = mutableListOf<TextView>()
    private val liveClockViews = mutableListOf<TextView>()

    private var isAttached = false
    var isPanelOpen: Boolean = false
        private set

    private var activeProfile: AppearanceProfile = AppearanceStore.presetMinimal()
    private var controlsConfig: GameControlsConfig = GameControlsStore.presetMinimal()
    private var keysEditMode: Boolean = false
    private var hudEditMode: Boolean = false

    // Real key state tracking (prevents stuck keys on pause/detach/menu open/focus loss)
    val isInputDebugLogEnabled: Boolean
        get() = controlsConfig.inputDebugLogEnabled
    private val toggledKeys = mutableSetOf<String>() // button IDs latched in TOGGLE mode
    private val heldKeyCodes = mutableMapOf<String, List<Int>>() // button ID -> dispatched DOWN keyCodes
    private val activeKeyCounts = mutableMapOf<Int, Int>() // keyCode -> concurrent hold count (for metaState + anti-stuck)
    private val keyDownTimes = mutableMapOf<Int, Long>() // keyCode -> original ACTION_DOWN uptimeMillis
    private val pendingTapReleases = mutableSetOf<Runnable>()
    private val repeatRunnables = mutableMapOf<String, Runnable>()
    private val drawerOpenGroups = mutableSetOf<String>() // expanded drawer groupIds

    private class DynamicHudEntry(val config: HudWidgetConfig, val view: TextView, var lastUpdateMs: Long = 0L)
    private val dynamicTextViews = mutableListOf<DynamicHudEntry>()
    private val activePlayers = mutableListOf<ActiveVideoEntry>()
    private val clockFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    // Real metrics
    private var frameCount = 0
    private var lastFpsSampleMs = 0L
    private var measuredFps = 0
    private val clickTimestamps = ArrayDeque<Long>()
    private var maxCps = 0
    private var totalClicks = 0L
    private var timerRunning = true
    private var timerElapsedBaseMs = 0L
    private var timerStartedAtMs = SystemClock.uptimeMillis()

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttached) return
            frameCount++
            val now = SystemClock.uptimeMillis()
            if (lastFpsSampleMs == 0L) {
                lastFpsSampleMs = now
            } else if (now - lastFpsSampleMs >= 500L) {
                measuredFps = ((frameCount * 1000f) / (now - lastFpsSampleMs)).roundToInt()
                frameCount = 0
                lastFpsSampleMs = now
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private val hudTickRunnable = object : Runnable {
        override fun run() {
            if (!isAttached) return
            updateDynamicHudTexts()
            val hudVisible = hudLayer?.visibility == View.VISIBLE
            for (entry in activePlayers) {
                runCatching {
                    val mp = entry.player
                    if (!hudVisible) {
                        if (mp.isPlaying) mp.pause()
                    } else if (entry.endMs > entry.startMs && entry.endMs > 0L && mp.isPlaying && mp.currentPosition >= entry.endMs) {
                        mp.seekTo(entry.startMs.toInt().coerceAtLeast(0))
                    }
                }
            }
            handler.postDelayed(this, 200L)
        }
    }

    // Safe cutout insets
    private var safeLeft = 0
    private var safeTop = 0
    private var safeRight = 0
    private var safeBottom = 0

    // Saved corner button prefs
    private var xFraction = DEFAULT_X
    private var yFraction = DEFAULT_Y
    private var sizeDp = DEFAULT_SIZE_DP
    private var btnOpacity = DEFAULT_OPACITY

    // Drag gesture state for menu button
    private var downRawX = 0f
    private var downRawY = 0f
    private var startBtnX = 0f
    private var startBtnY = 0f
    private var downTimeMs = 0L
    private var isDragging = false

    private val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        applyButtonBounds()
        layoutHudWidgets()
        layoutVirtualKeys()
        if (isPanelOpen) applyPanelDimensions()
    }

    fun attach() {
        if (isAttached || activity.isFinishing || activity.isDestroyed) return
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return

        content.post {
            if (isAttached || activity.isFinishing || activity.isDestroyed) return@post
            runCatching {
                loadPrefs()
                activeProfile = AppearanceStore.getActive(activity.applicationContext)
                controlsConfig = GameControlsStore.load(activity.applicationContext)
                buildViews(content)
                isAttached = true
                rebuildHudWidgets()
                rebuildVirtualKeys()
                updateEditBanner()
                startLoops()
                LaunchSession.log(
                    "ingame_menu",
                    "attached_hud=${activeProfile.hudWidgets.count { it.enabled }}_keys=${controlsConfig.buttons.size}"
                )
            }.onFailure { err ->
                Log.e(TAG, "Failed to attach in-game menu layer", err)
            }
        }
    }

    fun maybeRequestUnbufferedTouch(event: MotionEvent) {
        if (!controlsConfig.unbufferedTouchEnabled) return
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            runCatching { activity.window?.decorView?.requestUnbufferedDispatch(event) }
        }
    }

    fun onGameTouchEvent(event: MotionEvent) {
        if (!isAttached || isPanelOpen || hudEditMode || keysEditMode) return
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            val now = SystemClock.uptimeMillis()
            clickTimestamps.addLast(now)
            totalClicks++
            while (clickTimestamps.isNotEmpty() && now - clickTimestamps.first() > 1000L) {
                clickTimestamps.removeFirst()
            }
            if (clickTimestamps.size > maxCps) maxCps = clickTimestamps.size
        }
    }

    fun onResume() {
        if (!isAttached) {
            attach()
            return
        }
        runCatching {
            activeProfile = AppearanceStore.getActive(activity.applicationContext)
            controlsConfig = GameControlsStore.load(activity.applicationContext)
            rebuildHudWidgets()
            rebuildVirtualKeys()
            updateEditBanner()
            resumeVisibleVideos()
            startLoops()
            rootLayer?.post {
                rootLayer?.bringToFront()
                applyButtonBounds()
                layoutHudWidgets()
                layoutVirtualKeys()
                if (isPanelOpen) {
                    applyPanelDimensions()
                    renderPanel()
                }
            }
        }
    }

    fun onPause() {
        releaseAllActiveKeys()
        handler.removeCallbacks(hudTickRunnable)
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        activePlayers.forEach { entry -> runCatching { if (entry.player.isPlaying) entry.player.pause() } }
    }

    fun onWindowFocusChanged(hasFocus: Boolean) {
        if (!hasFocus) {
            releaseAllActiveKeys()
        }
    }

    fun closePanel(): Boolean {
        if (!isPanelOpen) return false
        isPanelOpen = false
        panelBackdrop?.visibility = View.GONE
        menuButton?.setActive(false)
        return true
    }

    fun togglePanel() {
        if (isPanelOpen) {
            closePanel()
        } else {
            releaseAllActiveKeys()
            if (hudEditMode || keysEditMode) {
                exitEditModes()
            }
            isPanelOpen = true
            voiceFeedbackText = null
            applyPanelDimensions()
            renderPanel()
            panelBackdrop?.visibility = View.VISIBLE
            panelBackdrop?.bringToFront()
            menuButton?.setActive(true)
        }
    }

    fun detach() {
        releaseAllActiveKeys()
        onPause()
        releaseVideoPlayers()
        liveFpsViews.clear()
        liveCpsViews.clear()
        liveClicksViews.clear()
        liveTimerViews.clear()
        liveClockViews.clear()
        dynamicTextViews.clear()
        runCatching {
            rootLayer?.removeOnLayoutChangeListener(layoutListener)
            (rootLayer?.parent as? ViewGroup)?.removeView(rootLayer)
        }
        rootLayer = null
        hudLayer = null
        keysLayer = null
        menuButton = null
        editBanner = null
        editBannerText = null
        panelBackdrop = null
        panelShell = null
        panelBodyHost = null
        lastUseTopTabs = null
        isAttached = false
        isPanelOpen = false
        hudEditMode = false
        keysEditMode = false
    }

    private fun startLoops() {
        handler.removeCallbacks(hudTickRunnable)
        handler.post(hudTickRunnable)
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun resumeVisibleVideos() {
        if (hudLayer?.visibility != View.VISIBLE) return
        activePlayers.forEach { entry ->
            val w = activeProfile.hudWidgets.firstOrNull { it.id == entry.widgetId }
            if (w != null && w.enabled && w.mediaPlaying) {
                runCatching { entry.player.start() }
            }
        }
    }

    private fun releaseVideoPlayers() {
        activePlayers.forEach { entry -> runCatching { entry.player.stop(); entry.player.release() } }
        activePlayers.clear()
    }

    private fun releaseAllActiveKeys() {
        repeatRunnables.values.forEach { handler.removeCallbacks(it) }
        repeatRunnables.clear()
        val pendingCopy = pendingTapReleases.toList()
        pendingTapReleases.clear()
        pendingCopy.forEach { handler.removeCallbacks(it) }
        val toRelease = LinkedHashSet<Int>()
        heldKeyCodes.values.forEach { codes -> toRelease.addAll(codes.asReversed()) }
        toRelease.addAll(activeKeyCounts.keys)
        heldKeyCodes.clear()
        activeKeyCounts.clear()
        toRelease.forEach { code ->
            dispatchVirtualInput(code, KeyEvent.ACTION_UP, fromUi = "releaseAll")
        }
        keyDownTimes.clear()
        if (toggledKeys.isNotEmpty()) {
            val layer = keysLayer
            toggledKeys.clear()
            if (layer != null) {
                for (i in 0 until layer.childCount) {
                    val v = layer.getChildAt(i)
                    val cfg = v.tag as? VirtualKeyButton ?: continue
                    if (cfg.resolvedBehavior() == KeyBehavior.TOGGLE) {
                        v.background = keycapDrawable(cfg, active = false)
                    }
                }
            }
        }
    }

    private fun loadPrefs() {
        xFraction = prefs.getFloat(KEY_X_FRACTION, DEFAULT_X).coerceIn(0f, 1f)
        yFraction = prefs.getFloat(KEY_Y_FRACTION, DEFAULT_Y).coerceIn(0f, 1f)
        sizeDp = prefs.getInt(KEY_SIZE_DP, DEFAULT_SIZE_DP).coerceIn(MIN_SIZE_DP, MAX_SIZE_DP)
        btnOpacity = prefs.getFloat(KEY_OPACITY, DEFAULT_OPACITY).coerceIn(MIN_OPACITY, 1f)
    }

    private fun savePrefs() {
        prefs.edit()
            .putFloat(KEY_X_FRACTION, xFraction)
            .putFloat(KEY_Y_FRACTION, yFraction)
            .putInt(KEY_SIZE_DP, sizeDp)
            .putFloat(KEY_OPACITY, btnOpacity)
            .apply()
    }

    private fun exitEditModes() {
        val hadHud = hudEditMode
        val hadKeys = keysEditMode
        hudEditMode = false
        keysEditMode = false
        if (hadHud) rebuildHudWidgets()
        if (hadKeys) rebuildVirtualKeys()
        updateEditBanner()
    }

    private fun buildViews(content: ViewGroup) {
        val root = FrameLayout(activity).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
        }

        root.setOnApplyWindowInsetsListener { v, insets ->
            val pad = dp(6)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val cutout = insets.displayCutout
                safeLeft = (cutout?.safeInsetLeft ?: 0) + pad
                safeTop = (cutout?.safeInsetTop ?: 0) + pad
                safeRight = (cutout?.safeInsetRight ?: 0) + pad
                safeBottom = (cutout?.safeInsetBottom ?: 0) + pad
            } else {
                safeLeft = pad; safeTop = pad; safeRight = pad; safeBottom = pad
            }
            v.post {
                applyButtonBounds()
                layoutHudWidgets()
                layoutVirtualKeys()
                if (isPanelOpen) applyPanelDimensions()
            }
            insets
        }
        root.addOnLayoutChangeListener(layoutListener)

        val hud = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = false
            isFocusable = false
        }

        val keys = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = false
            isFocusable = false
            isMotionEventSplittingEnabled = true
        }

        val fab = MenuFabView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
            alpha = btnOpacity
            contentDescription = "Кукурузный Лаунчер"
            setOnTouchListener { v, event -> handleButtonTouch(v, event) }
        }

        val banner = buildEditBanner()

        val backdrop = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(COLOR_BACKDROP)
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            setOnClickListener { closePanel() }
        }

        val shell = buildPanelShell()
        backdrop.addView(shell, FrameLayout.LayoutParams(dp(490), dp(310), Gravity.CENTER))

        root.addView(hud)
        root.addView(keys)
        root.addView(banner)
        root.addView(fab)
        root.addView(backdrop)
        content.addView(root)

        rootLayer = root
        hudLayer = hud
        keysLayer = keys
        menuButton = fab
        editBanner = banner
        panelBackdrop = backdrop
        panelShell = shell

        root.requestApplyInsets()
        root.post {
            applyButtonBounds()
            layoutHudWidgets()
            layoutVirtualKeys()
        }
    }

    private fun buildEditBanner(): LinearLayout {
        val bar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = rectDrawable(COLOR_PANEL_BG, COLOR_AMBER, 1f, 10f)
            setPadding(dp(12), dp(6), dp(8), dp(6))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = dp(8) }
            isClickable = true
        }
        val label = TextView(activity).apply {
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(10) }
        }
        editBannerText = label
        val doneBtn = makeFlatButton(tr("Готово", "Done"), primary = true) {
            exitEditModes()
        }.apply {
            setPadding(dp(10), dp(4), dp(10), dp(4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(26))
        }
        bar.addView(label)
        bar.addView(doneBtn)
        return bar
    }

    private fun updateEditBanner() {
        val bar = editBanner ?: return
        (bar.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.topMargin = (safeTop + dp(2)).coerceAtLeast(dp(8))
            bar.layoutParams = it
        }
        when {
            hudEditMode -> {
                editBannerText?.text = tr("Перетащите HUD (заблокированные фиксированы)", "Drag HUD (locked items stay fixed)")
                bar.visibility = View.VISIBLE
                bar.bringToFront()
            }
            keysEditMode -> {
                editBannerText?.text = tr("Перетащите кнопки", "Drag buttons")
                bar.visibility = View.VISIBLE
                bar.bringToFront()
            }
            else -> bar.visibility = View.GONE
        }
    }

    // -------------------------------------------------------------------------
    // Panel shell & responsive 7-section layout
    // -------------------------------------------------------------------------

    private fun buildPanelShell(): LinearLayout {
        val shell = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = rectDrawable(COLOR_PANEL_BG, COLOR_BORDER, 1f, 10f)
            isClickable = true
            isFocusable = true
        }

        val topBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COLOR_HEADER_BG)
            setPadding(dp(12), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36))
        }

        val brandText = TextView(activity).apply {
            text = "Кукурузный Лаунчер"
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val sep = TextView(activity).apply {
            text = "|"
            setTextColor(COLOR_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(6), 0, dp(6), 0)
            isSingleLine = true
        }
        val versionText = TextView(activity).apply {
            text = "MC $versionLabel"
            setTextColor(COLOR_TEXT_SUB)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.MONOSPACE
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
            contentDescription = tr("Закрыть", "Close")
            addView(MenuIconView(activity, IconKind.CLOSE, COLOR_TEXT_SUB), FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                closePanel()
            }
        }
        topBar.addView(brandText)
        topBar.addView(sep)
        topBar.addView(versionText)
        topBar.addView(closeBtn)

        shell.addView(topBar)
        shell.addView(hairlineHorizontal(COLOR_BORDER))

        val bodyHost = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        panelBodyHost = bodyHost
        shell.addView(bodyHost)
        return shell
    }

    private fun currentPanelSpec(): InGameMenuMetrics.PanelSpec {
        val dm = activity.resources.displayMetrics
        val rootW = rootLayer?.width?.takeIf { it > 0 } ?: dm.widthPixels
        val rootH = rootLayer?.height?.takeIf { it > 0 } ?: dm.heightPixels
        val usableW = (rootW - safeLeft - safeRight).coerceAtLeast(dp(260))
        val usableH = (rootH - safeTop - safeBottom).coerceAtLeast(dp(220))
        return InGameMenuMetrics.computePanelSpec(usableW, usableH, density)
    }

    private fun applyPanelDimensions() {
        val shell = panelShell ?: return
        val spec = currentPanelSpec()
        val lp = (shell.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(spec.widthPx, spec.heightPx, Gravity.CENTER)
        if (lp.width != spec.widthPx || lp.height != spec.heightPx) {
            lp.width = spec.widthPx
            lp.height = spec.heightPx
            lp.gravity = Gravity.CENTER
            shell.layoutParams = lp
        }
        if (lastUseTopTabs != spec.useTopTabs) renderPanel()
    }

    private fun renderPanel() {
        val host = panelBodyHost ?: return
        val spec = currentPanelSpec()
        lastUseTopTabs = spec.useTopTabs

        liveFpsViews.clear()
        liveCpsViews.clear()
        liveClicksViews.clear()
        liveTimerViews.clear()
        liveClockViews.clear()

        host.removeAllViews()
        host.orientation = if (spec.useTopTabs) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL

        if (spec.useTopTabs) {
            host.addView(buildTopTabStrip())
            host.addView(hairlineHorizontal(COLOR_BORDER))
        } else {
            host.addView(buildSidebar(spec.sidebarWidthPx))
            host.addView(hairlineVertical(COLOR_BORDER))
        }

        val scroll = ScrollView(activity).apply {
            layoutParams = if (spec.useTopTabs) {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            } else {
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            }
            isVerticalScrollBarEnabled = true
        }
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(0, 0, 0, dp(6))
        }
        scroll.addView(column)
        host.addView(scroll)

        populateContent(column)
        updateDynamicHudTexts()
    }

    private fun tabLabel(tab: MenuTab): String = when (tab) {
        MenuTab.HUD -> "HUD"
        MenuTab.BUTTONS -> tr("Кнопки", "Buttons")
        MenuTab.IMAGES -> tr("Изображения", "Images")
        MenuTab.VIDEOS -> tr("Видео", "Videos")
        MenuTab.WIDGETS -> tr("Виджеты", "Widgets")
        MenuTab.VOICE -> "Voice Chat"
        MenuTab.SETTINGS -> tr("Настройки", "Settings")
    }

    private fun tabIcon(tab: MenuTab): IconKind = when (tab) {
        MenuTab.HUD -> IconKind.HUD
        MenuTab.BUTTONS -> IconKind.BUTTONS
        MenuTab.IMAGES -> IconKind.IMAGES
        MenuTab.VIDEOS -> IconKind.VIDEOS
        MenuTab.WIDGETS -> IconKind.WIDGETS
        MenuTab.VOICE -> IconKind.VOICE
        MenuTab.SETTINGS -> IconKind.SETTINGS
    }

    private fun buildSidebar(widthPx: Int): ScrollView {
        val scroll = ScrollView(activity).apply {
            setBackgroundColor(COLOR_SIDEBAR_BG)
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(widthPx, LinearLayout.LayoutParams.MATCH_PARENT)
        }
        val rail = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        for (tab in MenuTab.entries) {
            val active = selectedTab == tab
            val item = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(if (active) COLOR_SURFACE_ACTIVE else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(33))
                isClickable = true
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    selectedTab = tab
                    detailPage = null
                    voiceFeedbackText = null
                    renderPanel()
                }
            }
            item.addView(View(activity).apply {
                setBackgroundColor(if (active) COLOR_MC_GREEN_LIGHT else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(dp(3), LinearLayout.LayoutParams.MATCH_PARENT)
            })
            item.addView(MenuIconView(activity, tabIcon(tab), if (active) COLOR_TEXT_MAIN else COLOR_TEXT_SUB), LinearLayout.LayoutParams(dp(13), dp(13)).apply {
                marginStart = dp(9); marginEnd = dp(8)
            })
            item.addView(TextView(activity).apply {
                text = tabLabel(tab)
                setTextColor(if (active) COLOR_TEXT_MAIN else COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            })
            rail.addView(item)
        }
        scroll.addView(rail)
        return scroll
    }

    private fun buildTopTabStrip(): HorizontalScrollView {
        val hsv = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(COLOR_SIDEBAR_BG)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(34))
        }
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        for (tab in MenuTab.entries) {
            val active = selectedTab == tab
            val tabBox = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundColor(if (active) COLOR_SURFACE_ACTIVE else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34))
                isClickable = true
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    selectedTab = tab
                    detailPage = null
                    voiceFeedbackText = null
                    renderPanel()
                }
            }
            val inner = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(9), 0, dp(9), 0)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 0, 1f)
            }
            inner.addView(MenuIconView(activity, tabIcon(tab), if (active) COLOR_TEXT_MAIN else COLOR_TEXT_SUB), LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(5) })
            inner.addView(TextView(activity).apply {
                text = tabLabel(tab)
                setTextColor(if (active) COLOR_TEXT_MAIN else COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                isSingleLine = true
            })
            tabBox.addView(inner)
            tabBox.addView(View(activity).apply {
                setBackgroundColor(if (active) COLOR_MC_GREEN_LIGHT else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2))
            })
            row.addView(tabBox)
        }
        hsv.addView(row)
        return hsv
    }

    // -------------------------------------------------------------------------
    // Content routing
    // -------------------------------------------------------------------------

    private fun populateContent(col: LinearLayout) {
        val page = detailPage
        if (page != null) {
            when (page) {
                is DetailPage.HudProfiles -> buildHudProfilesDetail(col)
                is DetailPage.HudWidgetSettings -> buildHudWidgetSettingsDetail(col, page.widgetId, page.backTab)
                is DetailPage.FeatureFps -> buildFeatureFpsDetail(col)
                is DetailPage.FeatureCps -> buildFeatureCpsDetail(col)
                is DetailPage.FeatureTimer -> buildFeatureTimerDetail(col)
                is DetailPage.FeatureClock -> buildFeatureClockDetail(col)
                is DetailPage.FeatureHookInfo -> buildFeatureHookDetail(col, page.type)
                is DetailPage.MenuButtonSettings -> buildMenuButtonDetail(col)
                is DetailPage.KeyPresets -> buildKeyPresetsDetail(col)
                is DetailPage.KeyList -> buildKeyListDetail(col)
                is DetailPage.KeySettings -> buildKeySettingsDetail(col, page.keyId)
                is DetailPage.About -> buildAboutDetail(col)
            }
            return
        }

        when (selectedTab) {
            MenuTab.HUD -> buildHudTab(col)
            MenuTab.BUTTONS -> buildButtonsTab(col)
            MenuTab.IMAGES -> buildMediaTab(col, isVideo = false)
            MenuTab.VIDEOS -> buildMediaTab(col, isVideo = true)
            MenuTab.WIDGETS -> buildWidgetsTab(col)
            MenuTab.VOICE -> buildVoiceTab(col)
            MenuTab.SETTINGS -> buildSettingsTab(col)
        }
    }

    // --- 1. HUD --------------------------------------------------------------

    private fun buildHudTab(col: LinearLayout) {
        addSectionHeader(col, "HUD")

        addToggleRow(col, tr("HUD в игре", "In-game HUD"), tr("Показать или скрыть все слои", "Show or hide all HUD layers"), activeProfile.showInGameHud) {
            activeProfile = activeProfile.copy(showInGameHud = !activeProfile.showInGameHud)
            AppearanceStore.saveProfile(activity.applicationContext, activeProfile)
            rebuildHudWidgets()
            renderPanel()
        }

        val enabledCount = activeProfile.hudWidgets.count { it.enabled }
        addActionRow(
            col,
            title = tr("Расположение элементов", "Edit layout"),
            subtitle = tr("Перетаскивание любых элементов прямо в игре", "Drag unlocked elements anywhere on screen"),
            trailingIcon = IconKind.MOVE,
            enabled = activeProfile.showInGameHud && enabledCount > 0
        ) {
            hudEditMode = true
            keysEditMode = false
            closePanel()
            rebuildHudWidgets()
            updateEditBanner()
        }

        addNavRow(col, tr("Профиль HUD", "HUD profile"), activeProfile.name) {
            detailPage = DetailPage.HudProfiles
            renderPanel()
        }

        addActionRow(
            col,
            title = tr("Открыть полный редактор", "Open full HUD editor"),
            subtitle = tr("Слои, импорт фото/видео, каталог клавиш", "Layers, gallery media & key catalog")
        ) { openLauncher() }
    }

    private fun buildHudProfilesDetail(col: LinearLayout) {
        addBackHeader(col, tr("Профиль HUD", "HUD profile"))
        val profiles = AppearanceStore.loadAll(activity.applicationContext)
        for (prof in profiles) {
            val isCurrent = prof.id == activeProfile.id
            addRowContainer(col, onClick = {
                if (!isCurrent) {
                    AppearanceStore.setActive(activity.applicationContext, prof.id)
                    activeProfile = AppearanceStore.getActive(activity.applicationContext)
                    controlsConfig = GameControlsStore.load(activity.applicationContext)
                    toggledKeys.clear()
                    releaseAllActiveKeys()
                    rebuildHudWidgets()
                    rebuildVirtualKeys()
                }
                detailPage = null
                renderPanel()
            }) {
                val info = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                info.addView(rowTitleText(prof.name, bold = isCurrent))
                val keyCnt = prof.virtualControls?.buttons?.size ?: controlsConfig.buttons.size
                info.addView(rowSubtitleText(tr("Элементов: ${prof.hudWidgets.size} · Кнопок: $keyCnt", "Elements: ${prof.hudWidgets.size} · Keys: $keyCnt")))
                addView(info)
                addView(makeStatusTag(if (isCurrent) tr("АКТИВЕН", "ACTIVE") else tr("ВЫБРАТЬ", "SELECT"), isCurrent))
            }
        }
    }

    // --- 2. Buttons ----------------------------------------------------------

    private fun buildButtonsTab(col: LinearLayout) {
        addSectionHeader(col, tr("Кнопки", "Buttons"))

        addToggleRow(col, tr("Виртуальные кнопки", "Virtual buttons"), tr("Передают KeyEvent прямо в окно игры", "Dispatches real KeyEvents to game"), controlsConfig.enabled) {
            val next = !controlsConfig.enabled
            releaseAllActiveKeys()
            controlsConfig = GameControlsStore.save(activity.applicationContext, controlsConfig.copy(enabled = next))
            AppearanceStore.syncControlsToActiveProfile(activity.applicationContext, controlsConfig)
            if (!next) keysEditMode = false
            rebuildVirtualKeys()
            updateEditBanner()
            renderPanel()
        }

        addActionRow(
            col,
            title = tr("Переместить кнопки", "Move buttons"),
            subtitle = tr("Заблокированные кнопки остаются на месте", "Locked buttons stay fixed"),
            trailingIcon = IconKind.MOVE,
            enabled = controlsConfig.enabled
        ) {
            keysEditMode = true
            hudEditMode = false
            closePanel()
            rebuildVirtualKeys()
            updateEditBanner()
        }

        addToggleRow(col, tr("Сырой ввод (Unbuffered)", "Unbuffered touch"), tr("Меньше задержка касаний", "Lower touch latency"), controlsConfig.unbufferedTouchEnabled) {
            controlsConfig = GameControlsStore.save(activity.applicationContext, controlsConfig.copy(unbufferedTouchEnabled = !controlsConfig.unbufferedTouchEnabled))
            AppearanceStore.syncControlsToActiveProfile(activity.applicationContext, controlsConfig)
            renderPanel()
        }

        addToggleRow(
            col,
            tr("Лог ввода (logcat)", "Input debug log"),
            tr("Тег BclCtrlInput: CTRL_UI -> DISPATCH -> NATIVE", "Tag BclCtrlInput: CTRL_UI -> DISPATCH -> NATIVE"),
            controlsConfig.inputDebugLogEnabled
        ) {
            controlsConfig = GameControlsStore.save(activity.applicationContext, controlsConfig.copy(inputDebugLogEnabled = !controlsConfig.inputDebugLogEnabled))
            AppearanceStore.syncControlsToActiveProfile(activity.applicationContext, controlsConfig)
            renderPanel()
        }

        addNavRow(col, tr("Пресеты раскладки", "Layout presets"), "${controlsConfig.buttons.size}") {
            detailPage = DetailPage.KeyPresets
            renderPanel()
        }

        val vis = controlsConfig.buttons.count { it.visible }
        addNavRow(col, tr("Список кнопок", "Buttons list"), "$vis / ${controlsConfig.buttons.size}") {
            detailPage = DetailPage.KeyList
            renderPanel()
        }

        addActionRow(
            col,
            title = tr("Добавить кнопку (Space)", "Quick-add button (Space)"),
            subtitle = tr("Текущее кол-во: ${controlsConfig.buttons.size} (без лимита 9; тех. порог ${GameControlsStore.MAX_BUTTONS})", "Current: ${controlsConfig.buttons.size} (safety cap ${GameControlsStore.MAX_BUTTONS})"),
            enabled = controlsConfig.buttons.size < GameControlsStore.MAX_BUTTONS
        ) {
            val idx = controlsConfig.buttons.size + 1
            val newBtn = VirtualKeyButton(
                id = "k_quick_${SystemClock.uptimeMillis()}_$idx",
                label = "K$idx",
                keyCode = KeyEvent.KEYCODE_SPACE,
                xFraction = (0.15f + (idx % 6) * 0.12f).coerceIn(0.05f, 0.92f),
                yFraction = (0.20f + ((idx / 6) % 5) * 0.14f).coerceIn(0.10f, 0.88f),
                behavior = KeyBehavior.HOLD
            )
            controlsConfig = GameControlsStore.save(
                activity.applicationContext,
                controlsConfig.copy(enabled = true, buttons = controlsConfig.buttons + newBtn)
            )
            AppearanceStore.syncControlsToActiveProfile(activity.applicationContext, controlsConfig)
            rebuildVirtualKeys()
            detailPage = DetailPage.KeySettings(newBtn.id)
            renderPanel()
        }
    }

    private fun buildKeyPresetsDetail(col: LinearLayout) {
        addBackHeader(col, tr("Пресеты раскладки", "Layout presets"))
        val presets = listOf(
            Triple("Minimal", "Q, F5, HUD", GameControlsStore.presetMinimal()),
            Triple("PvP", tr("Q, F5, Sprint, Sneak, 1-3, Tab, HUD · Unbuffered", "Q, F5, Sprint, Sneak, 1-3, Tab, HUD · Unbuffered"), GameControlsStore.presetPvp()),
            Triple("Survival", "Q, F5, T, HUD, ESC", GameControlsStore.presetSurvival()),
            Triple("Mini Games", "Space, Sprint, Tab, F5, Q", GameControlsStore.presetMiniGames())
        )
        for ((name, desc, cfg) in presets) {
            addActionRow(col, name, desc) {
                releaseAllActiveKeys()
                controlsConfig = GameControlsStore.save(activity.applicationContext, cfg)
                AppearanceStore.syncControlsToActiveProfile(activity.applicationContext, controlsConfig)
                rebuildVirtualKeys()
                detailPage = null
                renderPanel()
            }
        }
    }

    private fun buildKeyListDetail(col: LinearLayout) {
        addBackHeader(col, tr("Список кнопок (${controlsConfig.buttons.size})", "Buttons list (${controlsConfig.buttons.size})"))
        if (controlsConfig.buttons.isEmpty()) {
            addNoteRow(col, tr("Кнопки не добавлены. Добавьте их здесь или в редакторе лаунчера.", "No buttons added. Add them here or in the launcher editor."))
        }
        addActionRow(
            col,
            title = tr("+ Добавить кнопку (W)", "+ Add button (W)"),
            subtitle = tr("Лимит безопасности: ${GameControlsStore.MAX_BUTTONS}", "Safety cap: ${GameControlsStore.MAX_BUTTONS}"),
            enabled = controlsConfig.buttons.size < GameControlsStore.MAX_BUTTONS
        ) {
            val idx = controlsConfig.buttons.size + 1
            val newBtn = VirtualKeyButton(
                id = "k_list_${SystemClock.uptimeMillis()}_$idx",
                label = "B$idx",
                keyCode = KeyEvent.KEYCODE_W,
                xFraction = (0.12f + (idx % 7) * 0.11f).coerceIn(0.05f, 0.92f),
                yFraction = (0.20f + ((idx / 7) % 5) * 0.14f).coerceIn(0.10f, 0.88f),
                behavior = KeyBehavior.HOLD
            )
            controlsConfig = GameControlsStore.save(
                activity.applicationContext,
                controlsConfig.copy(enabled = true, buttons = controlsConfig.buttons + newBtn)
            )
            AppearanceStore.syncControlsToActiveProfile(activity.applicationContext, controlsConfig)
            rebuildVirtualKeys()
            detailPage = DetailPage.KeySettings(newBtn.id)
            renderPanel()
        }
        for (btn in controlsConfig.buttons) {
            addRowContainer(col, onClick = {
                detailPage = DetailPage.KeySettings(btn.id)
                renderPanel()
            }) {
                val info = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
                }
                info.addView(rowTitleText(btn.label + if (btn.locked) " [L]" else ""))
                info.addView(rowSubtitleText("${btn.resolvedBehavior().label} · ${btn.widthDp}×${btn.heightDp}dp · ${(btn.opacity * 100).roundToInt()}%"))
                addView(info)
                addView(makeToggleSwitch(btn.visible) {
                    updateKey(btn.id) { it.copy(visible = !it.visible) }
                    renderPanel()
                }, LinearLayout.LayoutParams(dp(42), dp(22)).apply { marginEnd = dp(6) })
                addView(MenuIconView(activity, IconKind.CHEVRON, COLOR_TEXT_DIM), LinearLayout.LayoutParams(dp(12), dp(12)))
            }
        }
    }

    private fun buildKeySettingsDetail(col: LinearLayout, keyId: String) {
        val btn = controlsConfig.buttons.firstOrNull { it.id == keyId }
        if (btn == null) {
            detailPage = DetailPage.KeyList
            buildKeyListDetail(col)
            return
        }
        addBackHeader(col, tr("Кнопка: ${btn.label}", "Button: ${btn.label}")) {
            detailPage = DetailPage.KeyList
            renderPanel()
        }

        addToggleRow(col, tr("Видимость", "Visible"), null, btn.visible) {
            updateKey(btn.id) { it.copy(visible = !it.visible) }
            renderPanel()
        }
        addToggleRow(col, tr("Блокировать позицию", "Lock position"), null, btn.locked) {
            updateKey(btn.id) { it.copy(locked = !it.locked) }
            renderPanel()
        }
        if (!btn.isHideHudAction) {
            addSectionHeader(col, tr("Режим работы", "Behavior"))
            addButtonsRow(
                col,
                KeyBehavior.entries.map { bh ->
                    Triple(bh.label, btn.resolvedBehavior() == bh) {
                        releaseAllActiveKeys()
                        updateKey(btn.id) { it.copy(behavior = bh, toggleMode = bh == KeyBehavior.TOGGLE) }
                        renderPanel()
                    }
                }
            )
            if (btn.resolvedBehavior() == KeyBehavior.REPEAT) {
                addSliderRow(col, tr("Интервал повтора", "Repeat interval"), "${btn.repeatIntervalMs}ms", 470, (btn.repeatIntervalMs - 30).coerceIn(0, 470), { "${30 + it}ms" }) { v, commit ->
                    updateKey(btn.id, persist = commit) { it.copy(repeatIntervalMs = 30 + v) }
                }
            }
        }
        if (btn.comboKeyCodes.isNotEmpty()) {
            addNoteRow(col, tr("Комбо: ", "Combo: ") + btn.comboKeyCodes.joinToString("+") { GameControlsStore.keyNameForCode(it) })
        }
        addSliderRow(col, tr("Ширина", "Width"), "${btn.widthDp}dp", 132, (btn.widthDp - 28).coerceIn(0, 132), { "${28 + it}dp" }) { v, commit ->
            updateKey(btn.id, persist = commit) { it.copy(widthDp = 28 + v) }
        }
        addSliderRow(col, tr("Высота", "Height"), "${btn.heightDp}dp", 94, (btn.heightDp - 26).coerceIn(0, 94), { "${26 + it}dp" }) { v, commit ->
            updateKey(btn.id, persist = commit) { it.copy(heightDp = 26 + v) }
        }
        addSliderRow(col, tr("Масштаб", "Scale"), "${(btn.scale * 100).roundToInt()}%", 170, ((btn.scale - 0.5f) * 100).roundToInt().coerceIn(0, 170), { "${50 + it}%" }) { v, commit ->
            updateKey(btn.id, persist = commit) { it.copy(scale = (0.5f + v / 100f).coerceIn(0.5f, 2.2f)) }
        }
        addSliderRow(col, tr("Прозрачность", "Opacity"), "${(btn.opacity * 100).roundToInt()}%", 88, ((btn.opacity - 0.12f) * 100).roundToInt().coerceIn(0, 88), { "${12 + it}%" }) { v, commit ->
            updateKey(btn.id, persist = commit) { it.copy(opacity = (0.12f + v / 100f).coerceIn(0.12f, 1f)) }
        }
    }

    // --- 3 & 4. Images / Videos ---------------------------------------------

    private fun buildMediaTab(col: LinearLayout, isVideo: Boolean) {
        addSectionHeader(col, if (isVideo) tr("Видео", "Videos") else tr("Изображения", "Images"))
        val targetType = if (isVideo) HudWidgetType.VIDEO_WIDGET else HudWidgetType.IMAGE_WIDGET
        val items = activeProfile.hudWidgets.filter { it.type == targetType }

        if (isVideo && items.count { it.enabled && it.mediaPlaying } >= 2) {
            addNoteRow(col, tr("Внимание: одновременно активны несколько видеодекодеров. Это может повысить расход ОЗУ и батареи.", "Warning: multiple active video decoders may increase RAM/battery use."))
        }

        if (items.isEmpty()) {
            addNoteRow(
                col,
                if (isVideo) tr("Видео ещё не добавлены. Выберите их из галереи в лаунчере → HUD Editor.", "No videos yet. Pick videos from Gallery inside Launcher → HUD Editor.")
                else tr("Изображения ещё не добавлены. Выберите их из галереи в лаунчере → HUD Editor.", "No images yet. Pick images from Gallery inside Launcher → HUD Editor.")
            )
            addActionRow(col, tr("Открыть HUD Editor в лаунчере", "Open HUD Editor in launcher"), null) { openLauncher() }
            return
        }

        for (w in items) {
            val fileExists = w.mediaPath?.let { File(it).exists() } == true
            addRowContainer(col, onClick = {
                detailPage = DetailPage.HudWidgetSettings(w.id, if (isVideo) MenuTab.VIDEOS else MenuTab.IMAGES)
                renderPanel()
            }) {
                val info = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
                }
                info.addView(rowTitleText(widgetDisplayName(w) + if (w.locked) " [L]" else ""))
                val status = buildString {
                    append(if (fileExists) "${(w.scale * 100).roundToInt()}%" else tr("файл не выбран", "no file"))
                    append(" · ${(w.opacity * 100).roundToInt()}%")
                    if (isVideo && fileExists) append(if (w.mediaPlaying) " · Play" else " · Pause")
                }
                info.addView(rowSubtitleText(status))
                addView(info)
                addView(makeToggleSwitch(w.enabled) {
                    updateWidget(w.id, persist = true) { it.copy(enabled = !it.enabled) }
                    renderPanel()
                }, LinearLayout.LayoutParams(dp(42), dp(22)).apply { marginEnd = dp(6) })
                addView(MenuIconView(activity, IconKind.CHEVRON, COLOR_TEXT_DIM), LinearLayout.LayoutParams(dp(12), dp(12)))
            }
        }
        addActionRow(col, tr("Добавить из галереи (лаунчер)", "Add from gallery (launcher)"), null) { openLauncher() }
    }

    private fun buildHudWidgetSettingsDetail(col: LinearLayout, widgetId: String, backTab: MenuTab) {
        val w = activeProfile.hudWidgets.firstOrNull { it.id == widgetId }
        if (w == null) {
            detailPage = null
            renderPanel()
            return
        }
        addBackHeader(col, widgetDisplayName(w)) {
            detailPage = null
            selectedTab = backTab
            renderPanel()
        }

        addToggleRow(col, tr("Показывать", "Visible"), null, w.enabled) {
            updateWidget(w.id, persist = true) { it.copy(enabled = !it.enabled) }
            renderPanel()
        }
        addToggleRow(col, tr("Блокировать позицию", "Lock position"), null, w.locked) {
            updateWidget(w.id, persist = true) { it.copy(locked = !it.locked) }
            renderPanel()
        }

        if (w.type == HudWidgetType.VIDEO_WIDGET) {
            addButtonsRow(
                col,
                listOf(
                    Triple(if (w.mediaPlaying) tr("Пауза", "Pause") else tr("Старт", "Play"), w.mediaPlaying) {
                        updateWidget(w.id, persist = true) { it.copy(mediaPlaying = !it.mediaPlaying) }
                        renderPanel()
                    },
                    Triple(if (w.mediaLoop) tr("Повтор", "Loop") else tr("1 раз", "Once"), w.mediaLoop) {
                        updateWidget(w.id, persist = true) { it.copy(mediaLoop = !it.mediaLoop) }
                        renderPanel()
                    },
                    Triple(if (w.mediaMuted) tr("Без звука", "Muted") else tr("Звук", "Audio"), !w.mediaMuted) {
                        updateWidget(w.id, persist = true) { it.copy(mediaMuted = !it.mediaMuted) }
                        renderPanel()
                    }
                )
            )
            if (!w.mediaMuted) {
                addSliderRow(col, tr("Громкость", "Volume"), "${(w.mediaVolume * 100).roundToInt()}%", 100, (w.mediaVolume * 100).roundToInt().coerceIn(0, 100), { "$it%" }) { v, commit ->
                    val vol = (v / 100f).coerceIn(0f, 1f)
                    updateWidget(w.id, persist = commit) { it.copy(mediaVolume = vol) }
                }
            }
            addToggleRow(col, tr("Автозапуск", "Auto-play"), null, w.mediaAutoPlay) {
                updateWidget(w.id, persist = true) { it.copy(mediaAutoPlay = !it.mediaAutoPlay) }
                renderPanel()
            }
        }

        if (w.type == HudWidgetType.IMAGE_WIDGET || w.type == HudWidgetType.VIDEO_WIDGET) {
            addSliderRow(col, tr("Масштаб обрезки", "Crop zoom"), "${(w.mediaZoom * 100).roundToInt()}%", 200, ((w.mediaZoom - 1f) * 100).roundToInt().coerceIn(0, 200), { "${100 + it}%" }) { v, commit ->
                updateWidget(w.id, persist = commit) { it.copy(mediaZoom = (1f + v / 100f).coerceIn(1f, 3f)) }
            }
        }

        addSliderRow(col, tr("Масштаб", "Scale"), "${(w.scale * 100).roundToInt()}%", 210, ((w.scale - 0.4f) * 100).roundToInt().coerceIn(0, 210), { "${40 + it}%" }) { v, commit ->
            updateWidget(w.id, persist = commit) { it.copy(scale = (0.4f + v / 100f).coerceIn(0.4f, 2.5f)) }
        }
        addSliderRow(col, tr("Прозрачность", "Opacity"), "${(w.opacity * 100).roundToInt()}%", 90, ((w.opacity - 0.1f) * 100).roundToInt().coerceIn(0, 90), { "${10 + it}%" }) { v, commit ->
            updateWidget(w.id, persist = commit) { it.copy(opacity = (0.1f + v / 100f).coerceIn(0.1f, 1f)) }
        }
        addSliderRow(col, tr("Фон", "BG opacity"), "${(w.bgAlpha * 100).roundToInt()}%", 100, (w.bgAlpha * 100).roundToInt().coerceIn(0, 100), { "$it%" }) { v, commit ->
            updateWidget(w.id, persist = commit) { it.copy(bgAlpha = (v / 100f).coerceIn(0f, 1f)) }
        }
        addActionRow(col, tr("Сбросить позицию", "Reset position"), "X ${(w.xFraction * 100).roundToInt()}% · Y ${(w.yFraction * 100).roundToInt()}%") {
            updateWidget(w.id, persist = true) { it.copy(xFraction = 0.04f, yFraction = 0.08f) }
            renderPanel()
        }
    }

    // --- 5. Widgets ----------------------------------------------------------

    private fun buildWidgetsTab(col: LinearLayout) {
        addSectionHeader(col, tr("Виджеты", "Widgets"))

        addFeatureMetricRow(col, "FPS", if (measuredFps > 0) "$measuredFps" else "—", liveFpsViews, findWidget(HudWidgetType.FPS)?.enabled ?: false, { toggleOrAddWidget(HudWidgetType.FPS) }) {
            detailPage = DetailPage.FeatureFps; renderPanel()
        }
        addFeatureMetricRow(col, "CPS", InGameMenuMetrics.formatCps(currentCps(), maxCps), liveCpsViews, findWidget(HudWidgetType.CPS)?.enabled ?: false, { toggleOrAddWidget(HudWidgetType.CPS) }) {
            detailPage = DetailPage.FeatureCps; renderPanel()
        }
        addFeatureMetricRow(col, tr("Таймер", "Timer"), InGameMenuMetrics.formatTimer(currentTimerSeconds()), liveTimerViews, findWidget(HudWidgetType.TIMER)?.enabled ?: false, { toggleOrAddWidget(HudWidgetType.TIMER) }) {
            detailPage = DetailPage.FeatureTimer; renderPanel()
        }
        addFeatureMetricRow(col, tr("Часы", "Clock"), clockFmt.format(Date()), liveClockViews, findWidget(HudWidgetType.CLOCK)?.enabled ?: false, { toggleOrAddWidget(HudWidgetType.CLOCK) }) {
            detailPage = DetailPage.FeatureClock; renderPanel()
        }
        addFeatureMetricRow(col, tr("Координаты (XYZ)", "Coordinates (XYZ)"), "—", null, findWidget(HudWidgetType.COORDS)?.enabled ?: false, { toggleOrAddWidget(HudWidgetType.COORDS) }) {
            detailPage = DetailPage.FeatureHookInfo(HudWidgetType.COORDS); renderPanel()
        }
        addFeatureMetricRow(col, tr("Пинг (Ping)", "Ping"), "—", null, findWidget(HudWidgetType.PING)?.enabled ?: false, { toggleOrAddWidget(HudWidgetType.PING) }) {
            detailPage = DetailPage.FeatureHookInfo(HudWidgetType.PING); renderPanel()
        }

        val extras = activeProfile.hudWidgets.filter {
            it.type in setOf(HudWidgetType.CUSTOM_TEXT, HudWidgetType.SHAPE, HudWidgetType.VOICE_INDICATOR)
        }
        for (w in extras) {
            addRowContainer(col, onClick = {
                detailPage = DetailPage.HudWidgetSettings(w.id, MenuTab.WIDGETS)
                renderPanel()
            }) {
                addView(rowTitleText(widgetDisplayName(w)).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
                addView(makeToggleSwitch(w.enabled) {
                    updateWidget(w.id, persist = true) { it.copy(enabled = !it.enabled) }
                    renderPanel()
                }, LinearLayout.LayoutParams(dp(42), dp(22)).apply { marginEnd = dp(6) })
                addView(MenuIconView(activity, IconKind.CHEVRON, COLOR_TEXT_DIM), LinearLayout.LayoutParams(dp(12), dp(12)))
            }
        }
    }

    private fun buildFeatureFpsDetail(col: LinearLayout) {
        addBackHeader(col, "FPS")
        addReadoutRow(col, tr("Текущее", "Current"), if (measuredFps > 0) "$measuredFps" else "—", liveFpsViews)
        addToggleRow(col, tr("Показывать в HUD", "Show on HUD"), null, findWidget(HudWidgetType.FPS)?.enabled ?: false) { toggleOrAddWidget(HudWidgetType.FPS) }
        findWidget(HudWidgetType.FPS)?.let { w ->
            addNavRow(col, tr("Размер и прозрачность", "Size & opacity"), "${(w.scale * 100).roundToInt()}%") {
                detailPage = DetailPage.HudWidgetSettings(w.id, MenuTab.WIDGETS); renderPanel()
            }
        }
    }

    private fun buildFeatureCpsDetail(col: LinearLayout) {
        addBackHeader(col, "CPS")
        addReadoutRow(col, tr("Текущий | макс.", "Current | max"), InGameMenuMetrics.formatCps(currentCps(), maxCps), liveCpsViews)
        addReadoutRow(col, tr("Всего нажатий", "Total taps"), "$totalClicks", liveClicksViews)
        addActionRow(col, tr("Сбросить CPS", "Reset CPS"), null) {
            clickTimestamps.clear(); maxCps = 0; totalClicks = 0L; updateDynamicHudTexts()
        }
        addToggleRow(col, tr("Показывать в HUD", "Show on HUD"), null, findWidget(HudWidgetType.CPS)?.enabled ?: false) { toggleOrAddWidget(HudWidgetType.CPS) }
    }

    private fun buildFeatureTimerDetail(col: LinearLayout) {
        addBackHeader(col, tr("Таймер", "Timer"))
        addReadoutRow(col, tr("Время сессии", "Session time"), InGameMenuMetrics.formatTimer(currentTimerSeconds()), liveTimerViews)
        addButtonsRow(col, listOf(
            Triple(if (timerRunning) tr("Пауза", "Pause") else tr("Старт", "Start"), true) {
                val now = SystemClock.uptimeMillis()
                if (timerRunning) { timerElapsedBaseMs += (now - timerStartedAtMs); timerRunning = false }
                else { timerStartedAtMs = now; timerRunning = true }
                renderPanel()
            },
            Triple(tr("Сбросить", "Reset"), false) {
                timerElapsedBaseMs = 0L; timerStartedAtMs = SystemClock.uptimeMillis(); updateDynamicHudTexts()
            }
        ))
        addToggleRow(col, tr("Показывать в HUD", "Show on HUD"), null, findWidget(HudWidgetType.TIMER)?.enabled ?: false) { toggleOrAddWidget(HudWidgetType.TIMER) }
    }

    private fun buildFeatureClockDetail(col: LinearLayout) {
        addBackHeader(col, tr("Часы", "Clock"))
        addReadoutRow(col, tr("Системное время", "System time"), clockFmt.format(Date()), liveClockViews)
        addToggleRow(col, tr("Показывать в HUD", "Show on HUD"), null, findWidget(HudWidgetType.CLOCK)?.enabled ?: false) { toggleOrAddWidget(HudWidgetType.CLOCK) }
    }

    private fun buildFeatureHookDetail(col: LinearLayout, type: HudWidgetType) {
        val title = if (type == HudWidgetType.COORDS) tr("Координаты (XYZ)", "Coordinates (XYZ)") else tr("Пинг (Ping)", "Ping")
        addBackHeader(col, title)
        addNoteRow(col, if (type == HudWidgetType.COORDS)
            tr("Живые координаты игрока требуют нативного C++ хука Bedrock, не встроенного в эту сборку.", "Live player coordinates require a native Bedrock C++ hook not bundled in this build.")
        else tr("Пинг активного сервера требует нативного сетевого хука Bedrock, не встроенного в эту сборку.", "Live server ping requires a native Bedrock network hook not bundled in this build."))
        addToggleRow(col, tr("Заглушка в HUD", "HUD placeholder"), null, findWidget(type)?.enabled ?: false) { toggleOrAddWidget(type) }
    }

    // --- 6. Voice Chat -------------------------------------------------------

    private fun buildVoiceTab(col: LinearLayout) {
        addSectionHeader(col, "Voice Chat")
        val running = isVoiceServiceRunning()
        addRowContainer(col, onClick = null) {
            val info = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(rowTitleText(tr("Сервис голоса", "Voice service")))
            info.addView(rowSubtitleText(if (running) tr("Активен в процессе лаунчера", "Running in launcher process") else tr("Выключен. Вход во вкладке Voice.", "Stopped. Join a room in Voice tab.")))
            addView(info)
            addView(makeStatusTag(if (running) tr("АКТИВЕН", "ACTIVE") else tr("ВЫКЛ", "OFF"), running))
        }
        addActionRow(col, tr("Переключить микрофон", "Toggle mute"), null, enabled = running) {
            sendVoiceCommand(VOICE_ACTION_TOGGLE_MUTE)
            voiceFeedbackText = tr("Команда отправлена", "Command sent")
            renderPanel()
        }
        addActionRow(col, if (voiceOverlayRequested) tr("Скрыть мини-окно", "Hide voice pill") else tr("Показать мини-окно", "Show voice pill"), null, enabled = running) {
            voiceOverlayRequested = !voiceOverlayRequested
            sendVoiceCommand(VOICE_ACTION_TOGGLE_OVERLAY) { putExtra(VOICE_EXTRA_SHOW_OVERLAY, voiceOverlayRequested) }
            voiceFeedbackText = if (voiceOverlayRequested) tr("Запрошен показ мини-окна", "Requested voice pill") else tr("Мини-окно скрыто", "Voice pill hidden")
            renderPanel()
        }
        addActionRow(col, tr("Отключиться", "Leave voice"), null, titleColor = if (running) COLOR_DANGER else COLOR_TEXT_DIM, enabled = running) {
            sendVoiceCommand(VOICE_ACTION_STOP)
            voiceOverlayRequested = false
            voiceFeedbackText = tr("Отключение отправлено", "Disconnect sent")
            renderPanel()
        }
        addActionRow(col, tr("Открыть Voice в лаунчере", "Open Voice in launcher"), tr("Не закрывает игру", "Keeps Minecraft running")) { openLauncher() }
        voiceFeedbackText?.let { addNoteRow(col, it) }
    }

    // --- 7. Settings & About -------------------------------------------------

    private fun buildSettingsTab(col: LinearLayout) {
        addSectionHeader(col, tr("Настройки", "Settings"))

        addNavRow(col, tr("Кнопка меню", "Menu button"), "${sizeDp}dp · ${(btnOpacity * 100).roundToInt()}%") {
            detailPage = DetailPage.MenuButtonSettings
            renderPanel()
        }
        val fgsEnabled = GameForegroundService.isEnabled(activity.applicationContext)
        addToggleRow(col, tr("Защита в фоне (FGS)", "Background guard (FGS)"), tr("Снижает выгрузку игры системой", "Reduces OS killing game in background"), fgsEnabled) {
            val next = !GameForegroundService.isEnabled(activity.applicationContext)
            GameForegroundService.setEnabled(activity.applicationContext, next)
            if (next) GameForegroundService.start(activity.applicationContext, versionLabel) else GameForegroundService.stop(activity.applicationContext)
            renderPanel()
        }
        addActionRow(col, tr("Обновить HUD и кнопки", "Reload HUD & buttons"), null) {
            activeProfile = AppearanceStore.getActive(activity.applicationContext)
            controlsConfig = GameControlsStore.load(activity.applicationContext)
            rebuildHudWidgets()
            rebuildVirtualKeys()
            renderPanel()
        }
        addActionRow(col, tr("Сбросить CPS и таймер", "Reset CPS & timer"), null) {
            clickTimestamps.clear(); maxCps = 0; totalClicks = 0L
            timerElapsedBaseMs = 0L; timerStartedAtMs = SystemClock.uptimeMillis()
            updateDynamicHudTexts()
        }
        addNavRow(col, tr("О программе", "About"), "v$appVersionName") {
            detailPage = DetailPage.About
            renderPanel()
        }
        addActionRow(col, tr("Свернуть в лаунчер", "Switch to launcher"), tr("Не завершает игру", "Keeps Minecraft open")) { openLauncher() }
    }

    private fun buildMenuButtonDetail(col: LinearLayout) {
        addBackHeader(col, tr("Кнопка меню", "Menu button"))
        addButtonsRow(col, listOf(
            Triple("TL", false) { xFraction = 0f; yFraction = 0f; applyButtonBounds(); savePrefs() },
            Triple("TR", false) { xFraction = 1f; yFraction = 0f; applyButtonBounds(); savePrefs() },
            Triple("BL", false) { xFraction = 0f; yFraction = 1f; applyButtonBounds(); savePrefs() },
            Triple("BR", false) { xFraction = 1f; yFraction = 1f; applyButtonBounds(); savePrefs() }
        ))
        addSliderRow(col, tr("Размер", "Size"), "${sizeDp}dp", MAX_SIZE_DP - MIN_SIZE_DP, (sizeDp - MIN_SIZE_DP).coerceIn(0, MAX_SIZE_DP - MIN_SIZE_DP), { "${MIN_SIZE_DP + it}dp" }) { v, commit ->
            sizeDp = MIN_SIZE_DP + v; applyButtonBounds(); if (commit) savePrefs()
        }
        addSliderRow(col, tr("Прозрачность", "Opacity"), "${(btnOpacity * 100).roundToInt()}%", 75, ((btnOpacity - MIN_OPACITY) * 100f).roundToInt().coerceIn(0, 75), { "${((MIN_OPACITY + it / 100f) * 100).roundToInt()}%" }) { v, commit ->
            btnOpacity = (MIN_OPACITY + v / 100f).coerceIn(MIN_OPACITY, 1f); menuButton?.alpha = btnOpacity; if (commit) savePrefs()
        }
    }

    private fun buildAboutDetail(col: LinearLayout) {
        addBackHeader(col, tr("О программе", "About"))
        addNoteRow(
            col,
            buildString {
                appendLine(tr("Название: Кукурузный Лаунчер", "Name: Кукурузный Лаунчер"))
                appendLine(tr("Версия: $appVersionName", "Version: $appVersionName"))
                appendLine("Minecraft: $versionLabel (ARM64)")
                appendLine(tr("Автор лаунчера: $AUTHOR_HANDLE", "Author: $AUTHOR_HANDLE"))
                appendLine(tr("Telegram-аккаунт: $AUTHOR_TG_NAME", "Telegram account: $AUTHOR_TG_NAME"))
                append("Telegram: $AUTHOR_TG_USERNAME")
            }
        )
    }

    // -------------------------------------------------------------------------
    // UI helpers
    // -------------------------------------------------------------------------

    private fun addSectionHeader(parent: LinearLayout, text: String) {
        parent.addView(TextView(activity).apply {
            this.text = text.uppercase(Locale.getDefault())
            setTextColor(COLOR_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setPadding(dp(12), dp(8), dp(12), dp(4))
            isSingleLine = true
        })
    }

    private fun addBackHeader(parent: LinearLayout, title: String, onBack: (() -> Unit)? = null) {
        val bar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF1D1D22.toInt())
            setPadding(dp(6), 0, dp(10), 0)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(33))
            isClickable = true
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                if (onBack != null) onBack() else { detailPage = null; renderPanel() }
            }
        }
        bar.addView(MenuIconView(activity, IconKind.BACK, COLOR_TEXT_SUB), LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginStart = dp(4); marginEnd = dp(8) })
        bar.addView(TextView(activity).apply {
            text = title
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        })
        parent.addView(bar)
        parent.addView(hairlineHorizontal(COLOR_DIVIDER))
    }

    private fun addRowContainer(parent: LinearLayout, onClick: (() -> Unit)?, enabled: Boolean = true, content: LinearLayout.() -> Unit) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(7), dp(12), dp(7))
            minimumHeight = dp(36)
            alpha = if (enabled) 1f else 0.45f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            if (onClick != null && enabled) {
                isClickable = true
                setOnClickListener { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onClick() }
            }
        }
        row.content()
        parent.addView(row)
        parent.addView(hairlineHorizontal(COLOR_DIVIDER))
    }

    private fun addToggleRow(parent: LinearLayout, title: String, subtitle: String?, checked: Boolean, onToggle: () -> Unit) {
        addRowContainer(parent, onClick = onToggle) {
            val info = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) }
            }
            info.addView(rowTitleText(title))
            if (!subtitle.isNullOrBlank()) info.addView(rowSubtitleText(subtitle))
            addView(info)
            addView(makeToggleSwitch(checked, onToggle), LinearLayout.LayoutParams(dp(42), dp(22)))
        }
    }

    private fun addNavRow(parent: LinearLayout, title: String, value: String, onClick: () -> Unit) {
        addRowContainer(parent, onClick = onClick) {
            addView(rowTitleText(title).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) } })
            addView(TextView(activity).apply {
                text = value; setTextColor(COLOR_TEXT_SUB); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.MONOSPACE; isSingleLine = true
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
            })
            addView(MenuIconView(activity, IconKind.CHEVRON, COLOR_TEXT_DIM), LinearLayout.LayoutParams(dp(12), dp(12)))
        }
    }

    private fun addActionRow(parent: LinearLayout, title: String, subtitle: String?, trailingIcon: IconKind? = null, titleColor: Int = COLOR_TEXT_MAIN, enabled: Boolean = true, onClick: () -> Unit) {
        addRowContainer(parent, onClick = onClick, enabled = enabled) {
            val info = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
            }
            info.addView(rowTitleText(title, color = titleColor))
            if (!subtitle.isNullOrBlank()) info.addView(rowSubtitleText(subtitle))
            addView(info)
            if (trailingIcon != null) addView(MenuIconView(activity, trailingIcon, COLOR_TEXT_SUB), LinearLayout.LayoutParams(dp(14), dp(14)))
        }
    }

    private fun addFeatureMetricRow(parent: LinearLayout, title: String, metricText: String, metricSink: MutableList<TextView>?, widgetEnabled: Boolean, onToggle: () -> Unit, onOpenDetail: () -> Unit) {
        addRowContainer(parent, onClick = onOpenDetail) {
            addView(rowTitleText(title).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) } })
            val mv = TextView(activity).apply {
                text = metricText; setTextColor(COLOR_TEXT_SUB); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.MONOSPACE; isSingleLine = true
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) }
            }
            metricSink?.add(mv); addView(mv)
            addView(makeToggleSwitch(widgetEnabled, onToggle), LinearLayout.LayoutParams(dp(42), dp(22)).apply { marginEnd = dp(6) })
            addView(MenuIconView(activity, IconKind.CHEVRON, COLOR_TEXT_DIM), LinearLayout.LayoutParams(dp(12), dp(12)))
        }
    }

    private fun addReadoutRow(parent: LinearLayout, title: String, initialValue: String, sink: MutableList<TextView>) {
        addRowContainer(parent, onClick = null) {
            addView(rowTitleText(title, color = COLOR_TEXT_SUB).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            val vv = TextView(activity).apply {
                text = initialValue; setTextColor(COLOR_TEXT_MAIN); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.MONOSPACE; isSingleLine = true
            }
            sink.add(vv); addView(vv)
        }
    }

    private fun addSliderRow(parent: LinearLayout, title: String, valueText: String, max: Int, progress: Int, formatValue: (Int) -> String, onChanged: (Int, Boolean) -> Unit) {
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(6), dp(12), dp(5)) }
        val top = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(rowTitleText(title).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        val valView = TextView(activity).apply { text = valueText; setTextColor(COLOR_TEXT_SUB); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f); typeface = Typeface.MONOSPACE; isSingleLine = true }
        top.addView(valView); box.addView(top)
        box.addView(SeekBar(activity).apply {
            this.max = max; this.progress = progress.coerceIn(0, max)
            progressTintList = ColorStateList.valueOf(COLOR_MC_GREEN_LIGHT)
            thumbTintList = ColorStateList.valueOf(COLOR_TEXT_MAIN)
            progressBackgroundTintList = ColorStateList.valueOf(COLOR_BORDER_STRONG)
            setPadding(dp(2), dp(3), dp(2), dp(2))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    valView.text = formatValue(value)
                    onChanged(value, false)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) { onChanged(sb?.progress ?: progress, true) }
            })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(25)))
        parent.addView(box); parent.addView(hairlineHorizontal(COLOR_DIVIDER))
    }

    private fun addButtonsRow(parent: LinearLayout, buttons: List<Triple<String, Boolean, () -> Unit>>) {
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(12), dp(6), dp(12), dp(6)) }
        buttons.forEachIndexed { idx, (label, primary, onClick) ->
            row.addView(makeFlatButton(label, primary, onClick).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(29), 1f).apply { if (idx < buttons.lastIndex) marginEnd = dp(5) }
            })
        }
        parent.addView(row); parent.addView(hairlineHorizontal(COLOR_DIVIDER))
    }

    private fun addNoteRow(parent: LinearLayout, text: String) {
        parent.addView(TextView(activity).apply {
            this.text = text; setTextColor(COLOR_TEXT_DIM); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setLineSpacing(dp(2).toFloat(), 1f); setPadding(dp(12), dp(8), dp(12), dp(8))
        })
    }

    private fun rowTitleText(text: String, color: Int = COLOR_TEXT_MAIN, bold: Boolean = false): TextView = TextView(activity).apply {
        this.text = text; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
    }

    private fun rowSubtitleText(text: String): TextView = TextView(activity).apply {
        this.text = text; setTextColor(COLOR_TEXT_DIM); setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
    }

    private fun makeToggleSwitch(checked: Boolean, onToggle: () -> Unit): TextView = TextView(activity).apply {
        text = if (checked) "ON" else "OFF"; gravity = Gravity.CENTER
        setTextColor(if (checked) COLOR_ACCENT_TEXT else COLOR_TEXT_SUB); setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        typeface = Typeface.DEFAULT_BOLD; isSingleLine = true
        background = rectDrawable(if (checked) COLOR_ACCENT else COLOR_SURFACE_BTN, if (checked) COLOR_ACCENT else COLOR_BORDER, 1f, 8f)
        setOnClickListener { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onToggle() }
    }

    private fun makeStatusTag(label: String, active: Boolean): TextView = TextView(activity).apply {
        text = label; gravity = Gravity.CENTER; setTextColor(if (active) COLOR_ACCENT_TEXT else COLOR_TEXT_SUB)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f); typeface = Typeface.DEFAULT_BOLD; isSingleLine = true
        setPadding(dp(8), dp(3), dp(8), dp(3))
        background = rectDrawable(if (active) COLOR_ACCENT else COLOR_SURFACE_BTN, if (active) COLOR_ACCENT else COLOR_BORDER, 1f, 6f)
    }

    private fun makeFlatButton(label: String, primary: Boolean = false, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label; gravity = Gravity.CENTER; setTextColor(if (primary) COLOR_ACCENT_TEXT else COLOR_TEXT_MAIN)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f); typeface = Typeface.DEFAULT_BOLD
        isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
        background = rectDrawable(if (primary) COLOR_ACCENT else COLOR_SURFACE_BTN, if (primary) COLOR_ACCENT else COLOR_BORDER, 1f, 8f)
        setOnClickListener { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onClick() }
    }

    private fun hairlineHorizontal(color: Int): View = View(activity).apply {
        setBackgroundColor(color); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
    }

    private fun hairlineVertical(color: Int): View = View(activity).apply {
        setBackgroundColor(color); layoutParams = LinearLayout.LayoutParams(1, LinearLayout.LayoutParams.MATCH_PARENT)
    }

    private fun rectDrawable(fillColor: Int, strokeColor: Int = Color.TRANSPARENT, strokeWidthDp: Float = 0f, radiusDp: Float = 8f): GradientDrawable =
        GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = radiusDp * density
            if (strokeWidthDp > 0f && strokeColor != Color.TRANSPARENT) {
                setStroke((strokeWidthDp * density).roundToInt().coerceAtLeast(1), strokeColor)
            }
        }

    // -------------------------------------------------------------------------
    // State mutators
    // -------------------------------------------------------------------------

    private fun findWidget(type: HudWidgetType): HudWidgetConfig? =
        activeProfile.hudWidgets.firstOrNull { it.type == type }

    private fun toggleOrAddWidget(type: HudWidgetType) {
        val existing = findWidget(type)
        val updated = if (existing != null) {
            activeProfile.hudWidgets.map { if (it.id == existing.id) it.copy(enabled = !it.enabled) else it }
        } else {
            activeProfile.hudWidgets + AppearanceStore.createDefaultWidget(type).copy(enabled = true)
        }
        activeProfile = activeProfile.copy(hudWidgets = updated)
        AppearanceStore.saveProfile(activity.applicationContext, activeProfile)
        rebuildHudWidgets()
        renderPanel()
    }

    private fun updateWidget(widgetId: String, persist: Boolean = true, transform: (HudWidgetConfig) -> HudWidgetConfig) {
        activeProfile = activeProfile.copy(hudWidgets = activeProfile.hudWidgets.map { if (it.id == widgetId) transform(it) else it })
        if (persist) {
            AppearanceStore.saveProfile(activity.applicationContext, activeProfile)
            rebuildHudWidgets()
        } else {
            val updated = activeProfile.hudWidgets.firstOrNull { it.id == widgetId } ?: return
            // Live volume update for active MediaPlayer without tearing down SurfaceTexture
            activePlayers.filter { it.widgetId == widgetId }.forEach { entry ->
                val vol = if (updated.mediaMuted) 0f else updated.mediaVolume.coerceIn(0f, 1f)
                runCatching { entry.player.setVolume(vol, vol) }
            }
            val layer = hudLayer ?: return
            for (i in 0 until layer.childCount) {
                val child = layer.getChildAt(i)
                val cfg = child.tag as? HudWidgetConfig ?: continue
                if (cfg.id == widgetId) {
                    child.tag = updated
                    child.alpha = updated.opacity.coerceIn(0.1f, 1f)
                    val lp = child.layoutParams
                    val tw = dp((updated.widthDp * updated.scale).roundToInt()).coerceAtLeast(dp(24))
                    val th = dp((updated.heightDp * updated.scale).roundToInt()).coerceAtLeast(dp(18))
                    if (lp.width != tw || lp.height != th) {
                        lp.width = tw; lp.height = th; child.layoutParams = lp
                    }
                    (child.background as? GradientDrawable)?.setColor(parseColorWithAlpha(updated.bgColorHex, 0xFF141418.toInt(), updated.bgAlpha))
                    layoutHudWidgets()
                    break
                }
            }
        }
    }

    private fun updateKey(keyId: String, persist: Boolean = true, transform: (VirtualKeyButton) -> VirtualKeyButton) {
        val updated = controlsConfig.copy(buttons = controlsConfig.buttons.map { if (it.id == keyId) transform(it) else it })
        controlsConfig = if (persist) {
            val saved = GameControlsStore.save(activity.applicationContext, updated)
            AppearanceStore.syncControlsToActiveProfile(activity.applicationContext, saved)
            saved
        } else {
            GameControlsStore.sanitize(updated)
        }
        rebuildVirtualKeys()
    }

    private fun currentCps(): Int {
        val now = SystemClock.uptimeMillis()
        while (clickTimestamps.isNotEmpty() && now - clickTimestamps.first() > 1000L) clickTimestamps.removeFirst()
        return clickTimestamps.size
    }

    private fun currentTimerSeconds(): Long {
        val now = SystemClock.uptimeMillis()
        val elapsedMs = if (timerRunning) timerElapsedBaseMs + (now - timerStartedAtMs) else timerElapsedBaseMs
        return (elapsedMs / 1000L).coerceAtLeast(0L)
    }

    private fun widgetDisplayName(w: HudWidgetConfig): String {
        val custom = w.label.takeIf { it.isNotBlank() }
        return when (w.type) {
            HudWidgetType.FPS -> "FPS"
            HudWidgetType.CPS -> "CPS"
            HudWidgetType.BATTERY -> tr("Батарея", "Battery")
            HudWidgetType.RAM -> tr("ОЗУ (RAM)", "RAM")
            HudWidgetType.COORDS -> tr("Координаты (XYZ)", "Coordinates (XYZ)")
            HudWidgetType.PING -> tr("Пинг (Ping)", "Ping")
            HudWidgetType.TIMER -> tr("Таймер", "Timer")
            HudWidgetType.CLOCK -> tr("Часы", "Clock")
            HudWidgetType.CUSTOM_TEXT -> custom ?: tr("Текст", "Text")
            HudWidgetType.IMAGE_WIDGET -> custom ?: tr("Изображение", "Image")
            HudWidgetType.VIDEO_WIDGET -> custom ?: tr("Видео", "Video")
            HudWidgetType.SHAPE -> custom ?: tr("Фигура", "Shape")
            HudWidgetType.VOICE_INDICATOR -> tr("Индикатор голоса", "Voice indicator")
        }
    }

    // -------------------------------------------------------------------------
    // Cross-process Voice & Launcher actions
    // -------------------------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun isVoiceServiceRunning(): Boolean = runCatching {
        val am = activity.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        am.getRunningServices(64).any { it.service.className == VOICE_SERVICE_CLASS }
    }.getOrDefault(false)

    private fun sendVoiceCommand(action: String, extras: (Intent.() -> Unit)? = null) {
        if (!isVoiceServiceRunning()) {
            voiceFeedbackText = tr("Сервис голоса не активен", "Voice service is not running")
            return
        }
        runCatching {
            val intent = Intent(action).apply {
                setClassName(activity.packageName, VOICE_SERVICE_CLASS)
                extras?.invoke(this)
            }
            activity.applicationContext.startService(intent)
        }.onFailure { err ->
            Log.w(TAG, "Unable to send voice command $action", err)
            voiceFeedbackText = tr("Ошибка отправки команды", "Failed to send command")
        }
    }

    private fun openLauncher() {
        runCatching {
            val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            if (intent != null) {
                closePanel()
                activity.startActivity(intent)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Virtual keycaps layer (TAP, HOLD, TOGGLE, REPEAT + multi-key combos)
    // -------------------------------------------------------------------------

    private fun rebuildVirtualKeys() {
        val layer = keysLayer ?: return
        layer.removeAllViews()
        if (!controlsConfig.enabled) {
            layer.visibility = View.GONE
            return
        }
        layer.visibility = View.VISIBLE
        val buttons = controlsConfig.buttons.filter { it.visible }
        val hasDrawerToggleFor = buttons.filter { it.isDrawerToggle && it.groupId.isNotBlank() }.map { it.groupId }.toSet()
        for (btn in buttons) {
            val hiddenByDrawer = !keysEditMode &&
                !btn.isDrawerToggle &&
                btn.groupId.isNotBlank() &&
                btn.groupId in hasDrawerToggleFor &&
                btn.groupId !in drawerOpenGroups
            if (hiddenByDrawer) continue
            layer.addView(buildVirtualKeyView(btn))
        }
        layoutVirtualKeys()
    }

    private fun buildVirtualKeyView(btn: VirtualKeyButton): TextView {
        val bh = btn.resolvedBehavior()
        val isLatched = (bh == KeyBehavior.TOGGLE && toggledKeys.contains(btn.id)) ||
            (btn.isDrawerToggle && btn.groupId.isNotBlank() && btn.groupId in drawerOpenGroups)
        val wPx = dp((btn.widthDp * btn.scale).roundToInt()).coerceAtLeast(dp(26))
        val hPx = dp((btn.heightDp * btn.scale).roundToInt()).coerceAtLeast(dp(24))
        val tv = TextView(activity).apply {
            tag = btn
            text = when {
                !btn.showText && btn.iconName.isNotBlank() -> shortIconGlyph(btn.iconName)
                btn.iconName.isNotBlank() && btn.showText -> "${shortIconGlyph(btn.iconName)} ${btn.label}".trim()
                else -> btn.label
            }
            gravity = when (btn.textAlign) {
                "TOP" -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                "BOTTOM" -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                "LEFT" -> Gravity.START or Gravity.CENTER_VERTICAL
                "RIGHT" -> Gravity.END or Gravity.CENTER_VERTICAL
                else -> Gravity.CENTER
            }
            setPadding(dp(3), dp(2), dp(3), dp(2))
            setTextColor(parseColorSafe(btn.textColorHex, COLOR_TEXT_MAIN))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, btn.textSizeSp.coerceIn(7f, 24f))
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            alpha = btn.opacity.coerceIn(0.12f, 1f)
            background = keycapDrawable(btn, isLatched)
            layoutParams = FrameLayout.LayoutParams(wPx, hPx)
        }

        var dragStartX = 0f
        var dragStartY = 0f
        var viewStartX = 0f
        var viewStartY = 0f
        var activePointerId = MotionEvent.INVALID_POINTER_ID
        val touchSlopPx = dp(8).toFloat()

        tv.setOnTouchListener { v, event ->
            val currentCfg = v.tag as? VirtualKeyButton ?: return@setOnTouchListener false
            if (keysEditMode) {
                if (currentCfg.locked) return@setOnTouchListener true
                val parent = keysLayer ?: return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dragStartX = event.rawX; dragStartY = event.rawY
                        viewStartX = v.x; viewStartY = v.y; true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val maxX = (parent.width - v.width).coerceAtLeast(1)
                        val maxY = (parent.height - v.height).coerceAtLeast(1)
                        v.x = (viewStartX + (event.rawX - dragStartX)).coerceIn(0f, maxX.toFloat())
                        v.y = (viewStartY + (event.rawY - dragStartY)).coerceIn(0f, maxY.toFloat())
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val maxX = (parent.width - v.width).coerceAtLeast(1)
                        val maxY = (parent.height - v.height).coerceAtLeast(1)
                        val updatedBtn = currentCfg.copy(
                            xFraction = InGameMenuMetrics.clampFraction(v.x / maxX.toFloat()),
                            yFraction = InGameMenuMetrics.clampFraction(v.y / maxY.toFloat())
                        )
                        v.tag = updatedBtn
                        controlsConfig = controlsConfig.copy(buttons = controlsConfig.buttons.map { if (it.id == updatedBtn.id) updatedBtn else it })
                        GameControlsStore.save(activity.applicationContext, controlsConfig)
                        AppearanceStore.syncControlsToActiveProfile(activity.applicationContext, controlsConfig)
                        true
                    }
                    else -> false
                }
            } else {
                val codes = (listOf(currentCfg.keyCode) + currentCfg.comboKeyCodes).distinct()
                val behavior = currentCfg.resolvedBehavior()
                val action = event.actionMasked
                when (action) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                        val idx = event.actionIndex
                        activePointerId = event.getPointerId(idx)
                        dragStartX = event.rawX
                        dragStartY = event.rawY
                        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        if (currentCfg.isDrawerToggle && currentCfg.groupId.isNotBlank()) {
                            if (!drawerOpenGroups.add(currentCfg.groupId)) {
                                drawerOpenGroups.remove(currentCfg.groupId)
                            }
                            rebuildVirtualKeys()
                        } else if (currentCfg.isHideHudAction) {
                            val nowVisible = hudLayer?.visibility != View.VISIBLE
                            hudLayer?.visibility = if (nowVisible) View.VISIBLE else View.GONE
                            if (!nowVisible) activePlayers.forEach { runCatching { if (it.player.isPlaying) it.player.pause() } }
                            else resumeVisibleVideos()
                            sendTimedTap(codes, origin = "btn:${currentCfg.label}", onReleased = null)
                        } else if (currentCfg.macroSequence.isNotEmpty()) {
                            v.background = keycapDrawable(currentCfg, true)
                            playMacroSequence(currentCfg.macroSequence) {
                                if (isAttached) v.background = keycapDrawable(currentCfg, false)
                            }
                        } else when (behavior) {
                            KeyBehavior.TAP -> {
                                v.background = keycapDrawable(currentCfg, true)
                                logCtrlUi("TAP down btn=${currentCfg.label} codes=$codes")
                                sendTimedTap(codes, origin = "btn:${currentCfg.label}") {
                                    if (isAttached) v.background = keycapDrawable(currentCfg, false)
                                }
                            }
                            KeyBehavior.HOLD -> {
                                v.background = keycapDrawable(currentCfg, true)
                                logCtrlUi("HOLD down btn=${currentCfg.label} codes=$codes")
                                heldKeyCodes[currentCfg.id] = codes
                                codes.forEach { dispatchVirtualInput(it, KeyEvent.ACTION_DOWN, fromUi = "btn:${currentCfg.label}") }
                            }
                            KeyBehavior.TOGGLE -> {
                                val nowOn = if (toggledKeys.contains(currentCfg.id)) {
                                    toggledKeys.remove(currentCfg.id)
                                    logCtrlUi("TOGGLE off btn=${currentCfg.label} codes=$codes")
                                    heldKeyCodes.remove(currentCfg.id)?.asReversed()?.forEach { dispatchVirtualInput(it, KeyEvent.ACTION_UP, fromUi = "btn:${currentCfg.label}") }
                                    false
                                } else {
                                    toggledKeys.add(currentCfg.id)
                                    logCtrlUi("TOGGLE on btn=${currentCfg.label} codes=$codes")
                                    heldKeyCodes[currentCfg.id] = codes
                                    codes.forEach { dispatchVirtualInput(it, KeyEvent.ACTION_DOWN, fromUi = "btn:${currentCfg.label}") }
                                    true
                                }
                                v.background = keycapDrawable(currentCfg, nowOn)
                            }
                            KeyBehavior.REPEAT -> {
                                v.background = keycapDrawable(currentCfg, true)
                                stopRepeat(currentCfg.id)
                                val interval = currentCfg.repeatIntervalMs.coerceIn(30, 1000).toLong()
                                val pulseMs = (interval - 10L).coerceIn(20L, TAP_HOLD_MS)
                                val r = object : Runnable {
                                    override fun run() {
                                        if (!isAttached || isPanelOpen) {
                                            stopRepeat(currentCfg.id)
                                            return
                                        }
                                        sendTimedTap(codes, holdMs = pulseMs, origin = "repeat:${currentCfg.label}", onReleased = null)
                                        handler.postDelayed(this, interval)
                                    }
                                }
                                repeatRunnables[currentCfg.id] = r
                                handler.post(r)
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (currentCfg.passThrough && hypot(event.rawX - dragStartX, event.rawY - dragStartY) > touchSlopPx) {
                            // Release held state cleanly and let underlying game surface receive drag/camera look
                            if (behavior == KeyBehavior.HOLD) {
                                logCtrlUi("PASS_THROUGH release btn=${currentCfg.label}")
                                heldKeyCodes.remove(currentCfg.id)?.asReversed()?.forEach { dispatchVirtualInput(it, KeyEvent.ACTION_UP, fromUi = "passThrough:${currentCfg.label}") }
                                v.background = keycapDrawable(currentCfg, false)
                            }
                            false
                        } else {
                            true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                        val upIdx = event.actionIndex
                        if (action == MotionEvent.ACTION_POINTER_UP && event.getPointerId(upIdx) != activePointerId) {
                            return@setOnTouchListener true
                        }
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        if (!currentCfg.isHideHudAction && !currentCfg.isDrawerToggle) {
                            when (behavior) {
                                KeyBehavior.TAP -> {
                                    // Timed release runnable sends real ACTION_UP after TAP_HOLD_MS so Bedrock never drops 0ms taps
                                }
                                KeyBehavior.HOLD -> {
                                    logCtrlUi("HOLD up btn=${currentCfg.label} act=$action")
                                    v.background = keycapDrawable(currentCfg, false)
                                    heldKeyCodes.remove(currentCfg.id)?.asReversed()?.forEach { dispatchVirtualInput(it, KeyEvent.ACTION_UP, fromUi = "btn:${currentCfg.label}") }
                                }
                                KeyBehavior.REPEAT -> {
                                    logCtrlUi("REPEAT stop btn=${currentCfg.label}")
                                    v.background = keycapDrawable(currentCfg, false)
                                    stopRepeat(currentCfg.id)
                                }
                                KeyBehavior.TOGGLE -> Unit
                            }
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        return tv
    }

    private fun stopRepeat(buttonId: String) {
        repeatRunnables.remove(buttonId)?.let { handler.removeCallbacks(it) }
    }

    private fun sendTimedTap(codes: List<Int>, holdMs: Long = TAP_HOLD_MS, origin: String, onReleased: (() -> Unit)?) {
        codes.forEach { dispatchVirtualInput(it, KeyEvent.ACTION_DOWN, fromUi = origin) }
        lateinit var releaseTask: Runnable
        releaseTask = Runnable {
            pendingTapReleases.remove(releaseTask)
            codes.asReversed().forEach { dispatchVirtualInput(it, KeyEvent.ACTION_UP, fromUi = origin) }
            onReleased?.invoke()
        }
        pendingTapReleases.add(releaseTask)
        handler.postDelayed(releaseTask, holdMs)
    }

    private fun playMacroSequence(sequence: List<Int>, onComplete: (() -> Unit)? = null) {
        if (sequence.isEmpty()) {
            onComplete?.invoke()
            return
        }
        val stepGapMs = 65L
        sequence.forEachIndexed { idx, code ->
            val delay = idx * stepGapMs
            handler.postDelayed({
                if (isAttached && !isPanelOpen) {
                    sendTimedTap(listOf(code), holdMs = TAP_HOLD_MS, origin = "macro#$idx") {
                        if (idx == sequence.lastIndex) onComplete?.invoke()
                    }
                } else if (idx == sequence.lastIndex) {
                    onComplete?.invoke()
                }
            }, delay)
        }
    }

    private fun shortIconGlyph(name: String): String = when (name) {
        "arrow_up", "jump" -> "UP"
        "arrow_down", "sneak" -> "DN"
        "arrow_left" -> "LT"
        "arrow_right", "sprint" -> "RT"
        "drop" -> "Q"
        "eye" -> "CAM"
        "hud" -> "HUD"
        "chat" -> "TXT"
        "bag" -> "INV"
        "sword" -> "ATK"
        "pause" -> "II"
        "star" -> "*"
        else -> ""
    }

    private fun keycapDrawable(btn: VirtualKeyButton, active: Boolean): GradientDrawable = rectDrawable(
        fillColor = if (active) 0xE6D49B35.toInt() else parseColorWithAlpha(btn.bgColorHex, 0xFF17191C.toInt(), 0.84f),
        strokeColor = when {
            keysEditMode && btn.locked -> COLOR_DANGER
            keysEditMode -> COLOR_AMBER
            active -> COLOR_ACCENT
            else -> parseColorSafe(btn.borderColorHex, COLOR_BORDER)
        },
        strokeWidthDp = btn.borderWidthDp.coerceIn(0f, 3f).let { if (keysEditMode) maxOf(it, 1f) else it },
        radiusDp = btn.cornerRadiusDp.toFloat().coerceIn(0f, 12f)
    )

    private fun layoutVirtualKeys() {
        val layer = keysLayer ?: return
        if (layer.width <= 0 || layer.height <= 0) return
        val w = layer.width
        val h = layer.height
        for (i in 0 until layer.childCount) {
            val child = layer.getChildAt(i)
            val cfg = child.tag as? VirtualKeyButton ?: continue
            val cw = child.layoutParams?.width ?: dp((cfg.widthDp * cfg.scale).roundToInt())
            val ch = child.layoutParams?.height ?: dp((cfg.heightDp * cfg.scale).roundToInt())
            val maxX = (w - cw).coerceAtLeast(1)
            val maxY = (h - ch).coerceAtLeast(1)
            child.x = (cfg.xFraction * maxX).coerceIn(0f, maxX.toFloat())
            child.y = (cfg.yFraction * maxY).coerceIn(0f, maxY.toFloat())
        }
    }

    private fun currentMetaState(): Int {
        var meta = 0
        if ((activeKeyCounts[KeyEvent.KEYCODE_SHIFT_LEFT] ?: 0) > 0) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        if ((activeKeyCounts[KeyEvent.KEYCODE_SHIFT_RIGHT] ?: 0) > 0) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_RIGHT_ON
        if ((activeKeyCounts[KeyEvent.KEYCODE_CTRL_LEFT] ?: 0) > 0) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        if ((activeKeyCounts[KeyEvent.KEYCODE_CTRL_RIGHT] ?: 0) > 0) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_RIGHT_ON
        if ((activeKeyCounts[KeyEvent.KEYCODE_ALT_LEFT] ?: 0) > 0) meta = meta or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        if ((activeKeyCounts[KeyEvent.KEYCODE_ALT_RIGHT] ?: 0) > 0) meta = meta or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_RIGHT_ON
        if ((activeKeyCounts[KeyEvent.KEYCODE_META_LEFT] ?: 0) > 0) meta = meta or KeyEvent.META_META_ON or KeyEvent.META_META_LEFT_ON
        if ((activeKeyCounts[KeyEvent.KEYCODE_META_RIGHT] ?: 0) > 0) meta = meta or KeyEvent.META_META_ON or KeyEvent.META_META_RIGHT_ON
        if ((activeKeyCounts[KeyEvent.KEYCODE_CAPS_LOCK] ?: 0) > 0) meta = meta or KeyEvent.META_CAPS_LOCK_ON
        return meta
    }

    private fun logCtrlUi(msg: String) {
        if (controlsConfig.inputDebugLogEnabled) {
            Log.i(CTRL_LOG_TAG, "[CTRL_UI] $msg")
        }
    }

    private fun dispatchVirtualInput(keyCode: Int, action: Int, fromUi: String = "direct") {
        val now = SystemClock.uptimeMillis()
        val downTime = if (action == KeyEvent.ACTION_DOWN) {
            val prev = activeKeyCounts[keyCode] ?: 0
            activeKeyCounts[keyCode] = prev + 1
            keyDownTimes.getOrPut(keyCode) { now }
        } else {
            val prev = activeKeyCounts[keyCode] ?: 0
            if (prev <= 1) activeKeyCounts.remove(keyCode) else activeKeyCounts[keyCode] = prev - 1
            keyDownTimes.remove(keyCode) ?: now
        }
        val metaState = currentMetaState()
        logCtrlUi("dispatch origin=$fromUi code=$keyCode act=${if (action == KeyEvent.ACTION_DOWN) "DOWN" else "UP"} meta=$metaState")
        if (GameControlsStore.isMouseCode(keyCode)) {
            dispatchVirtualMouse(keyCode, action, downTime)
        } else {
            dispatchVirtualKey(keyCode, action, downTime, metaState)
        }
    }

    private fun dispatchVirtualMouse(mouseCode: Int, keyAction: Int, downTime: Long) {
        runCatching {
            val host = activity as? MinecraftHostActivity
            if (host != null) {
                host.injectGameMouseEvent(
                    mouseCode = mouseCode,
                    keyAction = keyAction,
                    downTime = downTime,
                    overlayRoot = rootLayer,
                    debugLog = controlsConfig.inputDebugLogEnabled
                )
                return
            }
            val now = SystemClock.uptimeMillis().coerceAtLeast(downTime)
            val cx = (rootLayer?.width ?: 1280) / 2f
            val cy = (rootLayer?.height ?: 720) / 2f
            val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE })
            val coords = arrayOf(MotionEvent.PointerCoords().apply { x = cx; y = cy; pressure = if (keyAction == KeyEvent.ACTION_DOWN) 1f else 0f })
            val mAction = if (keyAction == KeyEvent.ACTION_DOWN) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_UP
            val ev = MotionEvent.obtain(downTime, now, mAction, 1, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
            activity.dispatchTouchEvent(ev)
            ev.recycle()
        }.onFailure { err ->
            Log.w(TAG, "dispatchVirtualMouse failed for code=$mouseCode", err)
        }
    }

    private fun dispatchVirtualKey(keyCode: Int, action: Int, downTime: Long = SystemClock.uptimeMillis(), metaState: Int = 0) {
        runCatching {
            val host = activity as? MinecraftHostActivity
            if (host != null) {
                host.injectGameKeyEvent(
                    keyCode = keyCode,
                    action = action,
                    metaState = metaState,
                    downTime = downTime,
                    debugLog = controlsConfig.inputDebugLogEnabled
                )
                return
            }
            val now = SystemClock.uptimeMillis().coerceAtLeast(downTime)
            val ev = KeyEvent(
                downTime,
                now,
                action,
                keyCode,
                0,
                metaState,
                android.view.KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                0,
                InputDevice.SOURCE_KEYBOARD
            )
            activity.dispatchKeyEvent(ev)
        }.onFailure { err ->
            Log.w(TAG, "dispatchVirtualKey failed for key=$keyCode", err)
        }
    }

    // -------------------------------------------------------------------------
    // Live HUD renderer (Images, Videos, Widgets + anchor drag-to-move edit mode)
    // -------------------------------------------------------------------------

    private fun rebuildHudWidgets() {
        val layer = hudLayer ?: return
        releaseVideoPlayers()
        dynamicTextViews.clear()
        layer.removeAllViews()

        if (!activeProfile.showInGameHud) return

        for (w in activeProfile.hudWidgets) {
            if (!w.enabled) continue
            val view = buildHudWidgetView(w)
            view.tag = w
            val sx = if (w.lockAspect) 1f else w.scaleX
            val sy = if (w.lockAspect) 1f else w.scaleY
            val lp = FrameLayout.LayoutParams(
                dp((w.widthDp * w.scale * sx).roundToInt()).coerceAtLeast(dp(24)),
                dp((w.heightDp * w.scale * sy).roundToInt()).coerceAtLeast(dp(18))
            )
            layer.addView(view, lp)
        }
        layoutHudWidgets()
        updateDynamicHudTexts()
    }

    private fun buildMediaPlaceholder(label: String): TextView = TextView(activity).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(COLOR_AMBER)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        setBackgroundColor(0x442A1818)
    }

    private fun buildHudWidgetView(w: HudWidgetConfig): View {
        val radiusPx = dp(w.cornerRadiusDp).toFloat()
        val bgColor = parseColorWithAlpha(w.bgColorHex, 0xFF14161A.toInt(), w.bgAlpha)
        val borderColor = when {
            hudEditMode && w.locked -> COLOR_DANGER
            hudEditMode -> COLOR_AMBER
            else -> parseColorSafe(w.borderColorHex, COLOR_BORDER_STRONG)
        }
        val textColor = parseColorSafe(w.textColorHex, COLOR_TEXT_MAIN)
        val strokePx = if (hudEditMode) dp(1).coerceAtLeast(1) else (w.borderWidthDp * density).roundToInt()
        val shouldClipMedia = w.cornerRadiusDp > 0 && w.mediaScaleMode != BackgroundScaleMode.FIT

        val view: View = when (w.type) {
            HudWidgetType.SHAPE -> ShapeWidgetView(activity, w.shapeType, bgColor, borderColor, if (hudEditMode) 1.5f else w.borderWidthDp, w.cornerRadiusDp)
            HudWidgetType.IMAGE_WIDGET -> {
                val container = FrameLayout(activity).apply {
                    background = GradientDrawable().apply {
                        setColor(bgColor); cornerRadius = radiusPx
                        if (strokePx > 0) setStroke(strokePx, borderColor)
                    }
                    if (shouldClipMedia) {
                        outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(v: View, outline: Outline) { outline.setRoundRect(0, 0, v.width, v.height, radiusPx) }
                        }
                        clipToOutline = true
                    } else {
                        clipToOutline = false
                    }
                }
                val file = w.mediaPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                if (file != null) {
                    val bmp = runCatching {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.absolutePath, opts)
                        val target = dp((w.widthDp * w.scale).roundToInt()).coerceAtLeast(128)
                        var sample = 1
                        while (opts.outWidth / sample > target * 2 || opts.outHeight / sample > target * 2) sample *= 2
                        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                    }.getOrNull()
                    if (bmp != null) {
                        val iv = ImageView(activity).apply {
                            setImageBitmap(bmp)
                            scaleType = when (w.mediaScaleMode) {
                                BackgroundScaleMode.CROP -> ImageView.ScaleType.CENTER_CROP
                                BackgroundScaleMode.FIT -> ImageView.ScaleType.FIT_CENTER
                                BackgroundScaleMode.STRETCH -> ImageView.ScaleType.FIT_XY
                            }
                            val z = w.mediaZoom.coerceIn(1f, 3f)
                            scaleX = z; scaleY = z
                        }
                        container.addView(iv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    } else {
                        container.addView(buildMediaPlaceholder("IMG —"), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    }
                } else {
                    container.addView(buildMediaPlaceholder(if (w.mediaPath.isNullOrBlank()) "IMG" else "IMG —"), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                }
                container
            }
            HudWidgetType.VIDEO_WIDGET -> {
                val container = FrameLayout(activity).apply {
                    background = GradientDrawable().apply {
                        setColor(bgColor); cornerRadius = radiusPx
                        if (strokePx > 0) setStroke(strokePx, borderColor)
                    }
                    if (shouldClipMedia) {
                        outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(v: View, outline: Outline) { outline.setRoundRect(0, 0, v.width, v.height, radiusPx) }
                        }
                        clipToOutline = true
                    } else {
                        clipToOutline = false
                    }
                }
                val file = w.mediaPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                val shouldPlay = file != null && (w.mediaPlaying || w.mediaAutoPlay) && hudLayer?.visibility == View.VISIBLE
                if (file == null) {
                    container.addView(buildMediaPlaceholder(if (w.mediaPath.isNullOrBlank()) "VID" else "VID —"), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                } else if (shouldPlay) {
                    runCatching {
                        val tv = TextureView(activity).apply {
                            val z = w.mediaZoom.coerceIn(1f, 3f)
                            scaleX = z; scaleY = z
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                                    val tvRef = this@apply
                                    runCatching {
                                        val mp = MediaPlayer().apply {
                                            setSurface(Surface(st))
                                            setDataSource(file.absolutePath)
                                            isLooping = w.mediaLoop && (w.mediaEndMs <= w.mediaStartMs || w.mediaEndMs <= 0L)
                                            val vol = if (w.mediaMuted) 0f else w.mediaVolume.coerceIn(0f, 1f)
                                            setVolume(vol, vol)
                                            setOnVideoSizeChangedListener { _, vw, vh -> applyTextureScale(tvRef, vw, vh, w.mediaScaleMode) }
                                            setOnErrorListener { failed, what, extra ->
                                                Log.w(TAG, "Video HUD playback error what=$what extra=$extra")
                                                runCatching { failed.reset(); failed.release() }
                                                activePlayers.removeAll { it.player === failed }
                                                handler.post {
                                                    container.removeAllViews()
                                                    container.addView(buildMediaPlaceholder("VID —"), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                                                }
                                                true
                                            }
                                            setOnPreparedListener { p ->
                                                if (w.mediaStartMs > 0L) p.seekTo(w.mediaStartMs.toInt())
                                                if (w.mediaPlaying) p.start()
                                            }
                                            prepareAsync()
                                        }
                                        activePlayers.add(ActiveVideoEntry(w.id, mp, w.mediaStartMs, w.mediaEndMs))
                                    }.onFailure { err ->
                                        Log.w(TAG, "Video HUD init failed", err)
                                        handler.post {
                                            container.removeAllViews()
                                            container.addView(buildMediaPlaceholder("VID —"), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                                        }
                                    }
                                }
                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit
                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                    activePlayers.filter { it.widgetId == w.id }.toList().forEach { entry ->
                                        runCatching { entry.player.stop(); entry.player.release() }
                                        activePlayers.remove(entry)
                                    }
                                    return true
                                }
                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                            }
                        }
                        container.addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    }.onFailure {
                        container.addView(buildMediaPlaceholder("VID —"), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    }
                }
                container
            }
            else -> {
                val effectiveBg = when (w.widgetStyle) {
                    HudWidgetStyle.BADGE -> bgColor
                    HudWidgetStyle.TEXT_ONLY -> Color.TRANSPARENT
                    HudWidgetStyle.MINIMAL -> parseColorWithAlpha(w.bgColorHex, 0xFF14161A.toInt(), (w.bgAlpha * 0.45f).coerceIn(0f, 0.45f))
                }
                val tv = TextView(activity).apply {
                    gravity = Gravity.CENTER
                    setTextColor(textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, w.textSizeSp.coerceIn(8f, 30f))
                    fontFeatureSettings = "tnum"
                    typeface = when (w.fontFamily) {
                        HudFontFamily.DEFAULT -> Typeface.DEFAULT
                        HudFontFamily.SANS -> Typeface.SANS_SERIF
                        HudFontFamily.MONOSPACE -> Typeface.MONOSPACE
                        HudFontFamily.SERIF -> Typeface.SERIF
                    }
                    setPadding(dp(w.paddingDp), dp(w.paddingDp / 2), dp(w.paddingDp), dp(w.paddingDp / 2))
                    background = when (w.widgetStyle) {
                        HudWidgetStyle.BADGE -> GradientDrawable().apply {
                            setColor(effectiveBg); cornerRadius = radiusPx
                            if (strokePx > 0) setStroke(strokePx, borderColor)
                        }
                        HudWidgetStyle.TEXT_ONLY -> if (hudEditMode) GradientDrawable().apply {
                            setColor(Color.TRANSPARENT); cornerRadius = radiusPx
                            setStroke(dp(1).coerceAtLeast(1), borderColor)
                        } else null
                        HudWidgetStyle.MINIMAL -> GradientDrawable().apply {
                            setColor(effectiveBg); cornerRadius = dp(2).toFloat()
                            setStroke(1, parseColorWithAlpha(w.borderColorHex, COLOR_BORDER_STRONG, 0.45f))
                        }
                    }
                    maxLines = 1
                    text = if (w.type == HudWidgetType.CUSTOM_TEXT) w.customText else w.type.shortTag
                }
                dynamicTextViews.add(DynamicHudEntry(w, tv, 0L))
                tv
            }
        }

        view.alpha = w.opacity.coerceIn(0.1f, 1f)
        view.rotation = w.rotationDeg
        if (hudEditMode) {
            view.isClickable = true
            view.isFocusable = false
            attachHudDragHandler(view)
        } else {
            view.isClickable = false
            view.isFocusable = false
        }
        return view
    }

    private fun attachHudDragHandler(view: View) {
        var dragStartX = 0f
        var dragStartY = 0f
        var viewStartX = 0f
        var viewStartY = 0f
        view.setOnTouchListener { v, event ->
            val parent = hudLayer ?: return@setOnTouchListener false
            val currentCfg = v.tag as? HudWidgetConfig ?: return@setOnTouchListener false
            if (currentCfg.locked) return@setOnTouchListener true
            val minX = safeLeft.toFloat()
            val maxX = (parent.width - safeRight - v.width).toFloat().coerceAtLeast(minX)
            val minY = safeTop.toFloat()
            val maxY = (parent.height - safeBottom - v.height).toFloat().coerceAtLeast(minY)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { dragStartX = event.rawX; dragStartY = event.rawY; viewStartX = v.x; viewStartY = v.y; true }
                MotionEvent.ACTION_MOVE -> {
                    v.x = (viewStartX + (event.rawX - dragStartX)).coerceIn(minX, maxX)
                    v.y = (viewStartY + (event.rawY - dragStartY)).coerceIn(minY, maxY)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val (xf, yf) = AppearanceStore.positionToFraction(
                        currentCfg.anchor, v.x, v.y,
                        parent.width.toFloat(), parent.height.toFloat(),
                        v.width.toFloat(), v.height.toFloat(),
                        safeLeft.toFloat(), safeTop.toFloat(), safeRight.toFloat(), safeBottom.toFloat()
                    )
                    val updated = currentCfg.copy(xFraction = xf, yFraction = yf)
                    v.tag = updated
                    activeProfile = activeProfile.copy(hudWidgets = activeProfile.hudWidgets.map { if (it.id == updated.id) updated else it })
                    AppearanceStore.saveProfile(activity.applicationContext, activeProfile)
                    true
                }
                else -> false
            }
        }
    }

    private fun layoutHudWidgets() {
        val layer = hudLayer ?: return
        val rw = layer.width; val rh = layer.height
        if (rw <= 0 || rh <= 0) return
        for (i in 0 until layer.childCount) {
            val child = layer.getChildAt(i)
            val w = child.tag as? HudWidgetConfig ?: continue
            val sx = if (w.lockAspect) 1f else w.scaleX
            val sy = if (w.lockAspect) 1f else w.scaleY
            val wPx = dp((w.widthDp * w.scale * sx).roundToInt()).coerceAtLeast(dp(24)).toFloat()
            val hPx = dp((w.heightDp * w.scale * sy).roundToInt()).coerceAtLeast(dp(18)).toFloat()
            val (px, py) = AppearanceStore.resolveWidgetPosition(
                w.anchor, w.xFraction, w.yFraction,
                rw.toFloat(), rh.toFloat(), wPx, hPx,
                safeLeft.toFloat(), safeTop.toFloat(), safeRight.toFloat(), safeBottom.toFloat()
            )
            child.x = px
            child.y = py
        }
    }

    private fun readBatteryPercent(): String {
        val pct = runCatching {
            val bm = activity.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val cap = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (cap in 0..100) cap else {
                val intent = activity.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val lvl = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                if (lvl >= 0 && scale > 0) (lvl * 100) / scale else -1
            }
        }.getOrDefault(-1)
        return if (pct in 0..100) "BAT $pct%" else "BAT —"
    }

    private fun readUsedRamLabel(): String {
        return runCatching {
            val am = activity.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return "RAM —"
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val usedGb = ((mi.totalMem - mi.availMem).coerceAtLeast(0L)) / (1024f * 1024f * 1024f)
            String.format(Locale.US, "RAM %.1fG", usedGb)
        }.getOrDefault("RAM —")
    }

    private fun updateDynamicHudTexts() {
        val now = SystemClock.uptimeMillis()
        val cpsStr = InGameMenuMetrics.formatCps(currentCps(), maxCps)
        val fpsStr = if (measuredFps > 0) "$measuredFps" else "—"
        val timerStr = InGameMenuMetrics.formatTimer(currentTimerSeconds())
        val clockStr = clockFmt.format(Date())
        var cachedBat: String? = null
        var cachedRam: String? = null
        for (entry in dynamicTextViews) {
            val interval = entry.config.updateIntervalMs.coerceIn(100, 5000).toLong()
            if (entry.lastUpdateMs != 0L && now - entry.lastUpdateMs < interval) continue
            entry.lastUpdateMs = now
            val tv = entry.view
            when (entry.config.type) {
                HudWidgetType.FPS -> tv.text = "FPS $fpsStr"
                HudWidgetType.CPS -> tv.text = "CPS $cpsStr"
                HudWidgetType.BATTERY -> tv.text = cachedBat ?: readBatteryPercent().also { cachedBat = it }
                HudWidgetType.RAM -> tv.text = cachedRam ?: readUsedRamLabel().also { cachedRam = it }
                HudWidgetType.COORDS -> tv.text = "XYZ: —"
                HudWidgetType.PING -> tv.text = "PING —"
                HudWidgetType.TIMER -> tv.text = timerStr
                HudWidgetType.CLOCK -> tv.text = clockStr
                HudWidgetType.VOICE_INDICATOR -> tv.text = "MIC"
                else -> Unit
            }
        }
        if (isPanelOpen) {
            liveFpsViews.forEach { it.text = fpsStr }
            liveCpsViews.forEach { it.text = cpsStr }
            liveClicksViews.forEach { it.text = "$totalClicks" }
            liveTimerViews.forEach { it.text = timerStr }
            liveClockViews.forEach { it.text = clockStr }
        }
    }

    // -------------------------------------------------------------------------
    // Corner trigger button & math
    // -------------------------------------------------------------------------

    private fun applyButtonBounds() {
        val root = rootLayer ?: return
        val btn = menuButton ?: return
        val rw = root.width; val rh = root.height
        if (rw <= 0 || rh <= 0) return
        val sizePx = dp(sizeDp)
        val lp = btn.layoutParams
        if (lp.width != sizePx || lp.height != sizePx) { lp.width = sizePx; lp.height = sizePx; btn.layoutParams = lp }
        val minX = safeLeft.toFloat(); val maxX = (rw - safeRight - sizePx).toFloat().coerceAtLeast(minX)
        val minY = safeTop.toFloat(); val maxY = (rh - safeBottom - sizePx).toFloat().coerceAtLeast(minY)
        btn.x = minX + (maxX - minX) * InGameMenuMetrics.clampFraction(xFraction)
        btn.y = minY + (maxY - minY) * InGameMenuMetrics.clampFraction(yFraction)
        btn.alpha = btnOpacity
    }

    private fun handleButtonTouch(view: View, event: MotionEvent): Boolean {
        val root = rootLayer ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX; downRawY = event.rawY; startBtnX = view.x; startBtnY = view.y
                downTimeMs = SystemClock.uptimeMillis(); isDragging = false
                view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(60).start()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX; val dy = event.rawY - downRawY
                if (!isDragging && hypot(dx, dy) >= DRAG_THRESHOLD_DP * density) isDragging = true
                if (isDragging) {
                    val sizePx = view.width.coerceAtLeast(dp(sizeDp))
                    val minX = safeLeft.toFloat(); val maxX = (root.width - safeRight - sizePx).toFloat().coerceAtLeast(minX)
                    val minY = safeTop.toFloat(); val maxY = (root.height - safeBottom - sizePx).toFloat().coerceAtLeast(minY)
                    val nx = (startBtnX + dx).coerceIn(minX, maxX); val ny = (startBtnY + dy).coerceIn(minY, maxY)
                    view.x = nx; view.y = ny
                    xFraction = if (maxX > minX) (nx - minX) / (maxX - minX) else DEFAULT_X
                    yFraction = if (maxY > minY) (ny - minY) / (maxY - minY) else DEFAULT_Y
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                view.animate().scaleX(1f).scaleY(1f).setDuration(70).start()
                if (isDragging) savePrefs()
                else if (event.actionMasked == MotionEvent.ACTION_UP && SystemClock.uptimeMillis() - downTimeMs <= TAP_MAX_MS) {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    togglePanel()
                }
                isDragging = false
                return true
            }
        }
        return false
    }

    private fun applyTextureScale(view: TextureView, vw: Int, vh: Int, mode: BackgroundScaleMode) {
        if (vw <= 0 || vh <= 0 || view.width <= 0 || view.height <= 0) return
        val tw = view.width.toFloat(); val th = view.height.toFloat()
        val m = Matrix()
        when (mode) {
            BackgroundScaleMode.CROP -> { val s = maxOf(tw / vw, th / vh); m.setScale((vw * s) / tw, (vh * s) / th, tw / 2f, th / 2f) }
            BackgroundScaleMode.FIT -> { val s = minOf(tw / vw, th / vh); m.setScale((vw * s) / tw, (vh * s) / th, tw / 2f, th / 2f) }
            BackgroundScaleMode.STRETCH -> Unit
        }
        view.setTransform(m)
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int = runCatching { Color.parseColor(hex) }.getOrDefault(fallback)
    private fun parseColorWithAlpha(hex: String, fallback: Int, alpha: Float): Int {
        val base = parseColorSafe(hex, fallback)
        return Color.argb((alpha.coerceIn(0f, 1f) * 255).roundToInt(), Color.red(base), Color.green(base), Color.blue(base))
    }
    private fun dp(value: Int): Int = (value * density).roundToInt()

    // -------------------------------------------------------------------------
    // Monochrome geometric icons & shapes
    // -------------------------------------------------------------------------

    private class MenuIconView(context: Context, private val kind: IconKind, iconColor: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = iconColor; style = Paint.Style.STROKE; strokeCap = Paint.Cap.SQUARE; strokeJoin = Paint.Join.MITER
        }
        private val rect = RectF()
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val sw = (minOf(w, h) * 0.11f).coerceAtLeast(1.2f)
            paint.strokeWidth = sw
            val p = sw * 1.15f
            when (kind) {
                IconKind.HUD -> {
                    rect.set(p, p * 1.3f, w - p, h - p * 1.3f); canvas.drawRect(rect, paint)
                    canvas.drawLine(w * 0.25f, h * 0.42f, w * 0.55f, h * 0.42f, paint)
                    canvas.drawLine(w * 0.25f, h * 0.62f, w * 0.72f, h * 0.62f, paint)
                }
                IconKind.BUTTONS -> {
                    val t = minOf(w, h) * 0.16f; val cx = w / 2f; val cy = h / 2f
                    path.reset(); path.moveTo(cx - t, p); path.lineTo(cx + t, p); path.lineTo(cx + t, cy - t)
                    path.lineTo(w - p, cy - t); path.lineTo(w - p, cy + t); path.lineTo(cx + t, cy + t)
                    path.lineTo(cx + t, h - p); path.lineTo(cx - t, h - p); path.lineTo(cx - t, cy + t)
                    path.lineTo(p, cy + t); path.lineTo(p, cy - t); path.lineTo(cx - t, cy - t); path.close()
                    canvas.drawPath(path, paint)
                }
                IconKind.IMAGES -> {
                    rect.set(p, p, w - p, h - p); canvas.drawRect(rect, paint)
                    path.reset(); path.moveTo(p, h * 0.74f); path.lineTo(w * 0.36f, h * 0.48f); path.lineTo(w * 0.62f, h * 0.68f); path.lineTo(w * 0.8f, h * 0.56f); path.lineTo(w - p, h * 0.74f)
                    canvas.drawPath(path, paint)
                }
                IconKind.VIDEOS -> {
                    rect.set(p, p * 1.3f, w - p, h - p * 1.3f); canvas.drawRect(rect, paint)
                    path.reset(); path.moveTo(w * 0.4f, h * 0.34f); path.lineTo(w * 0.68f, h * 0.5f); path.lineTo(w * 0.4f, h * 0.66f); path.close()
                    canvas.drawPath(path, paint)
                }
                IconKind.WIDGETS -> {
                    val cx = w / 2f; val cy = h * 0.55f; val r = minOf(w, h) * 0.33f
                    canvas.drawCircle(cx, cy, r, paint)
                    canvas.drawLine(cx, cy, cx + r * 0.45f, cy - r * 0.35f, paint)
                    canvas.drawLine(cx - r * 0.35f, p, cx + r * 0.35f, p, paint)
                }
                IconKind.VOICE -> {
                    val cx = w / 2f
                    rect.set(cx - w * 0.17f, p, cx + w * 0.17f, h * 0.56f); canvas.drawRoundRect(rect, w * 0.17f, w * 0.17f, paint)
                    rect.set(cx - w * 0.32f, h * 0.28f, cx + w * 0.32f, h * 0.72f); canvas.drawArc(rect, 0f, 180f, false, paint)
                    canvas.drawLine(cx, h * 0.72f, cx, h - p, paint)
                }
                IconKind.SETTINGS -> {
                    canvas.drawLine(p, h * 0.28f, w - p, h * 0.28f, paint)
                    canvas.drawLine(p, h * 0.50f, w - p, h * 0.50f, paint)
                    canvas.drawLine(p, h * 0.72f, w - p, h * 0.72f, paint)
                }
                IconKind.CLOSE -> {
                    val q = w * 0.2f; canvas.drawLine(q, q, w - q, h - q, paint); canvas.drawLine(w - q, q, q, h - q, paint)
                }
                IconKind.BACK -> {
                    path.reset(); path.moveTo(w * 0.66f, h * 0.2f); path.lineTo(w * 0.34f, h * 0.5f); path.lineTo(w * 0.66f, h * 0.8f); canvas.drawPath(path, paint)
                }
                IconKind.CHEVRON -> {
                    path.reset(); path.moveTo(w * 0.34f, h * 0.2f); path.lineTo(w * 0.66f, h * 0.5f); path.lineTo(w * 0.34f, h * 0.8f); canvas.drawPath(path, paint)
                }
                IconKind.MOVE -> {
                    val cx = w / 2f; val cy = h / 2f
                    canvas.drawLine(cx, p, cx, h - p, paint); canvas.drawLine(p, cy, w - p, cy, paint)
                    canvas.drawLine(cx - w * 0.16f, p + h * 0.16f, cx, p, paint); canvas.drawLine(cx + w * 0.16f, p + h * 0.16f, cx, p, paint)
                    canvas.drawLine(cx - w * 0.16f, h - p - h * 0.16f, cx, h - p, paint); canvas.drawLine(cx + w * 0.16f, h - p - h * 0.16f, cx, h - p, paint)
                    canvas.drawLine(p + w * 0.16f, cy - h * 0.16f, p, cy, paint); canvas.drawLine(p + w * 0.16f, cy + h * 0.16f, p, cy, paint)
                    canvas.drawLine(w - p - w * 0.16f, cy - h * 0.16f, w - p, cy, paint); canvas.drawLine(w - p - w * 0.16f, cy + h * 0.16f, w - p, cy, paint)
                }
            }
        }
    }

    private class ShapeWidgetView(context: Context, private val shapeType: HudShapeType, fillColor: Int, borderColor: Int, private val borderWidthDp: Float, private val cornerRadiusDp: Int) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor; style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = borderColor; style = Paint.Style.STROKE }
        private val rect = RectF(); private val path = Path()
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val sw = borderWidthDp * d
            strokePaint.strokeWidth = sw.coerceAtLeast(if (shapeType == HudShapeType.LINE) 1.5f * d else 0f)
            val pad = sw / 2f; rect.set(pad, pad, width - pad, height - pad)
            when (shapeType) {
                HudShapeType.ROUNDED_RECT -> { val r = cornerRadiusDp * d; canvas.drawRoundRect(rect, r, r, fillPaint); if (sw > 0f) canvas.drawRoundRect(rect, r, r, strokePaint) }
                HudShapeType.PILL -> { val r = height / 2f; canvas.drawRoundRect(rect, r, r, fillPaint); if (sw > 0f) canvas.drawRoundRect(rect, r, r, strokePaint) }
                HudShapeType.CIRCLE -> { canvas.drawOval(rect, fillPaint); if (sw > 0f) canvas.drawOval(rect, strokePaint) }
                HudShapeType.DIAMOND -> {
                    path.reset(); path.moveTo(width / 2f, pad); path.lineTo(width - pad, height / 2f); path.lineTo(width / 2f, height - pad); path.lineTo(pad, height / 2f); path.close()
                    canvas.drawPath(path, fillPaint); if (sw > 0f) canvas.drawPath(path, strokePaint)
                }
                HudShapeType.LINE -> canvas.drawLine(0f, height / 2f, width.toFloat(), height / 2f, strokePaint)
            }
        }
    }

    private class MenuFabView(context: Context) : View(context) {
        private var active = false
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_FAB_BG }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = COLOR_BORDER_STRONG }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.SQUARE; color = COLOR_TEXT_MAIN }
        private val rect = RectF()
        fun setActive(isActive: Boolean) {
            active = isActive
            rimPaint.color = if (isActive) COLOR_ACCENT else COLOR_BORDER
            fillPaint.color = if (isActive) 0xEE2B2416.toInt() else COLOR_FAB_BG
            invalidate()
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
            val inset = 1.0f * d; val radius = 8.0f * d
            rect.set(inset, inset, w - inset, h - inset)
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
            rimPaint.strokeWidth = (if (active) 1.5f else 1.0f) * d
            canvas.drawRoundRect(rect, radius, radius, rimPaint)
            iconPaint.strokeWidth = 1.8f * d
            val cx = w * 0.5f; val cy = h * 0.5f; val hw = w * 0.21f; val gap = h * 0.14f
            canvas.drawLine(cx - hw, cy - gap, cx + hw, cy - gap, iconPaint)
            canvas.drawLine(cx - hw, cy, cx + hw * 0.65f, cy, iconPaint)
            canvas.drawLine(cx - hw, cy + gap, cx + hw, cy + gap, iconPaint)
        }
    }
}
