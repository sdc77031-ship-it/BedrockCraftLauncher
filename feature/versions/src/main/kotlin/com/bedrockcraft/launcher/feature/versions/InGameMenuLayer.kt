package com.bedrockcraft.launcher.feature.versions

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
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
import com.bedrockcraft.launcher.core.model.HudFontFamily
import com.bedrockcraft.launcher.core.model.HudShapeType
import com.bedrockcraft.launcher.core.model.HudWidgetConfig
import com.bedrockcraft.launcher.core.model.HudWidgetType
import com.bedrockcraft.launcher.core.model.VirtualKeyButton
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Compact in-window Minecraft Bedrock / LeviLauncher-inspired game menu, live HUD renderer,
 * and virtual keycap layer.
 * - Attached directly inside `MinecraftHostActivity`'s `android.R.id.content` FrameLayout
 *   (single game window, zero `TYPE_APPLICATION_OVERLAY` / `SYSTEM_ALERT_WINDOW`).
 * - Neutral dark charcoal geometry with hairline dividers and crisp monochrome vector icons.
 * - Always reads/writes `applicationContext` storage so launcher and `:minecraft` stay in sync.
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

        // Neutral Minecraft Bedrock / LeviLauncher-style palette (no teal, no neon gradients)
        private const val COLOR_BACKDROP = 0x5A000000.toInt()
        private const val COLOR_PANEL_BG = 0xF219191C.toInt()
        private const val COLOR_HEADER_BG = 0xFF131316.toInt()
        private const val COLOR_SIDEBAR_BG = 0xFF151518.toInt()
        private const val COLOR_SURFACE_BTN = 0xFF27272D.toInt()
        private const val COLOR_SURFACE_ACTIVE = 0xFF25252B.toInt()
        private const val COLOR_DIVIDER = 0xFF2B2B32.toInt()
        private const val COLOR_BORDER = 0xFF3E3E47.toInt()
        private const val COLOR_BORDER_STRONG = 0xFF565662.toInt()
        private const val COLOR_TEXT_MAIN = 0xFFF2F2F4.toInt()
        private const val COLOR_TEXT_SUB = 0xFFA6A6B0.toInt()
        private const val COLOR_TEXT_DIM = 0xFF767682.toInt()
        private const val COLOR_MC_GREEN = 0xFF3C8527.toInt()
        private const val COLOR_MC_GREEN_LIGHT = 0xFF57A640.toInt()
        private const val COLOR_AMBER = 0xFFD99A2B.toInt()
        private const val COLOR_DANGER = 0xFFCE5959.toInt()
        private const val COLOR_FAB_BG = 0xD818181C.toInt()
        private const val COLOR_KEY_BG = 0xB818181C.toInt()
    }

    private enum class MenuTab {
        HUD,
        GAME,
        CONTROLS,
        VOICE,
        MORE
    }

    private sealed class DetailPage {
        data object HudProfiles : DetailPage()
        data object HudWidgets : DetailPage()
        data class HudWidgetSettings(val widgetId: String) : DetailPage()
        data object FeatureFps : DetailPage()
        data object FeatureCps : DetailPage()
        data object FeatureTimer : DetailPage()
        data object FeatureClock : DetailPage()
        data class FeatureHookInfo(val type: HudWidgetType) : DetailPage()
        data object MenuButtonSettings : DetailPage()
        data object KeyPresets : DetailPage()
        data object KeyList : DetailPage()
        data class KeySettings(val keyId: String) : DetailPage()
    }

    private enum class IconKind {
        HUD,
        GAME,
        CONTROLS,
        VOICE,
        MORE,
        CLOSE,
        BACK,
        CHEVRON,
        MOVE
    }

    private val prefs by lazy {
        activity.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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
    private var contentScroll: ScrollView? = null
    private var contentColumn: LinearLayout? = null

    private var selectedTab: MenuTab = MenuTab.HUD
    private var detailPage: DetailPage? = null
    private var lastUseTopTabs: Boolean? = null
    private var voiceFeedbackText: String? = null
    private var voiceOverlayRequested: Boolean = false

    // Live TextViews updated inside the open panel
    private var liveFpsViews = mutableListOf<TextView>()
    private var liveCpsViews = mutableListOf<TextView>()
    private var liveClicksViews = mutableListOf<TextView>()
    private var liveTimerViews = mutableListOf<TextView>()
    private var liveClockViews = mutableListOf<TextView>()

    private var isAttached = false
    var isPanelOpen: Boolean = false
        private set

    // Active Appearance Profile, Virtual Keycaps & dynamic HUD widget bindings
    private var activeProfile: AppearanceProfile = AppearanceStore.presetMinimal()
    private var controlsConfig: GameControlsConfig = GameControlsStore.presetMinimal()
    private var keysEditMode: Boolean = false
    private var hudEditMode: Boolean = false
    private val toggledKeys = mutableSetOf<Int>()
    private val dynamicTextViews = mutableListOf<Pair<HudWidgetType, TextView>>()
    private val activePlayers = mutableListOf<Triple<MediaPlayer, Long, Long>>() // player, startMs, endMs
    private val clockFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    // Real metrics (Choreographer FPS + dispatchTouchEvent CPS + session Timer)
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
            for ((mp, sMs, eMs) in activePlayers) {
                runCatching {
                    if (eMs > sMs && eMs > 0L && mp.isPlaying && mp.currentPosition >= eMs) {
                        mp.seekTo(sMs.toInt().coerceAtLeast(0))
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
        if (isPanelOpen) {
            applyPanelDimensions()
        }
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
                    "attached_in_window_hud=${activeProfile.hudWidgets.count { it.enabled }}_keys=${controlsConfig.buttons.size}"
                )
                Log.i(TAG, "Attached redesigned in-window menu, HUD & virtual keycaps")
            }.onFailure { err ->
                Log.e(TAG, "Failed to attach in-game menu layer", err)
            }
        }
    }

    fun maybeRequestUnbufferedTouch(event: MotionEvent) {
        if (!controlsConfig.unbufferedTouchEnabled) return
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            runCatching {
                activity.window?.decorView?.requestUnbufferedDispatch(event)
            }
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
            activePlayers.forEach { (mp, _, _) -> runCatching { mp.start() } }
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
        handler.removeCallbacks(hudTickRunnable)
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        activePlayers.forEach { (mp, _, _) -> runCatching { if (mp.isPlaying) mp.pause() } }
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
            val parent = rootLayer?.parent as? ViewGroup
            parent?.removeView(rootLayer)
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
        contentScroll = null
        contentColumn = null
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

    private fun releaseVideoPlayers() {
        activePlayers.forEach { (p, _, _) -> runCatching { p.stop(); p.release() } }
        activePlayers.clear()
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
        }

        val fabSizePx = dp(sizeDp)
        val fab = MenuFabView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(fabSizePx, fabSizePx)
            alpha = btnOpacity
            contentDescription = "BedrockCraft Menu"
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
        backdrop.addView(
            shell,
            FrameLayout.LayoutParams(
                dp(480),
                dp(300),
                Gravity.CENTER
            )
        )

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
            background = rectDrawable(0xEE18181C.toInt(), strokeColor = COLOR_AMBER, strokeWidthDp = 1f, radiusDp = 2f)
            setPadding(dp(10), dp(5), dp(6), dp(5))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = dp(8)
            }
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
            minHeight = dp(24)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(26)
            )
        }
        bar.addView(label)
        bar.addView(doneBtn)
        return bar
    }

    private fun updateEditBanner() {
        val bar = editBanner ?: return
        val lp = bar.layoutParams as? FrameLayout.LayoutParams
        lp?.topMargin = (safeTop + dp(2)).coerceAtLeast(dp(8))
        bar.layoutParams = lp
        when {
            hudEditMode -> {
                editBannerText?.text = tr("Перетащите элементы HUD", "Drag HUD elements")
                bar.visibility = View.VISIBLE
                bar.bringToFront()
            }
            keysEditMode -> {
                editBannerText?.text = tr("Перетащите клавиши", "Drag virtual keys")
                bar.visibility = View.VISIBLE
                bar.bringToFront()
            }
            else -> {
                bar.visibility = View.GONE
            }
        }
    }

    // -------------------------------------------------------------------------
    // Panel shell & responsive layout
    // -------------------------------------------------------------------------

    private fun buildPanelShell(): LinearLayout {
        val shell = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = rectDrawable(COLOR_PANEL_BG, strokeColor = COLOR_BORDER, strokeWidthDp = 1f, radiusDp = 2f)
            isClickable = true
            isFocusable = true
        }

        // Top Bar: BedrockCraft | MC version | Close [X]
        val topBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COLOR_HEADER_BG)
            setPadding(dp(12), 0, dp(6), 0)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36))
        }

        val accentMark = View(activity).apply {
            background = rectDrawable(COLOR_MC_GREEN, strokeColor = COLOR_MC_GREEN_LIGHT, strokeWidthDp = 1f, radiusDp = 1f)
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(8) }
        }
        val brandText = TextView(activity).apply {
            text = "BedrockCraft"
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }
        val sep = TextView(activity).apply {
            text = "|"
            setTextColor(COLOR_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(7), 0, dp(7), 0)
            isSingleLine = true
        }
        val versionText = TextView(activity).apply {
            text = "MC $versionLabel"
            setTextColor(COLOR_TEXT_SUB)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
            background = rectDrawable(Color.TRANSPARENT, strokeColor = Color.TRANSPARENT, strokeWidthDp = 0f, radiusDp = 2f)
            contentDescription = tr("Закрыть", "Close")
            addView(
                MenuIconView(activity, IconKind.CLOSE, COLOR_TEXT_SUB),
                FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER)
            )
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                closePanel()
            }
        }
        topBar.addView(accentMark)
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
        if (lastUseTopTabs != spec.useTopTabs) {
            renderPanel()
        }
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
            isFillViewport = false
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

        contentScroll = scroll
        contentColumn = column

        populateContent(column)
        updateDynamicHudTexts()
    }

    private fun tabLabel(tab: MenuTab): String = when (tab) {
        MenuTab.HUD -> "HUD"
        MenuTab.GAME -> tr("Игровые функции", "Game Features")
        MenuTab.CONTROLS -> tr("Управление", "Controls")
        MenuTab.VOICE -> tr("Голосовой чат", "Voice Chat")
        MenuTab.MORE -> tr("Дополнительно", "More")
    }

    private fun tabIcon(tab: MenuTab): IconKind = when (tab) {
        MenuTab.HUD -> IconKind.HUD
        MenuTab.GAME -> IconKind.GAME
        MenuTab.CONTROLS -> IconKind.CONTROLS
        MenuTab.VOICE -> IconKind.VOICE
        MenuTab.MORE -> IconKind.MORE
    }

    private fun buildSidebar(widthPx: Int): LinearLayout {
        val rail = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_SIDEBAR_BG)
            setPadding(0, dp(4), 0, dp(4))
            layoutParams = LinearLayout.LayoutParams(widthPx, LinearLayout.LayoutParams.MATCH_PARENT)
        }
        for (tab in MenuTab.entries) {
            val active = selectedTab == tab
            val item = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(if (active) COLOR_SURFACE_ACTIVE else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36))
                isClickable = true
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    selectedTab = tab
                    detailPage = null
                    voiceFeedbackText = null
                    renderPanel()
                }
            }
            val indicator = View(activity).apply {
                setBackgroundColor(if (active) COLOR_MC_GREEN_LIGHT else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(dp(3), LinearLayout.LayoutParams.MATCH_PARENT)
            }
            val icon = MenuIconView(
                activity,
                tabIcon(tab),
                if (active) COLOR_TEXT_MAIN else COLOR_TEXT_SUB
            ).apply {
                layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply {
                    marginStart = dp(9)
                    marginEnd = dp(8)
                }
            }
            val label = TextView(activity).apply {
                text = tabLabel(tab)
                setTextColor(if (active) COLOR_TEXT_MAIN else COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6)
                }
            }
            item.addView(indicator)
            item.addView(icon)
            item.addView(label)
            rail.addView(item)
        }
        return rail
    }

    private fun buildTopTabStrip(): HorizontalScrollView {
        val hsv = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(COLOR_SIDEBAR_BG)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36))
        }
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        for (tab in MenuTab.entries) {
            val active = selectedTab == tab
            val tabBox = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundColor(if (active) COLOR_SURFACE_ACTIVE else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
                )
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
                setPadding(dp(10), 0, dp(10), 0)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 0, 1f)
            }
            inner.addView(
                MenuIconView(activity, tabIcon(tab), if (active) COLOR_TEXT_MAIN else COLOR_TEXT_SUB),
                LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(6) }
            )
            inner.addView(TextView(activity).apply {
                text = tabLabel(tab)
                setTextColor(if (active) COLOR_TEXT_MAIN else COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                isSingleLine = true
            })
            val underline = View(activity).apply {
                setBackgroundColor(if (active) COLOR_MC_GREEN_LIGHT else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2))
            }
            tabBox.addView(inner)
            tabBox.addView(underline)
            row.addView(tabBox)
        }
        hsv.addView(row)
        return hsv
    }

    // -------------------------------------------------------------------------
    // Content routing (only selected section OR its detail sub-view)
    // -------------------------------------------------------------------------

    private fun populateContent(col: LinearLayout) {
        val page = detailPage
        if (page != null) {
            when (page) {
                is DetailPage.HudProfiles -> buildHudProfilesDetail(col)
                is DetailPage.HudWidgets -> buildHudWidgetsDetail(col)
                is DetailPage.HudWidgetSettings -> buildHudWidgetSettingsDetail(col, page.widgetId)
                is DetailPage.FeatureFps -> buildFeatureFpsDetail(col)
                is DetailPage.FeatureCps -> buildFeatureCpsDetail(col)
                is DetailPage.FeatureTimer -> buildFeatureTimerDetail(col)
                is DetailPage.FeatureClock -> buildFeatureClockDetail(col)
                is DetailPage.FeatureHookInfo -> buildFeatureHookDetail(col, page.type)
                is DetailPage.MenuButtonSettings -> buildMenuButtonDetail(col)
                is DetailPage.KeyPresets -> buildKeyPresetsDetail(col)
                is DetailPage.KeyList -> buildKeyListDetail(col)
                is DetailPage.KeySettings -> buildKeySettingsDetail(col, page.keyId)
            }
            return
        }

        when (selectedTab) {
            MenuTab.HUD -> buildHudTab(col)
            MenuTab.GAME -> buildGameTab(col)
            MenuTab.CONTROLS -> buildControlsTab(col)
            MenuTab.VOICE -> buildVoiceTab(col)
            MenuTab.MORE -> buildMoreTab(col)
        }
    }

    // --- Tab 1: HUD ----------------------------------------------------------

    private fun buildHudTab(col: LinearLayout) {
        addSectionHeader(col, "HUD")

        addToggleRow(
            col,
            title = tr("HUD в игре", "In-game HUD"),
            subtitle = tr("Показывать активные виджеты поверх игры", "Show active widgets over gameplay"),
            checked = activeProfile.showInGameHud
        ) {
            activeProfile = activeProfile.copy(showInGameHud = !activeProfile.showInGameHud)
            AppearanceStore.saveProfile(activity.applicationContext, activeProfile)
            rebuildHudWidgets()
            renderPanel()
        }

        val enabledCount = activeProfile.hudWidgets.count { it.enabled }
        val totalCount = activeProfile.hudWidgets.size
        val canEditPlacement = activeProfile.showInGameHud && enabledCount > 0

        addActionRow(
            col,
            title = tr("Расположение элементов", "Edit element layout"),
            subtitle = if (canEditPlacement) {
                tr("Закроет меню для перетаскивания по экрану", "Close menu to drag widgets on screen")
            } else {
                tr("Включите HUD и хотя бы один элемент", "Enable HUD and at least one element")
            },
            trailingIcon = IconKind.MOVE,
            enabled = canEditPlacement
        ) {
            hudEditMode = true
            keysEditMode = false
            closePanel()
            rebuildHudWidgets()
            updateEditBanner()
        }

        addNavRow(
            col,
            title = tr("Профиль HUD", "HUD profile"),
            value = activeProfile.name
        ) {
            detailPage = DetailPage.HudProfiles
            renderPanel()
        }

        addNavRow(
            col,
            title = tr("Элементы и размер", "Elements & sizing"),
            value = "$enabledCount / $totalCount"
        ) {
            detailPage = DetailPage.HudWidgets
            renderPanel()
        }
    }

    private fun buildHudProfilesDetail(col: LinearLayout) {
        addBackHeader(col, tr("Профиль HUD", "HUD profile"))
        val profiles = AppearanceStore.loadAll(activity.applicationContext)
        for (prof in profiles) {
            val isCurrent = prof.id == activeProfile.id
            val enabledWidgets = prof.hudWidgets.count { it.enabled }
            addRowContainer(col, onClick = {
                if (!isCurrent) {
                    AppearanceStore.setActive(activity.applicationContext, prof.id)
                    activeProfile = AppearanceStore.getActive(activity.applicationContext)
                    rebuildHudWidgets()
                }
                detailPage = null
                renderPanel()
            }) {
                val info = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                info.addView(rowTitleText(prof.name, bold = isCurrent))
                info.addView(rowSubtitleText(tr("Элементов: $enabledWidgets из ${prof.hudWidgets.size}", "Elements: $enabledWidgets of ${prof.hudWidgets.size}")))
                addView(info)
                addView(makeStatusTag(if (isCurrent) tr("АКТИВЕН", "ACTIVE") else tr("ВЫБРАТЬ", "SELECT"), active = isCurrent))
            }
        }
    }

    private fun buildHudWidgetsDetail(col: LinearLayout) {
        addBackHeader(col, tr("Элементы HUD", "HUD elements"))
        if (activeProfile.hudWidgets.isEmpty()) {
            addNoteRow(col, tr("В этом профиле нет виджетов. Добавьте их в лаунчере.", "No widgets in this profile. Add them in the launcher."))
            return
        }
        for (w in activeProfile.hudWidgets) {
            addRowContainer(col, onClick = {
                detailPage = DetailPage.HudWidgetSettings(w.id)
                renderPanel()
            }) {
                val info = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(8)
                    }
                }
                info.addView(rowTitleText(widgetDisplayName(w)))
                val scalePct = (w.scale * 100f).roundToInt()
                val opPct = (w.opacity * 100f).roundToInt()
                info.addView(rowSubtitleText("${scalePct}% · ${tr("прозр.", "op.")} ${opPct}%"))
                addView(info)
                addView(makeToggleSwitch(w.enabled) {
                    updateWidget(w.id) { it.copy(enabled = !it.enabled) }
                    renderPanel()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(22)).apply { marginEnd = dp(6) }
                })
                addView(MenuIconView(activity, IconKind.CHEVRON, COLOR_TEXT_DIM), LinearLayout.LayoutParams(dp(12), dp(12)))
            }
        }
    }

    private fun buildHudWidgetSettingsDetail(col: LinearLayout, widgetId: String) {
        val w = activeProfile.hudWidgets.firstOrNull { it.id == widgetId }
        if (w == null) {
            detailPage = DetailPage.HudWidgets
            buildHudWidgetsDetail(col)
            return
        }
        addBackHeader(col, widgetDisplayName(w)) {
            detailPage = DetailPage.HudWidgets
            renderPanel()
        }

        addToggleRow(col, tr("Показывать элемент", "Visible"), null, w.enabled) {
            updateWidget(w.id) { it.copy(enabled = !it.enabled) }
            renderPanel()
        }

        addSliderRow(
            col,
            title = tr("Масштаб", "Scale"),
            valueText = "${(w.scale * 100f).roundToInt()}%",
            max = 170,
            progress = ((w.scale - 0.5f) * 100f).roundToInt().coerceIn(0, 170),
            formatValue = { "${50 + it}%" },
            onChanged = { v, commit ->
                val newScale = (0.5f + v / 100f).coerceIn(0.5f, 2.2f)
                updateWidget(w.id, persist = commit) { it.copy(scale = newScale) }
            }
        )

        addSliderRow(
            col,
            title = tr("Прозрачность", "Opacity"),
            valueText = "${(w.opacity * 100f).roundToInt()}%",
            max = 85,
            progress = ((w.opacity - 0.15f) * 100f).roundToInt().coerceIn(0, 85),
            formatValue = { "${15 + it}%" },
            onChanged = { v, commit ->
                val newOp = (0.15f + v / 100f).coerceIn(0.15f, 1.0f)
                updateWidget(w.id, persist = commit) { it.copy(opacity = newOp) }
            }
        )

        addSliderRow(
            col,
            title = tr("Фон подложки", "Background opacity"),
            valueText = "${(w.bgAlpha * 100f).roundToInt()}%",
            max = 100,
            progress = (w.bgAlpha * 100f).roundToInt().coerceIn(0, 100),
            formatValue = { "$it%" },
            onChanged = { v, commit ->
                val newAlpha = (v / 100f).coerceIn(0f, 1f)
                updateWidget(w.id, persist = commit) { it.copy(bgAlpha = newAlpha) }
            }
        )

        addActionRow(
            col,
            title = tr("Сбросить позицию", "Reset position"),
            subtitle = "X ${(w.xFraction * 100).roundToInt()}% · Y ${(w.yFraction * 100).roundToInt()}%"
        ) {
            updateWidget(w.id) { it.copy(xFraction = 0.04f, yFraction = 0.08f) }
            renderPanel()
        }
    }

    // --- Tab 2: Game Features ------------------------------------------------

    private fun buildGameTab(col: LinearLayout) {
        addSectionHeader(col, tr("Игровые функции", "Game features"))

        // FPS
        val fpsWidget = findWidget(HudWidgetType.FPS)
        addFeatureMetricRow(
            col,
            title = "FPS",
            metricText = if (measuredFps > 0) "$measuredFps" else "—",
            metricSink = liveFpsViews,
            widgetEnabled = fpsWidget?.enabled ?: false,
            onToggle = { toggleOrAddWidget(HudWidgetType.FPS) },
            onOpenDetail = {
                detailPage = DetailPage.FeatureFps
                renderPanel()
            }
        )

        // CPS
        val cpsWidget = findWidget(HudWidgetType.CPS)
        addFeatureMetricRow(
            col,
            title = "CPS",
            metricText = InGameMenuMetrics.formatCps(currentCps(), maxCps),
            metricSink = liveCpsViews,
            widgetEnabled = cpsWidget?.enabled ?: false,
            onToggle = { toggleOrAddWidget(HudWidgetType.CPS) },
            onOpenDetail = {
                detailPage = DetailPage.FeatureCps
                renderPanel()
            }
        )

        // Timer
        val timerWidget = findWidget(HudWidgetType.TIMER)
        addFeatureMetricRow(
            col,
            title = tr("Таймер", "Timer"),
            metricText = InGameMenuMetrics.formatTimer(currentTimerSeconds()),
            metricSink = liveTimerViews,
            widgetEnabled = timerWidget?.enabled ?: false,
            onToggle = { toggleOrAddWidget(HudWidgetType.TIMER) },
            onOpenDetail = {
                detailPage = DetailPage.FeatureTimer
                renderPanel()
            }
        )

        // Clock
        val clockWidget = findWidget(HudWidgetType.CLOCK)
        addFeatureMetricRow(
            col,
            title = tr("Часы", "Clock"),
            metricText = clockFmt.format(Date()),
            metricSink = liveClockViews,
            widgetEnabled = clockWidget?.enabled ?: false,
            onToggle = { toggleOrAddWidget(HudWidgetType.CLOCK) },
            onOpenDetail = {
                detailPage = DetailPage.FeatureClock
                renderPanel()
            }
        )

        // Honest native-hook-dependent items (present in AppearanceProfile model)
        addFeatureMetricRow(
            col,
            title = tr("Координаты (XYZ)", "Coordinates (XYZ)"),
            metricText = "—",
            metricSink = null,
            widgetEnabled = findWidget(HudWidgetType.COORDS)?.enabled ?: false,
            onToggle = { toggleOrAddWidget(HudWidgetType.COORDS) },
            onOpenDetail = {
                detailPage = DetailPage.FeatureHookInfo(HudWidgetType.COORDS)
                renderPanel()
            }
        )

        addFeatureMetricRow(
            col,
            title = tr("Пинг (Ping)", "Ping"),
            metricText = "—",
            metricSink = null,
            widgetEnabled = findWidget(HudWidgetType.PING)?.enabled ?: false,
            onToggle = { toggleOrAddWidget(HudWidgetType.PING) },
            onOpenDetail = {
                detailPage = DetailPage.FeatureHookInfo(HudWidgetType.PING)
                renderPanel()
            }
        )

        // Extra user widgets (custom text, image, video, shape, voice indicator)
        val extraCount = activeProfile.hudWidgets.count {
            it.type in setOf(
                HudWidgetType.CUSTOM_TEXT,
                HudWidgetType.IMAGE_WIDGET,
                HudWidgetType.VIDEO_WIDGET,
                HudWidgetType.SHAPE,
                HudWidgetType.VOICE_INDICATOR
            )
        }
        if (extraCount > 0) {
            addNavRow(
                col,
                title = tr("Медиа и фигуры", "Media & shapes"),
                value = "$extraCount"
            ) {
                detailPage = DetailPage.HudWidgets
                renderPanel()
            }
        }
    }

    private fun buildFeatureFpsDetail(col: LinearLayout) {
        addBackHeader(col, "FPS")
        addReadoutRow(col, tr("Текущее значение", "Current"), if (measuredFps > 0) "$measuredFps" else "—", liveFpsViews)
        addNoteRow(col, tr("Измеряется через Choreographer внутри окна Minecraft.", "Measured via Choreographer inside the Minecraft window."))
        val w = findWidget(HudWidgetType.FPS)
        addToggleRow(col, tr("Показывать в HUD", "Show on HUD"), null, w?.enabled ?: false) {
            toggleOrAddWidget(HudWidgetType.FPS)
        }
        if (w != null) {
            addNavRow(col, tr("Размер и прозрачность", "Size & opacity"), "${(w.scale * 100).roundToInt()}%") {
                detailPage = DetailPage.HudWidgetSettings(w.id)
                renderPanel()
            }
        }
    }

    private fun buildFeatureCpsDetail(col: LinearLayout) {
        addBackHeader(col, "CPS")
        addReadoutRow(col, tr("Текущий | макс.", "Current | max"), InGameMenuMetrics.formatCps(currentCps(), maxCps), liveCpsViews)
        addReadoutRow(col, tr("Всего нажатий", "Total taps"), "$totalClicks", liveClicksViews)
        addActionRow(col, tr("Сбросить CPS", "Reset CPS"), null) {
            clickTimestamps.clear()
            maxCps = 0
            totalClicks = 0L
            updateDynamicHudTexts()
        }
        val w = findWidget(HudWidgetType.CPS)
        addToggleRow(col, tr("Показывать в HUD", "Show on HUD"), null, w?.enabled ?: false) {
            toggleOrAddWidget(HudWidgetType.CPS)
        }
        if (w != null) {
            addNavRow(col, tr("Размер и прозрачность", "Size & opacity"), "${(w.scale * 100).roundToInt()}%") {
                detailPage = DetailPage.HudWidgetSettings(w.id)
                renderPanel()
            }
        }
    }

    private fun buildFeatureTimerDetail(col: LinearLayout) {
        addBackHeader(col, tr("Таймер", "Timer"))
        addReadoutRow(col, tr("Время сессии", "Session time"), InGameMenuMetrics.formatTimer(currentTimerSeconds()), liveTimerViews)
        addButtonsRow(
            col,
            listOf(
                Triple(if (timerRunning) tr("Пауза", "Pause") else tr("Старт", "Start"), true) {
                    val now = SystemClock.uptimeMillis()
                    if (timerRunning) {
                        timerElapsedBaseMs += (now - timerStartedAtMs)
                        timerRunning = false
                    } else {
                        timerStartedAtMs = now
                        timerRunning = true
                    }
                    renderPanel()
                },
                Triple(tr("Сбросить", "Reset"), false) {
                    timerElapsedBaseMs = 0L
                    timerStartedAtMs = SystemClock.uptimeMillis()
                    updateDynamicHudTexts()
                }
            )
        )
        val w = findWidget(HudWidgetType.TIMER)
        addToggleRow(col, tr("Показывать в HUD", "Show on HUD"), null, w?.enabled ?: false) {
            toggleOrAddWidget(HudWidgetType.TIMER)
        }
        if (w != null) {
            addNavRow(col, tr("Размер и прозрачность", "Size & opacity"), "${(w.scale * 100).roundToInt()}%") {
                detailPage = DetailPage.HudWidgetSettings(w.id)
                renderPanel()
            }
        }
    }

    private fun buildFeatureClockDetail(col: LinearLayout) {
        addBackHeader(col, tr("Часы", "Clock"))
        addReadoutRow(col, tr("Системное время", "System time"), clockFmt.format(Date()), liveClockViews)
        val w = findWidget(HudWidgetType.CLOCK)
        addToggleRow(col, tr("Показывать в HUD", "Show on HUD"), null, w?.enabled ?: false) {
            toggleOrAddWidget(HudWidgetType.CLOCK)
        }
        if (w != null) {
            addNavRow(col, tr("Размер и прозрачность", "Size & opacity"), "${(w.scale * 100).roundToInt()}%") {
                detailPage = DetailPage.HudWidgetSettings(w.id)
                renderPanel()
            }
        }
    }

    private fun buildFeatureHookDetail(col: LinearLayout, type: HudWidgetType) {
        val title = if (type == HudWidgetType.COORDS) tr("Координаты (XYZ)", "Coordinates (XYZ)") else tr("Пинг (Ping)", "Ping")
        addBackHeader(col, title)
        val note = if (type == HudWidgetType.COORDS) {
            tr(
                "Точные координаты игрока внутри мира требуют нативного C++ хука Bedrock, который пока не встроен в эту сборку.",
                "Live player coordinates require a native Bedrock C++ hook not bundled in this build."
            )
        } else {
            tr(
                "Измерение пинга до активного сервера требует нативного сетевого хука Bedrock, который пока не встроен.",
                "Live server ping requires a native Bedrock network hook not bundled in this build."
            )
        }
        addNoteRow(col, note)
        val w = findWidget(type)
        addToggleRow(col, tr("Метка-заглушка в HUD", "HUD placeholder tag"), null, w?.enabled ?: false) {
            toggleOrAddWidget(type)
        }
    }

    // --- Tab 3: Controls -----------------------------------------------------

    private fun buildControlsTab(col: LinearLayout) {
        addSectionHeader(col, tr("Управление", "Controls"))

        addToggleRow(
            col,
            title = tr("Виртуальные клавиши", "Virtual keys"),
            subtitle = tr("Прямая отправка KeyEvent в игру", "Direct KeyEvent dispatch to game"),
            checked = controlsConfig.enabled
        ) {
            val next = !controlsConfig.enabled
            controlsConfig = GameControlsStore.save(activity.applicationContext, controlsConfig.copy(enabled = next))
            if (!next) keysEditMode = false
            rebuildVirtualKeys()
            updateEditBanner()
            renderPanel()
        }

        addActionRow(
            col,
            title = tr("Переместить клавиши", "Move keys"),
            subtitle = if (controlsConfig.enabled) {
                tr("Закроет меню для перетаскивания", "Close menu to drag keycaps")
            } else {
                tr("Сначала включите виртуальные клавиши", "Enable virtual keys first")
            },
            trailingIcon = IconKind.MOVE,
            enabled = controlsConfig.enabled
        ) {
            keysEditMode = true
            hudEditMode = false
            closePanel()
            rebuildVirtualKeys()
            updateEditBanner()
        }

        addToggleRow(
            col,
            title = tr("Сырой ввод (Unbuffered)", "Unbuffered touch"),
            subtitle = tr("Снижает задержку касаний", "Lower touch input latency"),
            checked = controlsConfig.unbufferedTouchEnabled
        ) {
            controlsConfig = GameControlsStore.save(
                activity.applicationContext,
                controlsConfig.copy(unbufferedTouchEnabled = !controlsConfig.unbufferedTouchEnabled)
            )
            renderPanel()
        }

        addNavRow(
            col,
            title = tr("Кнопка меню", "Menu button"),
            value = "${sizeDp}dp · ${(btnOpacity * 100).roundToInt()}%"
        ) {
            detailPage = DetailPage.MenuButtonSettings
            renderPanel()
        }

        addNavRow(
            col,
            title = tr("Раскладка клавиш", "Key presets"),
            value = "${controlsConfig.buttons.size}"
        ) {
            detailPage = DetailPage.KeyPresets
            renderPanel()
        }

        val visibleCount = controlsConfig.buttons.count { it.visible }
        addNavRow(
            col,
            title = tr("Список клавиш", "Keys list"),
            value = "$visibleCount / ${controlsConfig.buttons.size}"
        ) {
            detailPage = DetailPage.KeyList
            renderPanel()
        }
    }

    private fun buildMenuButtonDetail(col: LinearLayout) {
        addBackHeader(col, tr("Кнопка меню", "Menu button"))

        addSectionHeader(col, tr("Угол экрана", "Screen corner"))
        addButtonsRow(
            col,
            listOf(
                Triple("TL", false) { xFraction = 0f; yFraction = 0f; applyButtonBounds(); savePrefs() },
                Triple("TR", false) { xFraction = 1f; yFraction = 0f; applyButtonBounds(); savePrefs() },
                Triple("BL", false) { xFraction = 0f; yFraction = 1f; applyButtonBounds(); savePrefs() },
                Triple("BR", false) { xFraction = 1f; yFraction = 1f; applyButtonBounds(); savePrefs() }
            )
        )

        addSliderRow(
            col,
            title = tr("Размер кнопки", "Button size"),
            valueText = "${sizeDp}dp",
            max = MAX_SIZE_DP - MIN_SIZE_DP,
            progress = (sizeDp - MIN_SIZE_DP).coerceIn(0, MAX_SIZE_DP - MIN_SIZE_DP),
            formatValue = { "${MIN_SIZE_DP + it}dp" },
            onChanged = { v, commit ->
                sizeDp = MIN_SIZE_DP + v
                applyButtonBounds()
                if (commit) savePrefs()
            }
        )

        addSliderRow(
            col,
            title = tr("Прозрачность кнопки", "Button opacity"),
            valueText = "${(btnOpacity * 100).roundToInt()}%",
            max = 75,
            progress = ((btnOpacity - MIN_OPACITY) * 100f).roundToInt().coerceIn(0, 75),
            formatValue = { "${((MIN_OPACITY + it / 100f) * 100).roundToInt()}%" },
            onChanged = { v, commit ->
                btnOpacity = (MIN_OPACITY + v / 100f).coerceIn(MIN_OPACITY, 1f)
                menuButton?.alpha = btnOpacity
                if (commit) savePrefs()
            }
        )
    }

    private fun buildKeyPresetsDetail(col: LinearLayout) {
        addBackHeader(col, tr("Раскладка клавиш", "Key presets"))
        val presets = listOf(
            Triple("Minimal", tr("Q, F5, HUD (по умолчанию выкл.)", "Q, F5, HUD (disabled by default)"), GameControlsStore.presetMinimal()),
            Triple("PvP", tr("9 клавиш · Sprint/Sneak toggle · Unbuffered", "9 keys · Sprint/Sneak toggle · Unbuffered"), GameControlsStore.presetPvp()),
            Triple("Survival", tr("Q, F5, T, HUD, ESC", "Q, F5, T, HUD, ESC"), GameControlsStore.presetSurvival())
        )
        for ((name, desc, cfg) in presets) {
            addActionRow(col, title = name, subtitle = desc) {
                toggledKeys.clear()
                controlsConfig = GameControlsStore.save(activity.applicationContext, cfg)
                rebuildVirtualKeys()
                detailPage = null
                renderPanel()
            }
        }
    }

    private fun buildKeyListDetail(col: LinearLayout) {
        addBackHeader(col, tr("Список клавиш", "Keys list"))
        if (controlsConfig.buttons.isEmpty()) {
            addNoteRow(col, tr("Клавиши не настроены.", "No virtual keys configured."))
            return
        }
        for (btn in controlsConfig.buttons) {
            addRowContainer(col, onClick = {
                detailPage = DetailPage.KeySettings(btn.id)
                renderPanel()
            }) {
                val info = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(8)
                    }
                }
                info.addView(rowTitleText(btn.label))
                info.addView(
                    rowSubtitleText(
                        "${btn.widthDp}×${btn.heightDp}dp · ${(btn.opacity * 100).roundToInt()}%" +
                            if (btn.toggleMode) " · Toggle" else ""
                    )
                )
                addView(info)
                addView(makeToggleSwitch(btn.visible) {
                    updateKey(btn.id) { it.copy(visible = !it.visible) }
                    renderPanel()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(22)).apply { marginEnd = dp(6) }
                })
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
        addBackHeader(col, tr("Клавиша: ${btn.label}", "Key: ${btn.label}")) {
            detailPage = DetailPage.KeyList
            renderPanel()
        }

        addToggleRow(col, tr("Видимость", "Visible"), null, btn.visible) {
            updateKey(btn.id) { it.copy(visible = !it.visible) }
            renderPanel()
        }

        if (!btn.isHideHudAction) {
            addToggleRow(col, tr("Удержание (Toggle)", "Toggle mode"), null, btn.toggleMode) {
                toggledKeys.remove(btn.keyCode)
                updateKey(btn.id) { it.copy(toggleMode = !it.toggleMode) }
                renderPanel()
            }
        }

        addSliderRow(
            col,
            title = tr("Ширина", "Width"),
            valueText = "${btn.widthDp}dp",
            max = 90,
            progress = (btn.widthDp - 30).coerceIn(0, 90),
            formatValue = { "${30 + it}dp" },
            onChanged = { v, commit ->
                updateKey(btn.id, persist = commit) { it.copy(widthDp = 30 + v) }
            }
        )

        addSliderRow(
            col,
            title = tr("Высота", "Height"),
            valueText = "${btn.heightDp}dp",
            max = 68,
            progress = (btn.heightDp - 28).coerceIn(0, 68),
            formatValue = { "${28 + it}dp" },
            onChanged = { v, commit ->
                updateKey(btn.id, persist = commit) { it.copy(heightDp = 28 + v) }
            }
        )

        addSliderRow(
            col,
            title = tr("Прозрачность", "Opacity"),
            valueText = "${(btn.opacity * 100).roundToInt()}%",
            max = 85,
            progress = ((btn.opacity - 0.15f) * 100f).roundToInt().coerceIn(0, 85),
            formatValue = { "${15 + it}%" },
            onChanged = { v, commit ->
                updateKey(btn.id, persist = commit) { it.copy(opacity = (0.15f + v / 100f).coerceIn(0.15f, 1f)) }
            }
        )
    }

    // --- Tab 4: Voice Chat ---------------------------------------------------

    private fun buildVoiceTab(col: LinearLayout) {
        addSectionHeader(col, tr("Голосовой чат", "Voice chat"))

        val running = isVoiceServiceRunning()
        addRowContainer(col, onClick = null) {
            val info = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(rowTitleText(tr("Сервис голоса", "Voice service")))
            info.addView(
                rowSubtitleText(
                    if (running) {
                        tr("Работает в основном процессе лаунчера", "Running in main launcher process")
                    } else {
                        tr("Не запущен. Подключение во вкладке Voice.", "Not running. Join a room in the Voice tab.")
                    }
                )
            )
            addView(info)
            addView(makeStatusTag(if (running) tr("АКТИВЕН", "ACTIVE") else tr("ВЫКЛ", "OFF"), active = running))
        }

        addActionRow(
            col,
            title = tr("Переключить микрофон", "Toggle mute"),
            subtitle = tr("Отправит команду в VoiceForegroundService", "Sends command to VoiceForegroundService"),
            enabled = running
        ) {
            sendVoiceCommand(VOICE_ACTION_TOGGLE_MUTE)
            voiceFeedbackText = tr("Команда Mute отправлена", "Mute toggle sent")
            renderPanel()
        }

        addActionRow(
            col,
            title = if (voiceOverlayRequested) tr("Скрыть мини-окно голоса", "Hide voice pill") else tr("Показать мини-окно голоса", "Show voice pill"),
            subtitle = tr("Требует разрешение поверх окон, если включено", "Requires overlay permission when shown"),
            enabled = running
        ) {
            voiceOverlayRequested = !voiceOverlayRequested
            sendVoiceCommand(VOICE_ACTION_TOGGLE_OVERLAY) {
                putExtra(VOICE_EXTRA_SHOW_OVERLAY, voiceOverlayRequested)
            }
            voiceFeedbackText = if (voiceOverlayRequested) tr("Запрошен показ мини-окна", "Requested voice pill") else tr("Мини-окно скрыто", "Voice pill hidden")
            renderPanel()
        }

        addActionRow(
            col,
            title = tr("Отключиться от голоса", "Leave voice"),
            subtitle = null,
            titleColor = if (running) COLOR_DANGER else COLOR_TEXT_DIM,
            enabled = running
        ) {
            sendVoiceCommand(VOICE_ACTION_STOP)
            voiceOverlayRequested = false
            voiceFeedbackText = tr("Команда отключения отправлена", "Disconnect sent")
            renderPanel()
        }

        addActionRow(
            col,
            title = tr("Открыть лаунчер (Voice)", "Open launcher (Voice)"),
            subtitle = tr("Не закрывает Minecraft", "Keeps Minecraft running")
        ) {
            openLauncher()
        }

        voiceFeedbackText?.let { msg ->
            addNoteRow(col, msg)
        }
    }

    // --- Tab 5: More ---------------------------------------------------------

    private fun buildMoreTab(col: LinearLayout) {
        addSectionHeader(col, tr("Дополнительно", "More"))

        val fgsEnabled = GameForegroundService.isEnabled(activity.applicationContext)
        addToggleRow(
            col,
            title = tr("Защита в фоне (FGS)", "Background guard (FGS)"),
            subtitle = tr("Снижает риск выгрузки игры при сворачивании", "Reduces Android killing game in background"),
            checked = fgsEnabled
        ) {
            val next = !GameForegroundService.isEnabled(activity.applicationContext)
            GameForegroundService.setEnabled(activity.applicationContext, next)
            if (next) {
                GameForegroundService.start(activity.applicationContext, versionLabel)
            } else {
                GameForegroundService.stop(activity.applicationContext)
            }
            renderPanel()
        }

        addActionRow(
            col,
            title = tr("Обновить HUD и клавиши", "Reload HUD & keys"),
            subtitle = tr("Перечитать профили с диска", "Reload profiles from storage")
        ) {
            activeProfile = AppearanceStore.getActive(activity.applicationContext)
            controlsConfig = GameControlsStore.load(activity.applicationContext)
            rebuildHudWidgets()
            rebuildVirtualKeys()
            renderPanel()
        }

        addActionRow(
            col,
            title = tr("Сбросить CPS и таймер", "Reset CPS & timer"),
            subtitle = null
        ) {
            clickTimestamps.clear()
            maxCps = 0
            totalClicks = 0L
            timerElapsedBaseMs = 0L
            timerStartedAtMs = SystemClock.uptimeMillis()
            updateDynamicHudTexts()
        }

        addActionRow(
            col,
            title = tr("Свернуть в лаунчер", "Switch to launcher"),
            subtitle = tr("Переключиться без завершения игры", "Switch without closing Minecraft")
        ) {
            openLauncher()
        }

        addNoteRow(
            col,
            "Minecraft $versionLabel · ARM64 · In-Window\n" +
                tr("Без системного TYPE_APPLICATION_OVERLAY", "No system TYPE_APPLICATION_OVERLAY")
        )
    }

    // -------------------------------------------------------------------------
    // Compact UI building blocks (flat, neutral, crisp dividers)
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
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(34))
            isClickable = true
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                if (onBack != null) onBack() else {
                    detailPage = null
                    renderPanel()
                }
            }
        }
        bar.addView(
            MenuIconView(activity, IconKind.BACK, COLOR_TEXT_SUB),
            LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginStart = dp(4); marginEnd = dp(8) }
        )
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

    private fun addRowContainer(
        parent: LinearLayout,
        onClick: (() -> Unit)?,
        enabled: Boolean = true,
        content: LinearLayout.() -> Unit
    ) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minimumHeight = dp(38)
            alpha = if (enabled) 1f else 0.45f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            if (onClick != null && enabled) {
                isClickable = true
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                }
            }
        }
        row.content()
        parent.addView(row)
        parent.addView(hairlineHorizontal(COLOR_DIVIDER))
    }

    private fun addToggleRow(
        parent: LinearLayout,
        title: String,
        subtitle: String?,
        checked: Boolean,
        onToggle: () -> Unit
    ) {
        addRowContainer(parent, onClick = onToggle) {
            val info = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(10)
                }
            }
            info.addView(rowTitleText(title))
            if (!subtitle.isNullOrBlank()) info.addView(rowSubtitleText(subtitle))
            addView(info)
            addView(makeToggleSwitch(checked, onToggle), LinearLayout.LayoutParams(dp(44), dp(22)))
        }
    }

    private fun addNavRow(
        parent: LinearLayout,
        title: String,
        value: String,
        onClick: () -> Unit
    ) {
        addRowContainer(parent, onClick = onClick) {
            addView(rowTitleText(title).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            })
            addView(TextView(activity).apply {
                text = value
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.MONOSPACE
                isSingleLine = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
            })
            addView(MenuIconView(activity, IconKind.CHEVRON, COLOR_TEXT_DIM), LinearLayout.LayoutParams(dp(12), dp(12)))
        }
    }

    private fun addActionRow(
        parent: LinearLayout,
        title: String,
        subtitle: String?,
        trailingIcon: IconKind? = null,
        titleColor: Int = COLOR_TEXT_MAIN,
        enabled: Boolean = true,
        onClick: () -> Unit
    ) {
        addRowContainer(parent, onClick = onClick, enabled = enabled) {
            val info = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            }
            info.addView(rowTitleText(title, color = titleColor))
            if (!subtitle.isNullOrBlank()) info.addView(rowSubtitleText(subtitle))
            addView(info)
            if (trailingIcon != null) {
                addView(MenuIconView(activity, trailingIcon, COLOR_TEXT_SUB), LinearLayout.LayoutParams(dp(14), dp(14)))
            }
        }
    }

    private fun addFeatureMetricRow(
        parent: LinearLayout,
        title: String,
        metricText: String,
        metricSink: MutableList<TextView>?,
        widgetEnabled: Boolean,
        onToggle: () -> Unit,
        onOpenDetail: () -> Unit
    ) {
        addRowContainer(parent, onClick = onOpenDetail) {
            addView(rowTitleText(title).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            })
            val metricView = TextView(activity).apply {
                text = metricText
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.MONOSPACE
                isSingleLine = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
            }
            metricSink?.add(metricView)
            addView(metricView)
            addView(makeToggleSwitch(widgetEnabled, onToggle), LinearLayout.LayoutParams(dp(42), dp(22)).apply {
                marginEnd = dp(6)
            })
            addView(MenuIconView(activity, IconKind.CHEVRON, COLOR_TEXT_DIM), LinearLayout.LayoutParams(dp(12), dp(12)))
        }
    }

    private fun addReadoutRow(
        parent: LinearLayout,
        title: String,
        initialValue: String,
        sink: MutableList<TextView>
    ) {
        addRowContainer(parent, onClick = null) {
            addView(rowTitleText(title, color = COLOR_TEXT_SUB).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val valueView = TextView(activity).apply {
                text = initialValue
                setTextColor(COLOR_TEXT_MAIN)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.MONOSPACE
                isSingleLine = true
            }
            sink.add(valueView)
            addView(valueView)
        }
    }

    private fun addSliderRow(
        parent: LinearLayout,
        title: String,
        valueText: String,
        max: Int,
        progress: Int,
        formatValue: (Int) -> String,
        onChanged: (value: Int, commit: Boolean) -> Unit
    ) {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(7), dp(12), dp(6))
        }
        val top = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(rowTitleText(title).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val valView = TextView(activity).apply {
            text = valueText
            setTextColor(COLOR_TEXT_SUB)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.MONOSPACE
            isSingleLine = true
        }
        top.addView(valView)
        box.addView(top)

        val seek = SeekBar(activity).apply {
            this.max = max
            this.progress = progress.coerceIn(0, max)
            progressTintList = ColorStateList.valueOf(COLOR_MC_GREEN_LIGHT)
            thumbTintList = ColorStateList.valueOf(COLOR_TEXT_MAIN)
            progressBackgroundTintList = ColorStateList.valueOf(COLOR_BORDER_STRONG)
            setPadding(dp(2), dp(4), dp(2), dp(2))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    valView.text = formatValue(value)
                    onChanged(value, false)
                }

                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    onChanged(sb?.progress ?: progress, true)
                }
            })
        }
        box.addView(seek, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(26)))
        parent.addView(box)
        parent.addView(hairlineHorizontal(COLOR_DIVIDER))
    }

    private fun addButtonsRow(parent: LinearLayout, buttons: List<Triple<String, Boolean, () -> Unit>>) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        buttons.forEachIndexed { idx, (label, primary, onClick) ->
            row.addView(
                makeFlatButton(label, primary = primary, onClick = onClick).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(30), 1f).apply {
                        if (idx < buttons.lastIndex) marginEnd = dp(6)
                    }
                }
            )
        }
        parent.addView(row)
        parent.addView(hairlineHorizontal(COLOR_DIVIDER))
    }

    private fun addNoteRow(parent: LinearLayout, text: String) {
        parent.addView(TextView(activity).apply {
            this.text = text
            setTextColor(COLOR_TEXT_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        })
    }

    private fun rowTitleText(text: String, color: Int = COLOR_TEXT_MAIN, bold: Boolean = false): TextView =
        TextView(activity).apply {
            this.text = text
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }

    private fun rowSubtitleText(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(COLOR_TEXT_DIM)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun makeToggleSwitch(checked: Boolean, onToggle: () -> Unit): TextView = TextView(activity).apply {
        text = if (checked) "ON" else "OFF"
        gravity = Gravity.CENTER
        setTextColor(if (checked) COLOR_TEXT_MAIN else COLOR_TEXT_SUB)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        typeface = Typeface.DEFAULT_BOLD
        isSingleLine = true
        background = rectDrawable(
            fillColor = if (checked) COLOR_MC_GREEN else COLOR_SURFACE_BTN,
            strokeColor = if (checked) COLOR_MC_GREEN_LIGHT else COLOR_BORDER_STRONG,
            strokeWidthDp = 1f,
            radiusDp = 2f
        )
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onToggle()
        }
    }

    private fun makeStatusTag(label: String, active: Boolean): TextView = TextView(activity).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(if (active) COLOR_TEXT_MAIN else COLOR_TEXT_SUB)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
        typeface = Typeface.DEFAULT_BOLD
        isSingleLine = true
        setPadding(dp(7), dp(3), dp(7), dp(3))
        background = rectDrawable(
            fillColor = if (active) COLOR_MC_GREEN else COLOR_SURFACE_BTN,
            strokeColor = if (active) COLOR_MC_GREEN_LIGHT else COLOR_BORDER,
            strokeWidthDp = 1f,
            radiusDp = 2f
        )
    }

    private fun makeFlatButton(label: String, primary: Boolean = false, onClick: () -> Unit): TextView =
        TextView(activity).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            background = rectDrawable(
                fillColor = if (primary) COLOR_MC_GREEN else COLOR_SURFACE_BTN,
                strokeColor = if (primary) COLOR_MC_GREEN_LIGHT else COLOR_BORDER_STRONG,
                strokeWidthDp = 1f,
                radiusDp = 2f
            )
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun hairlineHorizontal(color: Int): View = View(activity).apply {
        setBackgroundColor(color)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
    }

    private fun hairlineVertical(color: Int): View = View(activity).apply {
        setBackgroundColor(color)
        layoutParams = LinearLayout.LayoutParams(1, LinearLayout.LayoutParams.MATCH_PARENT)
    }

    private fun rectDrawable(
        fillColor: Int,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthDp: Float = 0f,
        radiusDp: Float = 2f
    ): GradientDrawable = GradientDrawable().apply {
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
        val updatedWidgets = if (existing != null) {
            activeProfile.hudWidgets.map { if (it.id == existing.id) it.copy(enabled = !it.enabled) else it }
        } else {
            activeProfile.hudWidgets + AppearanceStore.createDefaultWidget(type).copy(enabled = true)
        }
        activeProfile = activeProfile.copy(hudWidgets = updatedWidgets)
        AppearanceStore.saveProfile(activity.applicationContext, activeProfile)
        rebuildHudWidgets()
        renderPanel()
    }

    private fun updateWidget(
        widgetId: String,
        persist: Boolean = true,
        transform: (HudWidgetConfig) -> HudWidgetConfig
    ) {
        activeProfile = activeProfile.copy(
            hudWidgets = activeProfile.hudWidgets.map { if (it.id == widgetId) transform(it) else it }
        )
        if (persist) {
            AppearanceStore.saveProfile(activity.applicationContext, activeProfile)
            rebuildHudWidgets()
        } else {
            val updated = activeProfile.hudWidgets.firstOrNull { it.id == widgetId } ?: return
            val layer = hudLayer ?: return
            for (i in 0 until layer.childCount) {
                val child = layer.getChildAt(i)
                val cfg = child.tag as? HudWidgetConfig ?: continue
                if (cfg.id == widgetId) {
                    child.tag = updated
                    child.alpha = updated.opacity.coerceIn(0.1f, 1f)
                    val lp = child.layoutParams
                    val targetW = dp((updated.widthDp * updated.scale).roundToInt()).coerceAtLeast(dp(24))
                    val targetH = dp((updated.heightDp * updated.scale).roundToInt()).coerceAtLeast(dp(18))
                    if (lp.width != targetW || lp.height != targetH) {
                        lp.width = targetW
                        lp.height = targetH
                        child.layoutParams = lp
                    }
                    (child.background as? GradientDrawable)?.setColor(
                        parseColorWithAlpha(updated.bgColorHex, 0xFF141418.toInt(), updated.bgAlpha)
                    )
                    layoutHudWidgets()
                    break
                }
            }
        }
    }

    private fun updateKey(
        keyId: String,
        persist: Boolean = true,
        transform: (VirtualKeyButton) -> VirtualKeyButton
    ) {
        val updated = controlsConfig.copy(
            buttons = controlsConfig.buttons.map { if (it.id == keyId) transform(it) else it }
        )
        controlsConfig = if (persist) {
            GameControlsStore.save(activity.applicationContext, updated)
        } else {
            GameControlsStore.sanitize(updated)
        }
        rebuildVirtualKeys()
    }

    private fun currentCps(): Int {
        val now = SystemClock.uptimeMillis()
        while (clickTimestamps.isNotEmpty() && now - clickTimestamps.first() > 1000L) {
            clickTimestamps.removeFirst()
        }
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
        }.onFailure { err ->
            Log.w(TAG, "Failed to switch to launcher", err)
        }
    }

    // -------------------------------------------------------------------------
    // Virtual keycaps layer (real KeyEvent dispatch)
    // -------------------------------------------------------------------------

    private fun rebuildVirtualKeys() {
        val layer = keysLayer ?: return
        layer.removeAllViews()
        if (!controlsConfig.enabled) {
            layer.visibility = View.GONE
            return
        }
        layer.visibility = View.VISIBLE
        for (btn in controlsConfig.buttons.filter { it.visible }) {
            layer.addView(buildVirtualKeyView(btn))
        }
        layoutVirtualKeys()
    }

    private fun buildVirtualKeyView(btn: VirtualKeyButton): TextView {
        val isLatched = btn.toggleMode && toggledKeys.contains(btn.keyCode)
        val tv = TextView(activity).apply {
            tag = btn
            text = btn.label
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            isSingleLine = true
            alpha = btn.opacity.coerceIn(0.15f, 1f)
            background = keycapDrawable(isLatched)
            layoutParams = FrameLayout.LayoutParams(dp(btn.widthDp), dp(btn.heightDp))
        }

        var dragStartX = 0f
        var dragStartY = 0f
        var viewStartX = 0f
        var viewStartY = 0f

        tv.setOnTouchListener { v, event ->
            val currentCfg = v.tag as? VirtualKeyButton ?: return@setOnTouchListener false
            if (keysEditMode) {
                val parent = keysLayer ?: return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dragStartX = event.rawX
                        dragStartY = event.rawY
                        viewStartX = v.x
                        viewStartY = v.y
                        true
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
                        val newXf = InGameMenuMetrics.clampFraction(v.x / maxX.toFloat(), 0.02f, 0.96f)
                        val newYf = InGameMenuMetrics.clampFraction(v.y / maxY.toFloat(), 0.04f, 0.94f)
                        val updatedBtn = currentCfg.copy(xFraction = newXf, yFraction = newYf)
                        v.tag = updatedBtn
                        controlsConfig = controlsConfig.copy(
                            buttons = controlsConfig.buttons.map { if (it.id == updatedBtn.id) updatedBtn else it }
                        )
                        GameControlsStore.save(activity.applicationContext, controlsConfig)
                        true
                    }
                    else -> false
                }
            } else {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        if (currentCfg.isHideHudAction) {
                            val hudVis = hudLayer?.visibility == View.VISIBLE
                            hudLayer?.visibility = if (hudVis) View.GONE else View.VISIBLE
                            dispatchVirtualKey(currentCfg.keyCode, KeyEvent.ACTION_DOWN)
                            dispatchVirtualKey(currentCfg.keyCode, KeyEvent.ACTION_UP)
                        } else if (currentCfg.toggleMode) {
                            val nowOn = if (toggledKeys.contains(currentCfg.keyCode)) {
                                toggledKeys.remove(currentCfg.keyCode)
                                dispatchVirtualKey(currentCfg.keyCode, KeyEvent.ACTION_UP)
                                false
                            } else {
                                toggledKeys.add(currentCfg.keyCode)
                                dispatchVirtualKey(currentCfg.keyCode, KeyEvent.ACTION_DOWN)
                                true
                            }
                            v.background = keycapDrawable(nowOn)
                        } else {
                            v.background = keycapDrawable(true)
                            dispatchVirtualKey(currentCfg.keyCode, KeyEvent.ACTION_DOWN)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (!currentCfg.isHideHudAction && !currentCfg.toggleMode) {
                            v.background = keycapDrawable(false)
                            dispatchVirtualKey(currentCfg.keyCode, KeyEvent.ACTION_UP)
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        return tv
    }

    private fun keycapDrawable(active: Boolean): GradientDrawable = rectDrawable(
        fillColor = if (active) 0xD93C8527.toInt() else COLOR_KEY_BG,
        strokeColor = when {
            keysEditMode -> COLOR_AMBER
            active -> COLOR_MC_GREEN_LIGHT
            else -> 0x77A0A0AC
        },
        strokeWidthDp = 1f,
        radiusDp = 2f
    )

    private fun layoutVirtualKeys() {
        val layer = keysLayer ?: return
        if (layer.width <= 0 || layer.height <= 0) return
        val w = layer.width
        val h = layer.height
        for (i in 0 until layer.childCount) {
            val child = layer.getChildAt(i)
            val cfg = child.tag as? VirtualKeyButton ?: continue
            val cw = child.layoutParams?.width ?: dp(cfg.widthDp)
            val ch = child.layoutParams?.height ?: dp(cfg.heightDp)
            val maxX = (w - cw).coerceAtLeast(1)
            val maxY = (h - ch).coerceAtLeast(1)
            child.x = (cfg.xFraction * maxX).coerceIn(0f, maxX.toFloat())
            child.y = (cfg.yFraction * maxY).coerceIn(0f, maxY.toFloat())
        }
    }

    private fun dispatchVirtualKey(keyCode: Int, action: Int) {
        val now = SystemClock.uptimeMillis()
        runCatching {
            val event = KeyEvent(now, now, action, keyCode, 0)
            activity.dispatchKeyEvent(event)
        }.onFailure { err ->
            Log.w(TAG, "dispatchVirtualKey failed for key=$keyCode", err)
        }
    }

    // -------------------------------------------------------------------------
    // Live HUD renderer + direct drag-to-move edit mode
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
            val lp = FrameLayout.LayoutParams(
                dp((w.widthDp * w.scale).roundToInt()).coerceAtLeast(dp(24)),
                dp((w.heightDp * w.scale).roundToInt()).coerceAtLeast(dp(18))
            )
            layer.addView(view, lp)
        }
        layoutHudWidgets()
        updateDynamicHudTexts()
    }

    private fun buildHudWidgetView(w: HudWidgetConfig): View {
        val radiusPx = dp(w.cornerRadiusDp).toFloat()
        val bgColor = parseColorWithAlpha(w.bgColorHex, 0xFF141418.toInt(), w.bgAlpha)
        val borderColor = if (hudEditMode) COLOR_AMBER else parseColorSafe(w.borderColorHex, COLOR_BORDER_STRONG)
        val textColor = parseColorSafe(w.textColorHex, COLOR_TEXT_MAIN)
        val strokePx = if (hudEditMode) dp(1).coerceAtLeast(1) else (w.borderWidthDp * density).roundToInt()

        val view: View = when (w.type) {
            HudWidgetType.SHAPE -> ShapeWidgetView(
                activity,
                w.shapeType,
                bgColor,
                borderColor,
                if (hudEditMode) 1.5f else w.borderWidthDp,
                w.cornerRadiusDp
            )
            HudWidgetType.IMAGE_WIDGET -> {
                val container = FrameLayout(activity).apply {
                    background = GradientDrawable().apply {
                        setColor(bgColor)
                        cornerRadius = radiusPx
                        if (strokePx > 0) setStroke(strokePx, borderColor)
                    }
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(v: View, outline: Outline) {
                            outline.setRoundRect(0, 0, v.width, v.height, radiusPx)
                        }
                    }
                    clipToOutline = true
                }
                val file = w.mediaPath?.let { File(it) }?.takeIf { it.exists() }
                if (file != null) {
                    val bmp = runCatching {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.absolutePath, opts)
                        val target = dp((w.widthDp * w.scale).roundToInt()).coerceAtLeast(128)
                        var sample = 1
                        while (opts.outWidth / sample > target * 2 || opts.outHeight / sample > target * 2) sample *= 2
                        val realOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                        BitmapFactory.decodeFile(file.absolutePath, realOpts)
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
                            scaleX = z
                            scaleY = z
                        }
                        container.addView(
                            iv,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
                container
            }
            HudWidgetType.VIDEO_WIDGET -> {
                val container = FrameLayout(activity).apply {
                    background = GradientDrawable().apply {
                        setColor(bgColor)
                        cornerRadius = radiusPx
                        if (strokePx > 0) setStroke(strokePx, borderColor)
                    }
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(v: View, outline: Outline) {
                            outline.setRoundRect(0, 0, v.width, v.height, radiusPx)
                        }
                    }
                    clipToOutline = true
                }
                val file = w.mediaPath?.let { File(it) }?.takeIf { it.exists() }
                if (file != null && w.mediaPlaying) {
                    runCatching {
                        val tv = TextureView(activity).apply {
                            val z = w.mediaZoom.coerceIn(1f, 3f)
                            scaleX = z
                            scaleY = z
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                                    val tvRef = this@apply
                                    runCatching {
                                        val mp = MediaPlayer().apply {
                                            setSurface(Surface(st))
                                            setDataSource(file.absolutePath)
                                            isLooping = w.mediaLoop && (w.mediaEndMs <= w.mediaStartMs || w.mediaEndMs <= 0L)
                                            val vol = if (w.mediaMuted) 0f else 1f
                                            setVolume(vol, vol)
                                            setOnVideoSizeChangedListener { _, vw, vh ->
                                                applyTextureScale(tvRef, vw, vh, w.mediaScaleMode)
                                            }
                                            setOnPreparedListener { p ->
                                                if (w.mediaStartMs > 0L) p.seekTo(w.mediaStartMs.toInt())
                                                p.start()
                                            }
                                            prepareAsync()
                                        }
                                        activePlayers.add(Triple(mp, w.mediaStartMs, w.mediaEndMs))
                                    }.onFailure { err ->
                                        Log.w(TAG, "Video HUD widget init failed", err)
                                    }
                                }

                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit
                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                            }
                        }
                        container.addView(
                            tv,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                    }.onFailure { err ->
                        Log.w(TAG, "Video HUD widget view failed", err)
                    }
                }
                container
            }
            else -> {
                val tv = TextView(activity).apply {
                    gravity = Gravity.CENTER
                    setTextColor(textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, w.textSizeSp.coerceIn(8f, 30f))
                    typeface = when (w.fontFamily) {
                        HudFontFamily.DEFAULT -> Typeface.DEFAULT
                        HudFontFamily.SANS -> Typeface.SANS_SERIF
                        HudFontFamily.MONOSPACE -> Typeface.MONOSPACE
                        HudFontFamily.SERIF -> Typeface.SERIF
                    }
                    setPadding(dp(w.paddingDp), dp(w.paddingDp / 2), dp(w.paddingDp), dp(w.paddingDp / 2))
                    background = GradientDrawable().apply {
                        setColor(bgColor)
                        cornerRadius = radiusPx
                        if (strokePx > 0) setStroke(strokePx, borderColor)
                    }
                    maxLines = 1
                    text = if (w.type == HudWidgetType.CUSTOM_TEXT) w.customText else w.type.shortTag
                }
                dynamicTextViews.add(w.type to tv)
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
            val minX = safeLeft.toFloat()
            val maxX = (parent.width - safeRight - v.width).toFloat().coerceAtLeast(minX)
            val minY = safeTop.toFloat()
            val maxY = (parent.height - safeBottom - v.height).toFloat().coerceAtLeast(minY)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartX = event.rawX
                    dragStartY = event.rawY
                    viewStartX = v.x
                    viewStartY = v.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    v.x = (viewStartX + (event.rawX - dragStartX)).coerceIn(minX, maxX)
                    v.y = (viewStartY + (event.rawY - dragStartY)).coerceIn(minY, maxY)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val xf = if (maxX > minX) InGameMenuMetrics.clampFraction((v.x - minX) / (maxX - minX)) else 0f
                    val yf = if (maxY > minY) InGameMenuMetrics.clampFraction((v.y - minY) / (maxY - minY)) else 0f
                    val updated = currentCfg.copy(xFraction = xf, yFraction = yf)
                    v.tag = updated
                    activeProfile = activeProfile.copy(
                        hudWidgets = activeProfile.hudWidgets.map { if (it.id == updated.id) updated else it }
                    )
                    AppearanceStore.saveProfile(activity.applicationContext, activeProfile)
                    true
                }
                else -> false
            }
        }
    }

    private fun layoutHudWidgets() {
        val layer = hudLayer ?: return
        val rw = layer.width
        val rh = layer.height
        if (rw <= 0 || rh <= 0) return

        for (i in 0 until layer.childCount) {
            val child = layer.getChildAt(i)
            val w = child.tag as? HudWidgetConfig ?: continue
            val wPx = dp((w.widthDp * w.scale).roundToInt()).coerceAtLeast(dp(24))
            val hPx = dp((w.heightDp * w.scale).roundToInt()).coerceAtLeast(dp(18))
            val minX = safeLeft.toFloat()
            val maxX = (rw - safeRight - wPx).toFloat().coerceAtLeast(minX)
            val minY = safeTop.toFloat()
            val maxY = (rh - safeBottom - hPx).toFloat().coerceAtLeast(minY)
            child.x = minX + (maxX - minX) * InGameMenuMetrics.clampFraction(w.xFraction)
            child.y = minY + (maxY - minY) * InGameMenuMetrics.clampFraction(w.yFraction)
        }
    }

    private fun updateDynamicHudTexts() {
        val curCps = currentCps()
        val cpsStr = InGameMenuMetrics.formatCps(curCps, maxCps)
        val fpsStr = if (measuredFps > 0) "$measuredFps" else "—"
        val timerStr = InGameMenuMetrics.formatTimer(currentTimerSeconds())
        val clockStr = clockFmt.format(Date())

        for ((type, tv) in dynamicTextViews) {
            when (type) {
                HudWidgetType.FPS -> tv.text = "FPS $fpsStr"
                HudWidgetType.CPS -> tv.text = "CPS $cpsStr"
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
    // Corner trigger button
    // -------------------------------------------------------------------------

    private fun applyButtonBounds() {
        val root = rootLayer ?: return
        val btn = menuButton ?: return
        val rw = root.width
        val rh = root.height
        if (rw <= 0 || rh <= 0) return

        val sizePx = dp(sizeDp)
        val lp = btn.layoutParams
        if (lp.width != sizePx || lp.height != sizePx) {
            lp.width = sizePx
            lp.height = sizePx
            btn.layoutParams = lp
        }
        val minX = safeLeft.toFloat()
        val maxX = (rw - safeRight - sizePx).toFloat().coerceAtLeast(minX)
        val minY = safeTop.toFloat()
        val maxY = (rh - safeBottom - sizePx).toFloat().coerceAtLeast(minY)
        btn.x = minX + (maxX - minX) * InGameMenuMetrics.clampFraction(xFraction)
        btn.y = minY + (maxY - minY) * InGameMenuMetrics.clampFraction(yFraction)
        btn.alpha = btnOpacity
    }

    private fun handleButtonTouch(view: View, event: MotionEvent): Boolean {
        val root = rootLayer ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                startBtnX = view.x
                startBtnY = view.y
                downTimeMs = SystemClock.uptimeMillis()
                isDragging = false
                view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(60).start()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!isDragging && hypot(dx, dy) >= DRAG_THRESHOLD_DP * density) isDragging = true
                if (isDragging) {
                    val sizePx = view.width.coerceAtLeast(dp(sizeDp))
                    val minX = safeLeft.toFloat()
                    val maxX = (root.width - safeRight - sizePx).toFloat().coerceAtLeast(minX)
                    val minY = safeTop.toFloat()
                    val maxY = (root.height - safeBottom - sizePx).toFloat().coerceAtLeast(minY)
                    val nx = (startBtnX + dx).coerceIn(minX, maxX)
                    val ny = (startBtnY + dy).coerceIn(minY, maxY)
                    view.x = nx
                    view.y = ny
                    xFraction = if (maxX > minX) (nx - minX) / (maxX - minX) else DEFAULT_X
                    yFraction = if (maxY > minY) (ny - minY) / (maxY - minY) else DEFAULT_Y
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                view.animate().scaleX(1f).scaleY(1f).setDuration(70).start()
                if (isDragging) {
                    savePrefs()
                } else if (event.actionMasked == MotionEvent.ACTION_UP &&
                    SystemClock.uptimeMillis() - downTimeMs <= TAP_MAX_MS
                ) {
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
        val tw = view.width.toFloat()
        val th = view.height.toFloat()
        val m = Matrix()
        when (mode) {
            BackgroundScaleMode.CROP -> {
                val s = maxOf(tw / vw, th / vh)
                m.setScale((vw * s) / tw, (vh * s) / th, tw / 2f, th / 2f)
            }
            BackgroundScaleMode.FIT -> {
                val s = minOf(tw / vw, th / vh)
                m.setScale((vw * s) / tw, (vh * s) / th, tw / 2f, th / 2f)
            }
            BackgroundScaleMode.STRETCH -> Unit
        }
        view.setTransform(m)
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int =
        runCatching { Color.parseColor(hex) }.getOrDefault(fallback)

    private fun parseColorWithAlpha(hex: String, fallback: Int, alpha: Float): Int {
        val base = parseColorSafe(hex, fallback)
        val a = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        return Color.argb(a, Color.red(base), Color.green(base), Color.blue(base))
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()

    // -------------------------------------------------------------------------
    // Custom crisp geometric views (unified style, zero emoji)
    // -------------------------------------------------------------------------

    private class MenuIconView(
        context: Context,
        private val kind: IconKind,
        iconColor: Int
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = iconColor
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.SQUARE
            strokeJoin = Paint.Join.MITER
        }
        private val rect = RectF()
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val sw = (minOf(w, h) * 0.11f).coerceAtLeast(1.3f)
            paint.strokeWidth = sw
            val p = sw * 1.1f

            when (kind) {
                IconKind.HUD -> {
                    rect.set(p, p * 1.3f, w - p, h - p * 1.3f)
                    canvas.drawRect(rect, paint)
                    canvas.drawLine(w * 0.25f, h * 0.42f, w * 0.55f, h * 0.42f, paint)
                    canvas.drawLine(w * 0.25f, h * 0.62f, w * 0.72f, h * 0.62f, paint)
                }
                IconKind.GAME -> {
                    val cx = w / 2f
                    val cy = h * 0.56f
                    val r = (minOf(w, h) * 0.34f)
                    canvas.drawCircle(cx, cy, r, paint)
                    canvas.drawLine(cx, cy, cx + r * 0.45f, cy - r * 0.35f, paint)
                    canvas.drawLine(cx - r * 0.35f, p, cx + r * 0.35f, p, paint)
                }
                IconKind.CONTROLS -> {
                    val t = minOf(w, h) * 0.16f
                    val cx = w / 2f
                    val cy = h / 2f
                    path.reset()
                    path.moveTo(cx - t, p)
                    path.lineTo(cx + t, p)
                    path.lineTo(cx + t, cy - t)
                    path.lineTo(w - p, cy - t)
                    path.lineTo(w - p, cy + t)
                    path.lineTo(cx + t, cy + t)
                    path.lineTo(cx + t, h - p)
                    path.lineTo(cx - t, h - p)
                    path.lineTo(cx - t, cy + t)
                    path.lineTo(p, cy + t)
                    path.lineTo(p, cy - t)
                    path.lineTo(cx - t, cy - t)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                IconKind.VOICE -> {
                    val cx = w / 2f
                    rect.set(cx - w * 0.17f, p, cx + w * 0.17f, h * 0.56f)
                    canvas.drawRoundRect(rect, w * 0.17f, w * 0.17f, paint)
                    rect.set(cx - w * 0.32f, h * 0.28f, cx + w * 0.32f, h * 0.72f)
                    canvas.drawArc(rect, 0f, 180f, false, paint)
                    canvas.drawLine(cx, h * 0.72f, cx, h - p, paint)
                }
                IconKind.MORE -> {
                    canvas.drawLine(p, h * 0.28f, w - p, h * 0.28f, paint)
                    canvas.drawLine(p, h * 0.50f, w - p, h * 0.50f, paint)
                    canvas.drawLine(p, h * 0.72f, w - p, h * 0.72f, paint)
                }
                IconKind.CLOSE -> {
                    val q = w * 0.2f
                    canvas.drawLine(q, q, w - q, h - q, paint)
                    canvas.drawLine(w - q, q, q, h - q, paint)
                }
                IconKind.BACK -> {
                    path.reset()
                    path.moveTo(w * 0.66f, h * 0.2f)
                    path.lineTo(w * 0.34f, h * 0.5f)
                    path.lineTo(w * 0.66f, h * 0.8f)
                    canvas.drawPath(path, paint)
                }
                IconKind.CHEVRON -> {
                    path.reset()
                    path.moveTo(w * 0.34f, h * 0.2f)
                    path.lineTo(w * 0.66f, h * 0.5f)
                    path.lineTo(w * 0.34f, h * 0.8f)
                    canvas.drawPath(path, paint)
                }
                IconKind.MOVE -> {
                    val cx = w / 2f
                    val cy = h / 2f
                    canvas.drawLine(cx, p, cx, h - p, paint)
                    canvas.drawLine(p, cy, w - p, cy, paint)
                    canvas.drawLine(cx - w * 0.16f, p + h * 0.16f, cx, p, paint)
                    canvas.drawLine(cx + w * 0.16f, p + h * 0.16f, cx, p, paint)
                    canvas.drawLine(cx - w * 0.16f, h - p - h * 0.16f, cx, h - p, paint)
                    canvas.drawLine(cx + w * 0.16f, h - p - h * 0.16f, cx, h - p, paint)
                    canvas.drawLine(p + w * 0.16f, cy - h * 0.16f, p, cy, paint)
                    canvas.drawLine(p + w * 0.16f, cy + h * 0.16f, p, cy, paint)
                    canvas.drawLine(w - p - w * 0.16f, cy - h * 0.16f, w - p, cy, paint)
                    canvas.drawLine(w - p - w * 0.16f, cy + h * 0.16f, w - p, cy, paint)
                }
            }
        }
    }

    private class ShapeWidgetView(
        context: Context,
        private val shapeType: HudShapeType,
        fillColor: Int,
        borderColor: Int,
        private val borderWidthDp: Float,
        private val cornerRadiusDp: Int
    ) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor; style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = borderColor; style = Paint.Style.STROKE }
        private val rect = RectF()
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = resources.displayMetrics.density
            val sw = borderWidthDp * d
            strokePaint.strokeWidth = sw.coerceAtLeast(if (shapeType == HudShapeType.LINE) 1.5f * d else 0f)
            val pad = sw / 2f
            rect.set(pad, pad, width - pad, height - pad)
            when (shapeType) {
                HudShapeType.ROUNDED_RECT -> {
                    val r = cornerRadiusDp * d
                    canvas.drawRoundRect(rect, r, r, fillPaint)
                    if (sw > 0f) canvas.drawRoundRect(rect, r, r, strokePaint)
                }
                HudShapeType.PILL -> {
                    val r = height / 2f
                    canvas.drawRoundRect(rect, r, r, fillPaint)
                    if (sw > 0f) canvas.drawRoundRect(rect, r, r, strokePaint)
                }
                HudShapeType.CIRCLE -> {
                    canvas.drawOval(rect, fillPaint)
                    if (sw > 0f) canvas.drawOval(rect, strokePaint)
                }
                HudShapeType.DIAMOND -> {
                    path.reset()
                    path.moveTo(width / 2f, pad)
                    path.lineTo(width - pad, height / 2f)
                    path.lineTo(width / 2f, height - pad)
                    path.lineTo(pad, height / 2f)
                    path.close()
                    canvas.drawPath(path, fillPaint)
                    if (sw > 0f) canvas.drawPath(path, strokePaint)
                }
                HudShapeType.LINE -> {
                    canvas.drawLine(0f, height / 2f, width.toFloat(), height / 2f, strokePaint)
                }
            }
        }
    }

    private class MenuFabView(context: Context) : View(context) {
        private var active = false
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_FAB_BG }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_BORDER_STRONG
        }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.SQUARE
            color = COLOR_TEXT_MAIN
        }
        private val rect = RectF()

        fun setActive(isActive: Boolean) {
            active = isActive
            rimPaint.color = if (isActive) COLOR_MC_GREEN_LIGHT else COLOR_BORDER_STRONG
            fillPaint.color = if (isActive) 0xEE22301F.toInt() else COLOR_FAB_BG
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val d = resources.displayMetrics.density
            val inset = 1.0f * d
            val radius = 2.5f * d
            rect.set(inset, inset, w - inset, h - inset)
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
            rimPaint.strokeWidth = (if (active) 1.5f else 1.0f) * d
            canvas.drawRoundRect(rect, radius, radius, rimPaint)
            iconPaint.strokeWidth = 1.8f * d
            val cx = w * 0.5f
            val cy = h * 0.5f
            val hw = w * 0.21f
            val gap = h * 0.14f
            canvas.drawLine(cx - hw, cy - gap, cx + hw, cy - gap, iconPaint)
            canvas.drawLine(cx - hw, cy, cx + hw * 0.65f, cy, iconPaint)
            canvas.drawLine(cx - hw, cy + gap, cx + hw, cy + gap, iconPaint)
        }
    }
}
