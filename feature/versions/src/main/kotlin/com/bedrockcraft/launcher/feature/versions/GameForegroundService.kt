package com.bedrockcraft.launcher.feature.versions

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * Optional foreground service (runs in `:minecraft` process) that lowers the risk of Android
 * reclaiming Minecraft Bedrock while the user switches briefly to another app.
 */
class GameForegroundService : Service() {
    companion object {
        private const val TAG = "BclGameFgs"
        private const val CHANNEL_ID = "bcl_game_session"
        private const val NOTIFICATION_ID = 4401
        private const val EXTRA_VERSION = "version_label"
        private const val ACTION_START = "com.bedrockcraft.launcher.GAME_FGS_START"
        private const val ACTION_STOP = "com.bedrockcraft.launcher.GAME_FGS_STOP"

        private const val PREFS_NAME = "bcl_runtime_prefs"
        private const val KEY_KEEP_ALIVE = "keep_game_alive_fgs"

        fun isEnabled(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_KEEP_ALIVE, true)

        fun setEnabled(context: Context, enabled: Boolean) {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_KEEP_ALIVE, enabled).apply()
        }

        fun start(context: Context, versionLabel: String) {
            if (!isEnabled(context)) return
            runCatching {
                val intent = Intent(context, GameForegroundService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_VERSION, versionLabel)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { err ->
                Log.w(TAG, "Unable to start GameForegroundService", err)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, GameForegroundService::class.java))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val version = intent?.getStringExtra(EXTRA_VERSION).orEmpty().ifBlank { "Bedrock" }
        ensureChannel()
        val notification = buildNotification(version)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { err ->
            Log.w(TAG, "startForeground failed", err)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Active Game Session",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Minecraft Bedrock alive while switching apps."
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(version: String): Notification {
        val stopIntent = Intent(this, GameForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("Minecraft Bedrock $version")
            .setContentText("Session active in background")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Stop Guard", stopPending)
            .build()
    }
}
