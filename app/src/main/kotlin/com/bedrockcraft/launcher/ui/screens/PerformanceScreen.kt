package com.bedrockcraft.launcher.ui.screens

import android.view.Choreographer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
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
import com.bedrockcraft.launcher.ui.components.ClientButton
import com.bedrockcraft.launcher.ui.components.ClientButtonStyle
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import com.bedrockcraft.launcher.ui.theme.CornRadii
import com.bedrockcraft.launcher.ui.theme.CornTokens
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
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                }
                Column {
                    Text(stringResource(R.string.perf_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornRadii.container))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.container))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.perf_live_monitor), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Text(
                                "UI ${uiFps} FPS",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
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
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { metrics.ramPercent / 100f },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = if (metrics.ramPercent > 85) BedrockColors.Danger else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Text(
                            "${stringResource(R.string.perf_heap_label)}: ${metrics.appHeapUsedMb} / ${metrics.appHeapMaxMb} MB • Free: ${metrics.availRamMb} MB",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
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
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ((metrics.cpuLoadPercent ?: 0f) / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }

                    // Thermal & Battery chips
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(
                                "Thermal: ${metrics.thermalStatus}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        metrics.batteryTempC?.let { temp ->
                            Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    "${"%.1f".format(temp)}°C • ${metrics.batteryPercent ?: 0}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Text(
                                stringResource(R.string.perf_honest_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
            }
        }

        // Graphics & Launch Options Panel
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornRadii.container))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.container))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            activeInstance?.let { "${stringResource(R.string.perf_graphics_title)} • ${it.versionName}" }
                                ?: stringResource(R.string.perf_graphics_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        "Render Distance: $renderDistance chunks",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                    )
                    Slider(
                        value = renderDistance.toFloat().coerceIn(4f, 28f),
                        onValueChange = { renderDistance = it.toInt().coerceIn(4, 28) },
                        valueRange = 4f..28f
                    )

                    Text(
                        "Max Framerate: $maxFps FPS",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                    )
                    Slider(
                        value = maxFps.toFloat().coerceIn(30f, 144f),
                        onValueChange = { maxFps = it.toInt().coerceIn(30, 144) },
                        valueRange = 30f..144f
                    )

                    Text(
                        "FOV: ${fov.toInt()}°",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                    )
                    Slider(
                        value = fov.coerceIn(30f, 110f),
                        onValueChange = { fov = it.coerceIn(30f, 110f) },
                        valueRange = 30f..110f
                    )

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
                        "Примечание: Render Distance, Max FPS, FOV, VSync и Renderer записываются в options.txt и применяются при следующем запуске Minecraft.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        "${stringResource(R.string.section_renderer)} • ${stringResource(if (vulkanOk) R.string.vulkan_device_ok else R.string.vulkan_device_no)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RendererMode.entries.forEach { mode ->
                            val lbl = when (mode) {
                                RendererMode.AUTO -> stringResource(R.string.renderer_auto)
                                RendererMode.OPENGL_ES_POTATO -> stringResource(R.string.renderer_opengl_potato)
                                RendererMode.OPENGL_ES_SIMPLE -> stringResource(R.string.renderer_opengl_simple)
                                RendererMode.OPENGL_ES -> stringResource(R.string.renderer_opengl)
                                RendererMode.VULKAN_SIMPLE -> stringResource(R.string.renderer_vulkan_simple)
                                RendererMode.VULKAN -> stringResource(R.string.renderer_vulkan)
                                RendererMode.VIBRANT_VISUALS -> stringResource(R.string.renderer_vibrant)
                                RendererMode.RAY_TRACED -> stringResource(R.string.renderer_ray_traced)
                            }
                            ClientButton(
                                text = lbl,
                                style = if (rendererMode == mode) ClientButtonStyle.PRIMARY else ClientButtonStyle.SECONDARY,
                                onClick = { rendererMode = mode },
                                heightDp = 30
                            )
                        }
                    }
                    Text(
                        when (rendererMode) {
                            RendererMode.AUTO -> stringResource(R.string.renderer_desc_auto)
                            RendererMode.OPENGL_ES_POTATO -> stringResource(R.string.renderer_desc_opengl_potato)
                            RendererMode.OPENGL_ES_SIMPLE -> stringResource(R.string.renderer_desc_opengl_simple)
                            RendererMode.OPENGL_ES -> stringResource(R.string.renderer_desc_opengl)
                            RendererMode.VULKAN_SIMPLE -> stringResource(R.string.renderer_desc_vulkan_simple)
                            RendererMode.VULKAN -> stringResource(R.string.renderer_desc_vulkan)
                            RendererMode.VIBRANT_VISUALS -> stringResource(R.string.renderer_desc_vibrant)
                            RendererMode.RAY_TRACED -> stringResource(R.string.renderer_desc_ray_traced)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (activeInstance != null) {
                                    val cur = vm.loadInstanceOptions(activeInstance.id)
                                    vm.updateInstanceProfile(
                                        activeInstance.copy(rendererMode = rendererMode),
                                        cur.copy(
                                            renderDistanceChunks = renderDistance.coerceIn(4, 28),
                                            maxFramerate = maxFps.coerceIn(30, 144),
                                            fov = fov.coerceIn(30f, 110f),
                                            vsyncEnabled = vsync
                                        )
                                    )
                                } else {
                                    vm.emitMessage("Import a Minecraft instance first")
                                }
                            },
                            enabled = activeInstance != null,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                        ) {
                            Text(stringResource(R.string.apply_action), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                renderDistance = 12
                                maxFps = 60
                                fov = 60f
                                vsync = true
                                rendererMode = RendererMode.AUTO
                            },
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text("Reset")
                        }
                        OutlinedButton(
                            onClick = { showSaveDialog = true },
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.save))
                        }
                    }
            }
        }

        // Saved Profiles
        item {
            Text(
                stringResource(R.string.perf_profiles_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        items(profiles, key = { it.id }) { p ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornRadii.control))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, RoundedCornerShape(CornRadii.control))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(p.name, fontWeight = FontWeight.Bold)
                            if (p.isBuiltIn) {
                                Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Text("PRESET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                                }
                            }
                        }
                        Text(
                            "${p.renderDistanceChunks} ch • ${p.maxFramerate} FPS • ${p.rendererMode.name.replace('_', ' ')} • VSync=${if (p.vsyncEnabled) "ON" else "OFF"} • MSAA=${if (p.msaaSamples <= 1) "OFF" else "${p.msaaSamples}x"} • Clouds=${if (p.renderClouds) "ON" else "OFF"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!p.isBuiltIn) {
                        IconButton(onClick = { vm.deletePerfProfile(p.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = BedrockColors.Danger)
                        }
                    }
                    ClientButton(
                        text = stringResource(R.string.apply_action),
                        style = ClientButtonStyle.SECONDARY,
                        onClick = {
                            renderDistance = p.renderDistanceChunks
                            maxFps = p.maxFramerate
                            fov = p.fov
                            vsync = p.vsyncEnabled
                            rendererMode = p.rendererMode
                            vm.applyPerfProfile(p, activeInstance)
                        },
                        heightDp = 32
                    )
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
                    val curOpts = activeInstance?.let { vm.loadInstanceOptions(it.id) }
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
                            rendererMode = rendererMode,
                            fancyGraphics = curOpts?.fancyGraphics ?: true,
                            smoothLighting = curOpts?.smoothLighting ?: true,
                            renderClouds = curOpts?.renderClouds ?: true,
                            fancySkies = curOpts?.fancySkies ?: true,
                            bubbleParticles = curOpts?.bubbleParticles ?: false,
                            msaaSamples = curOpts?.msaaSamples ?: 1,
                            texelAa = curOpts?.texelAa ?: false,
                            upscaling = curOpts?.upscaling ?: false,
                            asyncTextureLoads = curOpts?.asyncTextureLoads ?: true,
                            maxDequeuedTexturesPerFrame = curOpts?.maxDequeuedTexturesPerFrame ?: 16,
                            screenAnimations = curOpts?.screenAnimations ?: true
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
