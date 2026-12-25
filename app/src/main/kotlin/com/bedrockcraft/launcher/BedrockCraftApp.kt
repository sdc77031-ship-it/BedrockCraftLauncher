package com.bedrockcraft.launcher

import android.app.Application
import android.content.Intent
import com.bedrockcraft.launcher.core.common.CrashLogStore
import com.bedrockcraft.launcher.core.common.SettingsRepository
import com.bedrockcraft.launcher.core.database.LauncherDatabase
import com.bedrockcraft.launcher.feature.addons.AddonsRepository
import com.bedrockcraft.launcher.feature.launcher.NewsRepository
import com.bedrockcraft.launcher.feature.servers.ServersRepository
import com.bedrockcraft.launcher.feature.social.SocialRepository
import com.bedrockcraft.launcher.feature.versions.VersionsRepository
import com.bedrockcraft.launcher.feature.voice.VoiceEngine
import com.bedrockcraft.launcher.feature.voice.VoiceForegroundService

class AppContainer(app: Application) {
    val settingsRepository = SettingsRepository(app)
    val database = LauncherDatabase.getInstance(app)
    val versionsRepository = VersionsRepository(app)
    val newsRepository = NewsRepository(database.newsDao())
    val serversRepository = ServersRepository(database.serverDao())
    val addonsRepository = AddonsRepository(app, database.addonDao())
    val forgeCatalogRepository = com.bedrockcraft.launcher.feature.addons.ForgeCatalogRepository(app, database.forgeFavoriteDao())
    val voiceEngine = VoiceEngine(app, settingsRepository)
    val socialRepository = SocialRepository(settingsRepository, database.socialDao(), voiceEngine)
    val systemMonitor = com.bedrockcraft.launcher.core.common.SystemMonitor(app)
    val screenshotsRepository = com.bedrockcraft.launcher.core.common.ScreenshotsRepository(app)
}

class BedrockCraftApp : Application() {
    lateinit var container: AppContainer
        private set

    private var isGameProcess = false

    override fun onCreate() {
        super.onCreate()
        CrashLogStore.install(this)
        val processName = CrashLogStore.currentProcessName(this)
        isGameProcess = processName.endsWith(":minecraft")
        val isAuthProcess = processName.endsWith(":auth")
        if (isAuthProcess) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                runCatching { android.webkit.WebView.setDataDirectorySuffix("xal_auth") }
            }
            return
        }
        if (isGameProcess) {
            // Keep the :minecraft game process lightweight — do not initialize Room,
            // Retrofit, WebRTC, or news repositories inside the game process.
            CrashLogStore.appendTrace(this, "app_onCreate:$processName build=${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE})")
            return
        }

        container = AppContainer(this)
        VoiceForegroundService.voiceEngineProvider = { container.voiceEngine }
        VoiceForegroundService.launchActivityIntentProvider = { ctx ->
            Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
    }

    override fun getAssets(): android.content.res.AssetManager {
        if (isGameProcess) {
            com.bedrockcraft.launcher.feature.versions.GameAssetBridge.activeAssets?.let { return it }
        }
        return super.getAssets()
    }

    override fun onTerminate() {
        if (!isGameProcess && ::container.isInitialized) {
            container.voiceEngine.release()
        }
        super.onTerminate()
    }
}
