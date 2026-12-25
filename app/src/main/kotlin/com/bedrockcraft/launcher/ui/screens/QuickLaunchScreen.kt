package com.bedrockcraft.launcher.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.core.common.QuickLaunchUriBuilder
import com.bedrockcraft.launcher.core.model.QuickLaunchActionType
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientSectionHeader

private data class QuickActionDef(
    val type: QuickLaunchActionType,
    val label: String,
    val hint: String
)

private val QUICK_ACTIONS = listOf(
    QuickActionDef(QuickLaunchActionType.CONNECT_SERVER, "Connect Server", "Join a Bedrock server directly"),
    QuickActionDef(QuickLaunchActionType.ADD_EXTERNAL_SERVER, "Add Server", "Register an external server in list"),
    QuickActionDef(QuickLaunchActionType.JOIN_REALM, "Join Realm", "Accept Realm invite by code"),
    QuickActionDef(QuickLaunchActionType.LOAD_WORLD, "Load World", "Open local world by name"),
    QuickActionDef(QuickLaunchActionType.EXECUTE_COMMAND, "Run Command", "Execute /slashcommand on launch"),
    QuickActionDef(QuickLaunchActionType.OPEN_SERVERS_TAB, "Servers Tab", "Open multiplayer servers screen"),
    QuickActionDef(QuickLaunchActionType.OPEN_PROFILE, "Profile", "Open Dressing Room / Profile"),
    QuickActionDef(QuickLaunchActionType.OPEN_STORE, "Marketplace", "Open Marketplace home"),
    QuickActionDef(QuickLaunchActionType.OPEN_MINECOINS, "Minecoins", "Open Minecoins offers"),
    QuickActionDef(QuickLaunchActionType.OPEN_MARKETPLACE_PASS, "Pass Tab", "Open Marketplace Pass section"),
    QuickActionDef(QuickLaunchActionType.HOW_TO_PLAY, "How To Play", "Open built-in help screen"),
    QuickActionDef(QuickLaunchActionType.CUSTOM_URI, "Custom URI", "Any minecraft:// deep link")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickLaunchScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val servers by vm.servers.collectAsStateWithLifecycle()

    var selected by remember { mutableStateOf(QuickLaunchActionType.CONNECT_SERVER) }
    var serverHost by remember { mutableStateOf(servers.firstOrNull()?.host ?: "") }
    var serverPort by remember { mutableStateOf(servers.firstOrNull()?.port?.toString() ?: "19132") }
    var serverName by remember { mutableStateOf(servers.firstOrNull()?.name ?: "") }
    var realmCode by remember { mutableStateOf("") }
    var worldName by remember { mutableStateOf("") }
    var slashCommand by remember { mutableStateOf("") }
    var passTab by remember { mutableStateOf("Home") }
    var customUri by remember { mutableStateOf("minecraft://") }

    val builtResult = remember(
        selected, serverHost, serverPort, serverName, realmCode, worldName, slashCommand, passTab, customUri
    ) {
        QuickLaunchUriBuilder.build(
            action = selected,
            serverAddress = serverHost,
            serverPort = serverPort.toIntOrNull() ?: 19132,
            serverName = serverName,
            realmCode = realmCode,
            worldName = worldName,
            slashCommand = slashCommand,
            passTab = passTab,
            customUri = customUri
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ClientSectionHeader("QUICK LAUNCH (minecraft://)")
        Text(
            "Builds standard Minecraft Bedrock deep-link URIs. Works with installed Minecraft packages that register the minecraft:// scheme.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QUICK_ACTIONS.forEach { action ->
                val isActive = selected == action.type
                Text(
                    text = action.label,
                    fontSize = 11.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        )
                        .border(
                            0.75.dp,
                            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(4.dp)
                        )
                        .clickable { selected = action.type }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }

        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        // Action-specific inputs
        when (selected) {
            QuickLaunchActionType.CONNECT_SERVER -> {
                OutlinedTextField(
                    value = serverHost,
                    onValueChange = { serverHost = it },
                    label = { Text("Server address", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serverPort,
                    onValueChange = { serverPort = it.filter(Char::isDigit).take(5) },
                    label = { Text("Port (default 19132)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            QuickLaunchActionType.ADD_EXTERNAL_SERVER -> {
                OutlinedTextField(
                    value = serverName,
                    onValueChange = { serverName = it },
                    label = { Text("Display name", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serverHost,
                    onValueChange = { serverHost = it },
                    label = { Text("Server address", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serverPort,
                    onValueChange = { serverPort = it.filter(Char::isDigit).take(5) },
                    label = { Text("Port (default 19132)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            QuickLaunchActionType.JOIN_REALM -> {
                OutlinedTextField(
                    value = realmCode,
                    onValueChange = { realmCode = it },
                    label = { Text("Realm invite code", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            QuickLaunchActionType.LOAD_WORLD -> {
                OutlinedTextField(
                    value = worldName,
                    onValueChange = { worldName = it },
                    label = { Text("Local world name", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            QuickLaunchActionType.EXECUTE_COMMAND -> {
                OutlinedTextField(
                    value = slashCommand,
                    onValueChange = { slashCommand = it },
                    label = { Text("Command (without leading /)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            QuickLaunchActionType.OPEN_MARKETPLACE_PASS -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Home", "Content", "Faq", "Subscribe").forEach { tab ->
                        val active = passTab == tab
                        ClientButton(
                            text = tab,
                            style = if (active) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                            onClick = { passTab = tab },
                            heightDp = 28
                        )
                    }
                }
            }
            QuickLaunchActionType.CUSTOM_URI -> {
                OutlinedTextField(
                    value = customUri,
                    onValueChange = { customUri = it },
                    label = { Text("Custom minecraft:// URI", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            else -> {
                Text(
                    QUICK_ACTIONS.first { it.type == selected }.hint,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // URI Preview box
        val uriText = builtResult.getOrNull()
        val errText = builtResult.exceptionOrNull()?.message
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("URI PREVIEW", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = uriText ?: (errText ?: "Invalid input"),
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                color = if (uriText != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClientButton(
                text = "Launch URI",
                icon = Icons.Rounded.PlayArrow,
                style = ClientButtonStyle.PRIMARY,
                enabled = uriText != null,
                onClick = {
                    if (uriText != null) {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriText)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            vm.emitMessage("No handler for URI: ${it.localizedMessage}")
                        }
                    }
                },
                heightDp = 32
            )
            ClientButton(
                text = "Copy URI",
                icon = Icons.Rounded.ContentCopy,
                style = ClientButtonStyle.SECONDARY,
                enabled = uriText != null,
                onClick = {
                    if (uriText != null) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("MinecraftURI", uriText))
                        vm.emitMessage("Copied URI")
                    }
                },
                heightDp = 32
            )
            Spacer(Modifier.width(4.dp))
        }

        if (servers.isNotEmpty() && (selected == QuickLaunchActionType.CONNECT_SERVER || selected == QuickLaunchActionType.ADD_EXTERNAL_SERVER)) {
            Spacer(Modifier.height(4.dp))
            ClientSectionHeader("SAVED SERVERS")
            servers.forEach { s ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .clickable {
                            serverName = s.name
                            serverHost = s.host
                            serverPort = s.port.toString()
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(s.name, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text("${s.host}:${s.port}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
