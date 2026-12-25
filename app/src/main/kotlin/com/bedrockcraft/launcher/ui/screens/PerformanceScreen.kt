package com.bedrockcraft.launcher.ui.screens

import android.view.Choreographer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.model.PerformanceProfile
import com.bedrockcraft.launcher.core.model.RendererMode
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PerformanceScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val metrics by vm.systemMetrics.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val instances by vm.instances.collectAsStateWithLifecycle()
    val profiles by vm.perfProfiles.collectAsStateWithLifecycle()
    val activeInstance = instances.firstOrNull { it.isPrimary } ?: instances.firstOrNull()
    val vulkanOk = remember { vm.isVulkanSupported() }

    // Draft graphics/launch parameters bound to active instance (loaded asynchronously on IO)
    var renderDistance by remember(activeInstance?.id) { mutableIntStateOf(12) }
    var maxFps by remember(activeInstance?.id) { mutableIntStateOf(60) }
    var fov by remember(activeInstance?.id) { mutableFloatStateOf(60f) }
    var vsync by remember(activeInstance?.id) { mutableStateOf(true) }
    var rendererMode by remember(activeInstance?.id) {
        mutableStateOf(activeInstance?.effectiveRendererMode ?: RendererMode.AUTO)
    }
    var showSaveDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeInstance?.id) {
        val inst = activeInstance ?: return@LaunchedEffect
        val opts = vm.loadInstanceOptionsAsync(inst.id)
        renderDistance = opts.renderDistanceChunks
        maxFps = opts.maxFramerate
        fov = opts.fov
        vsync = opts.vsyncEnabled
    }

    // Real launcher UI FPS via Choreographer (honestly labeled as Launcher UI FPS)
    var uiFps by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val choreographer = Choreographer.getInstance()
        var frameCount = 0
        var windowStartNs = System.nanoTime()
        var active = true
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!active) return
                frameCount++
                val elapsed = frameTimeNanos - windowStartNs
                if (elapsed >= 1_000_000_000L) {
                    uiFps = ((frameCount * 1_000_000_000L) / elapsed).toInt()
                    frameCount = 0
                    windowStartNs = frameTimeNanos
                }
                choreographer.postFrameCallback(this)
            }
        }
        choreographer.postFrameCallback(callback)
        onDispose {
            active = false
            choreographer.removeFrameCallback(callback)
        }
    }

    // Periodic live RAM / CPU / Thermal sampling on IO thread (2.5s interval for zero jank)
    LaunchedEffect(Unit) {
        while (true) {
            vm.refreshSystemMetrics()
            delay(2500)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                }
                Column {
                    Text(stringResource(R.string.perf_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "${metrics.hardwareName} • ${metrics.cpuCores} cores • ${metrics.abiSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Live Monitor Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BedrockColors.Teal.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = BedrockColors.TealGlow)
                            Text(stringResource(R.string.perf_live_monitor), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = BedrockColors.Emerald.copy(alpha = 0.16f)) {
                            Text(
                                "UI ${uiFps} FPS",
                                style = MaterialTheme.typography.labelSmall,
                                color = BedrockColors.EmeraldBright,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // RAM bar
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("RAM", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${metrics.usedRamMb} / ${metrics.totalRamMb} MB (${metrics.ramPercent}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { metrics.ramPercent / 100f },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = if (metrics.ramPercent > 85) BedrockColors.Danger else BedrockColors.EmeraldBright,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Text(
                            "${stringResource(R.string.perf_heap_label)}: ${metrics.appHeapUsedMb} / ${metrics.appHeapMaxMb} MB • Free: ${metrics.availRamMb} MB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // CPU bar (honestly labeled scope)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val cpuLabel = if (metrics.cpuScope == "system") {
                            stringResource(R.string.perf_cpu_system)
                        } else {
                            stringResource(R.string.perf_cpu_app)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(cpuLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                metrics.cpuLoadPercent?.let { "${"%.1f".format(it)}%" } ?: "Sampling…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ((metrics.cpuLoadPercent ?: 0f) / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = BedrockColors.TealGlow,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }

                    // Thermal & Battery chips
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(
                                "Thermal: ${metrics.thermalStatus}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        metrics.batteryTempC?.let { temp ->
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    "${"%.1f".format(temp)}°C • ${metrics.batteryPercent ?: 0}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = BedrockColors.TealGlow, modifier = Modifier.size(16.dp))
                            Text(
                                stringResource(R.string.perf_honest_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Graphics & Launch Options Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = BedrockColors.EmeraldBright)
                        Text(
                            activeInstance?.let { "${stringResource(R.string.perf_graphics_title)} • ${it.versionName}" }
                                ?: stringResource(R.string.perf_graphics_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text("Render Distance: $renderDistance chunks", style = MaterialTheme.typography.labelMedium)
                    Slider(value = renderDistance.toFloat(), onValueChange = { renderDistance = it.toInt() }, valueRange = 4f..28f)

                    Text("Max Framerate: $maxFps FPS", style = MaterialTheme.typography.labelMedium)
                    Slider(value = maxFps.toFloat(), onValueChange = { maxFps = it.toInt() }, valueRange = 30f..144f)

                    Text("FOV: ${fov.toInt()}°", style = MaterialTheme.typography.labelMedium)
                    Slider(value = fov, onValueChange = { fov = it }, valueRange = 30f..110f)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("VSync", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = vsync, onCheckedChange = { vsync = it })
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.low_memory_mode), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.lowMemoryMode,
                            onCheckedChange = { v -> vm.updateSettings { it.copy(lowMemoryMode = v) } }
                        )
                    }

                    Text(
                        "${stringResource(R.string.section_renderer)} • ${stringResource(if (vulkanOk) R.string.vulkan_device_ok else R.string.vulkan_device_no)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RendererMode.entries.forEach { mode ->
                            FilterChip(
                                selected = rendererMode == mode,
                                onClick = { rendererMode = mode },
                                label = { Text(mode.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (activeInstance != null) {
                                    val cur = vm.loadInstanceOptions(activeInstance.id)
                                    vm.updateInstanceProfile(
                                        activeInstance.copy(rendererMode = rendererMode),
                                        cur.copy(
                                            renderDistanceChunks = renderDistance,
                                            maxFramerate = maxFps,
                                            fov = fov,
                                            vsyncEnabled = vsync
                                        )
                                    )
                                } else {
                                    vm.emitMessage("Import a Minecraft instance first")
                                }
                            },
                            enabled = activeInstance != null,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BedrockColors.EmeraldBright, contentColor = Color(0xFF041C0E))
                        ) {
                            Text(stringResource(R.string.apply_action), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showSaveDialog = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.save))
                        }
                    }
                }
            }
        }

        // Saved Profiles
        item {
            Text(
                stringResource(R.string.perf_profiles_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        items(profiles, key = { it.id }) { p ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(p.name, fontWeight = FontWeight.Bold)
                            if (p.isBuiltIn) {
                                Surface(shape = RoundedCornerShape(6.dp), color = BedrockColors.Teal.copy(alpha = 0.16f)) {
                                    Text("PRESET", style = MaterialTheme.typography.labelSmall, color = BedrockColors.TealGlow, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                                }
                            }
                        }
                        Text(
                            "${p.renderDistanceChunks} ch • ${p.maxFramerate} FPS • ${p.rendererMode.name} • VSync=${if (p.vsyncEnabled) "ON" else "OFF"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!p.isBuiltIn) {
                        IconButton(onClick = { vm.deletePerfProfile(p.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = BedrockColors.Danger)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            renderDistance = p.renderDistanceChunks
                            maxFps = p.maxFramerate
                            fov = p.fov
                            vsync = p.vsyncEnabled
                            rendererMode = p.rendererMode
                            vm.applyPerfProfile(p, activeInstance)
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(stringResource(R.string.apply_action))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(stringResource(R.string.save_perf_profile)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.profile_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.savePerfProfile(
                        PerformanceProfile(
                            id = "",
                            name = name.ifBlank { "Custom ${renderDistance}ch" },
                            isBuiltIn = false,
                            renderDistanceChunks = renderDistance,
                            maxFramerate = maxFps,
                            fov = fov,
                            vsyncEnabled = vsync,
                            lowMemoryMode = settings.lowMemoryMode,
                            animationsEnabled = settings.animationsEnabled,
                            rendererMode = rendererMode
                        )
                    )
                    showSaveDialog = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
