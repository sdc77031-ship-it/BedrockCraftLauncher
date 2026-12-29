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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.bedrockcraft.launcher.ui.components.ClientIconButton
import com.bedrockcraft.launcher.ui.components.CustomBackgroundLayer
import com.bedrockcraft.launcher.ui.screens.AddonsScreen
import com.bedrockcraft.launcher.ui.screens.AppearanceScreen
import com.bedrockcraft.launcher.ui.screens.DiagnosticsAndToolsScreen
import com.bedrockcraft.launcher.ui.screens.ForgeScreen
import com.bedrockcraft.launcher.ui.screens.HomeScreen
import com.bedrockcraft.launcher.ui.screens.HudEditorScreen
import com.bedrockcraft.launcher.ui.screens.InGameControlsScreen
import com.bedrockcraft.launcher.ui.screens.LaunchHistoryScreen
import com.bedrockcraft.launcher.ui.screens.PerformanceScreen
import com.bedrockcraft.launcher.ui.screens.PluginsScreen
import com.bedrockcraft.launcher.ui.screens.QuickLaunchScreen
import com.bedrockcraft.launcher.ui.screens.ScreenshotsScreen
import com.bedrockcraft.launcher.ui.screens.ServersScreen
import com.bedrockcraft.launcher.ui.screens.SettingsScreen
import com.bedrockcraft.launcher.ui.screens.VersionsScreen
import com.bedrockcraft.launcher.ui.screens.VirtualKeysScreen
import com.bedrockcraft.launcher.ui.screens.VoiceAndSocialScreen
import com.bedrockcraft.launcher.ui.screens.WorldsManagerScreen
import com.bedrockcraft.launcher.ui.screens.XboxAccountsScreen
import com.bedrockcraft.launcher.ui.theme.BedrockColors
import com.bedrockcraft.launcher.ui.theme.BedrockCraftTheme
import kotlinx.coroutines.launch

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
            val profile by viewModel.userProfile.collectAsStateWithLifecycle()
            val unreadCount by viewModel.unreadNotifications.collectAsStateWithLifecycle()
            val activeThemeId by viewModel.activeThemeId.collectAsStateWithLifecycle()
            val customThemes by viewModel.customThemes.collectAsStateWithLifecycle()
            val installedPlugins by viewModel.installedPlugins.collectAsStateWithLifecycle()
            val pluginSafeMode by viewModel.pluginSafeMode.collectAsStateWithLifecycle()
            val appearanceProfiles by viewModel.appearanceProfiles.collectAsStateWithLifecycle()

            val activeProfile = remember(appearanceProfiles) {
                appearanceProfiles.firstOrNull { it.isActive }
                    ?: appearanceProfiles.firstOrNull()
                    ?: AppearanceStore.presetMinimal()
            }

            val activeCustomTheme = remember(activeThemeId, customThemes, installedPlugins, pluginSafeMode) {
                val id = activeThemeId ?: return@remember null
                customThemes.firstOrNull { it.id == id }
                    ?: if (!pluginSafeMode) {
                        installedPlugins.firstOrNull {
                            it.enabled && !it.safeModeDisabled && it.isCompatible &&
                                it.grantedPermissions.contains(PluginPermission.THEME_OVERRIDE) &&
                                it.manifest.themeTokens?.id == id
                        }?.manifest?.themeTokens
                    } else null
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
            val isWide = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 600

            LaunchedEffect(Unit) {
                viewModel.toastEvents.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            BackHandler(enabled = overlayRoute != null || pagerState.currentPage != 0) {
                if (overlayRoute != null) overlayRoute = null
                else scope.launch { pagerState.animateScrollToPage(0) }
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
                val sidebarBg = (if (isDarkUi) BedrockColors.DarkSidebar else BedrockColors.LightSidebar).copy(alpha = 0.94f)
                val headerBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                val crashLog by viewModel.lastLaunchError.collectAsStateWithLifecycle()
                val activeTabIndex = pagerState.currentPage
                val currentTab = tabs[activeTabIndex]
                val activeBgConfig = remember(activeProfile, currentTab) {
                    activeProfile.resolveBackground(currentTab.bgTarget)
                }
                val playMainBgVideo = overlayRoute != "appearance" && overlayRoute != "hud_editor"

                Box(modifier = Modifier.fillMaxSize()) {
                    // User photo/video background flows seamlessly behind the workspace
                    CustomBackgroundLayer(
                        config = activeBgConfig,
                        playVideo = playMainBgVideo,
                        fallbackColor = MaterialTheme.colorScheme.background
                    )

                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(snackbarHostState) }
                    ) { _ ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                        ) {
                            // LEFT COMPACT NAVIGATION SIDEBAR (Prism / Modrinth / desktop client style)
                            val railWidth = if (isWide) 142.dp else 46.dp
                            val itemHeightDp = 40
                            val itemHeightPx = with(LocalDensity.current) { itemHeightDp.dp.toPx() }.coerceAtLeast(1f)
                            var lastDragIdx by remember { mutableIntStateOf(-1) }

                            Column(
                                modifier = Modifier
                                    .width(railWidth)
                                    .fillMaxHeight()
                                    .background(sidebarBg)
                            ) {
                                // Small client monogram mark (38dp aligned with top header bar)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                        .padding(horizontal = if (isWide) 10.dp else 0.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = if (isWide) Arrangement.Start else Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("B", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                    if (isWide) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Кукурузный Лаунчер",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

                                // Nav items with vertical drag-to-scrub gesture
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .pointerInput(tabs.size, itemHeightPx) {
                                            detectVerticalDragGestures(
                                                onDragStart = { offset ->
                                                    val idx = (offset.y / itemHeightPx).toInt().coerceIn(0, tabs.lastIndex)
                                                    lastDragIdx = idx
                                                    overlayRoute = null
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    scope.launch { pagerState.scrollToPage(idx) }
                                                },
                                                onVerticalDrag = { change, _ ->
                                                    change.consume()
                                                    val idx = (change.position.y / itemHeightPx).toInt().coerceIn(0, tabs.lastIndex)
                                                    if (idx != lastDragIdx) {
                                                        lastDragIdx = idx
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        scope.launch { pagerState.scrollToPage(idx) }
                                                    }
                                                },
                                                onDragEnd = { lastDragIdx = -1 },
                                                onDragCancel = { lastDragIdx = -1 }
                                            )
                                        }
                                ) {
                                    tabs.forEachIndexed { idx, tab ->
                                        val selected = overlayRoute == null && activeTabIndex == idx
                                        val interaction = remember(tab.route) { MutableInteractionSource() }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(itemHeightDp.dp)
                                                .background(
                                                    if (selected) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
                                                    else Color.Transparent
                                                )
                                                .clickable(interactionSource = interaction, indication = null) {
                                                    navigateToTab(tab)
                                                },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // Crisp 2.5dp vertical active indicator bar on left edge
                                            Box(
                                                modifier = Modifier
                                                    .width(2.5.dp)
                                                    .height(22.dp)
                                                    .background(
                                                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                                    )
                                            )
                                            Box(
                                                modifier = Modifier.weight(1f).padding(horizontal = if (isWide) 8.dp else 0.dp),
                                                contentAlignment = if (isWide) Alignment.CenterStart else Alignment.Center
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                                ) {
                                                    Icon(
                                                        tab.icon,
                                                        contentDescription = stringResource(tab.labelRes),
                                                        tint = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    if (isWide) {
                                                        Text(
                                                            text = stringResource(tab.labelRes),
                                                            fontSize = 12.sp,
                                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Bottom pinned utility shortcuts (Appearance + HUD Editor)
                                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    SidebarToolButton(
                                        icon = Icons.Rounded.Wallpaper,
                                        label = "Theme",
                                        isWide = isWide,
                                        selected = overlayRoute == "appearance",
                                        onClick = { overlayRoute = "appearance" }
                                    )
                                    SidebarToolButton(
                                        icon = Icons.Rounded.DashboardCustomize,
                                        label = "HUD",
                                        isWide = isWide,
                                        selected = overlayRoute == "hud_editor",
                                        onClick = { overlayRoute = "hud_editor" }
                                    )
                                }
                            }

                            VerticalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

                            // RIGHT MAIN WORKSPACE (Slim top bar + main content)
                            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                // Slim 38dp workspace header with small user profile
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                        .background(headerBg)
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        if (overlayRoute != null) {
                                            ClientIconButton(
                                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                                contentDescription = "Back",
                                                onClick = { overlayRoute = null },
                                                sizeDp = 26
                                            )
                                            Spacer(Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = when (overlayRoute) {
                                                "appearance" -> "Appearance & Backgrounds"
                                                "hud_editor" -> "HUD Editor"
                                                "controls" -> "In-Game Overlay"
                                                "servers" -> stringResource(R.string.nav_servers)
                                                "performance" -> stringResource(R.string.perf_title)
                                                "worlds" -> stringResource(R.string.worlds_title)
                                                "quick_launch" -> "Quick Launch (minecraft://)"
                                                "xbox_accounts" -> "Xbox Accounts"
                                                "virtual_keys" -> "Virtual Keycaps (In-Game)"
                                                "diagnostics" -> "Diagnostics & Tools"
                                                "screenshots" -> stringResource(R.string.screenshots_title)
                                                "history" -> stringResource(R.string.history_title)
                                                else -> stringResource(currentTab.labelRes)
                                            },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (unreadCount > 0) {
                                            ClientIconButton(
                                                icon = Icons.Rounded.Notifications,
                                                contentDescription = "Notifications",
                                                tint = MaterialTheme.colorScheme.primary,
                                                onClick = { navigateToTab(NavTab.Home) },
                                                sizeDp = 26
                                            )
                                        }
                                        // Compact user profile badge at top — opens Xbox Multi-Account Manager
                                        Row(
                                            modifier = Modifier
                                                .height(24.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                                .border(0.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                                                .clickable { overlayRoute = "xbox_accounts" }
                                                .padding(horizontal = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    profile.displayName.take(1).uppercase(),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                            Text(
                                                text = profile.gamertag.ifBlank { profile.displayName },
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)

                                // Center Workspace Content
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                                onNavigateHudEditor = { overlayRoute = "hud_editor" },
                                                onNavigateQuickLaunch = { overlayRoute = "quick_launch" },
                                                onNavigateXboxAccounts = { overlayRoute = "xbox_accounts" },
                                                onNavigateVirtualKeys = { overlayRoute = "virtual_keys" },
                                                onNavigateDiagnostics = { overlayRoute = "diagnostics" }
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

                                    // Secondary overlay routes inside workspace (keeps left sidebar accessible!)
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
                                                "servers" -> ServersScreen(vm = viewModel)
                                                "performance" -> PerformanceScreen(vm = viewModel, onBack = { overlayRoute = null })
                                                "worlds" -> WorldsManagerScreen(vm = viewModel, onBack = { overlayRoute = null })
                                                "quick_launch" -> QuickLaunchScreen(vm = viewModel, onBack = { overlayRoute = null })
                                                "xbox_accounts" -> XboxAccountsScreen(vm = viewModel, onBack = { overlayRoute = null })
                                                "virtual_keys" -> VirtualKeysScreen(vm = viewModel, onBack = { overlayRoute = null })
                                                "diagnostics" -> DiagnosticsAndToolsScreen(vm = viewModel, onBack = { overlayRoute = null })
                                                "screenshots" -> ScreenshotsScreen(vm = viewModel, onBack = { overlayRoute = null })
                                                "history" -> LaunchHistoryScreen(vm = viewModel, onBack = { overlayRoute = null })
                                            }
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
            if (uri.scheme.equals("minecraft", ignoreCase = true)) {
                viewModel.emitMessage("Received Quick Launch URI: ${uri.toString().take(80)}")
                return
            }
            val path = uri.toString().lowercase()
            val mime = intent.type?.lowercase().orEmpty()
            val isPlugin = path.endsWith(".cornplug") || path.endsWith(".bclplugin.json") || path.endsWith(".bclplugin")
            val isModpack = path.endsWith(".mcmodpack")
            val isAddon = path.endsWith(".mcaddon") || path.endsWith(".mcpack") || path.endsWith(".mcworld")
            val isApkBundle = mime == "application/vnd.android.package-archive" ||
                path.endsWith(".apks") || path.endsWith(".xapk") || path.endsWith(".apkm") || path.endsWith(".apk")
            if (isPlugin) {
                viewModel.importPluginFromUri(uri)
            } else if (isModpack) {
                val target = viewModel.instances.value.firstOrNull { it.isPrimary } ?: viewModel.instances.value.firstOrNull()
                if (target != null) {
                    viewModel.importMcModpack(target.id, uri, overwriteOptions = true)
                } else {
                    viewModel.emitMessage("Import a Minecraft instance before importing .mcmodpack")
                }
            } else if (isApkBundle) {
                viewModel.importApkInstance(uri)
            } else if (isAddon || uri.scheme == "content") {
                viewModel.importAddon(uri)
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun SidebarToolButton(
    icon: ImageVector,
    label: String,
    isWide: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = if (isWide) 11.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (isWide) Arrangement.Start else Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        if (isWide) {
            Spacer(Modifier.width(9.dp))
            Text(label, fontSize = 11.5.sp, color = tint, maxLines = 1)
        }
    }
}
