package com.bedrockcraft.launcher.core.model

enum class AppThemeMode { SYSTEM, DARK, LIGHT }
enum class AppLanguage { SYSTEM, RU, EN }
enum class VoiceTransmissionMode { VOICE_ACTIVITY, PUSH_TO_TALK }
enum class VoiceAudioQuality(val bitrateBps: Int, val label: String) {
    LOW(16_000, "16 kbps"),
    MEDIUM(32_000, "32 kbps"),
    HIGH(64_000, "64 kbps"),
    STUDIO(96_000, "96 kbps")
}
enum class ProximityCurve { LINEAR, INVERSE, EXPONENTIAL }
enum class AudioOutputDeviceType { EARPIECE, SPEAKER, WIRED_HEADSET, BLUETOOTH }

data class AudioOutputDevice(
    val id: Int,
    val name: String,
    val type: AudioOutputDeviceType,
    val isSelected: Boolean = false
)

data class InstalledMinecraftVersion(
    val packageName: String,
    val displayName: String,
    val versionName: String,
    val versionCode: Long,
    val channel: String,
    val isInstalled: Boolean = true
)

data class NewsArticle(
    val id: String,
    val title: String,
    val summary: String,
    val date: String,
    val category: String,
    val imageUrl: String?,
    val readMoreUrl: String?
)

data class ServerEntry(
    val id: Long = 0,
    val name: String,
    val host: String,
    val port: Int = 19132,
    val isFavorite: Boolean = false,
    val notes: String = "",
    val lastConnectedAt: Long? = null,
    val connectCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

sealed class ServerPingStatus {
    data object Idle : ServerPingStatus()
    data object Pinging : ServerPingStatus()
    data class Online(
        val motd: String,
        val subMotd: String,
        val versionName: String,
        val protocolVersion: Int,
        val playersOnline: Int,
        val playersMax: Int,
        val gameMode: String,
        val latencyMs: Long,
        val checkedAt: Long = System.currentTimeMillis()
    ) : ServerPingStatus()
    data class Offline(val reason: String, val checkedAt: Long = System.currentTimeMillis()) : ServerPingStatus()
}

enum class AddonType {
    ADDON,
    RESOURCE_PACK,
    BEHAVIOR_PACK,
    WORLD,
    SKIN_PACK,
    UNKNOWN
}

enum class AddonSortOrder {
    DATE_DESC,
    NAME_ASC,
    TYPE,
    SIZE_DESC,
    ENABLED_FIRST
}

enum class CompatibilityStatus {
    COMPATIBLE,
    MAY_NEED_UPDATE,
    UNKNOWN
}

data class AddonItem(
    val id: Long = 0,
    val uuid: String,
    val name: String,
    val description: String,
    val version: String,
    val minEngineVersion: String?,
    val type: AddonType,
    val fileName: String,
    val storedPath: String,
    val iconPath: String?,
    val sizeBytes: Long,
    val isEnabled: Boolean = true,
    val importedAt: Long = System.currentTimeMillis(),
    val author: String = "",
    val loadOrder: Int = 0,
    val isFavorite: Boolean = false,
    val sourceUrl: String? = null,
    val subCategory: String = "",
    val updatedAt: Long = 0L,
    val latestVersion: String? = null,
    val updateUrl: String? = null
) {
    val hasUpdate: Boolean
        get() = !latestVersion.isNullOrBlank() && latestVersion != version
}

data class UserProfile(
    val id: String = "",
    val displayName: String = "Steve",
    val gamertag: String = "Steve",
    val friendCode: String = "",
    val authToken: String = "",
    val isRegisteredOnServer: Boolean = false
)

enum class VoiceConnectionState {
    DISABLED,
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

data class VoiceRoom(
    val id: String,
    val name: String,
    val code: String,
    val ownerId: String,
    val isPublic: Boolean,
    val proximityEnabled: Boolean,
    val proximityRadius: Float,
    val curve: ProximityCurve,
    val teamChannelOnly: Boolean,
    val maxParticipants: Int,
    val participantCount: Int,
    val bridgeActive: Boolean,
    val bridgeServerName: String? = null
)

data class PlayerPosition(
    val x: Double,
    val y: Double,
    val z: Double,
    val dimension: String,
    val team: String? = null
)

data class PeerProximityInfo(
    val gain: Float = 1f,
    val distanceBlocks: Double? = null,
    val audible: Boolean = true,
    val reason: String = "group_mode"
)

data class VoiceParticipant(
    val userId: String,
    val displayName: String,
    val gamertag: String,
    val isSelf: Boolean = false,
    val muted: Boolean = false,
    val deafened: Boolean = false,
    val speaking: Boolean = false,
    val audioLevel: Float = 0f,
    val team: String? = null,
    val userVolume: Float = 1f,
    val proximity: PeerProximityInfo = PeerProximityInfo(),
    val position: PlayerPosition? = null
)

data class FriendEntry(
    val friendshipId: String,
    val userId: String,
    val displayName: String,
    val gamertag: String,
    val friendCode: String,
    val status: String,     // PENDING or ACCEPTED
    val direction: String,  // INCOMING or OUTGOING
    val online: Boolean = false,
    val currentRoomId: String? = null,
    val currentRoomName: String? = null
)

data class SocialGroup(
    val id: String,
    val name: String,
    val ownerId: String,
    val roomId: String?,
    val memberIds: List<String>,
    val memberNames: List<String> = emptyList()
)

data class DirectMessage(
    val id: String,
    val peerId: String,
    val fromId: String,
    val fromName: String,
    val toId: String,
    val text: String,
    val createdAt: Long
)

data class AppNotification(
    val id: String,
    val type: String, // "voice_invite", "friend_request", "direct_message", "system"
    val title: String,
    val body: String,
    val payloadRoomId: String? = null,
    val payloadPeerId: String? = null,
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class LauncherSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val lowMemoryMode: Boolean = false,
    val animationsEnabled: Boolean = true,
    val serverPingTimeoutMs: Int = 2500,
    val preferredMinecraftPackage: String = "auto",
    val autoStartOverlayOnLaunch: Boolean = false,
    val voiceEnabled: Boolean = true,
    val voiceServerUrl: String = "http://10.0.2.2:8787",
    val turnServerUrl: String = "",
    val turnUsername: String = "",
    val turnCredential: String = "",
    val transmissionMode: VoiceTransmissionMode = VoiceTransmissionMode.VOICE_ACTIVITY,
    val audioQuality: VoiceAudioQuality = VoiceAudioQuality.MEDIUM,
    val vadThreshold: Float = 0.08f,
    val micGain: Float = 1.0f,
    val proximityRadius: Float = 40f,
    val proximityCurve: ProximityCurve = ProximityCurve.LINEAR,
    val overlayEnabled: Boolean = false,
    val notifyVoiceInvites: Boolean = true,
    val notifyDirectMessages: Boolean = true,
    val notifyFriendOnline: Boolean = true,
    val notifyVoiceBackground: Boolean = true,
    val updateFeedUrl: String = ""
)

data class VoiceUiSnapshot(
    val connectionState: VoiceConnectionState = VoiceConnectionState.DISCONNECTED,
    val wsConnected: Boolean = false,
    val currentRoom: VoiceRoom? = null,
    val participants: List<VoiceParticipant> = emptyList(),
    val selfMuted: Boolean = false,
    val selfDeafened: Boolean = false,
    val pttActive: Boolean = false,
    val selfAudioLevel: Float = 0f,
    val bridgeActive: Boolean = false,
    val activeBridgePeers: Int = 0,
    val selfPosition: PlayerPosition? = null,
    val activeTeam: String? = null,
    val selectedAudioDevice: AudioOutputDevice? = null,
    val availableAudioDevices: List<AudioOutputDevice> = emptyList(),
    val errorMessage: String? = null
)
