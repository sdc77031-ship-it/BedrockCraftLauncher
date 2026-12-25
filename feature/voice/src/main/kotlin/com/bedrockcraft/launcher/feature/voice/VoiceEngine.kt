package com.bedrockcraft.launcher.feature.voice

import android.content.Context
import com.bedrockcraft.launcher.core.common.SettingsRepository
import com.bedrockcraft.launcher.core.model.LauncherSettings
import com.bedrockcraft.launcher.core.model.PeerProximityInfo
import com.bedrockcraft.launcher.core.model.PlayerPosition
import com.bedrockcraft.launcher.core.model.ProximityCurve
import com.bedrockcraft.launcher.core.model.UserProfile
import com.bedrockcraft.launcher.core.model.VoiceConnectionState
import com.bedrockcraft.launcher.core.model.VoiceParticipant
import com.bedrockcraft.launcher.core.model.VoiceRoom
import com.bedrockcraft.launcher.core.model.VoiceTransmissionMode
import com.bedrockcraft.launcher.core.model.VoiceUiSnapshot
import com.bedrockcraft.launcher.core.network.IceServerDto
import com.bedrockcraft.launcher.core.network.NetworkFactory
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

sealed class SignalingEvent {
    data class DirectMessageReceived(
        val id: String, val fromId: String, val fromName: String, val toId: String, val text: String, val createdAt: Long
    ) : SignalingEvent()
    data class VoiceInviteReceived(
        val id: String, val fromName: String, val roomId: String, val roomName: String, val roomCode: String
    ) : SignalingEvent()
    data class FriendRequestReceived(val friendshipId: String, val fromName: String, val friendCode: String) : SignalingEvent()
    data class FriendAccepted(val userName: String) : SignalingEvent()
    data class PresenceChanged(val userId: String, val online: Boolean, val roomId: String?, val roomName: String?) : SignalingEvent()
    data class GroupAdded(val groupId: String, val groupName: String) : SignalingEvent()
}

/**
 * Core real-time WebRTC mesh voice engine + WebSocket signaling client.
 * - Uses native WebRTC Opus encoder/decoder with DTLS-SRTP encryption.
 * - Computes live microphone RMS energy directly from WebRTC's JavaAudioDeviceModule
 *   `SamplesReadyCallback` (zero competing AudioRecord conflicts!).
 * - Supports VAD gate, Push-to-Talk, Mute/Deafen, per-participant volume, AND
 *   server-bridge Proximity Voice Chat attenuation via `AudioTrack.setVolume(...)`.
 */
class VoiceEngine(
    private val context: Context,
    private val settingsRepo: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val audioRouteManager = AudioRouteManager(context)

    private val _state = MutableStateFlow(VoiceUiSnapshot())
    val state: StateFlow<VoiceUiSnapshot> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SignalingEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<SignalingEvent> = _events.asSharedFlow()

    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private val peers = ConcurrentHashMap<String, PeerConnection>()
    private val remoteTracks = ConcurrentHashMap<String, AudioTrack>()
    private val userVolumes = ConcurrentHashMap<String, Float>()
    private val proximityGains = ConcurrentHashMap<String, PeerProximityInfo>()
    private val peerPositions = ConcurrentHashMap<String, PlayerPosition>()

    private var webSocket: WebSocket? = null
    private var iceServers: List<PeerConnection.IceServer> = defaultIceServers()
    private var currentSettings = LauncherSettings()
    private var currentProfile = UserProfile()

    private var lastSpeakingSent = false
    private var lastVadTriggerMs = 0L
    private var statsJob: Job? = null
    private var deviceCollectJob: Job? = null
    private var pendingJoinRoomId: String? = null
    private var currentTeam: String? = null

    init {
        scope.launch {
            settingsRepo.settingsFlow.collect { s ->
                currentSettings = s
                if (!s.voiceEnabled && _state.value.currentRoom != null) {
                    leaveRoom()
                }
                if (!s.voiceEnabled) {
                    _state.update { it.copy(connectionState = VoiceConnectionState.DISABLED) }
                } else if (_state.value.connectionState == VoiceConnectionState.DISABLED) {
                    _state.update { it.copy(connectionState = VoiceConnectionState.DISCONNECTED) }
                }
                applyLocalTransmissionState()
            }
        }
        scope.launch {
            settingsRepo.userProfileFlow.collect { p -> currentProfile = p }
        }
        deviceCollectJob = scope.launch {
            audioRouteManager.devices.collect { devs ->
                _state.update {
                    it.copy(
                        availableAudioDevices = devs,
                        selectedAudioDevice = devs.firstOrNull { d -> d.isSelected }
                    )
                }
            }
        }
    }

    private fun defaultIceServers(): List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
    )

    private fun buildIceServers(dtos: List<IceServerDto>?, settings: LauncherSettings): List<PeerConnection.IceServer> {
        val list = mutableListOf<PeerConnection.IceServer>()
        dtos?.forEach { dto ->
            if (dto.urls.isNotEmpty()) {
                val b = PeerConnection.IceServer.builder(dto.urls)
                if (!dto.username.isNullOrBlank()) b.setUsername(dto.username)
                if (!dto.credential.isNullOrBlank()) b.setPassword(dto.credential)
                list.add(b.createIceServer())
            }
        }
        if (settings.turnServerUrl.isNotBlank()) {
            val b = PeerConnection.IceServer.builder(settings.turnServerUrl)
            if (settings.turnUsername.isNotBlank()) b.setUsername(settings.turnUsername)
            if (settings.turnCredential.isNotBlank()) b.setPassword(settings.turnCredential)
            list.add(b.createIceServer())
        }
        return if (list.isEmpty()) defaultIceServers() else list
    }

    @Synchronized
    private fun ensureWebRtcInitialized() {
        if (factory != null) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )

        audioDeviceModule = JavaAudioDeviceModule.builder(context.applicationContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .setSamplesReadyCallback { audioSamples ->
                processMicSamples(audioSamples.data)
            }
            .createAudioDeviceModule()

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .createPeerConnectionFactory()

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        audioSource = factory?.createAudioSource(constraints)
        localAudioTrack = factory?.createAudioTrack("ARDAMSa0", audioSource)
        applyLocalTransmissionState()
    }

    private fun processMicSamples(pcm16Bytes: ByteArray) {
        if (pcm16Bytes.isEmpty()) return
        val bb = ByteBuffer.wrap(pcm16Bytes).order(ByteOrder.LITTLE_ENDIAN)
        val samples = pcm16Bytes.size / 2
        if (samples <= 0) return
        var sumSq = 0.0
        var i = 0
        while (i < samples) {
            val s = bb.short.toDouble() / 32768.0
            sumSq += s * s
            i++
        }
        val rms = sqrt(sumSq / samples).toFloat().coerceIn(0f, 1f)
        val boosted = (rms * currentSettings.micGain).coerceIn(0f, 1f)
        val now = System.currentTimeMillis()
        val isMuted = _state.value.selfMuted || !currentSettings.voiceEnabled
        val isSpeaking = when {
            isMuted -> false
            currentSettings.transmissionMode == VoiceTransmissionMode.PUSH_TO_TALK -> {
                _state.value.pttActive && boosted > 0.015f
            }
            else -> {
                if (boosted >= currentSettings.vadThreshold) {
                    lastVadTriggerMs = now
                    true
                } else {
                    // 250ms hangover so words don't chop awkwardly
                    now - lastVadTriggerMs < 250L
                }
            }
        }

        // Update local track gating for PTT / Mute / VAD
        val shouldTransmit = !isMuted && when (currentSettings.transmissionMode) {
            VoiceTransmissionMode.PUSH_TO_TALK -> _state.value.pttActive
            VoiceTransmissionMode.VOICE_ACTIVITY -> isSpeaking
        }
        localAudioTrack?.setEnabled(shouldTransmit)

        if (_state.value.currentRoom != null) {
            _state.update { it.copy(selfAudioLevel = if (isMuted) 0f else boosted) }
            if (isSpeaking != lastSpeakingSent) {
                lastSpeakingSent = isSpeaking
                sendWs(JsonObject().apply {
                    addProperty("type", "voice_state")
                    addProperty("muted", isMuted)
                    addProperty("deafened", _state.value.selfDeafened)
                    addProperty("speaking", isSpeaking)
                })
                updateParticipantField(currentProfile.id) { it.copy(speaking = isSpeaking, audioLevel = boosted) }
            }
        }
    }

    fun connectSignaling() {
        scope.launch {
            val s = settingsRepo.settingsFlow.first()
            val p = settingsRepo.userProfileFlow.first()
            currentSettings = s
            currentProfile = p
            if (!s.voiceEnabled) {
                _state.update { it.copy(connectionState = VoiceConnectionState.DISABLED, wsConnected = false) }
                return@launch
            }
            if (p.authToken.isBlank()) {
                _state.update { it.copy(wsConnected = false, errorMessage = "Not signed in to voice server") }
                return@launch
            }
            if (webSocket != null && _state.value.wsConnected) return@launch

            closeWebSocketOnly()
            val wsUrl = NetworkFactory.toWebSocketUrl(s.voiceServerUrl, p.authToken)
            _state.update { it.copy(connectionState = VoiceConnectionState.CONNECTING, errorMessage = null) }
            val request = Request.Builder().url(wsUrl).build()
            webSocket = NetworkFactory.sharedOkHttp.newWebSocket(request, socketListener)
        }
    }

    fun disconnectSignaling() {
        leaveRoom()
        closeWebSocketOnly()
        _state.update {
            it.copy(
                wsConnected = false,
                connectionState = if (currentSettings.voiceEnabled) VoiceConnectionState.DISCONNECTED else VoiceConnectionState.DISABLED
            )
        }
    }

    fun joinRoom(roomId: String, team: String? = null) {
        if (!currentSettings.voiceEnabled) {
            _state.update { it.copy(errorMessage = "Voice chat is disabled in Settings") }
            return
        }
        currentTeam = team
        ensureWebRtcInitialized()
        audioRouteManager.startCommunicationAudio()
        if (!_state.value.wsConnected) {
            pendingJoinRoomId = roomId
            connectSignaling()
            return
        }
        _state.update { it.copy(connectionState = VoiceConnectionState.CONNECTING, errorMessage = null) }
        sendWs(JsonObject().apply {
            addProperty("type", "join_room")
            addProperty("roomId", roomId)
            addProperty("gamertag", currentProfile.gamertag)
            addProperty("muted", _state.value.selfMuted)
            addProperty("deafened", _state.value.selfDeafened)
            if (!team.isNullOrBlank()) addProperty("team", team)
        })
    }

    fun leaveRoom() {
        pendingJoinRoomId = null
        statsJob?.cancel()
        statsJob = null
        peers.values.forEach { runCatching { it.close() } }
        peers.clear()
        remoteTracks.clear()
        proximityGains.clear()
        peerPositions.clear()
        lastSpeakingSent = false

        if (_state.value.wsConnected && _state.value.currentRoom != null) {
            sendWs(JsonObject().apply { addProperty("type", "leave_room") })
        }
        audioRouteManager.stopCommunicationAudio()
        _state.update {
            it.copy(
                currentRoom = null,
                participants = emptyList(),
                bridgeActive = false,
                activeBridgePeers = 0,
                selfPosition = null,
                selfAudioLevel = 0f,
                pttActive = false,
                connectionState = when {
                    !currentSettings.voiceEnabled -> VoiceConnectionState.DISABLED
                    else -> VoiceConnectionState.DISCONNECTED
                }
            )
        }
    }

    fun setMuted(muted: Boolean) {
        _state.update { it.copy(selfMuted = muted, selfAudioLevel = if (muted) 0f else it.selfAudioLevel) }
        applyLocalTransmissionState()
        sendWs(JsonObject().apply {
            addProperty("type", "voice_state")
            addProperty("muted", muted)
            addProperty("deafened", _state.value.selfDeafened)
            addProperty("speaking", false)
        })
        updateParticipantField(currentProfile.id) { it.copy(muted = muted, speaking = if (muted) false else it.speaking) }
    }

    fun toggleMute() = setMuted(!_state.value.selfMuted)

    fun setDeafened(deafened: Boolean) {
        _state.update { it.copy(selfDeafened = deafened) }
        if (deafened && !_state.value.selfMuted) setMuted(true)
        applyAllRemoteVolumes()
        sendWs(JsonObject().apply {
            addProperty("type", "voice_state")
            addProperty("muted", _state.value.selfMuted)
            addProperty("deafened", deafened)
        })
        updateParticipantField(currentProfile.id) { it.copy(deafened = deafened) }
    }

    fun toggleDeafen() = setDeafened(!_state.value.selfDeafened)

    fun setPttActive(active: Boolean) {
        _state.update { it.copy(pttActive = active) }
        applyLocalTransmissionState()
    }

    fun setTeam(team: String?) {
        currentTeam = team?.trim()?.ifBlank { null }
        _state.update { it.copy(activeTeam = currentTeam) }
        sendWs(JsonObject().apply {
            addProperty("type", "voice_state")
            if (currentTeam == null) add("team", com.google.gson.JsonNull.INSTANCE)
            else addProperty("team", currentTeam)
        })
    }

    fun setPeerVolume(userId: String, volume: Float) {
        val clamped = volume.coerceIn(0f, 2f)
        userVolumes[userId] = clamped
        applyRemoteVolume(userId)
        updateParticipantField(userId) { it.copy(userVolume = clamped) }
    }

    fun sendDirectMessageWs(toId: String, text: String): Boolean {
        if (!_state.value.wsConnected) return false
        sendWs(JsonObject().apply {
            addProperty("type", "direct_message")
            addProperty("toId", toId)
            addProperty("text", text)
        })
        return true
    }

    private fun applyLocalTransmissionState() {
        val s = _state.value
        val enabled = currentSettings.voiceEnabled && !s.selfMuted && when (currentSettings.transmissionMode) {
            VoiceTransmissionMode.PUSH_TO_TALK -> s.pttActive
            VoiceTransmissionMode.VOICE_ACTIVITY -> true
        }
        localAudioTrack?.setEnabled(enabled)
    }

    private fun applyRemoteVolume(userId: String) {
        val track = remoteTracks[userId] ?: return
        val userVol = userVolumes[userId] ?: 1f
        val proxGain = proximityGains[userId]?.gain ?: 1f
        val deafenMul = if (_state.value.selfDeafened) 0f else 1f
        val finalGain = (userVol * proxGain * deafenMul).toDouble().coerceIn(0.0, 2.0)
        runCatching { track.setVolume(finalGain) }
    }

    private fun applyAllRemoteVolumes() {
        remoteTracks.keys.forEach { applyRemoteVolume(it) }
    }

    private fun sendWs(obj: JsonObject) {
        runCatching { webSocket?.send(obj.toString()) }
    }

    private fun closeWebSocketOnly() {
        runCatching { webSocket?.close(1000, "Client closing") }
        webSocket = null
    }

    private val socketListener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            _state.update { it.copy(wsConnected = true, errorMessage = null) }
            val pending = pendingJoinRoomId
            if (pending != null) {
                pendingJoinRoomId = null
                joinRoom(pending, currentTeam)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching { handleSignalingMessage(JsonParser.parseString(text).asJsonObject) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            this@VoiceEngine.webSocket = null
            _state.update {
                it.copy(
                    wsConnected = false,
                    connectionState = if (it.currentRoom != null) VoiceConnectionState.ERROR else VoiceConnectionState.DISCONNECTED,
                    errorMessage = t.localizedMessage ?: "Voice server connection failed"
                )
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            this@VoiceEngine.webSocket = null
            _state.update { it.copy(wsConnected = false) }
        }
    }

    private fun handleSignalingMessage(json: JsonObject) {
        when (json.get("type")?.asString) {
            "welcome" -> {
                iceServers = buildIceServers(parseIceServers(json.getAsJsonArray("iceServers")), currentSettings)
            }
            "room_joined" -> {
                val room = parseRoom(json.getAsJsonObject("room"))
                iceServers = buildIceServers(parseIceServers(json.getAsJsonArray("iceServers")), currentSettings)
                val self = parseParticipant(json.getAsJsonObject("self"), true)
                val existing = json.getAsJsonArray("peers")?.map { parseParticipant(it.asJsonObject, false) } ?: emptyList()

                _state.update {
                    it.copy(
                        currentRoom = room,
                        participants = listOf(self) + existing,
                        connectionState = VoiceConnectionState.CONNECTED,
                        bridgeActive = room.bridgeActive,
                        errorMessage = null
                    )
                }

                // Initiate WebRTC offers to all existing peers in the room
                for (peer in existing) {
                    if (peer.userId != currentProfile.id) {
                        createAndSendOffer(peer.userId)
                    }
                }
                startStatsPolling()
            }
            "peer_joined" -> {
                val peer = parseParticipant(json.getAsJsonObject("peer"), false)
                _state.update { s ->
                    val filtered = s.participants.filterNot { it.userId == peer.userId }
                    s.copy(participants = filtered + peer)
                }
            }
            "peer_left" -> {
                val userId = json.get("userId")?.asString ?: return
                peers.remove(userId)?.close()
                remoteTracks.remove(userId)
                proximityGains.remove(userId)
                peerPositions.remove(userId)
                _state.update { s -> s.copy(participants = s.participants.filterNot { it.userId == userId }) }
            }
            "peer_state" -> {
                val peerObj = json.getAsJsonObject("peer") ?: return
                val uid = peerObj.get("userId")?.asString ?: return
                updateParticipantField(uid) { old ->
                    old.copy(
                        muted = peerObj.get("muted")?.asBoolean ?: old.muted,
                        deafened = peerObj.get("deafened")?.asBoolean ?: old.deafened,
                        speaking = peerObj.get("speaking")?.asBoolean ?: old.speaking,
                        team = if (peerObj.has("team") && !peerObj.get("team").isJsonNull) peerObj.get("team").asString else null
                    )
                }
            }
            "proximity_update" -> handleProximityUpdate(json)
            "rtc_offer" -> {
                val fromId = json.get("fromUserId")?.asString ?: return
                val sdp = json.get("sdp")?.asString ?: return
                handleRemoteOffer(fromId, sdp)
            }
            "rtc_answer" -> {
                val fromId = json.get("fromUserId")?.asString ?: return
                val sdp = json.get("sdp")?.asString ?: return
                peers[fromId]?.setRemoteDescription(
                    NoOpSdpObserver(),
                    SessionDescription(SessionDescription.Type.ANSWER, sdp)
                )
            }
            "rtc_ice" -> {
                val fromId = json.get("fromUserId")?.asString ?: return
                val candidate = json.get("candidate")?.asString ?: return
                val sdpMid = json.get("sdpMid")?.asString ?: ""
                val idx = json.get("sdpMLineIndex")?.asInt ?: 0
                peers[fromId]?.addIceCandidate(IceCandidate(sdpMid, idx, candidate))
            }
            "direct_message" -> {
                val m = json.getAsJsonObject("message") ?: return
                _events.tryEmit(
                    SignalingEvent.DirectMessageReceived(
                        id = m.get("id")?.asString ?: "",
                        fromId = m.get("fromId")?.asString ?: "",
                        fromName = m.get("fromName")?.asString ?: "",
                        toId = m.get("toId")?.asString ?: "",
                        text = m.get("text")?.asString ?: "",
                        createdAt = m.get("createdAt")?.asLong ?: System.currentTimeMillis()
                    )
                )
            }
            "voice_invite" -> {
                val inv = json.getAsJsonObject("invite") ?: return
                _events.tryEmit(
                    SignalingEvent.VoiceInviteReceived(
                        id = inv.get("id")?.asString ?: "",
                        fromName = inv.get("fromName")?.asString ?: "",
                        roomId = inv.get("roomId")?.asString ?: "",
                        roomName = inv.get("roomName")?.asString ?: "",
                        roomCode = inv.get("roomCode")?.asString ?: ""
                    )
                )
            }
            "friend_request" -> {
                val from = json.getAsJsonObject("fromUser") ?: return
                _events.tryEmit(
                    SignalingEvent.FriendRequestReceived(
                        friendshipId = json.get("friendshipId")?.asString ?: "",
                        fromName = from.get("displayName")?.asString ?: "",
                        friendCode = from.get("friendCode")?.asString ?: ""
                    )
                )
            }
            "friend_accepted" -> {
                val u = json.getAsJsonObject("user") ?: return
                _events.tryEmit(SignalingEvent.FriendAccepted(u.get("displayName")?.asString ?: ""))
            }
            "presence_update" -> {
                _events.tryEmit(
                    SignalingEvent.PresenceChanged(
                        userId = json.get("userId")?.asString ?: return,
                        online = json.get("online")?.asBoolean ?: false,
                        roomId = json.get("currentRoomId")?.takeIf { !it.isJsonNull }?.asString,
                        roomName = json.get("currentRoomName")?.takeIf { !it.isJsonNull }?.asString
                    )
                )
            }
            "group_added" -> {
                val g = json.getAsJsonObject("group") ?: return
                _events.tryEmit(
                    SignalingEvent.GroupAdded(
                        groupId = g.get("id")?.asString ?: "",
                        groupName = g.get("name")?.asString ?: ""
                    )
                )
            }
            "room_closed" -> {
                leaveRoom()
                _state.update { it.copy(errorMessage = "Room was closed by host") }
            }
            "error" -> {
                _state.update { it.copy(errorMessage = json.get("message")?.asString) }
            }
        }
    }

    private fun handleProximityUpdate(json: JsonObject) {
        val bridgeActive = json.get("bridgeActive")?.asBoolean ?: false
        val activePeers = json.get("activeBridgePeers")?.asInt ?: 0
        val selfPos = json.get("selfPosition")?.takeIf { !it.isJsonNull && it.isJsonObject }?.asJsonObject?.let {
            parsePosition(it)
        }
        val peersObj = json.getAsJsonObject("peers")
        peersObj?.entrySet()?.forEach { (uid, el) ->
            val o = el.asJsonObject
            val info = PeerProximityInfo(
                gain = o.get("gain")?.asFloat ?: 1f,
                distanceBlocks = o.get("distance")?.takeIf { !it.isJsonNull }?.asDouble,
                audible = o.get("audible")?.asBoolean ?: true,
                reason = o.get("reason")?.asString ?: "group_mode"
            )
            proximityGains[uid] = info
            applyRemoteVolume(uid)
        }
        val positionsObj = json.getAsJsonObject("peerPositions")
        positionsObj?.entrySet()?.forEach { (uid, el) ->
            if (!el.isJsonNull && el.isJsonObject) {
                peerPositions[uid] = parsePosition(el.asJsonObject)
            } else {
                peerPositions.remove(uid)
            }
        }

        _state.update { s ->
            s.copy(
                bridgeActive = bridgeActive,
                activeBridgePeers = activePeers,
                selfPosition = selfPos,
                participants = s.participants.map { p ->
                    if (p.isSelf) p.copy(position = selfPos)
                    else p.copy(
                        proximity = proximityGains[p.userId] ?: p.proximity,
                        position = peerPositions[p.userId]
                    )
                }
            )
        }
    }

    private fun getOrCreatePeer(remoteUserId: String): PeerConnection? {
        peers[remoteUserId]?.let { return it }
        ensureWebRtcInitialized()
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                sendWs(JsonObject().apply {
                    addProperty("type", "rtc_ice")
                    addProperty("targetUserId", remoteUserId)
                    addProperty("candidate", candidate.sdp)
                    addProperty("sdpMid", candidate.sdpMid)
                    addProperty("sdpMLineIndex", candidate.sdpMLineIndex)
                })
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is AudioTrack) {
                    remoteTracks[remoteUserId] = track
                    track.setEnabled(true)
                    applyRemoteVolume(remoteUserId)
                }
            }

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {}
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dataChannel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onTrack(transceiver: org.webrtc.RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is AudioTrack) {
                    remoteTracks[remoteUserId] = track
                    track.setEnabled(true)
                    applyRemoteVolume(remoteUserId)
                }
            }
        }) ?: return null

        localAudioTrack?.let { track ->
            pc.addTrack(track, listOf("bedrockcraft_stream"))
        }
        peers[remoteUserId] = pc
        return pc
    }

    private fun createAndSendOffer(remoteUserId: String) {
        val pc = getOrCreatePeer(remoteUserId) ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null) return
                val tuned = SessionDescription(
                    desc.type,
                    OpusSdpOptimizer.tuneOpus(desc.description, currentSettings.audioQuality.bitrateBps)
                )
                pc.setLocalDescription(NoOpSdpObserver(), tuned)
                sendWs(JsonObject().apply {
                    addProperty("type", "rtc_offer")
                    addProperty("targetUserId", remoteUserId)
                    addProperty("sdp", tuned.description)
                })
            }
            override fun onSetSuccess() {}
            override fun onCreateFailure(error: String?) {}
            override fun onSetFailure(error: String?) {}
        }, constraints)
    }

    private fun handleRemoteOffer(fromUserId: String, remoteSdp: String) {
        val pc = getOrCreatePeer(fromUserId) ?: return
        pc.setRemoteDescription(
            object : SdpObserver {
                override fun onSetSuccess() {
                    val constraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                    }
                    pc.createAnswer(object : SdpObserver {
                        override fun onCreateSuccess(desc: SessionDescription?) {
                            if (desc == null) return
                            val tuned = SessionDescription(
                                desc.type,
                                OpusSdpOptimizer.tuneOpus(desc.description, currentSettings.audioQuality.bitrateBps)
                            )
                            pc.setLocalDescription(NoOpSdpObserver(), tuned)
                            sendWs(JsonObject().apply {
                                addProperty("type", "rtc_answer")
                                addProperty("targetUserId", fromUserId)
                                addProperty("sdp", tuned.description)
                            })
                        }
                        override fun onSetSuccess() {}
                        override fun onCreateFailure(error: String?) {}
                        override fun onSetFailure(error: String?) {}
                    }, constraints)
                }
                override fun onCreateSuccess(desc: SessionDescription?) {}
                override fun onCreateFailure(error: String?) {}
                override fun onSetFailure(error: String?) {}
            },
            SessionDescription(SessionDescription.Type.OFFER, remoteSdp)
        )
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && _state.value.currentRoom != null) {
                for ((uid, pc) in peers) {
                    pc.getStats { report ->
                        for (stat in report.statsMap.values) {
                            if (stat.type == "inbound-rtp" && stat.members["kind"] == "audio") {
                                val level = (stat.members["audioLevel"] as? Number)?.toFloat() ?: 0f
                                val active = level > 0.03f
                                updateParticipantField(uid) { p ->
                                    p.copy(audioLevel = level, speaking = if (p.muted) false else (active || p.speaking))
                                }
                            }
                        }
                    }
                }
                delay(400L)
            }
        }
    }

    private fun updateParticipantField(userId: String, transform: (VoiceParticipant) -> VoiceParticipant) {
        _state.update { s ->
            s.copy(participants = s.participants.map { p -> if (p.userId == userId) transform(p) else p })
        }
    }

    private fun parsePosition(o: JsonObject) = PlayerPosition(
        x = o.get("x")?.asDouble ?: 0.0,
        y = o.get("y")?.asDouble ?: 0.0,
        z = o.get("z")?.asDouble ?: 0.0,
        dimension = o.get("dimension")?.asString ?: "minecraft:overworld",
        team = o.get("team")?.takeIf { !it.isJsonNull }?.asString
    )

    private fun parseIceServers(arr: JsonArray?): List<IceServerDto> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            runCatching {
                val o = el.asJsonObject
                val urls = o.getAsJsonArray("urls")?.map { it.asString } ?: emptyList()
                IceServerDto(
                    urls = urls,
                    username = o.get("username")?.takeIf { !it.isJsonNull }?.asString,
                    credential = o.get("credential")?.takeIf { !it.isJsonNull }?.asString
                )
            }.getOrNull()
        }
    }

    private fun parseRoom(o: JsonObject) = VoiceRoom(
        id = o.get("id")?.asString ?: "",
        name = o.get("name")?.asString ?: "Room",
        code = o.get("code")?.asString ?: "",
        ownerId = o.get("ownerId")?.asString ?: "",
        isPublic = o.get("isPublic")?.asBoolean ?: true,
        proximityEnabled = o.get("proximityEnabled")?.asBoolean ?: false,
        proximityRadius = o.get("proximityRadius")?.asFloat ?: 40f,
        curve = o.get("curve")?.asString?.let { runCatching { ProximityCurve.valueOf(it) }.getOrNull() } ?: ProximityCurve.LINEAR,
        teamChannelOnly = o.get("teamChannelOnly")?.asBoolean ?: false,
        maxParticipants = o.get("maxParticipants")?.asInt ?: 16,
        participantCount = o.get("participantCount")?.asInt ?: 0,
        bridgeActive = o.get("bridgeActive")?.asBoolean ?: false,
        bridgeServerName = o.get("bridgeServerName")?.takeIf { !it.isJsonNull }?.asString
    )

    private fun parseParticipant(o: JsonObject, isSelf: Boolean): VoiceParticipant {
        val uid = o.get("userId")?.asString ?: ""
        return VoiceParticipant(
            userId = uid,
            displayName = o.get("displayName")?.asString ?: "Player",
            gamertag = o.get("gamertag")?.asString ?: "Player",
            isSelf = isSelf,
            muted = o.get("muted")?.asBoolean ?: false,
            deafened = o.get("deafened")?.asBoolean ?: false,
            speaking = o.get("speaking")?.asBoolean ?: false,
            team = o.get("team")?.takeIf { !it.isJsonNull }?.asString,
            userVolume = userVolumes[uid] ?: 1f,
            proximity = proximityGains[uid] ?: PeerProximityInfo()
        )
    }

    fun release() {
        leaveRoom()
        closeWebSocketOnly()
        deviceCollectJob?.cancel()
        runCatching { localAudioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { factory?.dispose() }
        runCatching { audioDeviceModule?.release() }
        factory = null
        audioDeviceModule = null
    }

    private class NoOpSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
