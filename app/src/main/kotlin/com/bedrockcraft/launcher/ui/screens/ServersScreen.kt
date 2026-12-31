package com.bedrockcraft.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.model.ServerEntry
import com.bedrockcraft.launcher.core.model.ServerPingStatus
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.theme.CornRadii
import com.bedrockcraft.launcher.ui.theme.CornTokens

@Composable
fun ServersScreen(vm: MainViewModel) {
    val servers by vm.servers.collectAsStateWithLifecycle()
    val pingStatuses by vm.pingStatuses.collectAsStateWithLifecycle()
    var favoritesOnly by remember { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf<ServerEntry?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val displayed = remember(servers, favoritesOnly) {
        if (favoritesOnly) servers.filter { it.isFavorite } else servers
    }

    LaunchedEffect(servers.size) {
        if (servers.isNotEmpty() && pingStatuses.isEmpty()) {
            vm.pingAllServers()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.servers_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClientButton(
                    text = stringResource(R.string.ping_all),
                    icon = Icons.Rounded.Refresh,
                    style = ClientButtonStyle.SECONDARY,
                    onClick = { vm.pingAllServers() },
                    heightDp = 32
                )
                ClientButton(
                    text = stringResource(R.string.add_server),
                    icon = Icons.Rounded.Add,
                    style = ClientButtonStyle.PRIMARY,
                    onClick = { showAddDialog = true },
                    heightDp = 32
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            ClientButton(
                text = stringResource(R.string.all_servers),
                style = if (!favoritesOnly) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                onClick = { favoritesOnly = false },
                heightDp = 30
            )
            ClientButton(
                text = stringResource(R.string.favorites_only),
                icon = Icons.Rounded.Star,
                style = if (favoritesOnly) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                onClick = { favoritesOnly = true },
                heightDp = 30
            )
        }

        if (displayed.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.empty_servers),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(displayed, key = { it.id }) { srv ->
                    val ping = pingStatuses[srv.id] ?: ServerPingStatus.Idle
                    ServerCard(
                        server = srv,
                        ping = ping,
                        onConnect = { vm.connectToServer(srv) },
                        onPing = { vm.pingServer(srv) },
                        onToggleFav = { vm.toggleServerFavorite(srv) },
                        onEdit = { editingServer = srv },
                        onDelete = { vm.deleteServer(srv) }
                    )
                }
            }
        }
    }

    if (showAddDialog || editingServer != null) {
        ServerEditorDialog(
            initial = editingServer,
            onDismiss = {
                showAddDialog = false
                editingServer = null
            },
            onSave = { entry ->
                vm.saveServer(entry)
                showAddDialog = false
                editingServer = null
            }
        )
    }
}

@Composable
private fun ServerCard(
    server: ServerEntry,
    ping: ServerPingStatus,
    onConnect: () -> Unit,
    onPing: () -> Unit,
    onToggleFav: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val dotColor = when (ping) {
        is ServerPingStatus.Online -> CornTokens.StatusSuccess
        is ServerPingStatus.Pinging -> CornTokens.StatusWarning
        is ServerPingStatus.Offline -> CornTokens.StatusError
        is ServerPingStatus.Idle -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val shape = RoundedCornerShape(CornRadii.container)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(dotColor)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(server.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${server.host}:${server.port}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onToggleFav) {
                Icon(
                    if (server.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = null,
                    tint = if (server.isFavorite) CornTokens.StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (ping) {
            is ServerPingStatus.Online -> {
                if (ping.motd.isNotBlank()) {
                    Text(ping.motd, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("v${ping.versionName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    Text("${stringResource(R.string.players_label)}: ${ping.playersOnline}/${ping.playersMax}", style = MaterialTheme.typography.labelSmall)
                    Text("${ping.latencyMs} ms", style = MaterialTheme.typography.labelSmall, color = CornTokens.StatusSuccess)
                }
            }
            is ServerPingStatus.Pinging -> Text(stringResource(R.string.pinging), style = MaterialTheme.typography.labelSmall, color = CornTokens.StatusWarning)
            is ServerPingStatus.Offline -> Text("${stringResource(R.string.offline)}: ${ping.reason}", style = MaterialTheme.typography.labelSmall, color = CornTokens.StatusError)
            is ServerPingStatus.Idle -> Unit
        }

        if (server.connectCount > 0 || server.lastConnectedAt != null) {
            Text(
                buildString {
                    append("${stringResource(R.string.history_joins)}: ${server.connectCount}")
                    server.lastConnectedAt?.let { append(" • ${FormatUtils.formatDateTime(it)}") }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onPing) { Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.ping_now)) }
                IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit_server)) }
                IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = CornTokens.StatusError) }
            }
            ClientButton(
                text = stringResource(R.string.connect),
                icon = Icons.Rounded.PlayArrow,
                style = ClientButtonStyle.PRIMARY,
                onClick = onConnect,
                heightDp = 32
            )
        }
    }
}

@Composable
private fun ServerEditorDialog(
    initial: ServerEntry?,
    onDismiss: () -> Unit,
    onSave: (ServerEntry) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var port by remember { mutableStateOf((initial?.port ?: 19132).toString()) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.add_server else R.string.edit_server)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.server_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text(stringResource(R.string.server_host)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = port, onValueChange = { port = it.filter { ch -> ch.isDigit() } }, label = { Text(stringResource(R.string.server_port)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(stringResource(R.string.server_notes)) }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && host.isNotBlank(),
                onClick = {
                    val p = port.toIntOrNull()?.coerceIn(1, 65535) ?: 19132
                    onSave(
                        (initial ?: ServerEntry(name = "", host = "")).copy(
                            name = name.trim(),
                            host = host.trim(),
                            port = p,
                            notes = notes.trim()
                        )
                    )
                }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
