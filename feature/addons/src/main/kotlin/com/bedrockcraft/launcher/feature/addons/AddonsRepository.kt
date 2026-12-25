package com.bedrockcraft.launcher.feature.addons

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.bedrockcraft.launcher.core.database.AddonDao
import com.bedrockcraft.launcher.core.database.AddonEntity
import com.bedrockcraft.launcher.core.model.AddonItem
import com.bedrockcraft.launcher.core.model.AddonType
import com.bedrockcraft.launcher.core.network.NetworkFactory
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Real SAF + HTTPS importer & manifest inspector for Minecraft Bedrock `.mcaddon`, `.mcpack`,
 * `.mcworld`, and `.zip` resource/behavior/UI/sound/shader packs.
 *
 * Security & Android limits:
 * - Protects against Zip-Slip / excessive archive sizes (250 MB cap) / non-HTTPS downloads.
 * - Verifies ZIP magic header (`PK`) before importing downloaded archives.
 * - Stores packs inside app-private storage (`filesDir/addons`).
 * - Exports/installs into Minecraft via FileProvider `ACTION_VIEW` handoff because
 *   Android 11+ Scoped Storage forbids third-party apps from writing directly into
 *   `/Android/data/com.mojang.minecraftpe`.
 */
class AddonsRepository(
    private val context: Context,
    private val addonDao: AddonDao
) {
    private val storageDir: File
        get() = File(context.filesDir, "addons").apply { mkdirs() }

    private val iconsDir: File
        get() = File(context.filesDir, "addon_icons").apply { mkdirs() }

    val addons: Flow<List<AddonItem>> = addonDao.observeAll().map { list -> list.map { it.toModel() } }

    suspend fun importFromUri(uri: Uri): Result<AddonItem> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = queryDisplayName(uri) ?: "pack_${System.currentTimeMillis()}.mcpack"
            val ext = fileName.substringAfterLast('.', "").lowercase()
            require(ext in setOf("mcaddon", "mcpack", "mcworld", "zip")) {
                "Unsupported file format: .$ext (expected .mcaddon, .mcpack, .mcworld, or .zip)"
            }

            val destId = UUID.randomUUID().toString()
            val storedFile = File(storageDir, "${destId}_${sanitizeFileName(fileName)}")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(storedFile).use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        val maxBytes = 250L * 1024L * 1024L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            total += read
                            require(total <= maxBytes) { "Archive exceeds 250 MB safety limit" }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: throw IllegalStateException("Cannot open selected file")
                verifyZipHeader(storedFile)
                registerStoredArchive(storedFile, fileName, ext, destId, authorHint = "", sourceUrl = null)
            } catch (t: Throwable) {
                storedFile.delete()
                throw t
            }
        }
    }

    suspend fun downloadAndInstall(
        downloadUrl: String,
        preferredFileName: String,
        authorHint: String = "",
        sourceUrl: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<AddonItem> = withContext(Dispatchers.IO) {
        runCatching {
            require(downloadUrl.startsWith("https://")) { "Only HTTPS downloads are allowed for security" }
            val safeName = sanitizeFileName(preferredFileName.ifBlank { "pack_${System.currentTimeMillis()}.mcpack" })
            val ext = safeName.substringAfterLast('.', "").lowercase()
            require(ext in setOf("mcaddon", "mcpack", "mcworld", "zip")) {
                "Refusing executable/unsupported download: .$ext"
            }

            val destId = UUID.randomUUID().toString()
            val storedFile = File(storageDir, "${destId}_$safeName")
            try {
                val request = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "BedrockCraftLauncher/3.0")
                    .build()
                NetworkFactory.sharedOkHttp.newCall(request).execute().use { response ->
                    require(response.isSuccessful) { "Download failed: HTTP ${response.code}" }
                    val body = response.body ?: throw IllegalStateException("Empty response body")
                    val contentLen = body.contentLength()
                    val maxBytes = 250L * 1024L * 1024L
                    require(contentLen <= maxBytes) { "File exceeds 250 MB safety limit" }

                    body.byteStream().use { input ->
                        FileOutputStream(storedFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var total = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                total += read
                                require(total <= maxBytes) { "Download exceeded 250 MB safety limit" }
                                output.write(buffer, 0, read)
                                if (contentLen > 0L) {
                                    onProgress((total.toFloat() / contentLen.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
                verifyZipHeader(storedFile)
                onProgress(1f)
                registerStoredArchive(storedFile, safeName, ext, destId, authorHint = authorHint, sourceUrl = sourceUrl ?: downloadUrl)
            } catch (t: Throwable) {
                storedFile.delete()
                throw t
            }
        }
    }

    private suspend fun registerStoredArchive(
        storedFile: File,
        fileName: String,
        ext: String,
        destId: String,
        authorHint: String,
        sourceUrl: String?
    ): AddonItem {
        val metadata = inspectArchive(storedFile, ext, destId)
        val existing = addonDao.findByUuid(metadata.uuid)
        val nextOrder = existing?.loadOrder ?: (addonDao.maxLoadOrder() + 1)
        val entity = AddonEntity(
            id = existing?.id ?: 0L,
            uuid = metadata.uuid,
            name = metadata.name.ifBlank { fileName.substringBeforeLast('.') },
            description = metadata.description,
            version = metadata.version,
            minEngineVersion = metadata.minEngineVersion,
            type = metadata.type.name,
            fileName = fileName,
            storedPath = storedFile.absolutePath,
            iconPath = metadata.iconPath,
            sizeBytes = storedFile.length(),
            isEnabled = existing?.isEnabled ?: true,
            importedAt = System.currentTimeMillis(),
            author = metadata.author.ifBlank { authorHint },
            loadOrder = nextOrder,
            isFavorite = existing?.isFavorite ?: false,
            sourceUrl = sourceUrl ?: existing?.sourceUrl,
            subCategory = metadata.subCategory,
            updatedAt = System.currentTimeMillis(),
            latestVersion = null,
            updateUrl = null
        )
        if (existing != null) {
            runCatching { File(existing.storedPath).takeIf { it != storedFile }?.delete() }
            existing.iconPath?.let { runCatching { File(it).takeIf { f -> f.absolutePath != metadata.iconPath }?.delete() } }
        }
        val rowId = addonDao.insert(entity)
        return entity.copy(id = if (rowId > 0L) rowId else entity.id).toModel()
    }

    suspend fun toggleEnabled(id: Long, enabled: Boolean) {
        addonDao.setEnabled(id, enabled)
    }

    suspend fun toggleFavorite(id: Long, favorite: Boolean) {
        addonDao.setFavorite(id, favorite)
    }

    suspend fun moveLoadOrder(currentList: List<AddonItem>, itemId: Long, delta: Int) = withContext(Dispatchers.IO) {
        val sorted = currentList.sortedWith(compareBy<AddonItem> { it.loadOrder }.thenByDescending { it.importedAt })
        val idx = sorted.indexOfFirst { it.id == itemId }
        if (idx < 0) return@withContext
        val targetIdx = (idx + delta).coerceIn(0, sorted.lastIndex)
        if (idx == targetIdx) return@withContext
        val mutable = sorted.toMutableList()
        val moved = mutable.removeAt(idx)
        mutable.add(targetIdx, moved)
        mutable.forEachIndexed { index, item ->
            addonDao.setLoadOrder(item.id, index)
        }
    }

    suspend fun markUpdateAvailable(id: Long, latestVersion: String?, updateUrl: String?) {
        addonDao.setUpdateInfo(id, latestVersion, updateUrl)
    }

    suspend fun delete(item: AddonItem) = withContext(Dispatchers.IO) {
        runCatching { File(item.storedPath).delete() }
        item.iconPath?.let { runCatching { File(it).delete() } }
        addonDao.delete(item.toEntity())
    }

    /**
     * Writes Bedrock-native `global_resource_packs.json` and `global_behavior_packs.json`
     * into the specified isolated instance's `games/com.mojang/minecraftpe/` directory
     * matching the exact `[ { "pack_id": "...", "version": [M, m, p] } ]` schema.
     */
    suspend fun applyPackOrderToInstance(
        gameDataDir: File,
        orderedPacks: List<AddonItem>
    ): Result<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val mcpeDir = File(gameDataDir, "minecraftpe").apply { mkdirs() }
            val enabled = orderedPacks.filter { it.isEnabled && it.uuid.isNotBlank() }
                .sortedBy { it.loadOrder }

            val rpArr = com.google.gson.JsonArray()
            val bpArr = com.google.gson.JsonArray()
            for (pack in enabled) {
                val obj = com.google.gson.JsonObject().apply {
                    addProperty("pack_id", pack.uuid)
                    val verArr = com.google.gson.JsonArray()
                    val parts = pack.version.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
                    verArr.add(parts.getOrElse(0) { 1 })
                    verArr.add(parts.getOrElse(1) { 0 })
                    verArr.add(parts.getOrElse(2) { 0 })
                    add("version", verArr)
                }
                when (pack.type) {
                    AddonType.RESOURCE_PACK, AddonType.SKIN_PACK -> rpArr.add(obj)
                    AddonType.BEHAVIOR_PACK -> bpArr.add(obj)
                    AddonType.ADDON -> {
                        rpArr.add(obj)
                        bpArr.add(obj)
                    }
                    else -> Unit
                }
            }
            val gson = com.google.gson.GsonBuilder().setPrettyPrinting().create()
            File(mcpeDir, "global_resource_packs.json").writeText(gson.toJson(rpArr))
            File(mcpeDir, "global_behavior_packs.json").writeText(gson.toJson(bpArr))
            rpArr.size() to bpArr.size()
        }
    }

    fun openInMinecraft(item: AddonItem, minecraftPackage: String? = null): Result<String> = runCatching {
        val file = File(item.storedPath)
        require(file.exists()) { "Stored addon file is missing" }
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/octet-stream")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!minecraftPackage.isNullOrBlank() && minecraftPackage != "auto") {
                setPackage(minecraftPackage)
            }
        }
        val target = intent.resolveActivity(context.packageManager)
            ?: throw IllegalStateException("No app found to open ${item.fileName}. Ensure Minecraft Bedrock is installed.")
        context.startActivity(intent)
        target.packageName
    }

    private fun verifyZipHeader(file: File) {
        require(file.length() >= 4L) { "Archive file is empty or corrupted" }
        val header = ByteArray(4)
        file.inputStream().use { it.read(header) }
        val isZip = header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
        require(isZip) { "Invalid package: file is not a valid ZIP/.mcpack/.mcaddon archive" }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .take(96)
            .ifBlank { "pack.mcpack" }

    private data class ParsedMeta(
        val uuid: String,
        val name: String,
        val description: String,
        val version: String,
        val minEngineVersion: String?,
        val type: AddonType,
        val iconPath: String?,
        val author: String,
        val subCategory: String
    )

    private fun inspectArchive(file: File, ext: String, destId: String): ParsedMeta {
        var manifestJson: JsonObject? = null
        var worldName: String? = null
        var hasLevelDat = false
        var hasUi = false
        var hasShaders = false
        var hasSounds = false
        var hasTextures = false
        var iconBytes: ByteArray? = null
        val nestedModuleTypes = mutableSetOf<String>()

        file.inputStream().buffered().use { fis ->
            ZipInputStream(fis).use { zis ->
                var entry = zis.nextEntry
                var entriesScanned = 0
                while (entry != null && entriesScanned < 5000) {
                    entriesScanned++
                    val name = entry.name.replace('\\', '/')
                    if (!entry.isDirectory && !name.contains("..")) {
                        val lower = name.lowercase()
                        when {
                            lower.contains("/ui/") || lower.startsWith("ui/") -> hasUi = true
                            lower.contains("/shaders/") || lower.startsWith("shaders/") || lower.contains("/materials/") || lower.endsWith(".material.bin") -> hasShaders = true
                            lower.contains("/sounds/") || lower.startsWith("sounds/") || lower.endsWith(".ogg") || lower.endsWith(".fsb") -> hasSounds = true
                            lower.contains("/textures/") || lower.startsWith("textures/") -> hasTextures = true
                        }
                        when {
                            lower == "manifest.json" || (lower.endsWith("/manifest.json") && name.count { it == '/' } <= 2) -> {
                                val bytes = readBounded(zis, 128 * 1024)
                                val parsed = parseManifest(bytes)
                                if (parsed != null) {
                                    if (manifestJson == null) manifestJson = parsed
                                    extractModuleTypes(parsed, nestedModuleTypes)
                                }
                            }
                            lower == "levelname.txt" || lower.endsWith("/levelname.txt") -> {
                                val bytes = readBounded(zis, 4096)
                                worldName = String(bytes, StandardCharsets.UTF_8).trim()
                            }
                            lower == "level.dat" || lower.endsWith("/level.dat") -> {
                                hasLevelDat = true
                            }
                            (lower == "pack_icon.png" || lower == "world_icon.jpeg" || lower.endsWith("/pack_icon.png")) && iconBytes == null -> {
                                iconBytes = readBounded(zis, 1024 * 1024)
                            }
                            ext == "mcaddon" && (lower.endsWith(".mcpack") || lower.endsWith(".zip")) && manifestJson == null -> {
                                val nestedBytes = readBounded(zis, 8 * 1024 * 1024)
                                runCatching {
                                    ZipInputStream(ByteArrayInputStream(nestedBytes)).use { nested ->
                                        var ne = nested.nextEntry
                                        while (ne != null) {
                                            val nl = ne.name.lowercase()
                                            if (nl == "manifest.json" || nl.endsWith("/manifest.json")) {
                                                parseManifest(readBounded(nested, 128 * 1024))?.let {
                                                    if (manifestJson == null) manifestJson = it
                                                    extractModuleTypes(it, nestedModuleTypes)
                                                }
                                            } else if (nl.endsWith("pack_icon.png") && iconBytes == null) {
                                                iconBytes = readBounded(nested, 1024 * 1024)
                                            }
                                            ne = nested.nextEntry
                                        }
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        val iconPath = iconBytes?.let { bytes ->
            val out = File(iconsDir, "$destId.png")
            out.writeBytes(bytes)
            out.absolutePath
        }

        if (ext == "mcworld" || hasLevelDat) {
            return ParsedMeta(
                uuid = "world-$destId",
                name = worldName ?: file.nameWithoutExtension,
                description = "Minecraft Bedrock World archive",
                version = "World",
                minEngineVersion = null,
                type = AddonType.WORLD,
                iconPath = iconPath,
                author = "",
                subCategory = "WORLDS"
            )
        }

        val header = manifestJson?.getAsJsonObject("header")
        val metadata = manifestJson?.getAsJsonObject("metadata")
        val authors = metadata?.getAsJsonArray("authors")?.mapNotNull { runCatching { it.asString }.getOrNull() }?.joinToString(", ").orEmpty()
        val uuid = header?.get("uuid")?.asString ?: destId
        val name = header?.get("name")?.asString ?: file.nameWithoutExtension
        val desc = header?.get("description")?.asString ?: ""
        val ver = formatVersionArray(header?.get("version")) ?: "1.0.0"
        val minEngine = formatVersionArray(header?.get("min_engine_version"))

        val type = when {
            ext == "mcaddon" || (nestedModuleTypes.contains("resources") && (nestedModuleTypes.contains("data") || nestedModuleTypes.contains("script"))) -> AddonType.ADDON
            nestedModuleTypes.contains("world_template") -> AddonType.WORLD
            nestedModuleTypes.contains("skin_pack") -> AddonType.SKIN_PACK
            nestedModuleTypes.contains("data") || nestedModuleTypes.contains("script") -> AddonType.BEHAVIOR_PACK
            nestedModuleTypes.contains("resources") -> AddonType.RESOURCE_PACK
            else -> AddonType.UNKNOWN
        }

        val subCategory = when {
            type == AddonType.WORLD -> "WORLDS"
            type == AddonType.SKIN_PACK -> "SKINS"
            hasShaders -> "SHADERS"
            hasUi -> "UI"
            hasSounds && !hasTextures -> "SOUNDS"
            type == AddonType.BEHAVIOR_PACK -> "BEHAVIOR"
            type == AddonType.ADDON -> "ADDONS"
            else -> "TEXTURES"
        }

        return ParsedMeta(uuid, name, desc, ver, minEngine, type, iconPath, authors, subCategory)
    }

    private fun parseManifest(bytes: ByteArray): JsonObject? = runCatching {
        val text = String(bytes, StandardCharsets.UTF_8).trimStart('\uFEFF')
        JsonParser.parseString(text).asJsonObject
    }.getOrNull()

    private fun extractModuleTypes(obj: JsonObject, out: MutableSet<String>) {
        val modules = obj.getAsJsonArray("modules") ?: return
        for (el in modules) {
            val type = runCatching { el.asJsonObject.get("type")?.asString?.lowercase() }.getOrNull()
            if (!type.isNullOrBlank()) out.add(type)
        }
    }

    private fun formatVersionArray(element: com.google.gson.JsonElement?): String? {
        if (element == null || element.isJsonNull) return null
        return if (element.isJsonArray) {
            element.asJsonArray.mapNotNull { runCatching { it.asInt }.getOrNull() }.joinToString(".")
                .takeIf { it.isNotBlank() }
        } else {
            runCatching { element.asString }.getOrNull()?.takeIf { it.isNotBlank() }
        }
    }

    private fun readBounded(zis: ZipInputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (total < maxBytes) {
            val n = zis.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (n <= 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun AddonEntity.toModel() = AddonItem(
        id = id,
        uuid = uuid,
        name = name,
        description = description,
        version = version,
        minEngineVersion = minEngineVersion,
        type = runCatching { AddonType.valueOf(type) }.getOrDefault(AddonType.UNKNOWN),
        fileName = fileName,
        storedPath = storedPath,
        iconPath = iconPath,
        sizeBytes = sizeBytes,
        isEnabled = isEnabled,
        importedAt = importedAt,
        author = author,
        loadOrder = loadOrder,
        isFavorite = isFavorite,
        sourceUrl = sourceUrl,
        subCategory = subCategory,
        updatedAt = updatedAt,
        latestVersion = latestVersion,
        updateUrl = updateUrl
    )

    private fun AddonItem.toEntity() = AddonEntity(
        id = id,
        uuid = uuid,
        name = name,
        description = description,
        version = version,
        minEngineVersion = minEngineVersion,
        type = type.name,
        fileName = fileName,
        storedPath = storedPath,
        iconPath = iconPath,
        sizeBytes = sizeBytes,
        isEnabled = isEnabled,
        importedAt = importedAt,
        author = author,
        loadOrder = loadOrder,
        isFavorite = isFavorite,
        sourceUrl = sourceUrl,
        subCategory = subCategory,
        updatedAt = updatedAt,
        latestVersion = latestVersion,
        updateUrl = updateUrl
    )
}
