package com.bedrockcraft.launcher.feature.servers

import com.bedrockcraft.launcher.core.database.ServerDao
import com.bedrockcraft.launcher.core.database.ServerEntity
import com.bedrockcraft.launcher.core.model.ServerEntry
import com.bedrockcraft.launcher.core.model.ServerPingStatus
import com.bedrockcraft.launcher.core.network.RakNetPinger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class ServersRepository(private val serverDao: ServerDao) {
    private val _pingStatuses = MutableStateFlow<Map<Long, ServerPingStatus>>(emptyMap())
    val pingStatuses: StateFlow<Map<Long, ServerPingStatus>> = _pingStatuses.asStateFlow()

    // Limit concurrent UDP sockets to protect RAM/battery on smartphones
    private val pingSemaphore = Semaphore(4)

    val servers: Flow<List<ServerEntry>> = serverDao.observeAll().map { list -> list.map { it.toModel() } }
    val recentServers: Flow<List<ServerEntry>> = serverDao.observeRecent(5).map { list -> list.map { it.toModel() } }

    suspend fun seedDefaultsIfEmpty() {
        if (serverDao.count() == 0) {
            val defaults = listOf(
                ServerEntity(name = "CubeCraft Games", host = "play.cubecraft.net", port = 19132, isFavorite = true, notes = "Official partner server", lastConnectedAt = null, connectCount = 0, createdAt = System.currentTimeMillis()),
                ServerEntity(name = "The Hive", host = "geo.hivebedrock.network", port = 19132, isFavorite = false, notes = "Minigames network", lastConnectedAt = null, connectCount = 0, createdAt = System.currentTimeMillis() - 1000),
                ServerEntity(name = "Lifeboat Network", host = "play.lbsg.net", port = 19132, isFavorite = false, notes = "Survival & BedWars", lastConnectedAt = null, connectCount = 0, createdAt = System.currentTimeMillis() - 2000)
            )
            defaults.forEach { serverDao.insert(it) }
        }
    }

    suspend fun addOrUpdate(entry: ServerEntry): Long = if (entry.id == 0L) {
        serverDao.insert(entry.toEntity())
    } else {
        serverDao.update(entry.toEntity())
        entry.id
    }

    suspend fun delete(entry: ServerEntry) {
        serverDao.delete(entry.toEntity())
        _pingStatuses.update { it - entry.id }
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) {
        serverDao.setFavorite(id, favorite)
    }

    suspend fun recordConnection(id: Long) {
        serverDao.recordConnection(id, System.currentTimeMillis())
    }

    suspend fun pingServer(entry: ServerEntry, timeoutMs: Int = 2500) {
        _pingStatuses.update { it + (entry.id to ServerPingStatus.Pinging) }
        val status = pingSemaphore.withPermit {
            RakNetPinger.ping(entry.host, entry.port, timeoutMs)
        }
        _pingStatuses.update { it + (entry.id to status) }
    }

    private fun ServerEntity.toModel() = ServerEntry(
        id = id,
        name = name,
        host = host,
        port = port,
        isFavorite = isFavorite,
        notes = notes,
        lastConnectedAt = lastConnectedAt,
        connectCount = connectCount,
        createdAt = createdAt
    )

    private fun ServerEntry.toEntity() = ServerEntity(
        id = id,
        name = name.trim(),
        host = host.trim(),
        port = port.coerceIn(1, 65535),
        isFavorite = isFavorite,
        notes = notes.trim(),
        lastConnectedAt = lastConnectedAt,
        connectCount = connectCount,
        createdAt = createdAt
    )
}
