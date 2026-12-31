package com.bedrockcraft.launcher.feature.versions

import android.content.Context
import android.net.Uri
import com.bedrockcraft.launcher.core.model.GameInstance
import com.bedrockcraft.launcher.core.model.ImportProgress
import com.bedrockcraft.launcher.core.model.InstanceOptions
import com.bedrockcraft.launcher.core.model.PlayStoreLicenseStatus
import com.bedrockcraft.launcher.core.model.WorldBackupEntry
import com.bedrockcraft.launcher.core.model.WorldEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Facade repository unifying APK instance management, Play Store license validation,
 * isolated storage, world backups, and per-instance `options.txt` configuration.
 */
class VersionsRepository(private val context: Context) {
    val storage = InstanceStorageManager(context)
    private val importer = ApkInstanceImporter(context, storage)
    private val worldBackup = WorldBackupManager(context, storage)
    val worldTools = WorldToolsManager(context, storage)
    val mcModpack = McModpackManager(context, storage)
    val optionsManager = InstanceOptionsManager(storage)

    private val _instances = MutableStateFlow<List<GameInstance>>(emptyList())
    val instances: StateFlow<List<GameInstance>> = _instances.asStateFlow()

    private val _licenseStatus = MutableStateFlow(PlayStoreValidator.check(context))
    val licenseStatus: StateFlow<PlayStoreLicenseStatus> = _licenseStatus.asStateFlow()

    private val _importProgress = MutableStateFlow<ImportProgress?>(null)
    val importProgress: StateFlow<ImportProgress?> = _importProgress.asStateFlow()

    suspend fun reload() = withContext(Dispatchers.IO) {
        _licenseStatus.value = PlayStoreValidator.check(context)
        _instances.value = storage.loadAllInstances()
    }

    suspend fun importApk(uri: Uri, customName: String? = null): Result<GameInstance> {
        val result = importer.importFromUri(uri, customName) { p -> _importProgress.value = p }
        _importProgress.value = null
        reload()
        return result
    }

    suspend fun importInstalledMinecraft(): Result<GameInstance> {
        val result = importer.importFromSystemInstalled { p -> _importProgress.value = p }
        _importProgress.value = null
        reload()
        return result
    }

    suspend fun setPrimary(instanceId: String) = withContext(Dispatchers.IO) {
        storage.setPrimary(instanceId)
        reload()
    }

    suspend fun updateInstance(instance: GameInstance) = withContext(Dispatchers.IO) {
        storage.saveInstance(instance)
        reload()
    }

    suspend fun deleteInstance(instanceId: String) = withContext(Dispatchers.IO) {
        storage.deleteInstance(instanceId)
        reload()
    }

    fun buildLaunchIntent(instance: GameInstance) =
        MinecraftLaunchActivity.createIntent(context, instance)

    /**
     * Pre-extracts the instance's native libraries and records its directory in
     * `files/active_minecraft_lib_dir.txt` BEFORE Zygote forks `:minecraft`, so
     * `BclAppComponentFactory` mounts the directory into `:minecraft`'s linker namespace.
     */
    fun resolveNativeLibDir(instance: GameInstance): java.io.File =
        GamePackageManager(context, storage, instance).nativeLibDir

    suspend fun prepareActiveNamespace(instance: GameInstance): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val gpm = GamePackageManager(context, storage, instance)
            gpm.prepareAndExtract { entry -> LaunchSession.log(entry.stage, entry.detail, entry.isError) }
            storage.writeActiveNativeLibDir(gpm.nativeLibDir)
            gpm.nativeLibDir.absolutePath
        }
    }

    // Worlds & Backups
    suspend fun listWorlds(instanceId: String): List<WorldEntry> = worldBackup.listWorlds(instanceId)
    suspend fun listBackups(instanceId: String): List<WorldBackupEntry> = worldBackup.listBackups(instanceId)
    suspend fun backupWorld(instanceId: String, world: WorldEntry) = worldBackup.backupWorld(instanceId, world)
    suspend fun restoreBackup(instanceId: String, backup: WorldBackupEntry) = worldBackup.restoreBackup(instanceId, backup)
    suspend fun exportBackup(backup: WorldBackupEntry, destUri: Uri) = worldBackup.exportBackupToUri(backup, destUri)
    suspend fun deleteBackup(backup: WorldBackupEntry) = worldBackup.deleteBackup(backup)

    // Per-instance options.txt
    fun loadOptions(instanceId: String): InstanceOptions = optionsManager.load(instanceId)
    fun saveOptions(instanceId: String, options: InstanceOptions) = optionsManager.save(instanceId, options)

    // Library inventory & renderer hardware capability
    suspend fun listInstanceLibraries(instance: GameInstance): List<com.bedrockcraft.launcher.core.model.NativeLibraryEntry> =
        withContext(Dispatchers.IO) {
            GamePackageManager(context, storage, instance).listAvailableLibraries()
        }

    fun isVulkanSupported(): Boolean =
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
}
