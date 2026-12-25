package com.bedrockcraft.launcher.feature.versions

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.bedrockcraft.launcher.core.model.PlayStoreLicenseStatus

/**
 * Verifies a legitimate Google Play installation of Minecraft Bedrock Edition.
 * Preserves store/license integrity (never bypasses DRM or PairIP verification).
 */
object PlayStoreValidator {
    const val MC_PACKAGE = "com.mojang.minecraftpe"
    private const val PLAY_STORE_INSTALLER = "com.android.vending"

    fun check(context: Context): PlayStoreLicenseStatus {
        val pm = context.packageManager
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(MC_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(MC_PACKAGE, 0)
            }
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching { pm.getInstallSourceInfo(MC_PACKAGE).installingPackageName }.getOrNull()
            } else {
                @Suppress("DEPRECATION")
                runCatching { pm.getInstallerPackageName(MC_PACKAGE) }.getOrNull()
            }
            val appInfo = pkgInfo.applicationInfo
            PlayStoreLicenseStatus(
                isInstalled = true,
                isFromPlayStore = installer == PLAY_STORE_INSTALLER,
                installerPackage = installer,
                installedVersion = pkgInfo.versionName,
                installedSourceDir = appInfo?.sourceDir,
                installedSplitDirs = appInfo?.splitPublicSourceDirs?.toList().orEmpty()
            )
        } catch (_: PackageManager.NameNotFoundException) {
            PlayStoreLicenseStatus(
                isInstalled = false,
                isFromPlayStore = false,
                installerPackage = null,
                installedVersion = null
            )
        }
    }
}
