package com.bedrockcraft.launcher.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.common.PermissionHelper
import com.bedrockcraft.launcher.core.model.FriendEntry
import com.bedrockcraft.launcher.core.model.VoiceParticipant
import com.bedrockcraft.launcher.core.model.VoiceRoom
import com.bedrockcraft.launcher.core.model.VoiceTransmissionMode
import com.bedrockcraft.launcher.ui.theme.BedrockColors

@Composable
fun VoiceAndSocialScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profile by vm.userProfile.collectAsStateWithLifecycle()
    val voiceState by vm.voiceState.collectAsStateWithLifecycle()
    val rooms by vm.rooms.collectAsStateWithLifecycle()
    val friends by vm.friends.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val serverOnline by vm.serverOnline.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(if (voiceState.currentRoom != null) 1 else 0) }
    var showCreateRoom by remember { mutableStateOf(false) }
    var showJoinByCode by remember { mutableStateOf(false) }
    var showAddFriend by remember { mutableStateOf(false) }
    var showCreateGroup by remember { mutableStateOf(false) }
    var chatPeer by remember { mutableStateOf<FriendEntry?>(null) }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.refreshPermissions()
        if (!granted) vm.emitMessage("Microphone permission denied")
    }

    LaunchedEffect(voiceState.currentRoom?.id) {
        if (voiceState.currentRoom != null && selectedTab == 0) selectedTab = 1
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(stringResource(R.string.voice_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Text(
                    text = if (serverOnline) "● ${settings.voiceServerUrl}" else "○ ${settings.voiceServerUrl}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (serverOnline) BedrockColors.EmeraldBright else BedrockColors.Warning,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { vm.refreshVoiceAndSocial() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.refresh))
            }
        }

        if (!serverOnline) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = BedrockColors.Warning.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, BedrockColors.Warning.copy(alpha = 0.5f))
            ) {
                Text(
                    stringResource(R.string.server_offline_banner),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(stringResource(R.string.tab_rooms)) })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(stringResource(R.string.tab_active)) })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(stringResource(R.string.tab_friends)) })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text(stringResource(R.string.tab_groups)) })
        }

        when (selectedTab) {
            0 -> RoomsTab(
                rooms = rooms,
                activeRoomId = voiceState.currentRoom?.id,
                onJoin = { room ->
                    if (!perms.recordAudioGranted) {
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        vm.joinVoiceRoom(room.id)
                    }
                },
                onCreate = { showCreateRoom = true },
                onJoinByCode = { showJoinByCode = true }
            )
            1 -> ActiveChannelTab(
                vm = vm,
                overlayGranted = perms.overlayGranted,
                onRequestMic = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onOpenOverlaySettings = {
                    runCatching { context.startActivity(PermissionHelper.overlaySettingsIntent(context)) }
                }
            )
            2 -> FriendsTab(
                myCode = profile.friendCode,
                friends = friends,
                canInvite = voiceState.currentRoom != null,
                onCopyCode = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("FriendCode", profile.friendCode))
                    vm.emitMessage(context.getString(R.string.copied))
                },
                onAddFriend = { showAddFriend = true },
                onAccept = { vm.acceptFriend(it.friendshipId) },
                onRemove = { vm.removeFriend(it.friendshipId) },
                onInvite = { vm.inviteFriendToCurrentRoom(it.userId) },
                onMessage = {
                    vm.syncMessages(it.userId)
                    chatPeer = it
                }
            )
            3 -> GroupsTab(
                groups = groups,
                onCreate = { showCreateGroup = true },
                onJoinRoom = { roomId ->
                    if (!perms.recordAudioGranted) {
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        vm.joinVoiceRoom(roomId)
                        selectedTab = 1
                    }
                }
            )
        }
    }

    if (showCreateRoom) {
        CreateRoomDialog(
            onDismiss = { showCreateRoom = false },
            onCreate = { name, isPublic, prox, teamOnly ->
                if (!perms.recordAudioGranted) micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                vm.createVoiceRoom(name, isPublic, prox, teamOnly)
                showCreateRoom = false
            }
        )
    }

    if (showJoinByCode) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinByCode = false },
            title = { Text(stringResource(R.string.join_by_code)) },
            text = {
                OutlinedTextField(value = code, onValueChange = { code = it.uppercase() }, label = { Text("Code (e.g. PROX01)") }, singleLine = true)
            },
            confirmButton = {
                Button(enabled = code.isNotBlank(), onClick = {
                    if (!perms.recordAudioGranted) micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    vm.joinRoomByCode(code)
                    showJoinByCode = false
                }) { Text(stringResource(R.string.join)) }
            },
            dismissButton = { TextButton(onClick = { showJoinByCode = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (showAddFriend) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFriend = false },
            title = { Text(stringResource(R.string.add_friend)) },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text(stringResource(R.string.enter_friend_code)) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(enabled = code.isNotBlank(), onClick = {
                    vm.sendFriendRequest(code)
                    showAddFriend = false
                }) { Text(stringResource(R.string.send_request)) }
            },
            dismissButton = { TextButton(onClick = { showAddFriend = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (showCreateGroup) {
        val acceptedFriends = friends.filter { it.status == "ACCEPTED" }
        var groupName by remember { mutableStateOf("") }
        var picked by remember { mutableStateOf(setOf<String>()) }
        AlertDialog(
            onDismissRequest = { showCreateGroup = false },
            title = { Text(stringResource(R.string.create_group)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text(stringResource(R.string.group_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    acceptedFriends.forEach { f ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable {
                                picked = if (f.userId in picked) picked - f.userId else picked + f.userId
                            }
                        ) {
                            Checkbox(
                                checked = f.userId in picked,
                                onCheckedChange = {
                                    picked = if (it) picked + f.userId else picked - f.userId
                                }
                            )
                            Text(f.displayName)
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = groupName.isNotBlank(), onClick = {
                    vm.createGroup(groupName, picked.toList())
                    showCreateGroup = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showCreateGroup = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    chatPeer?.let { peer ->
        DirectMessageDialog(
            vm = vm,
            peer = peer,
            onDismiss = { chatPeer = null }
        )
    }
}

@Composable
private fun RoomsTab(
    rooms: List<VoiceRoom>,
    activeRoomId: String?,
    onJoin: (VoiceRoom) -> Unit,
    onCreate: () -> Unit,
    onJoinByCode: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onCreate, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.create_room))
                }
                OutlinedButton(onClick = onJoinByCode, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text(stringResource(R.string.join_by_code))
                }
            }
        }
        items(rooms, key = { it.id }) { room ->
            val joined = room.id == activeRoomId
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (joined) BedrockColors.EmeraldBright else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(room.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Code: ${room.code}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            Text("• ${room.participantCount}/${room.maxParticipants}", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (room.proximityEnabled) BedrockColors.Teal.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = when {
                                        room.teamChannelOnly -> "TEAM"
                                        room.proximityEnabled && room.bridgeActive -> "PROXIMITY LIVE"
                                        room.proximityEnabled -> "PROXIMITY (NO BRIDGE)"
                                        else -> "GROUP"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (room.proximityEnabled && room.bridgeActive) BedrockColors.TealGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (room.proximityEnabled) {
                                Text("${room.proximityRadius.toInt()}m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Button(
                        onClick = { onJoin(room) },
                        enabled = !joined,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (joined) "Live" else stringResource(R.string.join))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ActiveChannelTab(
    vm: MainViewModel,
    overlayGranted: Boolean,
    onRequestMic: () -> Unit,
    onOpenOverlaySettings: () -> Unit
) {
    val voiceState by vm.voiceState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val room = voiceState.currentRoom
    var teamInput by remember { mutableStateOf(voiceState.activeTeam ?: "") }

    if (room == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Not connected to any voice room", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Pick a room from the Rooms tab or create a new one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Honest Proximity / Group Mode Banner
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (voiceState.bridgeActive) BedrockColors.Teal.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
                border = BorderStroke(
                    1.dp,
                    if (voiceState.bridgeActive) BedrockColors.Teal else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(room.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    Text(
                        text = if (voiceState.bridgeActive) stringResource(R.string.proximity_active_banner)
                        else stringResource(R.string.proximity_fallback_banner),
                        style = MaterialTheme.typography.bodySmall
                    )
                    voiceState.selfPosition?.let { pos ->
                        Text(
                            "You: X=${pos.x.toInt()} Y=${pos.y.toInt()} Z=${pos.z.toInt()} (${pos.dimension.removePrefix("minecraft:")})",
                            style = MaterialTheme.typography.labelSmall,
                            color = BedrockColors.TealGlow
                        )
                    }
                    // Team channel selector
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = teamInput,
                            onValueChange = { teamInput = it },
                            label = { Text("Team tag (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { vm.setTeam(teamInput) }) {
                            Text(stringResource(R.string.save))
                        }
                    }
                }
            }
        }

        // Local Mic Meter & Primary Controls
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ControlCircle(
                            icon = if (voiceState.selfMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = if (voiceState.selfMuted) stringResource(R.string.unmute) else stringResource(R.string.mute),
                            color = if (voiceState.selfMuted) BedrockColors.Danger else BedrockColors.EmeraldBright,
                            onClick = { vm.toggleMute() }
                        )
                        ControlCircle(
                            icon = if (voiceState.selfDeafened) Icons.Rounded.HeadsetOff else Icons.Rounded.Headset,
                            label = stringResource(R.string.deafen),
                            color = if (voiceState.selfDeafened) BedrockColors.Warning else BedrockColors.Teal,
                            onClick = { vm.toggleDeafen() }
                        )
                        ControlCircle(
                            icon = Icons.Rounded.CallEnd,
                            label = stringResource(R.string.leave),
                            color = BedrockColors.Danger,
                            onClick = { vm.leaveVoiceRoom() }
                        )
                    }

                    // Live PCM RMS Audio Meter
                    Column {
                        Text("Mic Input Level (WebRTC PCM)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { voiceState.selfAudioLevel.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = if (voiceState.selfMuted) BedrockColors.Danger else BedrockColors.EmeraldBright
                        )
                    }

                    // Push-to-Talk Hold Button
                    if (settings.transmissionMode == VoiceTransmissionMode.PUSH_TO_TALK) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (voiceState.pttActive) BedrockColors.EmeraldBright else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .border(2.dp, BedrockColors.Teal, RoundedCornerShape(16.dp))
                                .pointerInteropFilter { ev ->
                                    when (ev.action) {
                                        MotionEvent.ACTION_DOWN -> { vm.setPttActive(true); true }
                                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { vm.setPttActive(false); true }
                                        else -> false
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.hold_to_talk),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (voiceState.pttActive) Color(0xFF062111) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Audio Output Device Selector
                    if (voiceState.availableAudioDevices.isNotEmpty()) {
                        Text(stringResource(R.string.audio_device), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            voiceState.availableAudioDevices.forEach { dev ->
                                FilterChip(
                                    selected = dev.isSelected,
                                    onClick = { vm.selectAudioDevice(dev.id) },
                                    label = { Text(dev.name) }
                                )
                            }
                        }
                    }

                    // Floating Overlay Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Column {
                                Text(stringResource(R.string.overlay_panel), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (overlayGranted) "Ready over Minecraft" else "Permission needed (optional)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (overlayGranted) {
                            Switch(checked = settings.overlayEnabled, onCheckedChange = { vm.toggleOverlay(it) })
                        } else {
                            OutlinedButton(onClick = onOpenOverlaySettings) { Text(stringResource(R.string.grant)) }
                        }
                    }
                }
            }
        }

        // Participants list with speaking ring & per-participant volume slider
        items(voiceState.participants, key = { it.userId }) { peer ->
            ParticipantCard(
                peer = peer,
                animate = settings.animationsEnabled && !settings.lowMemoryMode,
                onVolumeChange = { vm.setPeerVolume(peer.userId, it) }
            )
        }
    }
}

@Composable
private fun ControlCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            modifier = Modifier.size(54.dp).clickable(onClick = onClick),
            shape = CircleShape,
            color = color.copy(alpha = 0.2f),
            border = BorderStroke(1.5.dp, color)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = color)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ParticipantCard(
    peer: VoiceParticipant,
    animate: Boolean,
    onVolumeChange: (Float) -> Unit
) {
    val ringScale = if (animate && peer.speaking) {
        val inf = rememberInfiniteTransition(label = "spk-${peer.userId}")
        inf.animateFloat(1f, 1.15f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "sc").value
    } else 1f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            if (peer.speaking) 1.5.dp else 1.dp,
            if (peer.speaking) BedrockColors.TealGlow else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .scale(ringScale)
                        .clip(CircleShape)
                        .background(if (peer.speaking) BedrockColors.EmeraldBright else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        peer.displayName.take(1).uppercase(),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (peer.speaking) Color(0xFF062111) else MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = peer.displayName + if (peer.isSelf) " (You)" else "",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        buildString {
                            append(peer.gamertag)
                            if (peer.muted) append(" • Muted")
                            else if (peer.speaking) append(" • Speaking")
                            peer.proximity.distanceBlocks?.let { append(" • ${it}m (${(peer.proximity.gain * 100).toInt()}%)") }
                            peer.team?.let { append(" • [$it]") }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (peer.speaking) BedrockColors.TealGlow else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (peer.muted) Icon(Icons.Rounded.MicOff, contentDescription = null, tint = BedrockColors.Danger)
            }
            if (!peer.isSelf) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Slider(
                        value = peer.userVolume,
                        onValueChange = onVolumeChange,
                        valueRange = 0f..2f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(peer.userVolume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun FriendsTab(
    myCode: String,
    friends: List<FriendEntry>,
    canInvite: Boolean,
    onCopyCode: () -> Unit,
    onAddFriend: () -> Unit,
    onAccept: (FriendEntry) -> Unit,
    onRemove: (FriendEntry) -> Unit,
    onInvite: (FriendEntry) -> Unit,
    onMessage: (FriendEntry) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(stringResource(R.string.friend_code), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(myCode.ifBlank { "Offline / Register first" }, fontWeight = FontWeight.ExtraBold)
                    }
                    Row {
                        if (myCode.isNotBlank()) {
                            IconButton(onClick = onCopyCode) { Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.copy)) }
                        }
                        Button(onClick = onAddFriend, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.add_friend))
                        }
                    }
                }
            }
        }
        items(friends, key = { it.friendshipId }) { f ->
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (f.online) BedrockColors.EmeraldBright else MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(f.displayName, fontWeight = FontWeight.Bold)
                        Text(
                            when {
                                f.status == "PENDING" && f.direction == "INCOMING" -> "Incoming request (${f.friendCode})"
                                f.status == "PENDING" -> "Pending (${f.friendCode})"
                                !f.currentRoomName.isNullOrBlank() -> "In voice: ${f.currentRoomName}"
                                f.online -> "Online • ${f.gamertag}"
                                else -> "Offline • ${f.gamertag}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (f.status == "PENDING" && f.direction == "INCOMING") {
                        IconButton(onClick = { onAccept(f) }) {
                            Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.accept), tint = BedrockColors.EmeraldBright)
                        }
                    } else if (f.status == "ACCEPTED") {
                        if (canInvite) {
                            TextButton(onClick = { onInvite(f) }) { Text(stringResource(R.string.invite_to_voice)) }
                        }
                        IconButton(onClick = { onMessage(f) }) { Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = stringResource(R.string.message)) }
                    }
                    IconButton(onClick = { onRemove(f) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = BedrockColors.Danger)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupsTab(
    groups: List<com.bedrockcraft.launcher.core.model.SocialGroup>,
    onCreate: () -> Unit,
    onJoinRoom: (String) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Button(onClick = onCreate, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.Groups, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.create_group))
            }
        }
        items(groups, key = { it.id }) { g ->
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(g.memberNames.joinToString(", "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!g.roomId.isNullOrBlank()) {
                        Button(onClick = { onJoinRoom(g.roomId!!) }, shape = RoundedCornerShape(12.dp)) {
                            Text(stringResource(R.string.join))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateRoomDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, isPublic: Boolean, proximity: Boolean, teamOnly: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(true) }
    var proximity by remember { mutableStateOf(false) }
    var teamOnly by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_room)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.room_name)) }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.public_room))
                    Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.enable_proximity), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = proximity, onCheckedChange = { proximity = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.team_channel_only), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = teamOnly, onCheckedChange = { teamOnly = it })
                }
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onCreate(name.trim(), isPublic, proximity, teamOnly) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun DirectMessageDialog(
    vm: MainViewModel,
    peer: FriendEntry,
    onDismiss: () -> Unit
) {
    val messages by vm.observeMessages(peer.userId).collectAsStateWithLifecycle(initialValue = emptyList())
    val profile by vm.userProfile.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${peer.displayName} (${peer.gamertag})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyColumn(modifier = Modifier.height(240.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(messages, key = { it.id }) { m ->
                        val mine = m.fromId == profile.id
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(m.text, style = MaterialTheme.typography.bodySmall)
                                    Text(FormatUtils.formatTime(m.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text(stringResource(R.string.type_message)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(enabled = draft.isNotBlank(), onClick = {
                        vm.sendMessage(peer.userId, draft.trim())
                        draft = ""
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.send), tint = BedrockColors.EmeraldBright)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}
