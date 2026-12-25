package com.bedrockcraft.launcher

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrockcraft.launcher.core.common.AppearanceStore
import com.bedrockcraft.launcher.core.model.AppThemeMode
import com.bedrockcraft.launcher.core.model.PluginPermission
import com.bedrockcraft.launcher.core.model.ScreenBackgroundTarget
import com.bedrockcraft.launcher.feature.versions.MinecraftHostActivity
import com.bedrockcraft.launcher.ui.components.CustomBackgroundLayer
import com.bedrockcraft.launcher.ui.screens.AddonsScreen
import com.bedrockcraft.launcher.ui.screens.AppearanceScreen
import com.bedrockcraft.launcher.ui.screens.ForgeScreen
import com.bedrockcraft.launcher.ui.screens.HomeScreen
import com.bedrockcraft.launcher.ui.screens.HudEditorScreen
import com.bedrockcraft.launcher.ui.screens.InGameControlsScreen
import com.bedrockcraft.launcher.ui.screens.LaunchHistoryScreen
import com.bedrockcraft.launcher.ui.screens.PerformanceScreen
import com.bedrockcraft.launcher.ui.screens.PluginsScreen
import com.bedrockcraft.launcher.ui.screens.ScreenshotsScreen
import com.bedrockcraft.launcher.ui.screens.ServersScreen
import com.bedrockcraft.launcher.ui.screens.SettingsScreen
import com.bedrockcraft.launcher.ui.screens.VersionsScreen
import com.bedrockcraft.launcher.ui.screens.VoiceAndSocialScreen
import com.bedrockcraft.launcher.ui.screens.WorldsManagerScreen
import com.bedrockcraft.launcher.ui.theme.BedrockCraftTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

sealed class NavTab(val route: String, val labelRes: Int, val icon: ImageVector, val bgTarget: ScreenBackgroundTarget) {
    data object Home : NavTab("home", R.string.nav_home, Icons.Rounded.Home, ScreenBackgroundTarget.HOME)
    data object Versions : NavTab("versions", R.string.nav_versions_short, Icons.Rounded.Memory, ScreenBackgroundTarget.VERSIONS)
    data object Forge : NavTab("forge", R.string.nav_forge, Icons.Rounded.AutoAwesome, ScreenBackgroundTarget.FORGE)
    data object Addons : NavTab("addons", R.string.nav_addons, Icons.Rounded.Extension, ScreenBackgroundTarget.ADDONS)
    data object Plugins : NavTab("plugins", R.string.nav_plugins, Icons.Rounded.Widgets, ScreenBackgroundTarget.PLUGINS)
    data object Voice : NavTab("voice", R.string.nav_voice_short, Icons.Rounded.Mic, ScreenBackgroundTarget.VOICE)
    data object Settings : NavTab("settings", R.string.nav_settings_short, Icons.Rounded.Settings, ScreenBackgroundTarget.SETTINGS)
}

class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val launchErrorReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val reason = intent?.getStringExtra(MinecraftHostActivity.EXTRA_FAILURE_REASON) ?: "Unknown launch error"
            viewModel.reportLaunchFailure(reason)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)

        val filter = IntentFilter(MinecraftHostActivity.ACTION_LAUNCH_FAILED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(launchErrorReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(launchErrorReceiver, filter)
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val activeThemeId by viewModel.activeThemeId.collectAsStateWithLifecycle()
            val customThemes by viewModel.customThemes.collectAsStateWithLifecycle()
            val installedPlugins by viewModel.installedPlugins.collectAsStateWithLifecycle()
            val appearanceProfiles by viewModel.appearanceProfiles.collectAsStateWithLifecycle()

            val activeProfile = remember(appearanceProfiles) {
                appearanceProfiles.firstOrNull { it.isActive }
                    ?: appearanceProfiles.firstOrNull()
                    ?: AppearanceStore.presetMinimal()
            }

            val activeCustomTheme = remember(activeThemeId, customThemes, installedPlugins) {
                val id = activeThemeId ?: return@remember null
                customThemes.firstOrNull { it.id == id }
                    ?: installedPlugins.firstOrNull {
                        it.enabled && it.isCompatible &&
                            it.grantedPermissions.contains(PluginPermission.THEME_OVERRIDE) &&
                            it.manifest.themeTokens?.id == id
                    }?.manifest?.themeTokens
            }

            val tabs = remember {
                listOf(
                    NavTab.Home,
                    NavTab.Versions,
                    NavTab.Forge,
                    NavTab.Addons,
                    NavTab.Plugins,
                    NavTab.Voice,
                    NavTab.Settings
                )
            }

            val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
            val scope = rememberCoroutineScope()
            val snackbarHostState = remember { SnackbarHostState() }
            val haptic = LocalHapticFeedback.current
            var overlayRoute by rememberSaveable { mutableStateOf<String?>(null) }

            val config = LocalConfiguration.current
            val isLandscapeOrWide = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 600

            LaunchedEffect(Unit) {
                viewModel.toastEvents.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            BackHandler(enabled = overlayRoute != null || pagerState.currentPage != 0) {
                if (overlayRoute != null) {
                    overlayRoute = null
                } else {
                    scope.launch { pagerState.animateScrollToPage(0) }
                }
            }

            val navigateToTab: (NavTab) -> Unit = remember(pagerState, scope, tabs) {
                { tab ->
                    overlayRoute = null
                    val targetIndex = tabs.indexOf(tab).coerceAtLeast(0)
                    scope.launch { pagerState.animateScrollToPage(targetIndex) }
                }
            }

            BedrockCraftTheme(themeMode = settings.themeMode, customTheme = activeCustomTheme) {
                val isDarkUi = activeCustomTheme?.isDark ?: when (settings.themeMode) {
                    AppThemeMode.DARK -> true
                    AppThemeMode.LIGHT -> false
                    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                }
                val crashLog by viewModel.lastLaunchError.collectAsStateWithLifecycle()
                val activeTabIndex = pagerState.currentPage
                val currentBgTarget = tabs[activeTabIndex].bgTarget
                val activeBgConfig = remember(activeProfile, currentBgTarget) {
                    activeProfile.resolveBackground(currentBgTarget)
                }
                // Pause main background video while Appearance/HUD editor shows its own video preview
                val playMainBgVideo = overlayRoute != "appearance" && overlayRoute != "hud_editor"

                Box(modifier = Modifier.fillMaxSize()) {
                    // Live Custom Image / Media3 Video Background layer across every screen
                    CustomBackgroundLayer(
                        config = activeBgConfig,
                        playVideo = playMainBgVideo,
                        fallbackColor = MaterialTheme.colorScheme.background
                    )

                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = Color.Transparent,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!isLandscapeOrWide) {
                                var isScrubbing by remember { mutableStateOf(false) }
                                var scrubFraction by remember { mutableFloatStateOf(0f) }
                                var lastScrubIndex by remember { mutableIntStateOf(-1) }
                                val density = LocalDensity.current

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            MaterialTheme.colorScheme.surface.copy(alpha = if (isDarkUi) 0.88f else 0.92f)
                                        )
                                        .navigationBarsPadding()
                                ) {
                                    HorizontalDivider(
                                        thickness = 0.6.dp,
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)
                                    )
                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 2.dp)
                                    ) {
                                        val tabWidthDp = maxWidth / tabs.size
                                        val tabWidthPx = with(density) { tabWidthDp.toPx() }.coerceAtLeast(1f)
                                        val maxIndexFloat = (tabs.size - 1).toFloat()

                                        val indicatorFraction = if (isScrubbing) {
                                            scrubFraction
                                        } else {
                                            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                                .coerceIn(0f, maxIndexFloat)
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min)
                                                .pointerInput(tabs.size, tabWidthPx) {
                                                    detectHorizontalDragGestures(
                                                        onDragStart = { startOffset ->
                                                            overlayRoute = null
                                                            isScrubbing = true
                                                            val frac = (startOffset.x / tabWidthPx - 0.5f).coerceIn(0f, maxIndexFloat)
                                                            scrubFraction = frac
                                                            val idx = frac.roundToInt().coerceIn(0, tabs.lastIndex)
                                                            lastScrubIndex = idx
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            scope.launch { pagerState.scrollToPage(idx) }
                                                        },
                                                        onHorizontalDrag = { change, _ ->
                                                            change.consume()
                                                            val frac = (change.position.x / tabWidthPx - 0.5f).coerceIn(0f, maxIndexFloat)
                                                            scrubFraction = frac
                                                            val idx = frac.roundToInt().coerceIn(0, tabs.lastIndex)
                                                            if (idx != lastScrubIndex) {
                                                                lastScrubIndex = idx
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                scope.launch { pagerState.scrollToPage(idx) }
                                                            }
                                                        },
                                                        onDragEnd = {
                                                            val idx = scrubFraction.roundToInt().coerceIn(0, tabs.lastIndex)
                                                            isScrubbing = false
                                                            lastScrubIndex = -1
                                                            scope.launch { pagerState.animateScrollToPage(idx) }
                                                        },
                                                        onDragCancel = {
                                                            isScrubbing = false
                                                            lastScrubIndex = -1
                                                        }
                                                    )
                                                }
                                        ) {
                                            // Crisp minimal 2dp top accent indicator gliding at 120Hz
                                            if (overlayRoute == null) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(tabWidthDp)
                                                        .height(2.dp)
                                                        .graphicsLayer {
                                                            translationX = indicatorFraction * tabWidthPx
                                                        }
                                                        .padding(horizontal = 10.dp)
                                                        .background(
                                                            MaterialTheme.colorScheme.primary,
                                                            RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp)
                                                        )
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                val visualSelectedIndex = if (isScrubbing) {
                                                    scrubFraction.roundToInt().coerceIn(0, tabs.lastIndex)
                                                } else {
                                                    activeTabIndex
                                                }

                                                tabs.forEachIndexed { idx, tab ->
                                                    val selected = overlayRoute == null && visualSelectedIndex == idx
                                                    val interactionSource = remember(tab.route) { MutableInteractionSource() }
                                                    val tint = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                    Column(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clickable(
                                                                interactionSource = interactionSource,
                                                                indication = null
                                                            ) { navigateToTab(tab) }
                                                            .padding(vertical = 2.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        Icon(
                                                            tab.icon,
                                                            contentDescription = stringResource(tab.labelRes),
                                                            tint = tint,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(Modifier.height(2.dp))
                                                        Text(
                                                            text = stringResource(tab.labelRes),
                                                            fontSize = 8.5.sp,
                                                            lineHeight = 10.sp,
                                                            letterSpacing = (-0.2).sp,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis,
                                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = tint
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) { padding ->
                        Row(modifier = Modifier.padding(padding).fillMaxSize()) {
                            if (isLandscapeOrWide) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                                ) {
                                    NavigationRail(
                                        containerColor = Color.Transparent,
                                        modifier = Modifier.fillMaxHeight()
                                    ) {
                                        tabs.forEachIndexed { idx, tab ->
                                            val selected = overlayRoute == null && activeTabIndex == idx
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { navigateToTab(tab) },
                                                icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes), modifier = Modifier.size(18.dp)) },
                                                label = {
                                                    Text(
                                                        stringResource(tab.labelRes),
                                                        maxLines = 1,
                                                        fontSize = 9.sp,
                                                        softWrap = false
                                                    )
                                                },
                                                colors = NavigationRailItemDefaults.colors(
                                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                // Swipeable 7-tab HorizontalPager
                                HorizontalPager(
                                    state = pagerState,
                                    beyondViewportPageCount = 1,
                                    userScrollEnabled = overlayRoute == null,
                                    modifier = Modifier.fillMaxSize()
                                ) { page ->
                                    when (tabs[page]) {
                                        NavTab.Home -> HomeScreen(
                                            vm = viewModel,
                                            onNavigateVersions = { navigateToTab(NavTab.Versions) },
                                            onNavigateServers = { overlayRoute = "servers" },
                                            onNavigateVoice = { navigateToTab(NavTab.Voice) },
                                            onNavigateSettings = { navigateToTab(NavTab.Settings) },
                                            onNavigatePerformance = { overlayRoute = "performance" },
                                            onNavigateWorlds = { overlayRoute = "worlds" },
                                            onNavigateScreenshots = { overlayRoute = "screenshots" },
                                            onNavigateHistory = { overlayRoute = "history" },
                                            onNavigateControls = { overlayRoute = "controls" },
                                            onNavigateForge = { navigateToTab(NavTab.Forge) },
                                            onNavigatePlugins = { navigateToTab(NavTab.Plugins) },
                                            onNavigateAppearance = { overlayRoute = "appearance" },
                                            onNavigateHudEditor = { overlayRoute = "hud_editor" }
                                        )
                                        NavTab.Versions -> VersionsScreen(
                                            vm = viewModel,
                                            onNavigateSettings = { navigateToTab(NavTab.Settings) },
                                            onNavigateWorlds = { overlayRoute = "worlds" },
                                            onNavigateHistory = { overlayRoute = "history" }
                                        )
                                        NavTab.Forge -> ForgeScreen(vm = viewModel)
                                        NavTab.Addons -> AddonsScreen(
                                            vm = viewModel,
                                            onNavigateForge = { navigateToTab(NavTab.Forge) }
                                        )
                                        NavTab.Plugins -> PluginsScreen(
                                            vm = viewModel,
                                            onOpenInGameControls = { overlayRoute = "hud_editor" }
                                        )
                                        NavTab.Voice -> VoiceAndSocialScreen(vm = viewModel)
                                        NavTab.Settings -> SettingsScreen(
                                            vm = viewModel,
                                            onNavigatePerformance = { overlayRoute = "performance" },
                                            onNavigateServers = { overlayRoute = "servers" },
                                            onNavigateScreenshots = { overlayRoute = "screenshots" },
                                            onNavigateWorlds = { overlayRoute = "worlds" },
                                            onNavigateHistory = { overlayRoute = "history" },
                                            onNavigateAppearance = { overlayRoute = "appearance" },
                                            onNavigateHudEditor = { overlayRoute = "hud_editor" }
                                        )
                                    }
                                }

                                // Secondary overlay routes (isolated from pager swipe gestures)
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = overlayRoute != null,
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.background)
                                    ) {
                                        when (overlayRoute) {
                                            "appearance" -> AppearanceScreen(
                                                vm = viewModel,
                                                onBack = { overlayRoute = null },
                                                onOpenHudEditor = { overlayRoute = "hud_editor" }
                                            )
                                            "hud_editor" -> HudEditorScreen(
                                                vm = viewModel,
                                                onBack = { overlayRoute = null }
                                            )
                                            "controls" -> InGameControlsScreen(vm = viewModel, onBack = { overlayRoute = null })
                                            "servers" -> Column(modifier = Modifier.fillMaxSize()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    IconButton(onClick = { overlayRoute = null }) {
                                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                                    }
                                                    Text(
                                                        text = stringResource(R.string.nav_servers),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                                    ServersScreen(vm = viewModel)
                                                }
                                            }
                                            "performance" -> PerformanceScreen(vm = viewModel, onBack = { overlayRoute = null })
                                            "worlds" -> WorldsManagerScreen(vm = viewModel, onBack = { overlayRoute = null })
                                            "screenshots" -> ScreenshotsScreen(vm = viewModel, onBack = { overlayRoute = null })
                                            "history" -> LaunchHistoryScreen(vm = viewModel, onBack = { overlayRoute = null })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                crashLog?.let { text ->
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissLaunchError() },
                        title = { Text("Diagnostic / Crash Report") },
                        text = {
                            LazyColumn(modifier = Modifier.fillMaxSize(0.55f)) {
                                item {
                                    Text(
                                        text = text,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(onClick = { viewModel.dismissLaunchError() }) {
                                Text(stringResource(R.string.close))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("BclCrashLog", text))
                                viewModel.emitMessage(getString(R.string.copied))
                            }) {
                                Text(stringResource(R.string.copy))
                            }
                        }
                    )
                }
            }
        }
    }

    private var lastResumeDiagMs: Long = 0L

    override fun onResume() {
        super.onResume()
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastResumeDiagMs > 3000L) {
            lastResumeDiagMs = now
            viewModel.checkPendingCrashReports()
        }
        viewModel.refreshAuthLog()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(launchErrorReceiver) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            val path = uri.toString().lowercase()
            val mime = intent.type?.lowercase().orEmpty()
            val isPlugin = path.endsWith(".bclplugin.json") || path.endsWith(".bclplugin")
            val isAddon = path.endsWith(".mcaddon") || path.endsWith(".mcpack") || path.endsWith(".mcworld")
            val isApkBundle = mime == "application/vnd.android.package-archive" ||
                path.endsWith(".apks") || path.endsWith(".xapk") || path.endsWith(".apkm") || path.endsWith(".apk")
            if (isPlugin) {
                viewModel.importPluginFromUri(uri)
            } else if (isApkBundle) {
                viewModel.importApkInstance(uri)
            } else if (isAddon || uri.scheme == "content") {
                viewModel.importAddon(uri)
            }
        }
    }
}
