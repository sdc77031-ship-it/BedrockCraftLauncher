package com.bedrockcraft.launcher.feature.versions

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * In-window game menu button & panel modeled after LiteLDev/LeviLauncher-Android (PR #511):
 * - Attached directly to `MinecraftHostActivity`'s own `android.R.id.content` FrameLayout
 *   (single game window, zero `TYPE_APPLICATION_OVERLAY`, zero `SYSTEM_ALERT_WINDOW`).
 * - Pure lightweight Android Views (no Compose runtime inside `:minecraft` process).
 * - Uses `applicationContext` SharedPreferences so settings persist globally instead of
 *   being diverted into the isolated instance `getDataDir()`.
 *
 * Stage 1 scope: Corner button (draggable, resizable, adjustable opacity, corner snap) +
 * opening/closing the integrated in-game panel cleanly over Minecraft's live frame.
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

        private const val DEFAULT_X = 0.94f
        private const val DEFAULT_Y = 0.08f
        private const val DEFAULT_SIZE_DP = 44
        private const val MIN_SIZE_DP = 34
        private const val MAX_SIZE_DP = 72
        private const val DEFAULT_OPACITY = 0.88f
        private const val MIN_OPACITY = 0.25f

        private const val DRAG_THRESHOLD_DP = 10f
        private const val TAP_MAX_MS = 350L

        // Colors matching BedrockCraft Launcher Liquid Glass dark theme
        private const val COLOR_PANEL_BG = 0xE6101317.toInt()
        private const val COLOR_CARD_BG = 0xCC171C22.toInt()
        private const val COLOR_GLASS_BTN = 0xC8141A20.toInt()
        private const val COLOR_EMERALD = 0xFF2EC46A.toInt()
        private const val COLOR_TEAL = 0xFF319795.toInt()
        private const val COLOR_BORDER = 0x66319795
        private const val COLOR_TEXT_MAIN = 0xFFF1F5F9.toInt()
        private const val COLOR_TEXT_MUTED = 0xFF94A3B8.toInt()
        private const val COLOR_BACKDROP = 0x7A050709.toInt()
    }

    private val prefs by lazy {
        // Critical: applicationContext bypasses MinecraftHostActivity's isolated getDataDir() override
        activity.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val density: Float
        get() = activity.resources.displayMetrics.density

    private var rootLayer: FrameLayout? = null
    private var menuButton: MenuFabView? = null
    private var panelBackdrop: FrameLayout? = null
    private var sizeSeek: SeekBar? = null
    private var sizeLabel: TextView? = null
    private var opacitySeek: SeekBar? = null
    private var opacityLabel: TextView? = null

    private var isAttached = false
    var isPanelOpen: Boolean = false
        private set

    // Safe insets inside landscape/cutout window
    private var safeLeft = 0
    private var safeTop = 0
    private var safeRight = 0
    private var safeBottom = 0

    // Saved button config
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
    }

    fun attach() {
        if (isAttached || activity.isFinishing || activity.isDestroyed) return
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return

        content.post {
            if (isAttached || activity.isFinishing || activity.isDestroyed) return@post
            runCatching {
                loadPrefs()
                buildViews(content)
                isAttached = true
                LaunchSession.log("ingame_menu", "attached_in_window")
                Log.i(TAG, "Attached in-game menu button inside MinecraftHostActivity window")
            }.onFailure { err ->
                Log.e(TAG, "Failed to attach in-game menu layer", err)
            }
        }
    }

    fun onResume() {
        if (!isAttached) {
            attach()
            return
        }
        runCatching {
            rootLayer?.post {
                rootLayer?.bringToFront()
                applyButtonBounds()
            }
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
            isPanelOpen = true
            syncPanelControls()
            panelBackdrop?.visibility = View.VISIBLE
            panelBackdrop?.bringToFront()
            menuButton?.setActive(true)
        }
    }

    fun detach() {
        runCatching {
            rootLayer?.removeOnLayoutChangeListener(layoutListener)
            val parent = rootLayer?.parent as? ViewGroup
            parent?.removeView(rootLayer)
        }
        rootLayer = null
        menuButton = null
        panelBackdrop = null
        isAttached = false
        isPanelOpen = false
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
            // Important: NOT clickable/focusable so all gameplay touches reach Minecraft GameActivity
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
        }

        // Respect camera cutout / display insets on phones (e.g. Realme GT 7)
        root.setOnApplyWindowInsetsListener { v, insets ->
            val pad = dp(8)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val cutout = insets.displayCutout
                safeLeft = (cutout?.safeInsetLeft ?: 0) + pad
                safeTop = (cutout?.safeInsetTop ?: 0) + pad
                safeRight = (cutout?.safeInsetRight ?: 0) + pad
                safeBottom = (cutout?.safeInsetBottom ?: 0) + pad
            } else {
                safeLeft = pad
                safeTop = pad
                safeRight = pad
                safeBottom = pad
            }
            v.post { applyButtonBounds() }
            insets
        }
        root.addOnLayoutChangeListener(layoutListener)

        // 1. Floating Corner Button (inside game window!)
        val fabSizePx = dp(sizeDp)
        val fab = MenuFabView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(fabSizePx, fabSizePx)
            alpha = btnOpacity
            contentDescription = "BedrockCraft In-Game Menu"
            setOnTouchListener { v, event -> handleButtonTouch(v, event) }
        }

        // 2. Full-window translucent panel backdrop (hidden when closed)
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

        val card = buildMenuCard()
        val cardLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        backdrop.addView(card, cardLp)

        root.addView(fab)
        root.addView(backdrop)
        content.addView(root)

        rootLayer = root
        menuButton = fab
        panelBackdrop = backdrop

        root.requestApplyInsets()
        root.post { applyButtonBounds() }
    }

    private fun buildMenuCard(): View {
        val dm = activity.resources.displayMetrics
        val maxCardWidthPx = (dm.widthPixels * 0.84f).roundToInt().coerceAtMost(dp(440))
        val maxCardHeightPx = (dm.heightPixels * 0.84f).roundToInt()

        val cardBg = GradientDrawable().apply {
            setColor(COLOR_PANEL_BG)
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), COLOR_BORDER)
        }

        val outerCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = ViewGroup.LayoutParams(maxCardWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
            // Consume taps on the card so they don't dismiss via backdrop
            isClickable = true
            isFocusable = true
        }

        // Header
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val dot = View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COLOR_EMERALD)
            }
        }

        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        titleCol.addView(TextView(activity).apply {
            text = "BedrockCraft Menu"
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(activity).apply {
            text = "In-Game Window • MC $versionLabel"
            setTextColor(COLOR_EMERALD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        })

        val closeBtn = TextView(activity).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(0x33FFFFFF)
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { closePanel() }
        }

        header.addView(dot)
        header.addView(titleCol)
        header.addView(closeBtn)
        outerCard.addView(header)

        // Scrollable content area
        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
            isVerticalScrollBarEnabled = false
        }

        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Section 1: Working Button Position / Size / Opacity Controls
        val ctrlCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(COLOR_CARD_BG)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), 0x33FFFFFF)
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        ctrlCard.addView(TextView(activity).apply {
            text = "Кнопка меню (перетащи в игре или выбери угол)"
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
        })

        val cornerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        val corners = listOf(
            "↖" to (0.0f to 0.0f),
            "↗" to (1.0f to 0.0f),
            "↙" to (0.0f to 1.0f),
            "↘" to (1.0f to 1.0f)
        )
        corners.forEachIndexed { idx, (label, pair) ->
            cornerRow.addView(makeChipButton(label) {
                xFraction = pair.first
                yFraction = pair.second
                applyButtonBounds()
                savePrefs()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                    if (idx < corners.lastIndex) marginEnd = dp(6)
                }
            })
        }
        ctrlCard.addView(cornerRow)

        // Size Slider
        val sizeRowLabel = TextView(activity).apply {
            text = "Размер: ${sizeDp}dp"
            setTextColor(COLOR_TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        sizeLabel = sizeRowLabel
        ctrlCard.addView(sizeRowLabel)

        val sSeek = SeekBar(activity).apply {
            max = MAX_SIZE_DP - MIN_SIZE_DP
            progress = sizeDp - MIN_SIZE_DP
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    sizeDp = MIN_SIZE_DP + value
                    sizeLabel?.text = "Размер: ${sizeDp}dp"
                    applyButtonBounds()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { savePrefs() }
            })
        }
        sizeSeek = sSeek
        ctrlCard.addView(sSeek)

        // Opacity Slider
        val opRowLabel = TextView(activity).apply {
            text = "Прозрачность: ${(btnOpacity * 100).roundToInt()}%"
            setTextColor(COLOR_TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        opacityLabel = opRowLabel
        ctrlCard.addView(opRowLabel)

        val oSeek = SeekBar(activity).apply {
            max = 75 // 25..100
            progress = ((btnOpacity - MIN_OPACITY) * 100f).roundToInt().coerceIn(0, 75)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    btnOpacity = (MIN_OPACITY + value / 100f).coerceIn(MIN_OPACITY, 1f)
                    opacityLabel?.text = "Прозрачность: ${(btnOpacity * 100).roundToInt()}%"
                    menuButton?.alpha = btnOpacity
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { savePrefs() }
            })
        }
        opacitySeek = oSeek
        ctrlCard.addView(oSeek)

        body.addView(ctrlCard)

        // Section 2: Honest Roadmap of modules to add AFTER Stage 1 verification on device
        val nextCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(COLOR_CARD_BG)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), 0x26FFFFFF)
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        nextCard.addView(TextView(activity).apply {
            text = "Разделы панели (Этап 2 — после теста кнопки)"
            setTextColor(COLOR_TEXT_MAIN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
        })
        nextCard.addView(TextView(activity).apply {
            text = "Performance • CPS Counter • Custom Buttons • HUD Editor • Quick Settings • Voice Chat • Customization"
            setTextColor(COLOR_TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        })
        nextCard.addView(TextView(activity).apply {
            text = "Встроено напрямую в окно MinecraftHostActivity (без TYPE_APPLICATION_OVERLAY и SYSTEM_ALERT_WINDOW)."
            setTextColor(0xFF5EEAD4.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        })
        body.addView(nextCard)

        // Footer actions
        val footer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        footer.addView(makeChipButton("Сбросить") {
            xFraction = DEFAULT_X
            yFraction = DEFAULT_Y
            sizeDp = DEFAULT_SIZE_DP
            btnOpacity = DEFAULT_OPACITY
            syncPanelControls()
            applyButtonBounds()
            savePrefs()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginEnd = dp(8) }
        })

        footer.addView(TextView(activity).apply {
            text = "Закрыть"
            gravity = Gravity.CENTER
            setTextColor(0xFF0A140E.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(COLOR_EMERALD)
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1.3f)
            setOnClickListener { closePanel() }
        })

        body.addView(footer)
        scroll.addView(body)
        outerCard.addView(scroll)

        // Wrap height limit cleanly
        val wrapper = FrameLayout(activity).apply {
            addView(outerCard, FrameLayout.LayoutParams(maxCardWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        if (maxCardHeightPx > 0) {
            scroll.post {
                val maxScroll = (maxCardHeightPx - dp(100)).coerceAtLeast(dp(120))
                if (scroll.height > maxScroll) {
                    scroll.layoutParams = (scroll.layoutParams as LinearLayout.LayoutParams).apply {
                        height = maxScroll
                    }
                }
            }
        }
        return wrapper
    }

    private fun makeChipButton(label: String, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(COLOR_TEXT_MAIN)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply {
            setColor(0x33319795)
            cornerRadius = dp(9).toFloat()
            setStroke(dp(1), 0x66319795)
        }
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
    }

    private fun syncPanelControls() {
        sizeSeek?.progress = (sizeDp - MIN_SIZE_DP).coerceIn(0, MAX_SIZE_DP - MIN_SIZE_DP)
        sizeLabel?.text = "Размер: ${sizeDp}dp"
        opacitySeek?.progress = ((btnOpacity - MIN_OPACITY) * 100f).roundToInt().coerceIn(0, 75)
        opacityLabel?.text = "Прозрачность: ${(btnOpacity * 100).roundToInt()}%"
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
            lp.width = sizePx
            lp.height = sizePx
            btn.layoutParams = lp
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
                downRawX = event.rawX
                downRawY = event.rawY
                startBtnX = view.x
                startBtnY = view.y
                downTimeMs = SystemClock.uptimeMillis()
                isDragging = false
                view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!isDragging && hypot(dx, dy) >= DRAG_THRESHOLD_DP * density) {
                    isDragging = true
                }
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
                view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(90).start()
                val elapsed = SystemClock.uptimeMillis() - downTimeMs
                if (isDragging) {
                    savePrefs()
                } else if (event.actionMasked == MotionEvent.ACTION_UP && elapsed <= TAP_MAX_MS) {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    togglePanel()
                }
                isDragging = false
                return true
            }
        }
        return false
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()

    /**
     * Crisp custom-drawn Liquid Glass corner button (zero XML drawable dependencies).
     */
    private class MenuFabView(context: Context) : View(context) {
        private var active = false
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GLASS_BTN }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_TEAL
        }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = COLOR_EMERALD
        }
        private val rect = RectF()

        fun setActive(isActive: Boolean) {
            active = isActive
            rimPaint.color = if (isActive) COLOR_EMERALD else COLOR_TEAL
            iconPaint.color = if (isActive) COLOR_TEXT_MAIN else COLOR_EMERALD
            fillPaint.color = if (isActive) 0xEE183526.toInt() else COLOR_GLASS_BTN
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val d = resources.displayMetrics.density
            val inset = 1.6f * d
            val radius = w * 0.30f

            rect.set(inset, inset, w - inset, h - inset)
            canvas.drawRoundRect(rect, radius, radius, fillPaint)

            rimPaint.strokeWidth = (if (active) 2.2f else 1.5f) * d
            canvas.drawRoundRect(rect, radius, radius, rimPaint)

            // Crisp 3-line menu emblem with small emerald accent dot
            iconPaint.strokeWidth = 2.2f * d
            val cx = w * 0.5f
            val cy = h * 0.5f
            val halfW = w * 0.20f
            val gap = h * 0.13f

            canvas.drawLine(cx - halfW, cy - gap, cx + halfW, cy - gap, iconPaint)
            canvas.drawLine(cx - halfW, cy, cx + halfW * 0.65f, cy, iconPaint)
            canvas.drawLine(cx - halfW, cy + gap, cx + halfW, cy + gap, iconPaint)
        }
    }
}
