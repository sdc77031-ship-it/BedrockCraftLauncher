package com.bedrockcraft.launcher.feature.voice

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service keeping real-time WebRTC voice alive while Minecraft Bedrock runs.
 * - Uses `foregroundServiceType="microphone"` (Android 14+ compliant).
 * - Provides persistent Notification controls (Mute/Unmute, Leave).
 * - Optionally displays a compact draggable Floating Overlay pill (`SYSTEM_ALERT_WINDOW`)
 *   ONLY when the user granted overlay permission; otherwise gracefully stays in notification mode.
 */
class VoiceForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayMicIcon: ImageView? = null
    private var overlayStatusText: TextView? = null
    private var showOverlayRequested = false

    companion object {
        const val CHANNEL_ID = "bedrockcraft_voice_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.bedrockcraft.voice.START"
        const val ACTION_TOGGLE_MUTE = "com.bedrockcraft.voice.TOGGLE_MUTE"
        const val ACTION_TOGGLE_OVERLAY = "com.bedrockcraft.voice.TOGGLE_OVERLAY"
        const val ACTION_STOP = "com.bedrockcraft.voice.STOP"
        const val EXTRA_SHOW_OVERLAY = "show_overlay"

        @Volatile
        var voiceEngineProvider: (() -> VoiceEngine)? = null

        @Volatile
        var launchActivityIntentProvider: ((Context) -> Intent)? = null

        fun start(context: Context, showOverlay: Boolean = false) {
            val intent = Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SHOW_OVERLAY, showOverlay)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun setOverlay(context: Context, show: Boolean) {
            val intent = Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_TOGGLE_OVERLAY
                putExtra(EXTRA_SHOW_OVERLAY, show)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val engine = voiceEngineProvider?.invoke()
        if (engine != null) {
            serviceScope.launch {
                engine.state.collectLatest { snap ->
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            roomName = snap.currentRoom?.name ?: "Voice Chat",
                            participantCount = snap.participants.size,
                            muted = snap.selfMuted,
                            bridgeActive = snap.bridgeActive
                        )
                    )
                    updateOverlayUi(snap.selfMuted, snap.participants.size, snap.participants.any { it.speaking })
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val engine = voiceEngineProvider?.invoke()
        when (intent?.action) {
            ACTION_STOP -> {
                engine?.leaveRoom()
                removeOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                engine?.toggleMute()
            }
            ACTION_TOGGLE_OVERLAY -> {
                showOverlayRequested = intent.getBooleanExtra(EXTRA_SHOW_OVERLAY, false)
                if (showOverlayRequested) attachOverlayIfPermitted() else removeOverlay()
            }
            else -> {
                showOverlayRequested = intent?.getBooleanExtra(EXTRA_SHOW_OVERLAY, false) ?: false
                val notif = buildNotification(
                    roomName = engine?.state?.value?.currentRoom?.name ?: "Voice Chat",
                    participantCount = engine?.state?.value?.participants?.size ?: 0,
                    muted = engine?.state?.value?.selfMuted ?: false,
                    bridgeActive = engine?.state?.value?.bridgeActive ?: false
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    startForeground(
                        NOTIFICATION_ID,
                        notif,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notif)
                }
                if (showOverlayRequested) attachOverlayIfPermitted()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        removeOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "BedrockCraft Voice Chat",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active voice chat session controls over Minecraft"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(
        roomName: String,
        participantCount: Int,
        muted: Boolean,
        bridgeActive: Boolean
    ): Notification {
        val openIntent = launchActivityIntentProvider?.invoke(this)
            ?: packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent()
        val openPi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val mutePi = PendingIntent.getService(
            this, 1, Intent(this, VoiceForegroundService::class.java).setAction(ACTION_TOGGLE_MUTE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPi = PendingIntent.getService(
            this, 2, Intent(this, VoiceForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val modeLabel = if (bridgeActive) "Proximity" else "Group"
        val micLabel = if (muted) "Unmute" else "Mute"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("$roomName • $modeLabel")
            .setContentText("$participantCount in channel • ${if (muted) "Mic muted" else "Mic active"}")
            .setContentIntent(openPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, micLabel, mutePi)
            .addAction(0, "Disconnect", stopPi)
            .build()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlayIfPermitted() {
        if (overlayView != null) return
        if (!Settings.canDrawOverlays(this)) return

        val density = resources.displayMetrics.density
        val padH = (12 * density).toInt()
        val padV = (8 * density).toInt()

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60F171A"))
                cornerRadius = 999f
                setStroke((1.5f * density).toInt(), Color.parseColor("#14B8A6"))
            }
            elevation = 8 * density
        }

        val micBtn = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_btn_speak_now)
            setColorFilter(Color.parseColor("#2ECC71"))
            layoutParams = LinearLayout.LayoutParams((26 * density).toInt(), (26 * density).toInt()).apply {
                marginEnd = (8 * density).toInt()
            }
            setOnClickListener {
                voiceEngineProvider?.invoke()?.toggleMute()
            }
        }
        val statusText = TextView(this).apply {
            text = "Voice • 0"
            setTextColor(Color.WHITE)
            textSize = 12f
        }
        val pttBtn = TextView(this).apply {
            text = " PTT "
            setTextColor(Color.parseColor("#081110"))
            textSize = 11f
            setPadding((6 * density).toInt(), (3 * density).toInt(), (6 * density).toInt(), (3 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#14B8A6"))
                cornerRadius = 999f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (8 * density).toInt() }
            setOnTouchListener { _, event ->
                val engine = voiceEngineProvider?.invoke()
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> { engine?.setPttActive(true); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { engine?.setPttActive(false); true }
                    else -> false
                }
            }
        }

        pill.addView(micBtn)
        pill.addView(statusText)
        pill.addView(pttBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (120 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        pill.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x; initialY = params.y
                    initialTouchX = event.rawX; initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    runCatching { windowManager?.updateViewLayout(pill, params) }
                    true
                }
                else -> false
            }
        }

        overlayMicIcon = micBtn
        overlayStatusText = statusText
        overlayView = pill
        runCatching { windowManager?.addView(pill, params) }
    }

    private fun updateOverlayUi(muted: Boolean, count: Int, speaking: Boolean) {
        val icon = overlayMicIcon ?: return
        val label = overlayStatusText ?: return
        icon.setColorFilter(
            when {
                muted -> Color.parseColor("#EF4444")
                speaking -> Color.parseColor("#00E5CC")
                else -> Color.parseColor("#2ECC71")
            }
        )
        label.text = if (muted) "Muted • $count" else "Live • $count"
    }

    private fun removeOverlay() {
        overlayView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        overlayView = null
        overlayMicIcon = null
        overlayStatusText = null
    }
}
