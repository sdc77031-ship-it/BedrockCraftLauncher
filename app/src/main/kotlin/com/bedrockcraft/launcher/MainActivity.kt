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
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.bedrockcraft.launcher.core.model.PluginPermission
import com.bedrockcraft.launcher.feature.versions.MinecraftHostActivity
import com.bedrockcraft.launcher.ui.screens.AddonsScreen
import com.bedrockcraft.launcher.ui.screens.ForgeScreen
import com.bedrockcraft.launcher.ui.screens.HomeScreen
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
import com.bedrockcraft.launcher.ui.theme.liquidGlass
import com.bedrockcraft.launcher.ui.theme.liquidGlassPill
import com.bedrockcraft.launcher.core.model.AppThemeMode
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.unit.sp

sealed class NavTab(val route: String, val labelRes: Int, val icon: ImageVector) {
    data object Home : NavTab("home", R.string.nav_home, Icons.Rounded.Home)
    data object Versions : NavTab("versions", R.string.nav_versions_short, Icons.Rounded.Memory)
    data object Forge : NavTab("forge", R.string.nav_forge, Icons.Rounded.AutoAwesome)
    data object Addons : NavTab("addons", R.string.nav_addons, Icons.Rounded.Extension)
    data object Plugins : NavTab("plugins", R.string.nav_plugins, Icons.Rounded.Widgets)
    data object Voice : NavTab("voice", R.string.nav_voice_short, Icons.Rounded.Mic)
    data object Settings : NavTab("settings", R.string.nav_settings_short, Icons.Rounded.Settings)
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

            val activeCustomTheme = remember(activeThemeId, customThemes, installedPlugins) {
                val id = activeThemeId ?: return@remember null
                customThemes.firstOrNull { it.id == id }
                    ?: installedPlugins.firstOrNull {
                        it.enabled && it.isCompatible &&
                            it.grantedPermissions.contains(PluginPermission.THEME_OVERRIDE) &&
                            it.manifest.themeTokens?.id == id
                    }?.manifest?.themeTokens
            }

            val navController = rememberNavController()
            val snackbarHostState = remember { SnackbarHostState() }
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route ?: NavTab.Home.route
            val config = LocalConfiguration.current
            val isLandscapeOrWide = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenWidthDp >= 600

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

            LaunchedEffect(Unit) {
                viewModel.toastEvents.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            val navigateToTab: (NavTab) -> Unit = remember(navController) {
                { tab ->
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }

            BedrockCraftTheme(themeMode = settings.themeMode, customTheme = activeCustomTheme) {
                val isDarkUi = activeCustomTheme?.isDark ?: when (settings.themeMode) {
                    AppThemeMode.DARK -> true
                    AppThemeMode.LIGHT -> false
                    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                }
                val glassCapsuleShape = remember { RoundedCornerShape(24.dp) }
                val glassPillShape = remember { RoundedCornerShape(16.dp) }
                val crashLog by viewModel.lastLaunchError.collectAsStateWithLifecycle()
                Scaffold(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!isLandscapeOrWide) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(androidx.compose.ui.graphics.Color.Transparent)
                                    .navigationBarsPadding()
                                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp, top = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlass(
                                            shape = glassCapsuleShape,
                                            isDark = isDarkUi,
                                            accent = MaterialTheme.colorScheme.primary,
                                            surfaceTint = MaterialTheme.colorScheme.surface,
                                            elevation = 16.dp,
                                            alphaBase = if (isDarkUi) 0.78f else 0.86f
                                        )
                                        .padding(horizontal = 4.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    tabs.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        val interactionSource = remember(tab.route) { MutableInteractionSource() }
                                        val tint = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(
                                                    if (selected) {
                                                        Modifier.liquidGlassPill(
                                                            shape = glassPillShape,
                                                            isDark = isDarkUi,
                                                            accent = MaterialTheme.colorScheme.primary
                                                        )
                                                    } else Modifier
                                                )
                                                .clickable(
                                                    interactionSource = interactionSource,
                                                    indication = null
                                                ) { navigateToTab(tab) }
                                                .padding(vertical = 6.dp, horizontal = 1.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                tab.icon,
                                                contentDescription = stringResource(tab.labelRes),
                                                tint = tint,
                                                modifier = Modifier.size(19.dp)
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = stringResource(tab.labelRes),
                                                fontSize = 9.sp,
                                                lineHeight = 11.sp,
                                                letterSpacing = (-0.25).sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = tint
                                            )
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
                                    .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                                    .liquidGlass(
                                        shape = glassCapsuleShape,
                                        isDark = isDarkUi,
                                        accent = MaterialTheme.colorScheme.primary,
                                        surfaceTint = MaterialTheme.colorScheme.surface,
                                        elevation = 12.dp,
                                        alphaBase = if (isDarkUi) 0.78f else 0.86f
                                    )
                            ) {
                                NavigationRail(
                                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                                    modifier = Modifier.fillMaxHeight()
                                ) {
                                    tabs.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateToTab(tab) },
                                            icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes), modifier = Modifier.size(19.dp)) },
                                            label = {
                                                Text(
                                                    stringResource(tab.labelRes),
                                                    maxLines = 1,
                                                    fontSize = 9.5.sp,
                                                    softWrap = false
                                                )
                                            },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkUi) 0.24f else 0.16f)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            NavHost(
                                navController = navController,
                                startDestination = NavTab.Home.route,
                                enterTransition = { androidx.compose.animation.EnterTransition.None },
                                exitTransition = { androidx.compose.animation.ExitTransition.None },
                                popEnterTransition = { androidx.compose.animation.EnterTransition.None },
                                popExitTransition = { androidx.compose.animation.ExitTransition.None }
                            ) {
                                composable(NavTab.Home.route) {
                                    HomeScreen(
                                        vm = viewModel,
                                        onNavigateVersions = { navigateToTab(NavTab.Versions) },
                                        onNavigateServers = { navController.navigate("servers") },
                                        onNavigateVoice = { navigateToTab(NavTab.Voice) },
                                        onNavigateSettings = { navigateToTab(NavTab.Settings) },
                                        onNavigatePerformance = { navController.navigate("performance") },
                                        onNavigateWorlds = { navController.navigate("worlds") },
                                        onNavigateScreenshots = { navController.navigate("screenshots") },
                                        onNavigateHistory = { navController.navigate("history") },
                                        onNavigateControls = { navController.navigate("controls") },
                                        onNavigateForge = { navigateToTab(NavTab.Forge) },
                                        onNavigatePlugins = { navigateToTab(NavTab.Plugins) }
                                    )
                                }
                                composable(NavTab.Versions.route) {
                                    VersionsScreen(
                                        vm = viewModel,
                                        onNavigateSettings = { navigateToTab(NavTab.Settings) },
                                        onNavigateWorlds = { navController.navigate("worlds") },
                                        onNavigateHistory = { navController.navigate("history") }
                                    )
                                }
                                composable(NavTab.Forge.route) {
                                    ForgeScreen(vm = viewModel)
                                }
                                composable(NavTab.Addons.route) {
                                    AddonsScreen(
                                        vm = viewModel,
                                        onNavigateForge = { navigateToTab(NavTab.Forge) }
                                    )
                                }
                                composable(NavTab.Plugins.route) {
                                    PluginsScreen(
                                        vm = viewModel,
                                        onOpenInGameControls = { navController.navigate("controls") }
                                    )
                                }
                                composable(NavTab.Voice.route) {
                                    VoiceAndSocialScreen(vm = viewModel)
                                }
                                composable(NavTab.Settings.route) {
                                    SettingsScreen(
                                        vm = viewModel,
                                        onNavigatePerformance = { navController.navigate("performance") },
                                        onNavigateServers = { navController.navigate("servers") },
                                        onNavigateScreenshots = { navController.navigate("screenshots") },
                                        onNavigateWorlds = { navController.navigate("worlds") },
                                        onNavigateHistory = { navController.navigate("history") }
                                    )
                                }
                                composable("controls") {
                                    InGameControlsScreen(vm = viewModel, onBack = { navController.popBackStack() })
                                }
                                composable("servers") {
                                    ServersScreen(vm = viewModel)
                                }
                                composable("performance") {
                                    PerformanceScreen(vm = viewModel, onBack = { navController.popBackStack() })
                                }
                                composable("worlds") {
                                    WorldsManagerScreen(vm = viewModel, onBack = { navController.popBackStack() })
                                }
                                composable("screenshots") {
                                    ScreenshotsScreen(vm = viewModel, onBack = { navController.popBackStack() })
                                }
                                composable("history") {
                                    LaunchHistoryScreen(vm = viewModel, onBack = { navController.popBackStack() })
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
