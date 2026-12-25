package com.bedrockcraft.launcher.feature.social

import com.bedrockcraft.launcher.core.common.SettingsRepository
import com.bedrockcraft.launcher.core.database.DirectMessageEntity
import com.bedrockcraft.launcher.core.database.FriendCacheEntity
import com.bedrockcraft.launcher.core.database.NotificationEntity
import com.bedrockcraft.launcher.core.database.SocialDao
import com.bedrockcraft.launcher.core.model.AppNotification
import com.bedrockcraft.launcher.core.model.DirectMessage
import com.bedrockcraft.launcher.core.model.FriendEntry
import com.bedrockcraft.launcher.core.model.ProximityCurve
import com.bedrockcraft.launcher.core.model.SocialGroup
import com.bedrockcraft.launcher.core.model.UserProfile
import com.bedrockcraft.launcher.core.model.VoiceRoom
import com.bedrockcraft.launcher.core.network.CreateGroupBodyDto
import com.bedrockcraft.launcher.core.network.CreateInviteBodyDto
import com.bedrockcraft.launcher.core.network.CreateRoomRequestDto
import com.bedrockcraft.launcher.core.network.FriendRequestBodyDto
import com.bedrockcraft.launcher.core.network.NetworkFactory
import com.bedrockcraft.launcher.core.network.RegisterRequestDto
import com.bedrockcraft.launcher.core.network.SendMessageBodyDto
import com.bedrockcraft.launcher.core.network.UpdateProfileRequestDto
import com.bedrockcraft.launcher.core.network.VoiceRoomDto
import com.bedrockcraft.launcher.feature.voice.SignalingEvent
import com.bedrockcraft.launcher.feature.voice.VoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Coordinates server-backed Voice Rooms, Friends, Invites, Groups, Direct Messages,
 * and Notifications with local Room caching and live WebSocket signaling updates.
 */
class SocialRepository(
    private val settingsRepo: SettingsRepository,
    private val socialDao: SocialDao,
    private val voiceEngine: VoiceEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _rooms = MutableStateFlow<List<VoiceRoom>>(emptyList())
    val rooms: StateFlow<List<VoiceRoom>> = _rooms.asStateFlow()

    private val _groups = MutableStateFlow<List<SocialGroup>>(emptyList())
    val groups: StateFlow<List<SocialGroup>> = _groups.asStateFlow()

    private val _serverOnline = MutableStateFlow(false)
    val serverOnline: StateFlow<Boolean> = _serverOnline.asStateFlow()

    private val _serverBridgeActive = MutableStateFlow(false)
    val serverBridgeActive: StateFlow<Boolean> = _serverBridgeActive.asStateFlow()

    val friends: Flow<List<FriendEntry>> = socialDao.observeFriends().map { list ->
        list.map {
            FriendEntry(
                friendshipId = it.friendshipId,
                userId = it.userId,
                displayName = it.displayName,
                gamertag = it.gamertag,
                friendCode = it.friendCode,
                status = it.status,
                direction = it.direction,
                online = it.online,
                currentRoomId = it.currentRoomId,
                currentRoomName = it.currentRoomName
            )
        }
    }

    val notifications: Flow<List<AppNotification>> = socialDao.observeNotifications().map { list ->
        list.map {
            AppNotification(
                id = it.id,
                type = it.type,
                title = it.title,
                body = it.body,
                payloadRoomId = it.payloadRoomId,
                payloadPeerId = it.payloadPeerId,
                isRead = it.isRead,
                createdAt = it.createdAt
            )
        }
    }

    val unreadCount: Flow<Int> = socialDao.observeUnreadCount()

    init {
        scope.launch {
            voiceEngine.events.collect { event ->
                val me = settingsRepo.userProfileFlow.first()
                when (event) {
                    is SignalingEvent.DirectMessageReceived -> {
                        val peerId = if (event.fromId == me.id) event.toId else event.fromId
                        socialDao.upsertMessage(
                            DirectMessageEntity(
                                id = event.id.ifBlank { UUID.randomUUID().toString() },
                                peerId = peerId,
                                fromId = event.fromId,
                                fromName = event.fromName,
                                toId = event.toId,
                                text = event.text,
                                createdAt = event.createdAt
                            )
                        )
                        if (event.fromId != me.id) {
                            socialDao.upsertNotification(
                                NotificationEntity(
                                    id = "dm-${event.id}",
                                    type = "direct_message",
                                    title = event.fromName,
                                    body = event.text,
                                    payloadRoomId = null,
                                    payloadPeerId = event.fromId,
                                    isRead = false,
                                    createdAt = event.createdAt
                                )
                            )
                        }
                    }
                    is SignalingEvent.VoiceInviteReceived -> {
                        socialDao.upsertNotification(
                            NotificationEntity(
                                id = "inv-${event.id}",
                                type = "voice_invite",
                                title = "Voice invite from ${event.fromName}",
                                body = "Room: ${event.roomName} (${event.roomCode})",
                                payloadRoomId = event.roomId,
                                payloadPeerId = null,
                                isRead = false,
                                createdAt = System.currentTimeMillis()
                            )
                        )
                    }
                    is SignalingEvent.FriendRequestReceived -> {
                        socialDao.upsertNotification(
                            NotificationEntity(
                                id = "fr-${event.friendshipId}",
                                type = "friend_request",
                                title = "Friend request",
                                body = "${event.fromName} (${event.friendCode})",
                                payloadRoomId = null,
                                payloadPeerId = null,
                                isRead = false,
                                createdAt = System.currentTimeMillis()
                            )
                        )
                        runCatching { refreshFriends() }
                    }
                    is SignalingEvent.FriendAccepted -> {
                        socialDao.upsertNotification(
                            NotificationEntity(
                                id = "fa-${System.currentTimeMillis()}",
                                type = "system",
                                title = "Friend accepted",
                                body = event.userName,
                                payloadRoomId = null,
                                payloadPeerId = null,
                                isRead = false,
                                createdAt = System.currentTimeMillis()
                            )
                        )
                        runCatching { refreshFriends() }
                    }
                    is SignalingEvent.PresenceChanged -> {
                        runCatching { refreshFriends() }
                    }
                    is SignalingEvent.GroupAdded -> {
                        socialDao.upsertNotification(
                            NotificationEntity(
                                id = "grp-${event.groupId}",
                                type = "system",
                                title = "Added to group",
                                body = event.groupName,
                                payloadRoomId = null,
                                payloadPeerId = null,
                                isRead = false,
                                createdAt = System.currentTimeMillis()
                            )
                        )
                        runCatching { refreshGroups() }
                    }
                }
            }
        }
    }

    fun observeMessages(peerId: String): Flow<List<DirectMessage>> =
        socialDao.observeMessages(peerId).map { list ->
            list.map {
                DirectMessage(it.id, it.peerId, it.fromId, it.fromName, it.toId, it.text, it.createdAt)
            }
        }

    suspend fun testServerHealth(urlOverride: String? = null): Result<Pair<Boolean, String?>> = runCatching {
        val url = urlOverride ?: settingsRepo.settingsFlow.first().voiceServerUrl
        val health = NetworkFactory.voiceServerApi(url).health()
        _serverOnline.value = health.ok
        _serverBridgeActive.value = health.bridgeActive
        health.ok to health.bridgeServerName
    }.onFailure {
        _serverOnline.value = false
        _serverBridgeActive.value = false
    }

    suspend fun ensureRegistered(displayName: String? = null, gamertag: String? = null): Result<UserProfile> = runCatching {
        val s = settingsRepo.settingsFlow.first()
        val existing = settingsRepo.userProfileFlow.first()
        val api = NetworkFactory.voiceServerApi(s.voiceServerUrl)

        if (existing.authToken.isNotBlank()) {
            val verified = runCatching { api.me(NetworkFactory.bearer(existing.authToken)) }.getOrNull()
            if (verified != null) {
                val updated = existing.copy(
                    id = verified.user.id,
                    displayName = verified.user.displayName,
                    gamertag = verified.user.gamertag,
                    friendCode = verified.user.friendCode,
                    isRegisteredOnServer = true
                )
                settingsRepo.saveUserProfile(updated)
                _serverOnline.value = true
                return@runCatching updated
            }
        }

        val name = (displayName ?: existing.displayName).ifBlank { "Steve" }
        val tag = (gamertag ?: existing.gamertag).ifBlank { name }
        val reg = api.register(RegisterRequestDto(displayName = name, gamertag = tag))
        val profile = UserProfile(
            id = reg.user.id,
            displayName = reg.user.displayName,
            gamertag = reg.user.gamertag,
            friendCode = reg.user.friendCode,
            authToken = reg.token,
            isRegisteredOnServer = true
        )
        settingsRepo.saveUserProfile(profile)
        _serverOnline.value = true
        profile
    }

    suspend fun updateProfile(displayName: String, gamertag: String): Result<UserProfile> = runCatching {
        val existing = settingsRepo.userProfileFlow.first()
        val localUpdated = existing.copy(displayName = displayName.trim().ifBlank { "Steve" }, gamertag = gamertag.trim().ifBlank { "Steve" })
        settingsRepo.saveUserProfile(localUpdated)
        if (existing.authToken.isNotBlank()) {
            val s = settingsRepo.settingsFlow.first()
            val res = NetworkFactory.voiceServerApi(s.voiceServerUrl)
                .updateMe(NetworkFactory.bearer(existing.authToken), UpdateProfileRequestDto(localUpdated.displayName, localUpdated.gamertag))
            val synced = localUpdated.copy(displayName = res.user.displayName, gamertag = res.user.gamertag, friendCode = res.user.friendCode)
            settingsRepo.saveUserProfile(synced)
            return@runCatching synced
        }
        localUpdated
    }

    suspend fun refreshAll(): Result<Unit> = runCatching {
        testServerHealth().getOrThrow()
        ensureRegistered().getOrThrow()
        refreshRooms()
        refreshFriends()
        refreshGroups()
        voiceEngine.connectSignaling()
    }

    suspend fun refreshRooms(): Result<List<VoiceRoom>> = runCatching {
        val (api, auth) = authedApi()
        val list = api.listRooms(auth).rooms.map { it.toModel() }
        _rooms.value = list
        list
    }

    suspend fun createRoom(
        name: String,
        isPublic: Boolean,
        proximityEnabled: Boolean,
        proximityRadius: Float,
        curve: ProximityCurve,
        teamChannelOnly: Boolean
    ): Result<VoiceRoom> = runCatching {
        val (api, auth) = authedApi()
        val created = api.createRoom(
            auth,
            CreateRoomRequestDto(
                name = name,
                isPublic = isPublic,
                proximityEnabled = proximityEnabled,
                proximityRadius = proximityRadius,
                curve = curve.name,
                teamChannelOnly = teamChannelOnly
            )
        ).room.toModel()
        _rooms.update { listOf(created) + it.filterNot { r -> r.id == created.id } }
        created
    }

    suspend fun findRoomByCode(code: String): Result<VoiceRoom> = runCatching {
        val (api, auth) = authedApi()
        api.findRoomByCode(auth, code.trim().uppercase()).room.toModel()
    }

    suspend fun refreshFriends(): Result<List<FriendEntry>> = runCatching {
        val (api, auth) = authedApi()
        val dtos = api.listFriends(auth).friends
        socialDao.clearFriends()
        socialDao.upsertFriends(dtos.map {
            FriendCacheEntity(
                friendshipId = it.friendshipId,
                userId = it.user.id,
                displayName = it.user.displayName,
                gamertag = it.user.gamertag,
                friendCode = it.user.friendCode,
                status = it.status,
                direction = it.direction,
                online = it.online,
                currentRoomId = it.currentRoomId,
                currentRoomName = it.currentRoomName
            )
        })
        dtos.map {
            FriendEntry(
                it.friendshipId, it.user.id, it.user.displayName, it.user.gamertag,
                it.user.friendCode, it.status, it.direction, it.online, it.currentRoomId, it.currentRoomName
            )
        }
    }

    suspend fun sendFriendRequest(friendCode: String): Result<Unit> = runCatching {
        val (api, auth) = authedApi()
        api.sendFriendRequest(auth, FriendRequestBodyDto(friendCode.trim().uppercase()))
        refreshFriends()
    }

    suspend fun acceptFriend(friendshipId: String): Result<Unit> = runCatching {
        val (api, auth) = authedApi()
        api.acceptFriend(auth, friendshipId)
        refreshFriends()
    }

    suspend fun removeFriend(friendshipId: String): Result<Unit> = runCatching {
        val (api, auth) = authedApi()
        api.deleteFriend(auth, friendshipId)
        refreshFriends()
    }

    suspend fun sendVoiceInvite(toUserId: String, roomId: String): Result<Unit> = runCatching {
        val (api, auth) = authedApi()
        api.sendInvite(auth, CreateInviteBodyDto(toUserId, roomId))
    }

    suspend fun refreshGroups(): Result<List<SocialGroup>> = runCatching {
        val (api, auth) = authedApi()
        val list = api.listGroups(auth).groups.map {
            SocialGroup(
                id = it.id,
                name = it.name,
                ownerId = it.ownerId,
                roomId = it.roomId,
                memberIds = it.memberIds,
                memberNames = it.members.map { m -> m.displayName }
            )
        }
        _groups.value = list
        list
    }

    suspend fun createGroup(name: String, memberIds: List<String>): Result<SocialGroup> = runCatching {
        val (api, auth) = authedApi()
        val g = api.createGroup(auth, CreateGroupBodyDto(name, memberIds)).group
        val model = SocialGroup(g.id, g.name, g.ownerId, g.roomId, g.memberIds, g.members.map { it.displayName })
        _groups.update { listOf(model) + it }
        refreshRooms()
        model
    }

    suspend fun syncMessages(peerId: String): Result<Unit> = runCatching {
        val (api, auth) = authedApi()
        val list = api.listMessages(auth, peerId).messages
        socialDao.upsertMessages(list.map {
            DirectMessageEntity(
                id = it.id,
                peerId = peerId,
                fromId = it.fromId,
                fromName = it.fromName,
                toId = it.toId,
                text = it.text,
                createdAt = it.createdAt
            )
        })
    }

    suspend fun sendMessage(peerId: String, text: String): Result<Unit> = runCatching {
        if (voiceEngine.sendDirectMessageWs(peerId, text)) return@runCatching
        val (api, auth) = authedApi()
        val res = api.sendMessage(auth, SendMessageBodyDto(peerId, text)).message
        socialDao.upsertMessage(
            DirectMessageEntity(
                id = res.id,
                peerId = peerId,
                fromId = res.fromId,
                fromName = res.fromName,
                toId = res.toId,
                text = res.text,
                createdAt = res.createdAt
            )
        )
    }

    suspend fun markAllNotificationsRead() = socialDao.markAllRead()
    suspend fun clearNotifications() = socialDao.clearNotifications()

    private suspend fun authedApi() = run {
        val s = settingsRepo.settingsFlow.first()
        var p = settingsRepo.userProfileFlow.first()
        if (p.authToken.isBlank()) {
            p = ensureRegistered().getOrThrow()
        }
        NetworkFactory.voiceServerApi(s.voiceServerUrl) to NetworkFactory.bearer(p.authToken)
    }

    private fun VoiceRoomDto.toModel() = VoiceRoom(
        id = id,
        name = name,
        code = code,
        ownerId = ownerId,
        isPublic = isPublic,
        proximityEnabled = proximityEnabled,
        proximityRadius = proximityRadius,
        curve = runCatching { ProximityCurve.valueOf(curve) }.getOrDefault(ProximityCurve.LINEAR),
        teamChannelOnly = teamChannelOnly,
        maxParticipants = maxParticipants,
        participantCount = participantCount,
        bridgeActive = bridgeActive,
        bridgeServerName = bridgeServerName
    )
}
