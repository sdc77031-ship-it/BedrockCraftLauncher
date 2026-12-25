package com.bedrockcraft.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.core.model.XboxAccountSlot
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientIconButton
import com.bedrockcraft.launcher.ui.components.ClientSectionHeader
import com.bedrockcraft.launcher.ui.components.ClientTag
import com.bedrockcraft.launcher.ui.theme.BedrockColors

@Composable
fun XboxAccountsScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val slots by vm.xboxAccounts.collectAsStateWithLifecycle()
    val multiEnabled by vm.multiXboxEnabled.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<XboxAccountSlot?>(null) }

    LaunchedEffect(Unit) { vm.reloadXboxAccounts() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ClientButton(
                text = "Add Account Slot",
                icon = Icons.Rounded.Add,
                style = ClientButtonStyle.PRIMARY,
                onClick = { showAddDialog = true },
                heightDp = 28
            )
            Spacer(Modifier.weight(1f))
            Text("Isolated XAL", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Switch(checked = multiEnabled, onCheckedChange = { vm.setMultiXboxEnabled(it) })
        }
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ClientSectionHeader("XBOX / MICROSOFT ACCOUNT SLOTS")
            Text(
                "Each slot isolates Minecraft's official XAL token folder (filesDir/xal/<id>/). Switch active slot before launching to sign into another Xbox account via official Microsoft OAuth. No passwords are stored in the launcher.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (slots.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("No account slots configured", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("Tap 'Add Account Slot' to create isolated Xbox login profiles.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(slots, key = { it.msUserId }) { slot ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                0.75.dp,
                                if (slot.active) BedrockColors.Emerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(slot.displayName, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                if (slot.active) ClientTag("ACTIVE", BedrockColors.Emerald)
                                if (slot.hasCachedTokens) ClientTag("TOKEN CACHED", BedrockColors.Teal)
                            }
                            Text(
                                if (slot.gamertag.isNotBlank()) "Gamertag: ${slot.gamertag}" else "Sign in inside Minecraft to populate session",
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!slot.active) {
                            ClientButton(
                                text = "Use",
                                icon = Icons.Rounded.CheckCircle,
                                style = ClientButtonStyle.PRIMARY,
                                onClick = { vm.setActiveXboxSlot(slot.msUserId) },
                                heightDp = 26
                            )
                        }
                        ClientIconButton(
                            icon = Icons.Rounded.Edit,
                            contentDescription = "Rename",
                            onClick = { editingSlot = slot },
                            sizeDp = 26
                        )
                        if (slot.hasCachedTokens) {
                            ClientIconButton(
                                icon = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Clear cached session",
                                onClick = { vm.clearXboxSlotTokens(slot.msUserId) },
                                sizeDp = 26
                            )
                        }
                        IconButton(
                            onClick = { vm.deleteXboxSlot(slot.msUserId) },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = BedrockColors.Danger, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var displayName by remember { mutableStateOf("") }
        var gamertag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Xbox Account Slot", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Label (e.g. Main / Alt)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gamertag, onValueChange = { gamertag = it }, label = { Text("Gamertag (optional note)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.addXboxSlot(displayName, gamertag)
                    showAddDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    editingSlot?.let { slot ->
        var displayName by remember(slot.msUserId) { mutableStateOf(slot.displayName) }
        var gamertag by remember(slot.msUserId) { mutableStateOf(slot.gamertag) }
        AlertDialog(
            onDismissRequest = { editingSlot = null },
            title = { Text("Edit Account Slot", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Display Name", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gamertag, onValueChange = { gamertag = it }, label = { Text("Gamertag note", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.renameXboxSlot(slot.msUserId, displayName, gamertag)
                    editingSlot = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingSlot = null }) { Text("Cancel") } }
        )
    }
}
