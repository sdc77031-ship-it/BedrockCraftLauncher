package com.bedrockcraft.launcher.core.common

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import com.bedrockcraft.launcher.core.model.AppLanguage
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PermissionStatusSnapshot(
    val recordAudioGranted: Boolean,
    val notificationsGranted: Boolean,
    val bluetoothConnectGranted: Boolean,
    val overlayGranted: Boolean,
    val ignoringBatteryOptimizations: Boolean
)

object PermissionHelper {
    fun snapshot(context: Context): PermissionStatusSnapshot {
        val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        val bt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
        val overlay = Settings.canDrawOverlays(context)
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val battery = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        return PermissionStatusSnapshot(
            recordAudioGranted = mic,
            notificationsGranted = notif,
            bluetoothConnectGranted = bt,
            overlayGranted = overlay,
            ignoringBatteryOptimizations = battery
        )
    }

    fun overlaySettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun batteryOptimizationIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

object LocaleHelper {
    fun applyLanguage(language: AppLanguage) {
        val locales = when (language) {
            AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
            AppLanguage.RU -> LocaleListCompat.forLanguageTags("ru")
            AppLanguage.EN -> LocaleListCompat.forLanguageTags("en")
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }
}

object FormatUtils {
    private val sizeDf = DecimalFormat("#0.0")

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> "${sizeDf.format(bytes / (1024.0 * 1024.0))} MB"
        bytes >= 1024L -> "${sizeDf.format(bytes / 1024.0)} KB"
        else -> "$bytes B"
    }

    fun formatTime(timestampMs: Long): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return fmt.format(Date(timestampMs))
    }

    fun formatDateTime(timestampMs: Long): String {
        val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        return fmt.format(Date(timestampMs))
    }

    fun stripMinecraftColorCodes(input: String): String =
        input.replace(Regex("§[0-9a-fk-orA-FK-OR]"), "").trim()
}
