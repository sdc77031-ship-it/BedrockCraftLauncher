package com.bedrockcraft.launcher.core.common

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bedrockcraft.launcher.core.model.AppLanguage
import com.bedrockcraft.launcher.core.model.AppThemeMode
import com.bedrockcraft.launcher.core.model.LauncherSettings
import com.bedrockcraft.launcher.core.model.ProximityCurve
import com.bedrockcraft.launcher.core.model.UserProfile
import com.bedrockcraft.launcher.core.model.VoiceAudioQuality
import com.bedrockcraft.launcher.core.model.VoiceTransmissionMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(name = "bedrockcraft_prefs")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val LOW_MEM = booleanPreferencesKey("low_mem")
        val ANIMATIONS = booleanPreferencesKey("animations")
        val PING_TIMEOUT = intPreferencesKey("ping_timeout")
        val PREFERRED_MC = stringPreferencesKey("preferred_mc")
        val AUTO_OVERLAY = booleanPreferencesKey("auto_overlay")
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val VOICE_SERVER_URL = stringPreferencesKey("voice_server_url")
        val TURN_URL = stringPreferencesKey("turn_url")
        val TURN_USER = stringPreferencesKey("turn_user")
        val TURN_CRED = stringPreferencesKey("turn_cred")
        val TRANSMISSION_MODE = stringPreferencesKey("transmission_mode")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val VAD_THRESHOLD = floatPreferencesKey("vad_threshold")
        val MIC_GAIN = floatPreferencesKey("mic_gain")
        val PROX_RADIUS = floatPreferencesKey("prox_radius")
        val PROX_CURVE = stringPreferencesKey("prox_curve")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val NOTIFY_INVITES = booleanPreferencesKey("notify_invites")
        val NOTIFY_DMS = booleanPreferencesKey("notify_dms")
        val NOTIFY_ONLINE = booleanPreferencesKey("notify_online")
        val NOTIFY_VOICE_BG = booleanPreferencesKey("notify_voice_bg")
        val UPDATE_FEED_URL = stringPreferencesKey("update_feed_url")

        // User profile
        val USER_ID = stringPreferencesKey("user_id")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val GAMERTAG = stringPreferencesKey("gamertag")
        val FRIEND_CODE = stringPreferencesKey("friend_code")
        val AUTH_TOKEN = stringPreferencesKey("auth_token")
        val REGISTERED = booleanPreferencesKey("user_registered")
    }

    val settingsFlow: Flow<LauncherSettings> = context.launcherDataStore.data.map { p ->
        LauncherSettings(
            themeMode = p[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.DARK,
            language = p[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM,
            lowMemoryMode = p[Keys.LOW_MEM] ?: false,
            animationsEnabled = p[Keys.ANIMATIONS] ?: true,
            serverPingTimeoutMs = p[Keys.PING_TIMEOUT] ?: 2500,
            preferredMinecraftPackage = p[Keys.PREFERRED_MC] ?: "auto",
            autoStartOverlayOnLaunch = p[Keys.AUTO_OVERLAY] ?: false,
            voiceEnabled = p[Keys.VOICE_ENABLED] ?: true,
            voiceServerUrl = p[Keys.VOICE_SERVER_URL] ?: "http://10.0.2.2:8787",
            turnServerUrl = p[Keys.TURN_URL] ?: "",
            turnUsername = p[Keys.TURN_USER] ?: "",
            turnCredential = p[Keys.TURN_CRED] ?: "",
            transmissionMode = p[Keys.TRANSMISSION_MODE]?.let { runCatching { VoiceTransmissionMode.valueOf(it) }.getOrNull() }
                ?: VoiceTransmissionMode.VOICE_ACTIVITY,
            audioQuality = p[Keys.AUDIO_QUALITY]?.let { runCatching { VoiceAudioQuality.valueOf(it) }.getOrNull() }
                ?: VoiceAudioQuality.MEDIUM,
            vadThreshold = p[Keys.VAD_THRESHOLD] ?: 0.08f,
            micGain = p[Keys.MIC_GAIN] ?: 1.0f,
            proximityRadius = p[Keys.PROX_RADIUS] ?: 40f,
            proximityCurve = p[Keys.PROX_CURVE]?.let { runCatching { ProximityCurve.valueOf(it) }.getOrNull() }
                ?: ProximityCurve.LINEAR,
            overlayEnabled = p[Keys.OVERLAY_ENABLED] ?: false,
            notifyVoiceInvites = p[Keys.NOTIFY_INVITES] ?: true,
            notifyDirectMessages = p[Keys.NOTIFY_DMS] ?: true,
            notifyFriendOnline = p[Keys.NOTIFY_ONLINE] ?: true,
            notifyVoiceBackground = p[Keys.NOTIFY_VOICE_BG] ?: true,
            updateFeedUrl = p[Keys.UPDATE_FEED_URL] ?: ""
        )
    }

    val userProfileFlow: Flow<UserProfile> = context.launcherDataStore.data.map { p ->
        UserProfile(
            id = p[Keys.USER_ID] ?: "",
            displayName = p[Keys.DISPLAY_NAME] ?: "Steve",
            gamertag = p[Keys.GAMERTAG] ?: "Steve",
            friendCode = p[Keys.FRIEND_CODE] ?: "",
            authToken = p[Keys.AUTH_TOKEN] ?: "",
            isRegisteredOnServer = p[Keys.REGISTERED] ?: false
        )
    }

    suspend fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        context.launcherDataStore.edit { p ->
            val current = LauncherSettings(
                themeMode = p[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.DARK,
                language = p[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM,
                lowMemoryMode = p[Keys.LOW_MEM] ?: false,
                animationsEnabled = p[Keys.ANIMATIONS] ?: true,
                serverPingTimeoutMs = p[Keys.PING_TIMEOUT] ?: 2500,
                preferredMinecraftPackage = p[Keys.PREFERRED_MC] ?: "auto",
                autoStartOverlayOnLaunch = p[Keys.AUTO_OVERLAY] ?: false,
                voiceEnabled = p[Keys.VOICE_ENABLED] ?: true,
                voiceServerUrl = p[Keys.VOICE_SERVER_URL] ?: "http://10.0.2.2:8787",
                turnServerUrl = p[Keys.TURN_URL] ?: "",
                turnUsername = p[Keys.TURN_USER] ?: "",
                turnCredential = p[Keys.TURN_CRED] ?: "",
                transmissionMode = p[Keys.TRANSMISSION_MODE]?.let { runCatching { VoiceTransmissionMode.valueOf(it) }.getOrNull() }
                    ?: VoiceTransmissionMode.VOICE_ACTIVITY,
                audioQuality = p[Keys.AUDIO_QUALITY]?.let { runCatching { VoiceAudioQuality.valueOf(it) }.getOrNull() }
                    ?: VoiceAudioQuality.MEDIUM,
                vadThreshold = p[Keys.VAD_THRESHOLD] ?: 0.08f,
                micGain = p[Keys.MIC_GAIN] ?: 1.0f,
                proximityRadius = p[Keys.PROX_RADIUS] ?: 40f,
                proximityCurve = p[Keys.PROX_CURVE]?.let { runCatching { ProximityCurve.valueOf(it) }.getOrNull() }
                    ?: ProximityCurve.LINEAR,
                overlayEnabled = p[Keys.OVERLAY_ENABLED] ?: false,
                notifyVoiceInvites = p[Keys.NOTIFY_INVITES] ?: true,
                notifyDirectMessages = p[Keys.NOTIFY_DMS] ?: true,
                notifyFriendOnline = p[Keys.NOTIFY_ONLINE] ?: true,
                notifyVoiceBackground = p[Keys.NOTIFY_VOICE_BG] ?: true,
                updateFeedUrl = p[Keys.UPDATE_FEED_URL] ?: ""
            )
            val updated = transform(current)
            p[Keys.THEME_MODE] = updated.themeMode.name
            p[Keys.LANGUAGE] = updated.language.name
            p[Keys.LOW_MEM] = updated.lowMemoryMode
            p[Keys.ANIMATIONS] = updated.animationsEnabled
            p[Keys.PING_TIMEOUT] = updated.serverPingTimeoutMs.coerceIn(800, 10_000)
            p[Keys.PREFERRED_MC] = updated.preferredMinecraftPackage
            p[Keys.AUTO_OVERLAY] = updated.autoStartOverlayOnLaunch
            p[Keys.VOICE_ENABLED] = updated.voiceEnabled
            p[Keys.VOICE_SERVER_URL] = updated.voiceServerUrl.trim().trimEnd('/')
            p[Keys.TURN_URL] = updated.turnServerUrl.trim()
            p[Keys.TURN_USER] = updated.turnUsername.trim()
            p[Keys.TURN_CRED] = updated.turnCredential
            p[Keys.TRANSMISSION_MODE] = updated.transmissionMode.name
            p[Keys.AUDIO_QUALITY] = updated.audioQuality.name
            p[Keys.VAD_THRESHOLD] = updated.vadThreshold.coerceIn(0.01f, 0.8f)
            p[Keys.MIC_GAIN] = updated.micGain.coerceIn(0.2f, 2.0f)
            p[Keys.PROX_RADIUS] = updated.proximityRadius.coerceIn(5f, 200f)
            p[Keys.PROX_CURVE] = updated.proximityCurve.name
            p[Keys.OVERLAY_ENABLED] = updated.overlayEnabled
            p[Keys.NOTIFY_INVITES] = updated.notifyVoiceInvites
            p[Keys.NOTIFY_DMS] = updated.notifyDirectMessages
            p[Keys.NOTIFY_ONLINE] = updated.notifyFriendOnline
            p[Keys.NOTIFY_VOICE_BG] = updated.notifyVoiceBackground
            p[Keys.UPDATE_FEED_URL] = updated.updateFeedUrl.trim()
        }
    }

    suspend fun saveUserProfile(profile: UserProfile) {
        context.launcherDataStore.edit { p ->
            p[Keys.USER_ID] = profile.id
            p[Keys.DISPLAY_NAME] = profile.displayName
            p[Keys.GAMERTAG] = profile.gamertag
            p[Keys.FRIEND_CODE] = profile.friendCode
            p[Keys.AUTH_TOKEN] = profile.authToken
            p[Keys.REGISTERED] = profile.isRegisteredOnServer
        }
    }
}
