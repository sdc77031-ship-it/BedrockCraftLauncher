package com.bedrockcraft.launcher.feature.versions

import android.app.Activity
import android.content.Context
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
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
 * In-window game menu button, panel, and REAL HUD renderer modeled after
 * LiteLDev/LeviLauncher-Android (PR #511):
 * - Attached directly to `MinecraftHostActivity`'s `android.R.id.content` FrameLayout
 *   (single game window, zero `TYPE_APPLICATION_OVERLAY`, zero `SYSTEM_ALERT_WINDOW`).
 * - Pure lightweight Android Views + Media3 ExoPlayer (TextureView) for video widgets.
 * - Reads active `AppearanceProfile` from `applicationContext.filesDir` (shared across
 *   main launcher process and `:minecraft` process).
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
        private const val DEFAULT_SIZE_DP = 42
        private const val MIN_SIZE_DP = 32
        private const val MAX_SIZE_DP = 70
        private const val DEFAULT_OPACITY = 0.86f
        private const val MIN_OPACITY = 0.25f

        private const val DRAG_THRESHOLD_DP = 10f
        private const val TAP_MAX_MS = 350L

        private const val COLOR_PANEL_BG = 0xE60B0D10.toInt()
        private const val COLOR_CARD_BG = 0xCC12161B.toInt()
        private const val COLOR_GLASS_BTN = 0xC8101419.toInt()
        private const val COLOR_EMERALD = 0xFF2EC46A.toInt()
        private const val COLOR_TEAL = 0xFF319795.toInt()
        private const val COLOR_BORDER = 0x66232A33
        private const val COLOR_TEXT_MAIN = 0xFFF1F5F9.toInt()
        private const val COLOR_TEXT_MUTED = 0xFF94A3B8.toInt()
        private const val COLOR_BACKDROP = 0x7A040608.toInt()
    }

    private val prefs by lazy {
        activity.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val handler = Handler(Looper.getMainLooper())
    private val density: Float
        get() = activity.resources.displayMetrics.density

    private var rootLayer: FrameLayout? = null
    private var hudLayer: FrameLayout? = null
    private var keysLayer: FrameLayout? = null
    private var menuButton: MenuFabView? = null
    private var panelBackdrop: FrameLayout? = null
    private var sizeSeek: SeekBar? = null
    private var sizeLabel: TextView? = null
    private var opacitySeek: SeekBar? = null
    private var opacityLabel: TextView? = null
    private var hudToggleBtn: TextView? = null
    private var keysToggleBtn: TextView? = null
    private var keysEditBtn: TextView? = null

    private var isAttached = false
    var isPanelOpen: Boolean = false
        private set

    // Active Appearance Profile, Virtual Keycaps & dynamic HUD widget bindings
    private var activeProfile: AppearanceProfile = AppearanceStore.presetMinimal()
    private var controlsConfig: GameControlsConfig = GameControlsStore.presetMinimal()
    private var keysEditMode: Boolean = false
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
    private var sessionStartMs = SystemClock.uptimeMillis()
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
            // Trim boundary check for active video HUD widgets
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

    // Drag gesture state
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
                startLoops()
                LaunchSession.log("ingame_menu", "attached_in_window_hud=${activeProfile.hudWidgets.count { it.enabled }}_keys=${controlsConfig.buttons.size}")
                Log.i(TAG, "Attached in-window menu, HUD & virtual keycaps inside MinecraftHostActivity")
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
        if (!isAttached || isPanelOpen) return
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
            activePlayers.forEach { (mp, _, _) -> runCatching { mp.start() } }
            startLoops()
            rootLayer?.post {
                rootLayer?.bringToFront()
                applyButtonBounds()
                layoutHudWidgets()
                layoutVirtualKeys()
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
            isPanelOpen = true
            syncPanelControls()
            panelBackdrop?.visibility = View.VISIBLE
            panelBackdrop?.bringToFront()
            menuButton?.setActive(true)
        }
    }

    fun detach() {
        onPause()
        releaseVideoPlayers()
        runCatching {
            rootLayer?.removeOnLayoutChangeListener(layoutListener)
            val parent = rootLayer?.parent as? ViewGroup
            parent?.removeView(rootLayer)
        }
        rootLayer = null
        hudLayer = null
        menuButton = null
        panelBackdrop = null
        isAttached = false
        isPanelOpen = false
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

        val fabSizePx = dp(sizeDp)
        val fab = MenuFabView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(fabSizePx, fabSizePx)
            alpha = btnOpacity
            contentDescription = "BedrockCraft In-Game Menu"
            setOnTouchListener { v, event -> handleButtonTouch(v, event) }
        }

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

        backdrop.addView(
            buildMenuCard(),
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        val keys = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = false
            isFocusable = false
        }

        root.addView(hud)
        root.addView(keys)
        root.addView(fab)
        root.addView(backdrop)
        content.addView(root)

        rootLayer = root
        hudLayer = hud
        keysLayer = keys
        menuButton = fab
        panelBackdrop = backdrop

        root.requestApplyInsets()
        root.post {
            applyButtonBounds()
            layoutHudWidgets()
            layoutVirtualKeys()
        }
    }

    private fun rebuildVirtualKeys() {
        val layer = keysLayer ?: return
        layer.removeAllViews()
        if (!controlsConfig.enabled) {
            layer.visibility = View.GONE
            return
        }
        layer.visibility = View.VISIBLE
        for (btn in controlsConfig.buttons.filter { it.visible }) {
            val view = buildVirtualKeyView(btn)
            layer.addView(view)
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            alpha = btn.opacity.coerceIn(0.15f, 1f)
            background = GradientDrawable().apply {
                setColor(if (isLatched) 0xCC1F9D55.toInt() else 0xAA12161B.toInt())
                cornerRadius = dp(6).toFloat()
                setStroke(dp(1), if (keysEditMode) 0xFFF59E0B.toInt() else if (isLatched) 0xFF2EC46A.toInt() else 0x66FFFFFF)
            }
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
                        val newXf = (v.x / maxX.toFloat()).coerceIn(0.02f, 0.96f)
                        val newYf = (v.y / maxY.toFloat()).coerceIn(0.04f, 0.94f)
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
                            (v.background as? GradientDrawable)?.apply {
                                setColor(if (nowOn) 0xCC1F9D55.toInt() else 0xAA12161B.toInt())
                                setStroke(dp(1), if (nowOn) 0xFF2EC46A.toInt() else 0x66FFFFFF)
                            }
                        } else {
                            (v.background as? GradientDrawable)?.setColor(0xCC1F9D55.toInt())
                            dispatchVirtualKey(currentCfg.keyCode, KeyEvent.ACTION_DOWN)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (!currentCfg.isHideHudAction && !currentCfg.toggleMode) {
                            (v.background as? GradientDrawable)?.setColor(0xAA12161B.toInt())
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
            val lp = FrameLayout.LayoutParams(dp((w.widthDp * w.scale).roundToInt()), dp((w.heightDp * w.scale).roundToInt()))
            layer.addView(view, lp)
        }
        layoutHudWidgets()
        updateDynamicHudTexts()
    }

    private fun buildHudWidgetView(w: HudWidgetConfig): View {
        val radiusPx = dp(w.cornerRadiusDp).toFloat()
        val bgColor = parseColorWithAlpha(w.bgColorHex, 0xFF10141A.toInt(), w.bgAlpha)
        val borderColor = parseColorSafe(w.borderColorHex, COLOR_EMERALD)
        val textColor = parseColorSafe(w.textColorHex, COLOR_TEXT_MAIN)
        val strokePx = (w.borderWidthDp * density).roundToInt()

        val view: View = when (w.type) {
            HudWidgetType.SHAPE -> ShapeWidgetView(activity, w.shapeType, bgColor, borderColor, w.borderWidthDp, w.cornerRadiusDp)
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
                        container.addView(iv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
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
                        container.addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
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
        view.isClickable = false
        view.isFocusable = false
        return view
    }

    private fun layoutHudWidgets() {
        val layer = hudLayer ?: return
        val rw = layer.width
        val rh = layer.height
        if (rw <= 0 || rh <= 0) return

        for (i in 0 until layer.childCount) {
            val child = layer.getChildAt(i)
            val w = child.tag as? HudWidgetConfig ?: continue
            val wPx = dp((w.widthDp * w.scale).roundToInt())
            val hPx = dp((w.heightDp * w.scale).roundToInt())
            val minX = safeLeft.toFloat()
            val maxX = (rw - safeRight - wPx).toFloat().coerceAtLeast(minX)
            val minY = safeTop.toFloat()
            val maxY = (rh - safeBottom - hPx).toFloat().coerceAtLeast(minY)
            child.x = minX + (maxX - minX) * w.xFraction.coerceIn(0f, 1f)
            child.y = minY + (maxY - minY) * w.yFraction.coerceIn(0f, 1f)
        }
    }

    private fun updateDynamicHudTexts() {
        if (dynamicTextViews.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        while (clickTimestamps.isNotEmpty() && now - clickTimestamps.first() > 1000L) {
            clickTimestamps.removeFirst()
        }
        val curCps = clickTimestamps.size
        val elapsedSec = if (timerRunning) {
            (timerElapsedBaseMs + (now - timerStartedAtMs)) / 1000L
        } else {
            timerElapsedBaseMs / 1000L
        }
        val hrs = elapsedSec / 3600
        val mins = (elapsedSec % 3600) / 60
        val secs = elapsedSec % 60
        val timerStr = if (hrs > 0) "%d:%02d:%02d".format(hrs, mins, secs) else "%02d:%02d".format(mins, secs)
        val clockStr = clockFmt.format(Date())

        for ((type, tv) in dynamicTextViews) {
            when (type) {
                HudWidgetType.FPS -> tv.text = if (measuredFps > 0) "FPS $measuredFps" else "FPS —"
                HudWidgetType.CPS -> tv.text = "CPS $curCps | $maxCps"
                HudWidgetType.COORDS -> tv.text = "XYZ: —"
                HudWidgetType.PING -> tv.text = "PING —"
                HudWidgetType.TIMER -> tv.text = timerStr
                HudWidgetType.CLOCK -> tv.text = clockStr
                HudWidgetType.VOICE_INDICATOR -> tv.text = "MIC"
                else -> Unit
            }
        }
    }

    private fun buildMenuCard(): View {
        val dm = activity.resources.displayMetrics
        val maxCardWidthPx = (dm.widthPixels * 0.84f).roundToInt().coerceAtMost(dp(440))

        val cardBg = GradientDrawable().apply {
            setColor(COLOR_PANEL_BG)
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), COLOR_BORDER)
        }

        val outerCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = ViewGroup.LayoutParams(maxCardWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
            isClickable = true
            isFocusable = true
        }

        // Header
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(activity).apply {
            text = "BedrockCraft · MC $versionLabel"
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(activity).apply {
            text = "In-Window Menu & Custom HUD"
            setTextColor(COLOR_EMERALD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        })
        val closeBtn = TextView(activity).apply {
            text = "Close"
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = GradientDrawable().apply { setColor(0x22FFFFFF); cornerRadius = dp(6).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
            setOnClickListener { closePanel() }
        }
        header.addView(titleCol)
        header.addView(closeBtn)
        outerCard.addView(header)

        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
            isVerticalScrollBarEnabled = false
        }
        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        // Quick Actions (HUD Toggle, Reset CPS, Timer Play/Pause, Timer Reset)
        val actionsRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val hudBtn = makeChipButton(if (activeProfile.showInGameHud) "HUD ON" else "HUD OFF") {
            activeProfile = activeProfile.copy(showInGameHud = !activeProfile.showInGameHud)
            AppearanceStore.saveProfile(activity.applicationContext, activeProfile)
            rebuildHudWidgets()
            syncPanelControls()
        }
        hudToggleBtn = hudBtn
        actionsRow.addView(hudBtn.apply { layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(6) } })
        actionsRow.addView(makeChipButton("Reset CPS") {
            clickTimestamps.clear(); maxCps = 0; totalClicks = 0L; updateDynamicHudTexts()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(6) } })
        actionsRow.addView(makeChipButton("Timer") {
            val now = SystemClock.uptimeMillis()
            if (timerRunning) {
                timerElapsedBaseMs += (now - timerStartedAtMs)
                timerRunning = false
            } else {
                timerStartedAtMs = now
                timerRunning = true
            }
            updateDynamicHudTexts()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f) })
        body.addView(actionsRow)

        // Button Controls card
        val ctrlCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(COLOR_CARD_BG)
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), 0x26FFFFFF)
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        val cornerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        listOf("TL" to (0f to 0f), "TR" to (1f to 0f), "BL" to (0f to 1f), "BR" to (1f to 1f)).forEachIndexed { idx, (lbl, xy) ->
            cornerRow.addView(makeChipButton(lbl) {
                xFraction = xy.first; yFraction = xy.second; applyButtonBounds(); savePrefs()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply { if (idx < 3) marginEnd = dp(6) }
            })
        }
        ctrlCard.addView(cornerRow)

        val sLbl = TextView(activity).apply {
            text = "Button Size: ${sizeDp}dp"
            setTextColor(COLOR_TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        sizeLabel = sLbl; ctrlCard.addView(sLbl)
        val sSeek = SeekBar(activity).apply {
            max = MAX_SIZE_DP - MIN_SIZE_DP
            progress = sizeDp - MIN_SIZE_DP
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    sizeDp = MIN_SIZE_DP + value; sizeLabel?.text = "Button Size: ${sizeDp}dp"; applyButtonBounds()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { savePrefs() }
            })
        }
        sizeSeek = sSeek; ctrlCard.addView(sSeek)

        val oLbl = TextView(activity).apply {
            text = "Button Opacity: ${(btnOpacity * 100).roundToInt()}%"
            setTextColor(COLOR_TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }
        }
        opacityLabel = oLbl; ctrlCard.addView(oLbl)
        val oSeek = SeekBar(activity).apply {
            max = 75
            progress = ((btnOpacity - MIN_OPACITY) * 100f).roundToInt().coerceIn(0, 75)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    btnOpacity = (MIN_OPACITY + value / 100f).coerceIn(MIN_OPACITY, 1f)
                    opacityLabel?.text = "Button Opacity: ${(btnOpacity * 100).roundToInt()}%"
                    menuButton?.alpha = btnOpacity
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { savePrefs() }
            })
        }
        opacitySeek = oSeek; ctrlCard.addView(oSeek)
        body.addView(ctrlCard)

        // Virtual Keycaps quick toggles (real KeyEvent dispatch inside game window)
        val keysRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        val kToggle = makeChipButton(if (controlsConfig.enabled) "Keys: ON" else "Keys: OFF") {
            controlsConfig = GameControlsStore.save(activity.applicationContext, controlsConfig.copy(enabled = !controlsConfig.enabled))
            keysToggleBtn?.text = if (controlsConfig.enabled) "Keys: ON" else "Keys: OFF"
            if (!controlsConfig.enabled) {
                keysEditMode = false
                keysEditBtn?.text = "Move Keys"
            }
            rebuildVirtualKeys()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply { marginEnd = dp(6) }
        }
        keysToggleBtn = kToggle
        val kEdit = makeChipButton(if (keysEditMode) "Done Moving" else "Move Keys") {
            keysEditMode = !keysEditMode
            keysEditBtn?.text = if (keysEditMode) "Done Moving" else "Move Keys"
            rebuildVirtualKeys()
            if (keysEditMode) closePanel()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f)
        }
        keysEditBtn = kEdit
        keysRow.addView(kToggle)
        keysRow.addView(kEdit)
        body.addView(keysRow)

        // Active Profile hint
        body.addView(TextView(activity).apply {
            text = "Profile: ${activeProfile.name} (${activeProfile.hudWidgets.count { it.enabled }} widgets). Edit positions, images & videos inside Launcher -> Custom HUD Editor."
            setTextColor(COLOR_TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        })

        // Footer
        val footer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        footer.addView(makeChipButton("Reload HUD") {
            activeProfile = AppearanceStore.getActive(activity.applicationContext)
            rebuildHudWidgets()
            syncPanelControls()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(8) } })
        footer.addView(TextView(activity).apply {
            text = "Close"
            gravity = Gravity.CENTER
            setTextColor(0xFF06150C.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { setColor(COLOR_EMERALD); cornerRadius = dp(7).toFloat() }
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1.2f)
            setOnClickListener { closePanel() }
        })
        body.addView(footer)
        scroll.addView(body)
        outerCard.addView(scroll)
        return outerCard
    }

    private fun makeChipButton(label: String, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_MAIN)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply {
            setColor(0x28319795)
            cornerRadius = dp(6).toFloat()
            setStroke(dp(1), 0x55319795)
        }
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
    }

    private fun syncPanelControls() {
        sizeSeek?.progress = (sizeDp - MIN_SIZE_DP).coerceIn(0, MAX_SIZE_DP - MIN_SIZE_DP)
        sizeLabel?.text = "Button Size: ${sizeDp}dp"
        opacitySeek?.progress = ((btnOpacity - MIN_OPACITY) * 100f).roundToInt().coerceIn(0, 75)
        opacityLabel?.text = "Button Opacity: ${(btnOpacity * 100).roundToInt()}%"
        hudToggleBtn?.text = if (activeProfile.showInGameHud) "HUD ON" else "HUD OFF"
    }

    private fun applyButtonBounds() {
        val root = rootLayer ?: return
        val btn = menuButton ?: return
        val rw = root.width
        val rh = root.height
        if (rw <= 0 || rh <= 0) return

        val sizePx = dp(sizeDp)
        val lp = btn.layoutParams
        if (lp.width != sizePx || lp.height != sizePx) {
            lp.width = sizePx; lp.height = sizePx; btn.layoutParams = lp
        }
        val minX = safeLeft.toFloat()
        val maxX = (rw - safeRight - sizePx).toFloat().coerceAtLeast(minX)
        val minY = safeTop.toFloat()
        val maxY = (rh - safeBottom - sizePx).toFloat().coerceAtLeast(minY)
        btn.x = minX + (maxX - minX) * xFraction.coerceIn(0f, 1f)
        btn.y = minY + (maxY - minY) * yFraction.coerceIn(0f, 1f)
        btn.alpha = btnOpacity
    }

    private fun handleButtonTouch(view: View, event: MotionEvent): Boolean {
        val root = rootLayer ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX; downRawY = event.rawY
                startBtnX = view.x; startBtnY = view.y
                downTimeMs = SystemClock.uptimeMillis(); isDragging = false
                view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70).start()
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
                    view.x = nx; view.y = ny
                    xFraction = if (maxX > minX) (nx - minX) / (maxX - minX) else DEFAULT_X
                    yFraction = if (maxY > minY) (ny - minY) / (maxY - minY) else DEFAULT_Y
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                view.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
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

    private fun parseColorSafe(hex: String, fallback: Int): Int = runCatching { Color.parseColor(hex) }.getOrDefault(fallback)

    private fun parseColorWithAlpha(hex: String, fallback: Int, alpha: Float): Int {
        val base = parseColorSafe(hex, fallback)
        val a = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        return Color.argb(a, Color.red(base), Color.green(base), Color.blue(base))
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()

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
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GLASS_BTN }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = COLOR_TEAL }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = COLOR_EMERALD
        }
        private val rect = RectF()

        fun setActive(isActive: Boolean) {
            active = isActive
            rimPaint.color = if (isActive) COLOR_EMERALD else COLOR_TEAL
            iconPaint.color = if (isActive) COLOR_TEXT_MAIN else COLOR_EMERALD
            fillPaint.color = if (isActive) 0xEE142B1E.toInt() else COLOR_GLASS_BTN
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
            val inset = 1.4f * d
            rect.set(inset, inset, w - inset, h - inset)
            canvas.drawRoundRect(rect, w * 0.24f, w * 0.24f, fillPaint)
            rimPaint.strokeWidth = (if (active) 1.8f else 1.2f) * d
            canvas.drawRoundRect(rect, w * 0.24f, w * 0.24f, rimPaint)
            iconPaint.strokeWidth = 2.0f * d
            val cx = w * 0.5f; val cy = h * 0.5f; val hw = w * 0.19f; val gap = h * 0.13f
            canvas.drawLine(cx - hw, cy - gap, cx + hw, cy - gap, iconPaint)
            canvas.drawLine(cx - hw, cy, cx + hw * 0.6f, cy, iconPaint)
            canvas.drawLine(cx - hw, cy + gap, cx + hw, cy + gap, iconPaint)
        }
    }
}
