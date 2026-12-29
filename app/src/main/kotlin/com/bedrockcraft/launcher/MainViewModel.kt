package com.bedrockcraft.launcher

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bedrockcraft.launcher.core.common.CrashLogStore
import com.bedrockcraft.launcher.core.common.LocaleHelper
import com.bedrockcraft.launcher.core.common.PermissionHelper
import com.bedrockcraft.launcher.core.common.PermissionStatusSnapshot
import com.bedrockcraft.launcher.core.model.AddonItem
import com.bedrockcraft.launcher.core.model.AppLanguage
import com.bedrockcraft.launcher.core.model.DirectMessage
import com.bedrockcraft.launcher.core.model.GameInstance
import com.bedrockcraft.launcher.core.model.InstalledMinecraftVersion
import com.bedrockcraft.launcher.core.model.InstanceOptions
import com.bedrockcraft.launcher.core.model.LauncherSettings
import com.bedrockcraft.launcher.core.model.ServerEntry
import com.bedrockcraft.launcher.core.model.UserProfile
import com.bedrockcraft.launcher.core.model.WorldBackupEntry
import com.bedrockcraft.launcher.core.model.WorldEntry
import com.bedrockcraft.launcher.feature.launcher.MinecraftLauncherBridge
import com.bedrockcraft.launcher.feature.settings.CacheManager
import com.bedrockcraft.launcher.feature.voice.VoiceForegroundService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BedrockCraftApp
    private val container = app.container

    val settings: StateFlow<LauncherSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings())

    val userProfile: StateFlow<UserProfile> = container.settingsRepository.userProfileFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserProfile())

    // Multi-Version Instance Engine
    val instances = container.versionsRepository.instances
    val licenseStatus = container.versionsRepository.licenseStatus
    val importProgress = container.versionsRepository.importProgress

    val news = container.newsRepository.cachedNews
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val servers = container.serversRepository.servers
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val recentServers = container.serversRepository.recentServers
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val pingStatuses = container.serversRepository.pingStatuses

    val addons = container.addonsRepository.addons
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val voiceState = container.voiceEngine.state
    val rooms = container.socialRepository.rooms
    val groups = container.socialRepository.groups
    val serverOnline = container.socialRepository.serverOnline
    val serverBridgeActive = container.socialRepository.serverBridgeActive

    val friends = container.socialRepository.friends
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val notifications = container.socialRepository.notifications
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val unreadNotifications = container.socialRepository.unreadCount
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    private val _installedVersions = MutableStateFlow<List<InstalledMinecraftVersion>>(emptyList())
    val installedVersions: StateFlow<List<InstalledMinecraftVersion>> = _installedVersions.asStateFlow()

    private val _selectedPackage = MutableStateFlow<String?>(null)
    val selectedPackage: StateFlow<String?> = _selectedPackage.asStateFlow()

    private val _lastLaunchError = MutableStateFlow<String?>(null)
    val lastLaunchError: StateFlow<String?> = _lastLaunchError.asStateFlow()

    private val _newsRefreshing = MutableStateFlow(false)
    val newsRefreshing: StateFlow<Boolean> = _newsRefreshing.asStateFlow()

    private val _newsOffline = MutableStateFlow(false)
    val newsOffline: StateFlow<Boolean> = _newsOffline.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionHelper.snapshot(app))
    val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()

    // Stage 2: Launch history, performance profiles, system monitor, screenshots, updates
    private val _launchHistory = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.LaunchHistoryEntry>>(emptyList())
    val launchHistory: StateFlow<List<com.bedrockcraft.launcher.core.model.LaunchHistoryEntry>> = _launchHistory.asStateFlow()

    private val _perfProfiles = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.PerformanceProfile>>(emptyList())
    val perfProfiles: StateFlow<List<com.bedrockcraft.launcher.core.model.PerformanceProfile>> = _perfProfiles.asStateFlow()

    private val _systemMetrics = MutableStateFlow(com.bedrockcraft.launcher.core.model.SystemMetricsSnapshot())
    val systemMetrics: StateFlow<com.bedrockcraft.launcher.core.model.SystemMetricsSnapshot> = _systemMetrics.asStateFlow()

    private val _screenshots = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.ScreenshotEntry>>(emptyList())
    val screenshots: StateFlow<List<com.bedrockcraft.launcher.core.model.ScreenshotEntry>> = _screenshots.asStateFlow()

    private val _updateResult = MutableStateFlow<com.bedrockcraft.launcher.core.model.UpdateCheckResult>(
        com.bedrockcraft.launcher.core.model.UpdateCheckResult.Idle
    )
    val updateResult: StateFlow<com.bedrockcraft.launcher.core.model.UpdateCheckResult> = _updateResult.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _authLog = MutableStateFlow("")
    val authLog: StateFlow<String> = _authLog.asStateFlow()

    private val _mcAuthLogcat = MutableStateFlow("")
    val mcAuthLogcat: StateFlow<String> = _mcAuthLogcat.asStateFlow()

    // Stage 3: Forge Catalog & Resource Pack Manager
    private val _forgeItems = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.ForgeItem>>(emptyList())
    val forgeItems: StateFlow<List<com.bedrockcraft.launcher.core.model.ForgeItem>> = _forgeItems.asStateFlow()

    val forgeFavorites: StateFlow<List<String>> = container.forgeCatalogRepository.favoriteIds
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _forgeRefreshing = MutableStateFlow(false)
    val forgeRefreshing: StateFlow<Boolean> = _forgeRefreshing.asStateFlow()

    private val _forgeDownloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val forgeDownloadProgress: StateFlow<Map<String, Float>> = _forgeDownloadProgress.asStateFlow()

    private val _customForgeFeedUrl = MutableStateFlow("")
    val customForgeFeedUrl: StateFlow<String> = _customForgeFeedUrl.asStateFlow()

    private val _customGithubRepos = MutableStateFlow<List<String>>(emptyList())
    val customGithubRepos: StateFlow<List<String>> = _customGithubRepos.asStateFlow()

    private val _forgeSearchItems = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.ForgeItem>>(emptyList())
    val forgeSearchItems: StateFlow<List<com.bedrockcraft.launcher.core.model.ForgeItem>> = _forgeSearchItems.asStateFlow()

    private val _forgeSearching = MutableStateFlow(false)
    val forgeSearching: StateFlow<Boolean> = _forgeSearching.asStateFlow()

    // Stage 3: In-Game Menu, Custom Buttons, Custom HUD & Profiles
    private val _controlProfiles = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.ControlProfile>>(emptyList())
    val controlProfiles: StateFlow<List<com.bedrockcraft.launcher.core.model.ControlProfile>> = _controlProfiles.asStateFlow()

    // Stage 3: Safe Declarative Plugins & Custom Themes
    private val _installedPlugins = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.InstalledPlugin>>(emptyList())
    val installedPlugins: StateFlow<List<com.bedrockcraft.launcher.core.model.InstalledPlugin>> = _installedPlugins.asStateFlow()

    private val _customThemes = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.CustomThemeTokens>>(emptyList())
    val customThemes: StateFlow<List<com.bedrockcraft.launcher.core.model.CustomThemeTokens>> = _customThemes.asStateFlow()

    private val _activeThemeId = MutableStateFlow<String?>(null)
    val activeThemeId: StateFlow<String?> = _activeThemeId.asStateFlow()

    private val _pluginSafeMode = MutableStateFlow(false)
    val pluginSafeMode: StateFlow<Boolean> = _pluginSafeMode.asStateFlow()

    private val _pluginErrorLog = MutableStateFlow("")
    val pluginErrorLog: StateFlow<String> = _pluginErrorLog.asStateFlow()

    // Single-threaded dispatcher prevents concurrent .tmp write races on rapid slider drags
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val storageDispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1)

    // Stage 4: Custom Backgrounds, Video Backgrounds, Custom HUD Editor & Appearance Profiles
    private val _appearanceProfiles = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.AppearanceProfile>>(emptyList())
    val appearanceProfiles: StateFlow<List<com.bedrockcraft.launcher.core.model.AppearanceProfile>> = _appearanceProfiles.asStateFlow()

    val pluginCatalog: List<com.bedrockcraft.launcher.core.model.PluginCatalogItem> =
        com.bedrockcraft.launcher.core.common.PluginStore.builtinCatalog()

    init {
        checkPendingCrashReports()
        rescanMinecraftVersions()
        reloadInstances()
        refreshCacheSize()
        refreshNews()
        refreshLaunchHistory()
        refreshPerfProfiles()
        refreshSystemMetrics()
        refreshAuthLog()
        loadStage3State()
        viewModelScope.launch { container.serversRepository.seedDefaultsIfEmpty() }
        viewModelScope.launch { container.socialRepository.refreshAll() }
    }

    fun checkPendingCrashReports() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            CrashLogStore.collectPendingReport(app)?.let { report ->
                _lastLaunchError.value = report
            }
        }
    }

    fun refreshAuthLog() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _authLog.value = com.microsoft.xal.logging.XalAuthDiagnostics.readAll(app)
            _mcAuthLogcat.value = CrashLogStore.readOwnAuthLogcat().orEmpty()
        }
    }

    fun clearAuthLog() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.microsoft.xal.logging.XalAuthDiagnostics.clear(app)
            _authLog.value = ""
        }
    }

    fun emitMessage(msg: String) {
        _toastEvents.tryEmit(msg)
    }

    fun reportLaunchFailure(reason: String) {
        _lastLaunchError.value = reason
    }

    fun dismissLaunchError() {
        _lastLaunchError.value = null
        CrashLogStore.clearAll(app)
    }

    fun refreshPermissions() {
        _permissions.value = PermissionHelper.snapshot(app)
    }

    fun refreshCacheSize() {
        viewModelScope.launch { _cacheSizeBytes.value = CacheManager.calculateCacheSizeBytes(app) }
    }

    fun clearCache() {
        viewModelScope.launch {
            val freed = CacheManager.clearCache(app)
            _cacheSizeBytes.value = CacheManager.calculateCacheSizeBytes(app)
            emitMessage("Cache cleared (${freed / 1024} KB)")
        }
    }

    // ---- Multi-Version Instances ----
    fun reloadInstances() {
        viewModelScope.launch { container.versionsRepository.reload() }
    }

    fun primaryInstance(): GameInstance? =
        instances.value.firstOrNull { it.isPrimary } ?: instances.value.firstOrNull()

    fun importApkInstance(uri: Uri) {
        viewModelScope.launch {
            container.versionsRepository.importApk(uri)
                .onSuccess { emitMessage("Imported ${it.displayName} (v${it.versionName})") }
                .onFailure { reportLaunchFailure(it.localizedMessage ?: "APK import failed") }
        }
    }

    fun importInstalledAsInstance() {
        viewModelScope.launch {
            container.versionsRepository.importInstalledMinecraft()
                .onSuccess { emitMessage("Snapshot created: ${it.displayName}") }
                .onFailure { reportLaunchFailure(it.localizedMessage ?: "Import failed") }
        }
    }

    fun setPrimaryInstance(instanceId: String) {
        viewModelScope.launch { container.versionsRepository.setPrimary(instanceId) }
    }

    fun deleteInstance(instanceId: String) {
        viewModelScope.launch {
            container.versionsRepository.deleteInstance(instanceId)
            emitMessage("Instance deleted")
        }
    }

    fun launchInstance(instance: GameInstance) {
        if (instance.enableVoiceOverlay &&
            settings.value.autoStartOverlayOnLaunch &&
            voiceState.value.currentRoom != null &&
            PermissionHelper.snapshot(app).overlayGranted
        ) {
            VoiceForegroundService.setOverlay(app, true)
        }
        viewModelScope.launch {
            com.bedrockcraft.launcher.core.common.CrashLogStore.resetTrace(app)
            com.bedrockcraft.launcher.core.common.CrashLogStore.appendTrace(
                app,
                "main_launch instance=${instance.id} ver=${instance.versionName} loader=${instance.effectiveLoaderMode} render=${instance.effectiveRendererMode}"
            )
            val previousDir = container.versionsRepository.storage.readActiveNativeLibDir()
            val targetDir = container.versionsRepository.storage.runtimeNativeLibDir(instance.id).absolutePath

            // Pre-extract .so cache and update active_minecraft_lib_dir.txt BEFORE Zygote forks :minecraft
            container.versionsRepository.prepareActiveNamespace(instance)
                .onSuccess { dir ->
                    com.bedrockcraft.launcher.core.common.CrashLogStore.appendTrace(app, "main_prep_ok dir=$dir")
                }
                .onFailure { err ->
                    com.bedrockcraft.launcher.core.common.CrashLogStore.appendTrace(app, "main_prep_err=${err.message}")
                    emitMessage("Prep warning: ${err.localizedMessage ?: err.javaClass.simpleName}")
                }

            // If a stale :minecraft process is alive for a different instance, terminate only it
            if (previousDir != null && previousDir != targetDir) {
                var killed = false
                runCatching {
                    val am = app.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                    val mcProcName = "${app.packageName}:minecraft"
                    am?.runningAppProcesses
                        ?.firstOrNull { it.processName == mcProcName }
                        ?.let {
                            android.os.Process.killProcess(it.pid)
                            killed = true
                        }
                }
                if (killed) kotlinx.coroutines.delay(150)
            }

            runCatching {
                com.bedrockcraft.launcher.core.common.LaunchHistoryStore.recordLaunch(
                    context = app,
                    instanceId = instance.id,
                    displayName = instance.displayName,
                    versionName = instance.versionName,
                    loaderMode = instance.effectiveLoaderMode.name,
                    rendererMode = instance.effectiveRendererMode.name,
                    source = instance.source.name
                )
                refreshLaunchHistory()
                val intent = container.versionsRepository.buildLaunchIntent(instance)
                app.startActivity(intent)
            }.onFailure { err ->
                reportLaunchFailure("Unable to start MinecraftLaunchActivity: ${err.localizedMessage ?: err.javaClass.simpleName}")
            }
        }
    }

    fun updateInstanceProfile(instance: GameInstance, options: InstanceOptions) {
        viewModelScope.launch {
            container.versionsRepository.updateInstance(instance)
            container.versionsRepository.saveOptions(instance.id, options)
            emitMessage("Instance profile saved")
        }
    }

    fun loadInstanceOptions(instanceId: String): InstanceOptions =
        container.versionsRepository.loadOptions(instanceId)

    suspend fun loadInstanceLibraries(instance: GameInstance): List<com.bedrockcraft.launcher.core.model.NativeLibraryEntry> =
        container.versionsRepository.listInstanceLibraries(instance)

    fun isVulkanSupported(): Boolean =
        container.versionsRepository.isVulkanSupported()

    suspend fun loadInstanceWorlds(instanceId: String): List<WorldEntry> =
        container.versionsRepository.listWorlds(instanceId)

    suspend fun loadInstanceBackups(instanceId: String): List<WorldBackupEntry> =
        container.versionsRepository.listBackups(instanceId)

    fun backupWorld(instanceId: String, world: WorldEntry, onDone: () -> Unit) {
        viewModelScope.launch {
            container.versionsRepository.backupWorld(instanceId, world)
                .onSuccess { emitMessage("Backup created: ${it.fileName}"); onDone() }
                .onFailure { emitMessage(it.localizedMessage ?: "Backup failed") }
        }
    }

    fun restoreWorldBackup(instanceId: String, backup: WorldBackupEntry, onDone: () -> Unit) {
        viewModelScope.launch {
            container.versionsRepository.restoreBackup(instanceId, backup)
                .onSuccess { emitMessage("Restored world: ${it.worldName}"); onDone() }
                .onFailure { emitMessage(it.localizedMessage ?: "Restore failed") }
        }
    }

    fun deleteWorldBackup(backup: WorldBackupEntry, onDone: () -> Unit) {
        viewModelScope.launch {
            container.versionsRepository.deleteBackup(backup)
            onDone()
        }
    }

    // ---- Minecraft System Discovery ----
    fun rescanMinecraftVersions() {
        val detected = MinecraftLauncherBridge.detectInstalledVersions(app)
        _installedVersions.value = detected
        val pref = settings.value.preferredMinecraftPackage
        _selectedPackage.value = when {
            pref != "auto" && detected.any { it.packageName == pref } -> pref
            detected.isNotEmpty() -> detected.first().packageName
            else -> null
        }
        reloadInstances()
    }

    fun selectMinecraftPackage(pkg: String) {
        _selectedPackage.value = pkg
    }

    fun launchMinecraft() {
        // Strictly launch the selected/primary imported instance via our own host engine!
        val primary = primaryInstance()
        if (primary != null) {
            launchInstance(primary)
            return
        }
        reportLaunchFailure(
            "No Minecraft instance imported yet. Open the Versions tab and tap Import APK (or Import Installed) to create an isolated instance."
        )
    }

    fun openPlayStore() = MinecraftLauncherBridge.openPlayStoreListing(app)

    fun refreshNews() {
        viewModelScope.launch {
            _newsRefreshing.value = true
            val res = container.newsRepository.refresh()
            _newsOffline.value = res.isFailure
            _newsRefreshing.value = false
        }
    }

    // ---- Servers ----
    fun saveServer(entry: ServerEntry) {
        viewModelScope.launch {
            val id = container.serversRepository.addOrUpdate(entry)
            container.serversRepository.pingServer(entry.copy(id = id), settings.value.serverPingTimeoutMs)
        }
    }

    fun deleteServer(entry: ServerEntry) {
        viewModelScope.launch { container.serversRepository.delete(entry) }
    }

    fun toggleServerFavorite(entry: ServerEntry) {
        viewModelScope.launch { container.serversRepository.setFavorite(entry.id, !entry.isFavorite) }
    }

    fun pingServer(entry: ServerEntry) {
        viewModelScope.launch { container.serversRepository.pingServer(entry, settings.value.serverPingTimeoutMs) }
    }

    fun pingAllServers() {
        servers.value.forEach { s -> pingServer(s) }
    }

    fun connectToServer(entry: ServerEntry) {
        viewModelScope.launch { container.serversRepository.recordConnection(entry.id) }
        val res = MinecraftLauncherBridge.launchWithExternalServer(
            context = app,
            serverName = entry.name,
            host = entry.host,
            port = entry.port,
            preferredPackage = settings.value.preferredMinecraftPackage
        )
        when (res) {
            is MinecraftLauncherBridge.LaunchResult.Launched -> Unit
            is MinecraftLauncherBridge.LaunchResult.NotInstalled ->
                emitMessage(app.getString(R.string.minecraft_not_installed))
            is MinecraftLauncherBridge.LaunchResult.Failed -> emitMessage(res.reason)
        }
    }

    // ---- Addons ----
    fun importAddon(uri: Uri) {
        viewModelScope.launch {
            val res = container.addonsRepository.importFromUri(uri)
            res.onSuccess { emitMessage("Imported: ${it.name}") }
                .onFailure { emitMessage(it.localizedMessage ?: "Import failed") }
        }
    }

    fun toggleAddonEnabled(item: AddonItem) {
        viewModelScope.launch { container.addonsRepository.toggleEnabled(item.id, !item.isEnabled) }
    }

    fun deleteAddon(item: AddonItem) {
        viewModelScope.launch { container.addonsRepository.delete(item) }
    }

    fun openAddonInMinecraft(item: AddonItem) {
        container.addonsRepository.openInMinecraft(item, _selectedPackage.value)
            .onFailure { emitMessage(it.localizedMessage ?: "Unable to open in Minecraft") }
    }

    // ---- Voice & Social ----
    fun refreshVoiceAndSocial() {
        viewModelScope.launch {
            container.socialRepository.refreshAll()
                .onFailure { emitMessage("Voice server offline: ${it.localizedMessage ?: "unreachable"}") }
        }
    }

    fun testVoiceServer(url: String) {
        viewModelScope.launch {
            container.socialRepository.testServerHealth(url)
                .onSuccess { (ok, bridge) ->
                    val b = if (!bridge.isNullOrBlank()) " (Bridge: $bridge)" else ""
                    emitMessage(if (ok) "Server online$b" else "Server returned unhealthy status")
                }
                .onFailure { emitMessage("Connection failed: ${it.localizedMessage}") }
        }
    }

    fun createVoiceRoom(name: String, isPublic: Boolean, proximityEnabled: Boolean, teamOnly: Boolean) {
        viewModelScope.launch {
            container.socialRepository.createRoom(
                name = name,
                isPublic = isPublic,
                proximityEnabled = proximityEnabled,
                proximityRadius = settings.value.proximityRadius,
                curve = settings.value.proximityCurve,
                teamChannelOnly = teamOnly
            ).onSuccess { room -> joinVoiceRoom(room.id) }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to create room") }
        }
    }

    fun joinRoomByCode(code: String) {
        viewModelScope.launch {
            container.socialRepository.findRoomByCode(code)
                .onSuccess { joinVoiceRoom(it.id) }
                .onFailure { emitMessage(it.localizedMessage ?: "Room code not found") }
        }
    }

    fun joinVoiceRoom(roomId: String, team: String? = null) {
        val perms = PermissionHelper.snapshot(app)
        if (!perms.recordAudioGranted) {
            emitMessage("Microphone permission required for voice chat")
            return
        }
        if (!settings.value.voiceEnabled) {
            emitMessage("Voice chat is disabled in Settings")
            return
        }
        val showOverlay = settings.value.overlayEnabled && perms.overlayGranted
        VoiceForegroundService.start(app, showOverlay = showOverlay)
        container.voiceEngine.joinRoom(roomId, team)
    }

    fun leaveVoiceRoom() {
        container.voiceEngine.leaveRoom()
        VoiceForegroundService.stop(app)
    }

    fun toggleMute() = container.voiceEngine.toggleMute()
    fun toggleDeafen() = container.voiceEngine.toggleDeafen()
    fun setPttActive(active: Boolean) = container.voiceEngine.setPttActive(active)
    fun setPeerVolume(userId: String, vol: Float) = container.voiceEngine.setPeerVolume(userId, vol)
    fun setTeam(team: String?) = container.voiceEngine.setTeam(team)
    fun selectAudioDevice(id: Int) = container.voiceEngine.audioRouteManager.selectDevice(id)

    fun toggleOverlay(enable: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings { it.copy(overlayEnabled = enable) }
            if (voiceState.value.currentRoom != null) {
                VoiceForegroundService.setOverlay(app, enable && PermissionHelper.snapshot(app).overlayGranted)
            }
        }
    }

    fun updateProfile(displayName: String, gamertag: String) {
        viewModelScope.launch {
            container.socialRepository.updateProfile(displayName, gamertag)
                .onSuccess { emitMessage("Profile saved") }
                .onFailure { emitMessage("Saved locally (server offline)") }
        }
    }

    fun sendFriendRequest(code: String) {
        viewModelScope.launch {
            container.socialRepository.sendFriendRequest(code)
                .onSuccess { emitMessage("Friend request sent") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to add friend") }
        }
    }

    fun acceptFriend(friendshipId: String) {
        viewModelScope.launch {
            container.socialRepository.acceptFriend(friendshipId)
                .onFailure { emitMessage(it.localizedMessage ?: "Failed") }
        }
    }

    fun removeFriend(friendshipId: String) {
        viewModelScope.launch { container.socialRepository.removeFriend(friendshipId) }
    }

    fun inviteFriendToCurrentRoom(toUserId: String) {
        val roomId = voiceState.value.currentRoom?.id ?: run {
            emitMessage("Join a voice room first to send invites")
            return
        }
        viewModelScope.launch {
            container.socialRepository.sendVoiceInvite(toUserId, roomId)
                .onSuccess { emitMessage("Invite sent") }
                .onFailure { emitMessage(it.localizedMessage ?: "Invite failed") }
        }
    }

    fun createGroup(name: String, memberIds: List<String>) {
        viewModelScope.launch {
            container.socialRepository.createGroup(name, memberIds)
                .onSuccess { emitMessage("Group created: ${it.name}") }
                .onFailure { emitMessage(it.localizedMessage ?: "Group creation failed") }
        }
    }

    fun observeMessages(peerId: String): Flow<List<DirectMessage>> =
        container.socialRepository.observeMessages(peerId)

    fun syncMessages(peerId: String) {
        viewModelScope.launch { container.socialRepository.syncMessages(peerId) }
    }

    fun sendMessage(peerId: String, text: String) {
        viewModelScope.launch {
            container.socialRepository.sendMessage(peerId, text)
                .onFailure { emitMessage(it.localizedMessage ?: "Message failed") }
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { container.socialRepository.markAllNotificationsRead() }
    }

    fun clearNotifications() {
        viewModelScope.launch { container.socialRepository.clearNotifications() }
    }

    // ---- Settings ----
    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch {
            val prevLang = settings.value.language
            container.settingsRepository.updateSettings(transform)
            val updated = transform(settings.value)
            if (updated.language != prevLang) LocaleHelper.applyLanguage(updated.language)
        }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings { it.copy(language = lang) }
            LocaleHelper.applyLanguage(lang)
        }
    }

    // ---- Stage 2: Launch History ----
    fun refreshLaunchHistory() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _launchHistory.value = com.bedrockcraft.launcher.core.common.LaunchHistoryStore.loadAll(app)
        }
    }

    fun clearLaunchHistory() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.LaunchHistoryStore.clear(app)
            _launchHistory.value = emptyList()
        }
    }

    // ---- Stage 2: Quick Rename & Cross-instance Worlds/Backups ----
    fun renameInstanceProfile(instance: GameInstance, newDisplayName: String, newProfileName: String) {
        viewModelScope.launch {
            container.versionsRepository.updateInstance(
                instance.copy(
                    displayName = newDisplayName.trim().ifBlank { instance.displayName },
                    profileName = newProfileName.trim().ifBlank { instance.profileName }
                )
            )
            emitMessage("Profile renamed")
        }
    }

    fun exportWorldBackup(backup: WorldBackupEntry, destUri: Uri) {
        viewModelScope.launch {
            container.versionsRepository.exportBackup(backup, destUri)
                .onSuccess { emitMessage("Exported backup: ${backup.fileName}") }
                .onFailure { emitMessage(it.localizedMessage ?: "Export failed") }
        }
    }

    suspend fun loadAllWorldsAcrossInstances(): List<com.bedrockcraft.launcher.core.model.CrossInstanceWorldEntry> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val list = mutableListOf<com.bedrockcraft.launcher.core.model.CrossInstanceWorldEntry>()
            instances.value.forEach { inst ->
                container.versionsRepository.listWorlds(inst.id).forEach { w ->
                    list.add(
                        com.bedrockcraft.launcher.core.model.CrossInstanceWorldEntry(
                            instanceId = inst.id,
                            instanceName = inst.displayName,
                            versionName = inst.versionName,
                            world = w
                        )
                    )
                }
            }
            list.sortedByDescending { it.world.lastModified }
        }

    suspend fun loadAllBackupsAcrossInstances(): List<com.bedrockcraft.launcher.core.model.CrossInstanceBackupEntry> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val list = mutableListOf<com.bedrockcraft.launcher.core.model.CrossInstanceBackupEntry>()
            instances.value.forEach { inst ->
                container.versionsRepository.listBackups(inst.id).forEach { b ->
                    list.add(
                        com.bedrockcraft.launcher.core.model.CrossInstanceBackupEntry(
                            instanceId = inst.id,
                            instanceName = inst.displayName,
                            versionName = inst.versionName,
                            backup = b
                        )
                    )
                }
            }
            list.sortedByDescending { it.backup.createdAt }
        }

    suspend fun loadInstanceOptionsAsync(instanceId: String): InstanceOptions =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            container.versionsRepository.loadOptions(instanceId)
        }

    // ---- Stage 2: Performance Profiles & Live System Monitor ----
    fun refreshPerfProfiles() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _perfProfiles.value = com.bedrockcraft.launcher.core.common.PerformanceProfileStore.loadAll(app)
        }
    }

    fun savePerfProfile(profile: com.bedrockcraft.launcher.core.model.PerformanceProfile) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _perfProfiles.value = com.bedrockcraft.launcher.core.common.PerformanceProfileStore.saveCustom(app, profile)
            emitMessage("Profile saved: ${profile.name}")
        }
    }

    fun deletePerfProfile(profileId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _perfProfiles.value = com.bedrockcraft.launcher.core.common.PerformanceProfileStore.deleteCustom(app, profileId)
        }
    }

    fun applyPerfProfile(profile: com.bedrockcraft.launcher.core.model.PerformanceProfile, targetInstance: GameInstance?) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            container.settingsRepository.updateSettings {
                it.copy(
                    lowMemoryMode = profile.lowMemoryMode,
                    animationsEnabled = profile.animationsEnabled
                )
            }
            if (targetInstance != null) {
                val curOpts = container.versionsRepository.loadOptions(targetInstance.id)
                val updatedOpts = curOpts.copy(
                    renderDistanceChunks = profile.renderDistanceChunks,
                    maxFramerate = profile.maxFramerate,
                    fov = profile.fov,
                    vsyncEnabled = profile.vsyncEnabled
                )
                container.versionsRepository.saveOptions(targetInstance.id, updatedOpts)
                container.versionsRepository.updateInstance(targetInstance.copy(rendererMode = profile.rendererMode))
            }
            emitMessage("Applied profile: ${profile.name}")
        }
    }

    fun refreshSystemMetrics() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _systemMetrics.value = container.systemMonitor.snapshot()
        }
    }

    // ---- Stage 2: Screenshots Manager ----
    fun refreshScreenshots() {
        viewModelScope.launch {
            val roots = instances.value.map { it.displayName to it.rootDirPath }.filter { it.second.isNotBlank() }
            _screenshots.value = container.screenshotsRepository.loadAll(roots)
        }
    }

    fun importScreenshot(uri: Uri) {
        viewModelScope.launch {
            container.screenshotsRepository.importFromUri(uri)
                .onSuccess {
                    emitMessage("Screenshot imported")
                    refreshScreenshots()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Import failed") }
        }
    }

    fun deleteScreenshot(entry: com.bedrockcraft.launcher.core.model.ScreenshotEntry) {
        viewModelScope.launch {
            if (container.screenshotsRepository.delete(entry)) {
                emitMessage("Screenshot deleted")
                refreshScreenshots()
            } else {
                emitMessage("System gallery images are read-only here")
            }
        }
    }

    fun shareScreenshot(entry: com.bedrockcraft.launcher.core.model.ScreenshotEntry) {
        container.screenshotsRepository.share(entry)
            .onFailure { emitMessage(it.localizedMessage ?: "Share failed") }
    }

    // ---- Stage 2: Update Checker ----
    fun checkForUpdates(feedUrl: String = settings.value.updateFeedUrl) {
        viewModelScope.launch {
            val trimmed = feedUrl.trim()
            if (trimmed != settings.value.updateFeedUrl) {
                container.settingsRepository.updateSettings { it.copy(updateFeedUrl = trimmed) }
            }
            _updateResult.value = com.bedrockcraft.launcher.core.model.UpdateCheckResult.Checking
            _updateResult.value = com.bedrockcraft.launcher.core.common.UpdateChecker.check(
                feedUrl = trimmed,
                currentVersion = BuildConfig.VERSION_NAME
            )
        }
    }

    // ---- Stage 3: Initialization ----
    private fun loadStage3State() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _customForgeFeedUrl.value = container.forgeCatalogRepository.getCustomFeedUrl()
            _customGithubRepos.value = container.forgeCatalogRepository.getCustomRepos()
            val initial = container.forgeCatalogRepository.loadInitialCatalog()
            _forgeItems.value = initial
            _controlProfiles.value = com.bedrockcraft.launcher.core.common.ControlProfileStore.loadAll(app)
            _installedPlugins.value = com.bedrockcraft.launcher.core.common.PluginStore.loadInstalled(app)
            _pluginSafeMode.value = com.bedrockcraft.launcher.core.common.PluginStore.isSafeMode(app)
            _pluginErrorLog.value = com.bedrockcraft.launcher.core.common.PluginStore.readErrorLog(app)
            _customThemes.value = com.bedrockcraft.launcher.core.common.PluginStore.loadCustomThemes(app)
            _activeThemeId.value = com.bedrockcraft.launcher.core.common.PluginStore.readActiveThemeId(app)
            _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.loadAll(app)

            // Auto-connect to live GitHub Bedrock releases when cache is missing/stale
            val needsAutoRefresh = !container.forgeCatalogRepository.isCacheFresh() ||
                initial.none { it.downloadUrl != null }
            if (needsAutoRefresh) {
                refreshForgeCatalog(force = true, silentError = true)
            }
        }
    }

    // ---- Stage 3: Forge Catalog & Downloads ----
    fun setCustomForgeFeedUrl(url: String) {
        val clean = url.trim()
        _customForgeFeedUrl.value = clean
        container.forgeCatalogRepository.setCustomFeedUrl(clean)
    }

    fun addCustomGithubRepo(repoInput: String) {
        container.forgeCatalogRepository.addCustomRepo(repoInput)
            .onSuccess { normalized ->
                _customGithubRepos.value = container.forgeCatalogRepository.getCustomRepos()
                emitMessage("Added GitHub source: $normalized")
                refreshForgeCatalog(force = true)
            }
            .onFailure { err ->
                emitMessage(err.localizedMessage ?: "Invalid owner/repo")
            }
    }

    fun removeCustomGithubRepo(repo: String) {
        container.forgeCatalogRepository.removeCustomRepo(repo)
        _customGithubRepos.value = container.forgeCatalogRepository.getCustomRepos()
        emitMessage("Removed $repo")
        refreshForgeCatalog(force = true)
    }

    fun refreshForgeCatalog(force: Boolean = true, silentError: Boolean = false) {
        if (_forgeRefreshing.value) return
        viewModelScope.launch {
            _forgeRefreshing.value = true
            container.forgeCatalogRepository.refreshCatalog(
                customFeedUrl = _customForgeFeedUrl.value.ifBlank { null },
                force = force
            )
                .onSuccess { list ->
                    _forgeItems.value = list
                    syncInstalledPackUpdates(list)
                }
                .onFailure { err ->
                    if (!silentError) {
                        emitMessage("Forge catalog offline: ${err.localizedMessage ?: err.javaClass.simpleName}")
                    }
                }
            _forgeRefreshing.value = false
        }
    }

    fun searchGithubBedrock(query: String) {
        if (_forgeSearching.value) return
        viewModelScope.launch {
            _forgeSearching.value = true
            container.forgeCatalogRepository.searchGithubBedrock(query)
                .onSuccess { found ->
                    _forgeSearchItems.value = found
                    if (found.isEmpty()) {
                        emitMessage("No extra GitHub Bedrock repos matched")
                    }
                }
                .onFailure { err ->
                    emitMessage("GitHub Search failed: ${err.localizedMessage ?: err.javaClass.simpleName}")
                }
            _forgeSearching.value = false
        }
    }

    fun clearForgeLiveSearch() {
        _forgeSearchItems.value = emptyList()
    }

    private fun syncInstalledPackUpdates(catalog: List<com.bedrockcraft.launcher.core.model.ForgeItem>) {
        val currentAddons = addons.value
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            for (addon in currentAddons) {
                val match = catalog.firstOrNull { item ->
                    (addon.sourceUrl != null && item.downloadUrl != null && addon.sourceUrl == item.pageUrl) ||
                        (addon.sourceUrl != null && addon.sourceUrl == item.downloadUrl) ||
                        addon.name.equals(item.title, ignoreCase = true)
                }
                if (match != null && !match.version.equals(addon.version, ignoreCase = true) && match.downloadUrl != null) {
                    container.addonsRepository.markUpdateAvailable(addon.id, match.version, match.downloadUrl)
                }
            }
        }
    }

    fun toggleForgeFavorite(itemId: String, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            container.forgeCatalogRepository.toggleFavorite(itemId, currentlyFavorite)
        }
    }

    fun downloadAndInstallForgeItem(item: com.bedrockcraft.launcher.core.model.ForgeItem) {
        val dlUrl = item.downloadUrl ?: run {
            emitMessage("No direct download asset found — open source page instead")
            return
        }
        val fileName = item.assetFileName ?: dlUrl.substringAfterLast('/').substringBefore('?').ifBlank { "${item.id}.mcpack" }
        viewModelScope.launch {
            _forgeDownloadProgress.value = _forgeDownloadProgress.value + (item.id to 0.01f)
            container.addonsRepository.downloadAndInstall(
                downloadUrl = dlUrl,
                preferredFileName = fileName,
                authorHint = item.author,
                sourceUrl = item.pageUrl,
                onProgress = { pct ->
                    _forgeDownloadProgress.value = _forgeDownloadProgress.value + (item.id to pct)
                }
            ).onSuccess { installed ->
                emitMessage("Installed ${installed.name} v${installed.version}")
            }.onFailure { err ->
                emitMessage("Download failed: ${err.localizedMessage ?: err.javaClass.simpleName}")
            }
            _forgeDownloadProgress.value = _forgeDownloadProgress.value - item.id
        }
    }

    // ---- Stage 3: Resource Pack Manager Extensions ----
    fun toggleAddonFavorite(item: AddonItem) {
        viewModelScope.launch {
            container.addonsRepository.toggleFavorite(item.id, !item.isFavorite)
        }
    }

    fun moveAddonLoadOrder(item: AddonItem, delta: Int) {
        viewModelScope.launch {
            container.addonsRepository.moveLoadOrder(addons.value, item.id, delta)
        }
    }

    fun updateInstalledAddon(item: AddonItem) {
        val url = item.updateUrl ?: return
        val name = item.fileName.ifBlank { "${item.name}.mcpack" }
        viewModelScope.launch {
            container.addonsRepository.downloadAndInstall(
                downloadUrl = url,
                preferredFileName = name,
                authorHint = item.author,
                sourceUrl = item.sourceUrl
            ).onSuccess {
                emitMessage("Updated ${it.name} to v${it.version}")
            }.onFailure {
                emitMessage("Update failed: ${it.localizedMessage ?: "error"}")
            }
        }
    }

    fun checkPackUpdates() {
        refreshForgeCatalog()
        emitMessage("Checking pack updates against Forge catalog…")
    }

    // ---- Stage 3: In-Game Menu, Custom Buttons & HUD Profiles ----
    fun saveControlProfile(profile: com.bedrockcraft.launcher.core.model.ControlProfile) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _controlProfiles.value = com.bedrockcraft.launcher.core.common.ControlProfileStore.saveProfile(app, profile)
            if (com.bedrockcraft.launcher.core.common.InGameSessionState.overlayRunning.value) {
                com.bedrockcraft.launcher.overlay.InGameOverlayService.refresh(app)
            }
        }
    }

    fun selectControlProfile(profileId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _controlProfiles.value = com.bedrockcraft.launcher.core.common.ControlProfileStore.setActive(app, profileId)
            if (com.bedrockcraft.launcher.core.common.InGameSessionState.overlayRunning.value) {
                com.bedrockcraft.launcher.overlay.InGameOverlayService.refresh(app)
            }
            emitMessage("Active layout switched")
        }
    }

    fun deleteControlProfile(profileId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _controlProfiles.value = com.bedrockcraft.launcher.core.common.ControlProfileStore.deleteProfile(app, profileId)
            if (com.bedrockcraft.launcher.core.common.InGameSessionState.overlayRunning.value) {
                com.bedrockcraft.launcher.overlay.InGameOverlayService.refresh(app)
            }
        }
    }

    fun resetControlProfile(profileId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _controlProfiles.value = com.bedrockcraft.launcher.core.common.ControlProfileStore.resetProfileToDefault(app, profileId)
            if (com.bedrockcraft.launcher.core.common.InGameSessionState.overlayRunning.value) {
                com.bedrockcraft.launcher.overlay.InGameOverlayService.refresh(app)
            }
            emitMessage("Layout reset to default")
        }
    }

    fun importControlProfile(uri: Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.ControlProfileStore.importProfileFromUri(app, uri)
                .onSuccess {
                    _controlProfiles.value = com.bedrockcraft.launcher.core.common.ControlProfileStore.loadAll(app)
                    emitMessage("Imported profile: ${it.name}")
                }
                .onFailure { emitMessage("Import failed: ${it.localizedMessage}") }
        }
    }

    fun exportControlProfile(profile: com.bedrockcraft.launcher.core.model.ControlProfile, destUri: Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.ControlProfileStore.exportProfileToUri(app, profile, destUri)
                .onSuccess { emitMessage("Exported profile: ${profile.name}") }
                .onFailure { emitMessage("Export failed: ${it.localizedMessage}") }
        }
    }

    fun startInGameOverlay() {
        val perms = PermissionHelper.snapshot(app)
        if (!perms.overlayGranted) {
            emitMessage("Grant 'Display over other apps' permission first")
            return
        }
        val firstServer = recentServers.value.firstOrNull() ?: servers.value.firstOrNull()
        com.bedrockcraft.launcher.overlay.InGameOverlayService.start(
            context = app,
            pingHost = firstServer?.host.orEmpty(),
            pingPort = firstServer?.port ?: 19132
        )
        emitMessage("In-Game Menu overlay started")
    }

    fun stopInGameOverlay() {
        com.bedrockcraft.launcher.overlay.InGameOverlayService.stop(app)
        emitMessage("In-Game Menu overlay stopped")
    }

    // ---- Stage 3 / Corn Plugin: Safe Declarative Plugins & Custom Themes ----
    fun installPluginFromCatalog(manifest: com.bedrockcraft.launcher.core.model.PluginManifest) {
        viewModelScope.launch(storageDispatcher) {
            runCatching {
                com.bedrockcraft.launcher.core.common.PluginStore.installFromCatalog(app, manifest).getOrThrow()
            }.onSuccess { updated ->
                _installedPlugins.value = updated
                val theme = manifest.themeTokens
                if (theme != null && !_pluginSafeMode.value) {
                    applyTheme(theme.id)
                }
                emitMessage("Плагин установлен: ${manifest.name}")
            }.onFailure { err ->
                com.bedrockcraft.launcher.core.common.PluginStore.appendErrorLog(app, manifest.id, "install_catalog", err.message ?: "Error", err)
                _pluginErrorLog.value = com.bedrockcraft.launcher.core.common.PluginStore.readErrorLog(app)
                emitMessage("Ошибка плагина: ${err.localizedMessage}")
            }
        }
    }

    fun buildAndInstallCornPlugin(
        manifest: com.bedrockcraft.launcher.core.model.PluginManifest,
        enableNow: Boolean = true
    ) {
        viewModelScope.launch(storageDispatcher) {
            com.bedrockcraft.launcher.core.common.PluginStore.installBuiltManifest(app, manifest, enableNow)
                .onSuccess { entry ->
                    _installedPlugins.value = com.bedrockcraft.launcher.core.common.PluginStore.loadInstalled(app)
                    val theme = entry.manifest.themeTokens
                    if (enableNow && theme != null && !_pluginSafeMode.value) {
                        applyTheme(theme.id)
                    }
                    emitMessage("Плагин ${entry.manifest.name} создан и установлен")
                }
                .onFailure { err ->
                    _pluginErrorLog.value = com.bedrockcraft.launcher.core.common.PluginStore.readErrorLog(app)
                    emitMessage("Ошибка сборки плагина: ${err.localizedMessage}")
                }
        }
    }

    fun exportCornPluginToUri(
        manifest: com.bedrockcraft.launcher.core.model.PluginManifest,
        uri: Uri
    ) {
        viewModelScope.launch(storageDispatcher) {
            runCatching {
                val json = com.bedrockcraft.launcher.core.common.PluginStore.exportManifestJson(manifest)
                val out = app.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть файл для записи")
                out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                emitMessage("Экспортирован ${manifest.id}.cornplug")
            }.onFailure { err ->
                emitMessage("Ошибка экспорта: ${err.localizedMessage}")
            }
        }
    }

    fun importPluginFromUri(uri: Uri) {
        viewModelScope.launch(storageDispatcher) {
            com.bedrockcraft.launcher.core.common.PluginStore.importFromUri(app, uri)
                .onSuccess { installed ->
                    _installedPlugins.value = com.bedrockcraft.launcher.core.common.PluginStore.loadInstalled(app)
                    val depNote = if (!installed.lastError.isNullOrBlank()) " (${installed.lastError})" else ""
                    emitMessage("Импортирован ${installed.manifest.name}$depNote — проверьте разрешения")
                }
                .onFailure { err ->
                    _pluginErrorLog.value = com.bedrockcraft.launcher.core.common.PluginStore.readErrorLog(app)
                    emitMessage("Плагин отклонён: ${err.localizedMessage}")
                }
        }
    }

    fun togglePlugin(pluginId: String, enabled: Boolean) {
        viewModelScope.launch(storageDispatcher) {
            runCatching {
                _installedPlugins.value = com.bedrockcraft.launcher.core.common.PluginStore.toggleEnabled(app, pluginId, enabled)
                val plugin = _installedPlugins.value.firstOrNull { it.manifest.id == pluginId }
                val theme = plugin?.manifest?.themeTokens
                if (enabled && !_pluginSafeMode.value && theme != null &&
                    plugin.grantedPermissions.contains(com.bedrockcraft.launcher.core.model.PluginPermission.THEME_OVERRIDE)
                ) {
                    applyTheme(theme.id)
                } else if (!enabled && theme?.id == _activeThemeId.value) {
                    applyTheme(null)
                }
            }.onFailure { err ->
                _installedPlugins.value = com.bedrockcraft.launcher.core.common.PluginStore.recordErrorAndDisable(
                    app, pluginId, err.message ?: "Toggle failed", "toggle", err
                )
                _pluginErrorLog.value = com.bedrockcraft.launcher.core.common.PluginStore.readErrorLog(app)
                emitMessage("Плагин отключён из-за ошибки: ${err.localizedMessage}")
            }
        }
    }

    fun setPluginSafeMode(enabled: Boolean) {
        viewModelScope.launch(storageDispatcher) {
            com.bedrockcraft.launcher.core.common.PluginStore.setSafeMode(app, enabled)
            _pluginSafeMode.value = enabled
            if (enabled) applyTheme(null)
            emitMessage(if (enabled) "Безопасный режим: плагины отключены" else "Безопасный режим выключен")
        }
    }

    fun refreshPluginErrorLog() {
        viewModelScope.launch(storageDispatcher) {
            _pluginErrorLog.value = com.bedrockcraft.launcher.core.common.PluginStore.readErrorLog(app)
        }
    }

    fun clearPluginErrorLog() {
        viewModelScope.launch(storageDispatcher) {
            com.bedrockcraft.launcher.core.common.PluginStore.clearErrorLog(app)
            _pluginErrorLog.value = ""
            emitMessage("Журнал ошибок плагинов очищен")
        }
    }

    fun setPluginPermission(
        pluginId: String,
        permission: com.bedrockcraft.launcher.core.model.PluginPermission,
        granted: Boolean
    ) {
        viewModelScope.launch(storageDispatcher) {
            _installedPlugins.value = com.bedrockcraft.launcher.core.common.PluginStore.updatePermission(app, pluginId, permission, granted)
        }
    }

    fun uninstallPlugin(pluginId: String) {
        viewModelScope.launch(storageDispatcher) {
            val removed = _installedPlugins.value.firstOrNull { it.manifest.id == pluginId }
            _installedPlugins.value = com.bedrockcraft.launcher.core.common.PluginStore.uninstall(app, pluginId)
            if (removed?.manifest?.themeTokens?.id == _activeThemeId.value) {
                applyTheme(null)
            }
            emitMessage("Плагин удалён")
        }
    }

    fun saveCustomTheme(theme: com.bedrockcraft.launcher.core.model.CustomThemeTokens) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.PluginStore.saveCustomTheme(app, theme)
                .onSuccess { list ->
                    _customThemes.value = list
                    applyTheme(theme.id)
                    emitMessage("Theme saved & applied: ${theme.name}")
                }
                .onFailure { emitMessage("Invalid theme: ${it.localizedMessage}") }
        }
    }

    fun deleteCustomTheme(themeId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _customThemes.value = com.bedrockcraft.launcher.core.common.PluginStore.deleteCustomTheme(app, themeId)
            _activeThemeId.value = com.bedrockcraft.launcher.core.common.PluginStore.readActiveThemeId(app)
        }
    }

    fun applyTheme(themeId: String?) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.PluginStore.saveActiveThemeId(app, themeId)
            _activeThemeId.value = themeId
        }
    }

    fun resolveActiveCustomTheme(): com.bedrockcraft.launcher.core.model.CustomThemeTokens? {
        val id = _activeThemeId.value ?: return null
        _customThemes.value.firstOrNull { it.id == id }?.let { return it }
        return _installedPlugins.value
            .firstOrNull {
                it.enabled && it.isCompatible &&
                    it.grantedPermissions.contains(com.bedrockcraft.launcher.core.model.PluginPermission.THEME_OVERRIDE) &&
                    it.manifest.themeTokens?.id == id
            }?.manifest?.themeTokens
    }

    fun exportThemeAsJson(theme: com.bedrockcraft.launcher.core.model.CustomThemeTokens): String =
        com.bedrockcraft.launcher.core.common.PluginStore.exportThemeAsPluginJson(theme)

    // ---- Stage 4: Custom Backgrounds, Video Backgrounds, Custom HUD & Appearance Profiles ----
    fun activeAppearanceProfile(): com.bedrockcraft.launcher.core.model.AppearanceProfile =
        _appearanceProfiles.value.firstOrNull { it.isActive }
            ?: _appearanceProfiles.value.firstOrNull()
            ?: com.bedrockcraft.launcher.core.common.AppearanceStore.presetMinimal()

    fun saveAppearanceProfile(profile: com.bedrockcraft.launcher.core.model.AppearanceProfile) {
        // Optimistic immediate UI update so sliders feel instantaneous with zero race/lag
        val clean = com.bedrockcraft.launcher.core.common.AppearanceStore.sanitizeProfile(profile)
        val cur = _appearanceProfiles.value.toMutableList()
        val idx = cur.indexOfFirst { it.id == clean.id }
        if (idx >= 0) cur[idx] = clean else cur.add(clean)
        _appearanceProfiles.value = cur
        val vc = clean.virtualControls
        if (clean.isActive && vc != null) {
            _gameControls.value = vc
        }
        viewModelScope.launch(storageDispatcher) {
            _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.saveProfile(app, clean)
        }
    }

    fun selectAppearanceProfile(profileId: String) {
        viewModelScope.launch(storageDispatcher) {
            _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.setActive(app, profileId)
            _gameControls.value = com.bedrockcraft.launcher.core.common.GameControlsStore.load(app)
            val active = _appearanceProfiles.value.firstOrNull { it.isActive }
            if (active != null) emitMessage("Profile: ${active.name}")
        }
    }

    fun duplicateAppearanceProfile(profileId: String) {
        viewModelScope.launch(storageDispatcher) {
            _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.duplicateProfile(app, profileId)
            emitMessage("Profile duplicated")
        }
    }

    fun createAppearanceProfile(name: String, cloneActive: Boolean = true) {
        viewModelScope.launch(storageDispatcher) {
            val base = if (cloneActive) activeAppearanceProfile() else com.bedrockcraft.launcher.core.common.AppearanceStore.presetMinimal()
            _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.createProfile(app, name, base)
            emitMessage("Created profile: $name")
        }
    }

    fun renameAppearanceProfile(profileId: String, newName: String) {
        viewModelScope.launch(storageDispatcher) {
            _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.renameProfile(app, profileId, newName)
        }
    }

    fun deleteAppearanceProfile(profileId: String) {
        viewModelScope.launch(storageDispatcher) {
            _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.deleteProfile(app, profileId)
            _gameControls.value = com.bedrockcraft.launcher.core.common.GameControlsStore.load(app)
        }
    }

    fun exportAppearanceProfile(profile: com.bedrockcraft.launcher.core.model.AppearanceProfile, uri: Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.AppearanceStore.exportProfileToUri(app, profile, uri)
                .onSuccess { emitMessage("Profile exported") }
                .onFailure { emitMessage("Export failed: ${it.localizedMessage}") }
        }
    }

    fun importAppearanceProfile(uri: Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.AppearanceStore.importProfileFromUri(app, uri)
                .onSuccess {
                    _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.loadAll(app)
                    emitMessage("Imported profile: ${it.name}")
                }
                .onFailure { emitMessage("Import failed: ${it.localizedMessage}") }
        }
    }

    fun importBackgroundImage(
        uri: Uri,
        target: com.bedrockcraft.launcher.core.model.ScreenBackgroundTarget
    ) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.AppearanceStore.importImage(app, uri)
                .onSuccess { media ->
                    val current = activeAppearanceProfile()
                    val existing = if (target == com.bedrockcraft.launcher.core.model.ScreenBackgroundTarget.GLOBAL) {
                        current.globalBackground
                    } else {
                        current.screenBackgrounds[target.key] ?: current.globalBackground
                    }
                    val updatedBg = com.bedrockcraft.launcher.core.common.AppearanceStore.makeBackgroundFromImage(media, existing)
                    val updated = if (target == com.bedrockcraft.launcher.core.model.ScreenBackgroundTarget.GLOBAL) {
                        current.copy(globalBackground = updatedBg)
                    } else {
                        current.copy(screenBackgrounds = current.screenBackgrounds + (target.key to updatedBg))
                    }
                    _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.saveProfile(app, updated)
                    emitMessage("Image applied (${target.label})")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Image import failed") }
        }
    }

    fun importBackgroundVideo(
        uri: Uri,
        target: com.bedrockcraft.launcher.core.model.ScreenBackgroundTarget
    ) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.AppearanceStore.importVideo(app, uri)
                .onSuccess { media ->
                    val current = activeAppearanceProfile()
                    val existing = if (target == com.bedrockcraft.launcher.core.model.ScreenBackgroundTarget.GLOBAL) {
                        current.globalBackground
                    } else {
                        current.screenBackgrounds[target.key] ?: current.globalBackground
                    }
                    val updatedBg = com.bedrockcraft.launcher.core.common.AppearanceStore.makeBackgroundFromVideo(media, existing)
                    val updated = if (target == com.bedrockcraft.launcher.core.model.ScreenBackgroundTarget.GLOBAL) {
                        current.copy(globalBackground = updatedBg)
                    } else {
                        current.copy(screenBackgrounds = current.screenBackgrounds + (target.key to updatedBg))
                    }
                    _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.saveProfile(app, updated)
                    emitMessage("Video applied (${target.label}, ${media.durationMs / 1000}s)")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Video import failed") }
        }
    }

    fun importHudWidgetMedia(
        widgetId: String,
        uri: Uri,
        isVideo: Boolean
    ) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = if (isVideo) {
                com.bedrockcraft.launcher.core.common.AppearanceStore.importVideo(app, uri)
            } else {
                com.bedrockcraft.launcher.core.common.AppearanceStore.importImage(app, uri)
            }
            res.onSuccess { media ->
                val current = activeAppearanceProfile()
                val newWidgets = current.hudWidgets.map { w ->
                    if (w.id == widgetId) {
                        w.copy(
                            mediaPath = media.localPath,
                            mediaDurationMs = media.durationMs,
                            mediaStartMs = 0L,
                            mediaEndMs = media.durationMs,
                            mediaPlaying = true
                        )
                    } else w
                }
                _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.saveProfile(
                    app,
                    current.copy(hudWidgets = newWidgets)
                )
                emitMessage(if (isVideo) "HUD video imported" else "HUD image imported")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Media import failed")
            }
        }
    }

    fun importNewHudMediaWidget(
        uri: Uri,
        isVideo: Boolean,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = if (isVideo) {
                com.bedrockcraft.launcher.core.common.AppearanceStore.importVideo(app, uri)
            } else {
                com.bedrockcraft.launcher.core.common.AppearanceStore.importImage(app, uri)
            }
            res.onSuccess { media ->
                val current = activeAppearanceProfile()
                val type = if (isVideo) com.bedrockcraft.launcher.core.model.HudWidgetType.VIDEO_WIDGET
                else com.bedrockcraft.launcher.core.model.HudWidgetType.IMAGE_WIDGET
                val existingCount = current.hudWidgets.count { it.type == type } + 1
                val staggeredY = (0.06f + (existingCount - 1) * 0.14f).coerceIn(0.02f, 0.80f)
                val w = com.bedrockcraft.launcher.core.common.AppearanceStore.createDefaultWidget(type).copy(
                    label = if (isVideo) "Video $existingCount" else "Image $existingCount",
                    mediaPath = media.localPath,
                    mediaDurationMs = media.durationMs,
                    mediaStartMs = 0L,
                    mediaEndMs = media.durationMs,
                    mediaPlaying = true,
                    mediaAutoPlay = true,
                    mediaScaleMode = com.bedrockcraft.launcher.core.model.BackgroundScaleMode.FIT,
                    cornerRadiusDp = 0,
                    bgAlpha = 0f,
                    borderWidthDp = 0f,
                    anchor = com.bedrockcraft.launcher.core.model.HudAnchor.TOP_RIGHT,
                    xFraction = 0.04f,
                    yFraction = staggeredY
                )
                _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.saveProfile(
                    app,
                    current.copy(hudWidgets = current.hudWidgets + w)
                )
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onCreated(w.id)
                }
                emitMessage(if (isVideo) "Video $existingCount added (${media.durationMs / 1000}s)" else "Image $existingCount added")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Media import failed")
            }
        }
    }

    // ---- v3.3.0 Stage 1: World Tools (level.dat NBT, flat worlds, .mcworld) & .mcmodpack ----

    fun readWorldMetadata(worldFolder: java.io.File, onResult: (com.bedrockcraft.launcher.core.model.WorldMetadata) -> Unit) {
        viewModelScope.launch {
            container.versionsRepository.worldTools.readMetadata(worldFolder)
                .onSuccess { onResult(it) }
                .onFailure { emitMessage("Failed reading level.dat: ${it.localizedMessage}") }
        }
    }

    fun saveWorldMetadata(worldFolder: java.io.File, meta: com.bedrockcraft.launcher.core.model.WorldMetadata, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            container.versionsRepository.worldTools.saveMetadata(worldFolder, meta)
                .onSuccess {
                    emitMessage("Saved level.dat (${meta.levelName})")
                    onDone()
                }
                .onFailure { emitMessage("Save failed: ${it.localizedMessage}") }
        }
    }

    fun createFlatWorld(
        instanceId: String,
        worldName: String,
        gameType: Int,
        difficulty: Int,
        cheatsEnabled: Boolean,
        customLayersJson: String,
        spawnY: Int,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            container.versionsRepository.worldTools.createFlatWorld(
                instanceId, worldName, gameType, difficulty, cheatsEnabled, customLayersJson, spawnY
            ).onSuccess {
                emitMessage("Created flat world: ${it.worldName}")
                onDone()
            }.onFailure {
                emitMessage("Failed creating world: ${it.localizedMessage}")
            }
        }
    }

    fun exportWorldAsMcWorld(worldFolder: java.io.File, destUri: Uri) {
        viewModelScope.launch {
            container.versionsRepository.worldTools.exportWorldAsMcWorld(worldFolder, destUri)
                .onSuccess { bytes -> emitMessage("Exported .mcworld (${com.bedrockcraft.launcher.core.common.FormatUtils.formatBytes(bytes)})") }
                .onFailure { emitMessage("Export failed: ${it.localizedMessage}") }
        }
    }

    fun importMcWorld(instanceId: String, srcUri: Uri, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            container.versionsRepository.worldTools.importMcWorld(instanceId, srcUri)
                .onSuccess {
                    emitMessage("Imported world: ${it.worldName}")
                    onDone()
                }
                .onFailure { emitMessage("Import failed: ${it.localizedMessage}") }
        }
    }

    fun inspectMcModpack(srcUri: Uri, onResult: (com.bedrockcraft.launcher.core.model.McModpackManifest) -> Unit) {
        viewModelScope.launch {
            container.versionsRepository.mcModpack.inspectArchive(srcUri)
                .onSuccess { onResult(it) }
                .onFailure { emitMessage("Invalid .mcmodpack: ${it.localizedMessage}") }
        }
    }

    fun exportMcModpack(
        instance: GameInstance,
        packName: String,
        author: String,
        description: String,
        includeWorlds: Boolean,
        includePacks: Boolean,
        includeOptions: Boolean,
        destUri: Uri
    ) {
        viewModelScope.launch {
            container.versionsRepository.mcModpack.exportInstance(
                instance, packName, author, description, includeWorlds, includePacks, includeOptions, destUri
            ).onSuccess { m ->
                emitMessage("Exported ${m.packName}.mcmodpack (${m.worldCount} worlds, ${m.resourcePackCount + m.behaviorPackCount} packs)")
            }.onFailure {
                emitMessage("Export failed: ${it.localizedMessage}")
            }
        }
    }

    fun importMcModpack(targetInstanceId: String, srcUri: Uri, overwriteOptions: Boolean) {
        viewModelScope.launch {
            container.versionsRepository.mcModpack.importIntoInstance(targetInstanceId, srcUri, overwriteOptions)
                .onSuccess { res ->
                    container.versionsRepository.reload()
                    emitMessage("Imported: ${res.importedWorlds} worlds, ${res.importedResourcePacks} RP, ${res.importedBehaviorPacks} BP")
                }
                .onFailure {
                    emitMessage("Import failed: ${it.localizedMessage}")
                }
        }
    }

    // ---- v3.3.0 Stage 2: Multi-Account Xbox (isolated XAL slots) ----

    private val _xboxAccounts = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.XboxAccountSlot>>(emptyList())
    val xboxAccounts: StateFlow<List<com.bedrockcraft.launcher.core.model.XboxAccountSlot>> = _xboxAccounts.asStateFlow()

    private val _multiXboxEnabled = MutableStateFlow(false)
    val multiXboxEnabled: StateFlow<Boolean> = _multiXboxEnabled.asStateFlow()

    fun reloadXboxAccounts() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _multiXboxEnabled.value = com.bedrockcraft.launcher.core.common.XboxAccountsManager.isMultiAccountEnabled(app)
            _xboxAccounts.value = com.bedrockcraft.launcher.core.common.XboxAccountsManager.loadSlots(app)
        }
    }

    fun setMultiXboxEnabled(enabled: Boolean) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.bedrockcraft.launcher.core.common.XboxAccountsManager.setMultiAccountEnabled(app, enabled)
            _multiXboxEnabled.value = enabled
            emitMessage(if (enabled) "Isolated Xbox account switching enabled" else "Using default XAL directory")
        }
    }

    fun addXboxSlot(displayName: String, gamertag: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _xboxAccounts.value = com.bedrockcraft.launcher.core.common.XboxAccountsManager.addSlot(app, displayName, gamertag)
            _multiXboxEnabled.value = com.bedrockcraft.launcher.core.common.XboxAccountsManager.isMultiAccountEnabled(app)
            emitMessage("Created account slot")
        }
    }

    fun setActiveXboxSlot(msUserId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _xboxAccounts.value = com.bedrockcraft.launcher.core.common.XboxAccountsManager.setActive(app, msUserId)
            emitMessage("Switched active Xbox account slot")
        }
    }

    fun renameXboxSlot(msUserId: String, displayName: String, gamertag: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _xboxAccounts.value = com.bedrockcraft.launcher.core.common.XboxAccountsManager.renameSlot(app, msUserId, displayName, gamertag)
        }
    }

    fun clearXboxSlotTokens(msUserId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _xboxAccounts.value = com.bedrockcraft.launcher.core.common.XboxAccountsManager.clearSlotTokens(app, msUserId)
            emitMessage("Cleared cached XAL tokens for slot")
        }
    }

    fun deleteXboxSlot(msUserId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _xboxAccounts.value = com.bedrockcraft.launcher.core.common.XboxAccountsManager.deleteSlot(app, msUserId)
            emitMessage("Deleted account slot")
        }
    }

    // ---- v3.3.0 Stage 3: In-Game Virtual Keycaps & Unbuffered Touch ----

    private val _gameControls = MutableStateFlow(com.bedrockcraft.launcher.core.common.GameControlsStore.presetMinimal())
    val gameControls: StateFlow<com.bedrockcraft.launcher.core.model.GameControlsConfig> = _gameControls.asStateFlow()
    private val gameControlsSaveSeq = java.util.concurrent.atomic.AtomicLong(0L)

    fun reloadGameControls() {
        val seq = gameControlsSaveSeq.incrementAndGet()
        viewModelScope.launch(storageDispatcher) {
            val loaded = com.bedrockcraft.launcher.core.common.GameControlsStore.load(app)
            if (gameControlsSaveSeq.get() == seq) {
                _gameControls.value = loaded
            }
        }
    }

    fun saveGameControls(config: com.bedrockcraft.launcher.core.model.GameControlsConfig) {
        val clean = com.bedrockcraft.launcher.core.common.GameControlsStore.sanitize(config)
        val seq = gameControlsSaveSeq.incrementAndGet()
        _gameControls.value = clean
        viewModelScope.launch(storageDispatcher) {
            val saved = com.bedrockcraft.launcher.core.common.GameControlsStore.save(app, clean)
            if (gameControlsSaveSeq.get() == seq) {
                _gameControls.value = saved
            }
            _appearanceProfiles.value = com.bedrockcraft.launcher.core.common.AppearanceStore.syncControlsToActiveProfile(app, saved)
        }
    }

    // ---- v3.3.0 Stage 4: Foreground Service, Process Manager, Diagnostics & Self-Updater ----

    private val _diagnosticsResults = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.DiagnosticCheckItem>>(emptyList())
    val diagnosticsResults: StateFlow<List<com.bedrockcraft.launcher.core.model.DiagnosticCheckItem>> = _diagnosticsResults.asStateFlow()

    private val _runningProcesses = MutableStateFlow<List<com.bedrockcraft.launcher.core.model.AppProcessInfo>>(emptyList())
    val runningProcesses: StateFlow<List<com.bedrockcraft.launcher.core.model.AppProcessInfo>> = _runningProcesses.asStateFlow()

    private val _gameKeepAliveFgs = MutableStateFlow(com.bedrockcraft.launcher.feature.versions.GameForegroundService.isEnabled(app))
    val gameKeepAliveFgs: StateFlow<Boolean> = _gameKeepAliveFgs.asStateFlow()

    private val _apkDownloadState = MutableStateFlow<com.bedrockcraft.launcher.core.model.ApkUpdateDownloadState>(
        com.bedrockcraft.launcher.core.model.ApkUpdateDownloadState.Idle
    )
    val apkDownloadState: StateFlow<com.bedrockcraft.launcher.core.model.ApkUpdateDownloadState> = _apkDownloadState.asStateFlow()

    fun setGameKeepAliveFgs(enabled: Boolean) {
        com.bedrockcraft.launcher.feature.versions.GameForegroundService.setEnabled(app, enabled)
        _gameKeepAliveFgs.value = enabled
        emitMessage(if (enabled) "Game background guard enabled" else "Game background guard disabled")
    }

    fun refreshProcesses() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _runningProcesses.value = com.bedrockcraft.launcher.core.common.SystemToolsHelper.listAppProcesses(app)
        }
    }

    fun killProcess(pid: Int) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ok = com.bedrockcraft.launcher.core.common.SystemToolsHelper.killAppOwnedProcess(app, pid)
            emitMessage(if (ok) "Ended process PID $pid" else "Could not end process")
            kotlinx.coroutines.delay(250)
            _runningProcesses.value = com.bedrockcraft.launcher.core.common.SystemToolsHelper.listAppProcesses(app)
        }
    }

    fun runDiagnostics() {
        viewModelScope.launch {
            _diagnosticsResults.value = com.bedrockcraft.launcher.core.common.SystemToolsHelper.runDiagnostics(
                context = app,
                instanceCount = instances.value.size,
                githubProxyUrl = githubProxyUrl.value
            )
        }
    }

    fun checkForUpdatesDefault() {
        viewModelScope.launch {
            val feed = settings.value.updateFeedUrl.ifBlank {
                com.bedrockcraft.launcher.core.common.UpdateChecker.DEFAULT_FEED_URL
            }
            _updateResult.value = com.bedrockcraft.launcher.core.model.UpdateCheckResult.Checking
            _updateResult.value = com.bedrockcraft.launcher.core.common.UpdateChecker.check(feed, BuildConfig.VERSION_NAME)
        }
    }

    fun downloadLauncherApk(url: String) {
        viewModelScope.launch {
            com.bedrockcraft.launcher.core.common.SystemToolsHelper.downloadApk(app, url) { st ->
                _apkDownloadState.value = st
            }
        }
    }

    fun installDownloadedApk(apkPath: String) {
        com.bedrockcraft.launcher.core.common.SystemToolsHelper.launchApkInstaller(app, apkPath)
            .onFailure { emitMessage("Install failed: ${it.localizedMessage}") }
    }

    // ---- v3.3.0 Stage 5: GitHub Proxy state ----
    private val _githubProxyUrl = MutableStateFlow(container.forgeCatalogRepository.getGithubProxyUrl())
    val githubProxyUrl: StateFlow<String> = _githubProxyUrl.asStateFlow()

    fun setGithubProxyUrl(url: String) {
        container.forgeCatalogRepository.setGithubProxyUrl(url)
        _githubProxyUrl.value = container.forgeCatalogRepository.getGithubProxyUrl()
        emitMessage(if (url.isBlank()) "GitHub Proxy disabled (direct)" else "GitHub Proxy updated")
    }

    fun applyPackOrderToInstance(instanceId: String, orderedPacks: List<AddonItem>) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            container.addonsRepository.applyPackOrderToInstance(
                gameDataDir = container.versionsRepository.storage.gameDataDir(instanceId),
                orderedPacks = orderedPacks
            ).onSuccess { (rpCount, bpCount) ->
                emitMessage("Applied pack order ($rpCount RP, $bpCount BP) to instance")
            }.onFailure {
                emitMessage("Failed applying pack order: ${it.localizedMessage}")
            }
        }
    }
}


