package com.bedrockcraft.launcher.feature.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.bedrockcraft.launcher.core.model.InstalledMinecraftVersion
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Discovers installed Minecraft Bedrock Edition packages on Android and launches
 * them using officially supported Android Intents / `minecraft://` deep links.
 * Never fabricates an installed version or pretends launch succeeded.
 */
object MinecraftLauncherBridge {
    data class KnownPackage(val pkg: String, val displayName: String, val channel: String)

    val KNOWN_PACKAGES = listOf(
        KnownPackage("com.mojang.minecraftpe", "Minecraft Bedrock", "Release"),
        KnownPackage("com.mojang.minecraftpe.beta", "Minecraft Beta", "Beta"),
        KnownPackage("com.mojang.minecraftpe.preview", "Minecraft Preview", "Preview")
    )

    fun detectInstalledVersions(context: Context): List<InstalledMinecraftVersion> {
        val pm = context.packageManager
        val found = mutableListOf<InstalledMinecraftVersion>()
        for (entry in KNOWN_PACKAGES) {
            try {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(entry.pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(entry.pkg, 0)
                }
                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
                found.add(
                    InstalledMinecraftVersion(
                        packageName = entry.pkg,
                        displayName = entry.displayName,
                        versionName = info.versionName ?: "Unknown",
                        versionCode = code,
                        channel = entry.channel,
                        isInstalled = true
                    )
                )
            } catch (_: PackageManager.NameNotFoundException) {
                // Package not installed; omit honestly.
            }
        }
        return found
    }

    sealed class LaunchResult {
        data class Launched(val packageName: String) : LaunchResult()
        data class NotInstalled(val packageName: String) : LaunchResult()
        data class Failed(val reason: String) : LaunchResult()
    }

    fun launchGame(context: Context, packageName: String): LaunchResult {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return LaunchResult.NotInstalled(packageName)
        return try {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            LaunchResult.Launched(packageName)
        } catch (e: Exception) {
            LaunchResult.Failed(e.localizedMessage ?: "Unable to start activity")
        }
    }

    /**
     * Uses Minecraft Bedrock's official URI scheme to add/open an external server.
     * Note: Minecraft opens the Add External Server prompt / server tab automatically.
     */
    fun launchWithExternalServer(
        context: Context,
        serverName: String,
        host: String,
        port: Int,
        preferredPackage: String? = null
    ): LaunchResult {
        val safeName = URLEncoder.encode(serverName.replace("|", " "), StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        val uri = Uri.parse("minecraft://?addExternalServer=$safeName|$host:$port")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!preferredPackage.isNullOrBlank() && preferredPackage != "auto") {
            intent.setPackage(preferredPackage)
        }
        val resolve = intent.resolveActivity(context.packageManager)
            ?: return LaunchResult.NotInstalled(preferredPackage ?: "com.mojang.minecraftpe")
        return try {
            context.startActivity(intent)
            LaunchResult.Launched(resolve.packageName)
        } catch (e: Exception) {
            LaunchResult.Failed(e.localizedMessage ?: "Failed to open server URI")
        }
    }

    fun openPlayStoreListing(context: Context) {
        val pkg = "com.mojang.minecraftpe"
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(marketIntent)
        } catch (_: Exception) {
            runCatching { context.startActivity(webIntent) }
        }
    }
}
