package com.bedrockcraft.launcher.overlay

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.bedrockcraft.launcher.BedrockCraftApp
import com.bedrockcraft.launcher.MainActivity
import com.bedrockcraft.launcher.core.common.ControlProfileStore
import com.bedrockcraft.launcher.core.common.InGameSessionState
import com.bedrockcraft.launcher.core.common.PluginStore
import com.bedrockcraft.launcher.core.model.ControlProfile
import com.bedrockcraft.launcher.core.model.CustomButtonAction
import com.bedrockcraft.launcher.core.model.CustomButtonConfig
import com.bedrockcraft.launcher.core.model.HudElementConfig
import com.bedrockcraft.launcher.core.model.HudElementType
import com.bedrockcraft.launcher.core.model.PluginPermission
import com.bedrockcraft.launcher.core.network.RakNetPinger
import com.bedrockcraft.launcher.feature.voice.VoiceForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating In-Game Menu, Custom Buttons, CPS Counter, and Custom HUD overlay service.
 * Uses only standard `SYSTEM_ALERT_WINDOW` (`TYPE_APPLICATION_OVERLAY`) — zero hidden APIs.
 * Every metric is genuine (RAM/CPU/Thermal from SystemMonitor, real RakNet ping, real touch CPS,
 * real voice status, real BDS bridge coords when connected, honest "N/A" labels otherwise).
 */
class InGameOverlayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var wm: WindowManager
    private var menuButtonView: View? = null
    private var menuPanelView: View? = null
    private val hudViews = mutableListOf<View>()
    private val hudBinders = mutableListOf<(TextView) -> Unit>()
    private val buttonViews = mutableListOf<View>()
    private var refreshJob: Job? = null
    private var activeProfile: ControlProfile? = null
    private var panelExpanded = false
    private var pingTargetHost: String = ""
    private var pingTargetPort: Int = 19132

    private var statsTextView: TextView? = null
    private var voiceTextView: TextView? = null
    private var cpsTextView: TextView? = null

    companion object {
        const val ACTION_START = "com.bedrockcraft.overlay.START"
        const val ACTION_REFRESH = "com.bedrockcraft.overlay.REFRESH"
        const val ACTION_STOP = "com.bedrockcraft.overlay.STOP"
        const val EXTRA_PING_HOST = "ping_host"
        const val EXTRA_PING_PORT = "ping_port"

        fun start(context: Context, pingHost: String = "", pingPort: Int = 19132) {
            val intent = Intent(context, InGameOverlayService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PING_HOST, pingHost)
                putExtra(EXTRA_PING_PORT, pingPort)
            }
            runCatching { context.startService(intent) }
        }

        fun refresh(context: Context) {
            val intent = Intent(context, InGameOverlayService::class.java).apply { action = ACTION_REFRESH }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, InGameOverlayService::class.java).apply { action = ACTION_STOP }
            runCatching { context.startService(intent) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                teardownAll()
                InGameSessionState.setOverlayRunning(false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                rebuildFromProfile()
            }
            else -> {
                if (!Settings.canDrawOverlays(this)) {
                    InGameSessionState.setOverlayRunning(false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                intent?.getStringExtra(EXTRA_PING_HOST)?.let { if (it.isNotBlank()) pingTargetHost = it }
                intent?.getIntExtra(EXTRA_PING_PORT, 19132)?.let { if (it > 0) pingTargetPort = it }
                InGameSessionState.setOverlayRunning(true)
                rebuildFromProfile()
                startRefreshLoop()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        teardownAll()
        InGameSessionState.setOverlayRunning(false)
        scope.cancel()
        super.onDestroy()
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun rebuildFromProfile() {
        teardownViewsOnly()
        val profiles = ControlProfileStore.loadAll(this)
        val profile = profiles.firstOrNull { it.isActive } ?: profiles.first()
        activeProfile = profile
        attachMenuButton(profile)
        attachHudElements(profile)
        attachCustomButtons(profile)
        if (panelExpanded) attachMenuPanel()
    }

    private fun teardownViewsOnly() {
        menuButtonView?.let { runCatching { wm.removeView(it) } }
        menuButtonView = null
        menuPanelView?.let { runCatching { wm.removeView(it) } }
        menuPanelView = null
        hudViews.forEach { runCatching { wm.removeView(it) } }
        hudViews.clear()
        hudBinders.clear()
        buttonViews.forEach { runCatching { wm.removeView(it) } }
        buttonViews.clear()
        statsTextView = null
        voiceTextView = null
        cpsTextView = null
    }

    private fun teardownAll() {
        refreshJob?.cancel()
        refreshJob = null
        teardownViewsOnly()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachMenuButton(profile: ControlProfile) {
        val dm = resources.displayMetrics
        val d = dm.density
        val size = (44 * d * profile.menuButtonScale.coerceIn(0.7f, 1.8f)).toInt()
        val btn = TextView(this).apply {
            text = "CL"
            setTextColor(Color.parseColor("#E8EAED"))
            textSize = 12f * profile.menuButtonScale.coerceIn(0.8f, 1.4f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            alpha = profile.menuButtonOpacity.coerceIn(0.25f, 1f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * d
                setColor(Color.parseColor("#17191C"))
                setStroke((1 * d).toInt().coerceAtLeast(1), Color.parseColor("#D49B35"))
            }
            elevation = 0f
        }
        val params = WindowManager.LayoutParams(
            size, size, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels * profile.menuButtonXFraction.coerceIn(0f, 0.92f)).toInt()
            y = (dm.heightPixels * profile.menuButtonYFraction.coerceIn(0.02f, 0.90f)).toInt()
        }

        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        btn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = params.x; sy = params.y; tx = event.rawX; ty = event.rawY; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - tx
                    val dy = event.rawY - ty
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    params.x = sx + dx.toInt()
                    params.y = sy + dy.toInt()
                    runCatching { wm.updateViewLayout(btn, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleMenuPanel()
                    true
                }
                else -> false
            }
        }
        menuButtonView = btn
        runCatching { wm.addView(btn, params) }
    }

    private fun toggleMenuPanel() {
        panelExpanded = !panelExpanded
        if (panelExpanded) attachMenuPanel() else {
            menuPanelView?.let { runCatching { wm.removeView(it) } }
            menuPanelView = null
            statsTextView = null
            voiceTextView = null
            cpsTextView = null
        }
    }

    private fun attachMenuPanel() {
        menuPanelView?.let { runCatching { wm.removeView(it) } }
        val dm = resources.displayMetrics
        val d = dm.density
        val pad = (12 * d).toInt()
        val app = applicationContext as? BedrockCraftApp
        val container = app?.let { runCatching { it.container }.getOrNull() }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F217191C"))
                cornerRadius = 10 * d
                setStroke((1 * d).toInt().coerceAtLeast(1), Color.parseColor("#2C3037"))
            }
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "HUD / Voice Overlay"
            setTextColor(Color.parseColor("#E8EAED"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(this).apply {
            text = "Close"
            setTextColor(Color.parseColor("#9AA0A6"))
            textSize = 12f
            setOnClickListener { toggleMenuPanel() }
        }
        header.addView(title)
        header.addView(closeBtn)
        panel.addView(header)

        val statsTv = TextView(this).apply {
            setTextColor(Color.parseColor("#E8EAED"))
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setPadding(0, (8 * d).toInt(), 0, (6 * d).toInt())
        }
        statsTextView = statsTv
        panel.addView(statsTv)

        val cpsTv = TextView(this).apply {
            setTextColor(Color.parseColor("#D49B35"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(0, (2 * d).toInt(), 0, (4 * d).toInt())
        }
        cpsTextView = cpsTv
        panel.addView(cpsTv)

        // Real CPS tap pad inside menu
        val tapPad = makeChipButton("TAP (CPS)", "#D49B35", "#12100A") {
            InGameSessionState.recordRealTap()
            updateMenuContent()
        }
        val cpsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(tapPad, LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f).apply { marginEnd = (6 * d).toInt() })
            addView(makeChipButton("Reset CPS", "#202328", "#E8EAED") {
                InGameSessionState.resetCps()
                updateMenuContent()
            }, LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f))
        }
        panel.addView(cpsRow)

        val timerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
            addView(makeChipButton("Timer", "#202328", "#E8EAED") {
                InGameSessionState.toggleTimer()
                updateMenuContent()
            }, LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f).apply { marginEnd = (6 * d).toInt() })
            addView(makeChipButton("Ping Now", "#202328", "#E8EAED") {
                triggerPing()
            }, LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f))
        }
        panel.addView(timerRow)

        val voiceTv = TextView(this).apply {
            setTextColor(Color.parseColor("#9AA0A6"))
            textSize = 11.5f
            setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt())
        }
        voiceTextView = voiceTv
        panel.addView(voiceTv)

        val voiceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(makeChipButton("Mute / Unmute", "#202328", "#E8EAED") {
                container?.voiceEngine?.toggleMute()
                updateMenuContent()
            }, LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f).apply { marginEnd = (6 * d).toInt() })
            val pttBtn = makeChipButton("HOLD PTT", "#D49B35", "#12100A") {}
            pttBtn.setOnTouchListener { _, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { container?.voiceEngine?.setPttActive(true); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { container?.voiceEngine?.setPttActive(false); true }
                    else -> false
                }
            }
            addView(pttBtn, LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f))
        }
        panel.addView(voiceRow)

        // Declarative MENU plugin quick actions
        val pluginActions = runCatching {
            PluginStore.loadInstalled(this)
                .filter { it.enabled && it.isCompatible && it.grantedPermissions.contains(PluginPermission.QUICK_MENU) }
                .flatMap { it.manifest.quickMenuActions }
                .take(4)
        }.getOrDefault(emptyList())
        if (pluginActions.isNotEmpty()) {
            val label = TextView(this).apply {
                text = "Plugin Actions"
                setTextColor(Color.parseColor("#949CA8"))
                textSize = 10.5f
                setPadding(0, (8 * d).toInt(), 0, (4 * d).toInt())
            }
            panel.addView(label)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pluginActions.forEachIndexed { idx, act ->
                row.addView(makeChipButton(act.label, "#262B33", "#F1F3F5") {
                    when (act.action) {
                        "reset_cps" -> InGameSessionState.resetCps()
                        "toggle_timer" -> InGameSessionState.toggleTimer()
                        "toggle_mute" -> container?.voiceEngine?.toggleMute()
                        "open_forge", "open_voice", "open_settings" -> openLauncher()
                    }
                    updateMenuContent()
                }, LinearLayout.LayoutParams(0, (32 * d).toInt(), 1f).apply {
                    if (idx > 0) marginStart = (4 * d).toInt()
                })
            }
            panel.addView(row)
        }

        // Bottom controls
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (8 * d).toInt(), 0, 0)
            addView(makeChipButton("Launcher", "#20242A", "#E6EAF0") {
                openLauncher()
            }, LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f).apply { marginEnd = (6 * d).toInt() })
            addView(makeChipButton("Hide HUD", "#3B1D1D", "#F87171") {
                stop(this@InGameOverlayService)
            }, LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f))
        }
        panel.addView(bottomRow)

        val scroll = ScrollView(this).apply { addView(panel) }
        val panelWidth = minOf((290 * d).toInt(), (dm.widthPixels * 0.85f).toInt())
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (56 * d).toInt()
        }
        menuPanelView = scroll
        runCatching { wm.addView(scroll, params) }
        updateMenuContent()
    }

    private fun makeChipButton(label: String, bgHex: String, fgHex: String, onClick: () -> Unit): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(fgHex))
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 8 * d
                setStroke((1 * d).toInt(), Color.parseColor("#2C323B"))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun attachHudElements(profile: ControlProfile) {
        val dm = resources.displayMetrics
        val d = dm.density
        profile.hudElements.filter { it.enabled }.forEach { el ->
            val tv = TextView(this).apply {
                setTextColor(Color.parseColor("#F1F3F5"))
                textSize = 11f * el.scale.coerceIn(0.6f, 1.8f)
                typeface = Typeface.MONOSPACE
                alpha = el.opacity.coerceIn(0.15f, 1f)
                setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#B3101214"))
                    cornerRadius = 7 * d
                    setStroke((1 * d).toInt(), Color.parseColor("#2C323B"))
                }
            }
            val binder: (TextView) -> Unit = { view ->
                view.text = formatHudText(el)
            }
            binder(tv)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (dm.widthPixels * el.xFraction.coerceIn(0f, 0.90f)).toInt()
                y = (dm.heightPixels * el.yFraction.coerceIn(0f, 0.92f)).toInt()
            }
            hudViews.add(tv)
            hudBinders.add(binder)
            runCatching { wm.addView(tv, params) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachCustomButtons(profile: ControlProfile) {
        val dm = resources.displayMetrics
        val d = dm.density
        profile.buttons.filter { it.visible && it.action != CustomButtonAction.TOGGLE_MENU }.forEach { b ->
            val bgColor = runCatching { Color.parseColor(b.colorHex) }.getOrDefault(Color.parseColor("#17191C"))
            val tv = TextView(this).apply {
                text = b.label
                setTextColor(Color.parseColor("#E8EAED"))
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                alpha = b.opacity.coerceIn(0.15f, 1f)
                background = GradientDrawable().apply {
                    setColor(bgColor)
                    cornerRadius = 8 * d
                    if (b.showBorder) setStroke((1 * d).toInt().coerceAtLeast(1), Color.parseColor("#2C3037"))
                }
            }
            val params = WindowManager.LayoutParams(
                (b.widthDp.coerceIn(36, 160) * d).toInt(),
                (b.heightDp.coerceIn(32, 120) * d).toInt(),
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (dm.widthPixels * b.xFraction.coerceIn(0f, 0.92f)).toInt()
                y = (dm.heightPixels * b.yFraction.coerceIn(0f, 0.92f)).toInt()
            }

            val app = applicationContext as? BedrockCraftApp
            val container = app?.let { runCatching { it.container }.getOrNull() }
            if (b.action == CustomButtonAction.PTT_HOLD) {
                tv.setOnTouchListener { _, ev ->
                    when (ev.action) {
                        MotionEvent.ACTION_DOWN -> { container?.voiceEngine?.setPttActive(true); true }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { container?.voiceEngine?.setPttActive(false); true }
                        else -> false
                    }
                }
            } else {
                tv.setOnClickListener {
                    InGameSessionState.recordRealTap()
                    when (b.action) {
                        CustomButtonAction.MUTE_VOICE -> container?.voiceEngine?.toggleMute()
                        CustomButtonAction.RESET_CPS -> InGameSessionState.resetCps()
                        CustomButtonAction.TOGGLE_TIMER -> InGameSessionState.toggleTimer()
                        CustomButtonAction.TOGGLE_VOICE_OVERLAY -> VoiceForegroundService.setOverlay(this, true)
                        CustomButtonAction.PING_NOW -> triggerPing()
                        CustomButtonAction.OPEN_LAUNCHER -> openLauncher()
                        else -> Unit
                    }
                    updateHudAndMenu()
                }
            }

            buttonViews.add(tv)
            runCatching { wm.addView(tv, params) }
        }
    }

    private fun startRefreshLoop() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            while (isActive) {
                InGameSessionState.tickCpsWindow()
                InGameSessionState.tickTimer()
                updateHudAndMenu()
                delay(500L)
            }
        }
    }

    private fun updateHudAndMenu() {
        hudViews.zip(hudBinders).forEach { (view, binder) ->
            (view as? TextView)?.let(binder)
        }
        if (panelExpanded) updateMenuContent()
    }

    private fun updateMenuContent() {
        val app = applicationContext as? BedrockCraftApp
        val container = app?.let { runCatching { it.container }.getOrNull() }
        val snap = container?.systemMonitor?.snapshot()
        val voice = container?.voiceEngine?.state?.value
        val net = currentNetworkLabel()
        val cps = InGameSessionState.cpsStats.value
        val timer = InGameSessionState.formatDuration(InGameSessionState.timerElapsedSec.value)
        val ping = InGameSessionState.lastPingMs.value?.let { "${it}ms" } ?: InGameSessionState.lastPingLabel.value
        val coords = voice?.selfPosition?.let { "%.0f, %.0f, %.0f (%s)".format(it.x, it.y, it.z, it.dimension) }
            ?: "Bridge offline"

        statsTextView?.text = buildString {
            appendLine("FPS (MC): N/A (Android blocks cross-proc GPU)")
            appendLine("RAM: ${snap?.usedRamMb ?: "?"}/${snap?.totalRamMb ?: "?"} MB (${snap?.ramPercent ?: 0}%)")
            val cpuStr = snap?.cpuLoadPercent?.let { "%.1f%% (%s)".format(it, snap.cpuScope) } ?: "N/A (${snap?.cpuScope ?: "os"})"
            appendLine("CPU: $cpuStr | Temp: ${snap?.batteryTempC?.let { "%.1f°C".format(it) } ?: "N/A"}")
            appendLine("Net: $net | Ping: $ping")
            appendLine("XYZ: $coords")
            append("Timer: $timer")
        }
        cpsTextView?.text = "CPS: ${cps.currentCps}  |  Max: ${cps.maxCps}  |  Avg: ${"%.1f".format(cps.avgCps)}  (${cps.totalClicks})"
        voiceTextView?.text = if (voice?.currentRoom != null) {
            "Voice: ${voice.currentRoom?.name} (${voice.participants.size}) • ${if (voice.selfMuted) "MUTED" else "LIVE"}"
        } else {
            "Voice: Not in a room"
        }
    }

    private fun formatHudText(el: HudElementConfig): String {
        val app = applicationContext as? BedrockCraftApp
        val container = app?.let { runCatching { it.container }.getOrNull() }
        val voice = container?.voiceEngine?.state?.value
        val cps = InGameSessionState.cpsStats.value
        return when (el.type) {
            HudElementType.FPS -> "FPS: N/A*"
            HudElementType.CPS -> "CPS: ${cps.currentCps} (M:${cps.maxCps})"
            HudElementType.COORDS -> voice?.selfPosition?.let { "XYZ: ${it.x.toInt()} ${it.y.toInt()} ${it.z.toInt()}" } ?: "XYZ: No bridge"
            HudElementType.FACING -> "DIR: Bridge req."
            HudElementType.TIMER -> "TIME: ${InGameSessionState.formatDuration(InGameSessionState.timerElapsedSec.value)}"
            HudElementType.PING -> "PING: ${InGameSessionState.lastPingMs.value?.let { "${it}ms" } ?: InGameSessionState.lastPingLabel.value}"
            HudElementType.CONNECTION -> currentNetworkLabel()
            HudElementType.VOICE -> if (voice?.currentRoom != null) {
                if (voice.selfMuted) "MIC: OFF" else "MIC: ON (${voice.participants.size})"
            } else "MIC: Idle"
            HudElementType.CUSTOM_TEXT -> el.customText.ifBlank { el.label }
        }
    }

    private fun currentNetworkLabel(): String = runCatching {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "Offline"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Online"
        }
    }.getOrDefault("Unknown")

    private fun triggerPing() {
        val host = pingTargetHost.ifBlank {
            InGameSessionState.updatePing(null, "No server")
            return
        }
        scope.launch(Dispatchers.IO) {
            val status = RakNetPinger.ping(host, pingTargetPort, 2500)
            when (status) {
                is com.bedrockcraft.launcher.core.model.ServerPingStatus.Online ->
                    InGameSessionState.updatePing(status.latencyMs, "OK")
                is com.bedrockcraft.launcher.core.model.ServerPingStatus.Offline ->
                    InGameSessionState.updatePing(null, "Offline")
                else -> Unit
            }
        }
    }

    private fun openLauncher() {
        val i = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        startActivity(i)
    }
}
