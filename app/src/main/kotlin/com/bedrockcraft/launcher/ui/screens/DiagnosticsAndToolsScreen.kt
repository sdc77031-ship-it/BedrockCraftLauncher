package com.bedrockcraft.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.model.ApkUpdateDownloadState
import com.bedrockcraft.launcher.core.model.DiagnosticStatus
import com.bedrockcraft.launcher.core.model.UpdateCheckResult
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.components.ClientSectionHeader
import com.bedrockcraft.launcher.ui.components.ClientTag
import com.bedrockcraft.launcher.ui.theme.BedrockColors

@Composable
fun DiagnosticsAndToolsScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val diagnostics by vm.diagnosticsResults.collectAsStateWithLifecycle()
    val runningProcesses by vm.runningProcesses.collectAsStateWithLifecycle()
    val keepAliveEnabled by vm.gameKeepAliveFgs.collectAsStateWithLifecycle()
    val updateResult by vm.updateResult.collectAsStateWithLifecycle()
    val downloadState by vm.apkDownloadState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.refreshProcesses()
        vm.runDiagnostics()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Background Foreground Service Guard
        ClientSectionHeader("GAME SESSION GUARD")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Keep Minecraft Alive (Foreground Service)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Shows a quiet notification while playing so Android avoids reclaiming :minecraft when switching apps.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = keepAliveEnabled, onCheckedChange = { vm.setGameKeepAliveFgs(it) })
        }

        // 2. Process Manager
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            ClientSectionHeader("PROCESS MANAGER")
            ClientButton("Scan", icon = Icons.Rounded.Refresh, style = ClientButtonStyle.SECONDARY, onClick = { vm.refreshProcesses() }, heightDp = 26)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (runningProcesses.isEmpty()) {
                Text("No running app processes reported.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                runningProcesses.forEach { proc ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(proc.processName, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                if (proc.isGameProcess) ClientTag("GAME", BedrockColors.Emerald)
                            }
                            Text("PID ${proc.pid} • PSS ${proc.memoryPssKb / 1024} MB", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (proc.isGameProcess) {
                            ClientButton("End", icon = Icons.Rounded.Close, style = ClientButtonStyle.DANGER, onClick = { vm.killProcess(proc.pid) }, heightDp = 26)
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        // 3. System & Environment Diagnostics
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            ClientSectionHeader("DIAGNOSTICS")
            ClientButton("Run Check", icon = Icons.Rounded.HealthAndSafety, style = ClientButtonStyle.PRIMARY, onClick = { vm.runDiagnostics() }, heightDp = 26)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            diagnostics.forEach { item ->
                val tagColor = when (item.status) {
                    DiagnosticStatus.OK -> BedrockColors.Emerald
                    DiagnosticStatus.WARN -> BedrockColors.Warning
                    DiagnosticStatus.ERROR -> BedrockColors.Danger
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(item.detail, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ClientTag(item.status.name, tagColor)
                }
            }
        }

        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

        // 4. In-App APK Self-Updater
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            ClientSectionHeader("LAUNCHER UPDATES (GITHUB)")
            ClientButton("Check", icon = Icons.Rounded.SystemUpdate, style = ClientButtonStyle.SECONDARY, onClick = { vm.checkForUpdatesDefault() }, heightDp = 26)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (val res = updateResult) {
                is UpdateCheckResult.Idle -> Text("Tap Check to query GitHub Releases.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                is UpdateCheckResult.Checking -> Text("Checking GitHub Releases…", fontSize = 11.sp)
                is UpdateCheckResult.UpToDate -> Text("Up to date (${res.currentVersion}).", fontSize = 11.5.sp, color = BedrockColors.Emerald)
                is UpdateCheckResult.UpdateAvailable -> {
                    Text("Update available: ${res.latestVersion}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BedrockColors.Emerald)
                    val dlUrl = res.downloadUrl
                    if (!dlUrl.isNullOrBlank() && dlUrl.lowercase().endsWith(".apk")) {
                        ClientButton("Download APK", icon = Icons.Rounded.Download, style = ClientButtonStyle.PRIMARY, onClick = { vm.downloadLauncherApk(dlUrl) }, heightDp = 28)
                    }
                }
                is UpdateCheckResult.NotConfigured -> Text("No update feed URL configured.", fontSize = 11.sp)
                is UpdateCheckResult.Error -> Text("Error: ${res.message}", fontSize = 11.sp, color = BedrockColors.Danger)
            }

            when (val dl = downloadState) {
                is ApkUpdateDownloadState.Idle -> Unit
                is ApkUpdateDownloadState.Downloading -> {
                    Text("Downloading: ${(dl.progress * 100).toInt()}% (${FormatUtils.formatBytes(dl.bytesRead)})", fontSize = 10.5.sp)
                    LinearProgressIndicator(progress = { dl.progress }, modifier = Modifier.fillMaxWidth().height(3.dp))
                }
                is ApkUpdateDownloadState.ReadyToInstall -> {
                    Text("APK verified (${FormatUtils.formatBytes(dl.sizeBytes)}). Ready to install.", fontSize = 11.sp, color = BedrockColors.Emerald)
                    ClientButton("Install APK", icon = Icons.Rounded.SystemUpdate, style = ClientButtonStyle.PRIMARY, onClick = { vm.installDownloadedApk(dl.apkPath) }, heightDp = 28)
                }
                is ApkUpdateDownloadState.Failed -> Text("Download failed: ${dl.error}", fontSize = 11.sp, color = BedrockColors.Danger)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
