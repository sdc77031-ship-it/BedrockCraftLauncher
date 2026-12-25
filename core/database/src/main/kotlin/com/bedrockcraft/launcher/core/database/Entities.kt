package com.bedrockcraft.launcher.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val host: String,
    val port: Int,
    val isFavorite: Boolean,
    val notes: String,
    val lastConnectedAt: Long?,
    val connectCount: Int,
    val createdAt: Long
)

@Entity(tableName = "addons")
data class AddonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val name: String,
    val description: String,
    val version: String,
    val minEngineVersion: String?,
    val type: String,
    val fileName: String,
    val storedPath: String,
    val iconPath: String?,
    val sizeBytes: Long,
    val isEnabled: Boolean,
    val importedAt: Long,
    val author: String = "",
    val loadOrder: Int = 0,
    val isFavorite: Boolean = false,
    val sourceUrl: String? = null,
    val subCategory: String = "",
    val updatedAt: Long = 0L,
    val latestVersion: String? = null,
    val updateUrl: String? = null
)

@Entity(tableName = "forge_favorites")
data class ForgeFavoriteEntity(
    @PrimaryKey val itemId: String,
    val savedAt: Long
)

@Entity(tableName = "cached_news")
data class NewsCacheEntity(
    @PrimaryKey val id: String,
    val title: String,
    val summary: String,
    val date: String,
    val category: String,
    val imageUrl: String?,
    val readMoreUrl: String?,
    val cachedAt: Long
)

@Entity(tableName = "direct_messages")
data class DirectMessageEntity(
    @PrimaryKey val id: String,
    val peerId: String,
    val fromId: String,
    val fromName: String,
    val toId: String,
    val text: String,
    val createdAt: Long
)

@Entity(tableName = "app_notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val body: String,
    val payloadRoomId: String?,
    val payloadPeerId: String?,
    val isRead: Boolean,
    val createdAt: Long
)

@Entity(tableName = "friends_cache")
data class FriendCacheEntity(
    @PrimaryKey val friendshipId: String,
    val userId: String,
    val displayName: String,
    val gamertag: String,
    val friendCode: String,
    val status: String,
    val direction: String,
    val online: Boolean,
    val currentRoomId: String?,
    val currentRoomName: String?
)
