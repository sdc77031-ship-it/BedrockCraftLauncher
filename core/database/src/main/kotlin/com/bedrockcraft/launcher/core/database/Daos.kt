package com.bedrockcraft.launcher.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY isFavorite DESC, COALESCE(lastConnectedAt, 0) DESC, createdAt DESC")
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE lastConnectedAt IS NOT NULL ORDER BY lastConnectedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 5): Flow<List<ServerEntity>>

    @Query("SELECT COUNT(*) FROM servers")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ServerEntity): Long

    @Update
    suspend fun update(entity: ServerEntity)

    @Delete
    suspend fun delete(entity: ServerEntity)

    @Query("UPDATE servers SET lastConnectedAt = :timestamp, connectCount = connectCount + 1 WHERE id = :id")
    suspend fun recordConnection(id: Long, timestamp: Long)

    @Query("UPDATE servers SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)
}

@Dao
interface AddonDao {
    @Query("SELECT * FROM addons ORDER BY loadOrder ASC, importedAt DESC")
    fun observeAll(): Flow<List<AddonEntity>>

    @Query("SELECT * FROM addons WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): AddonEntity?

    @Query("SELECT COALESCE(MAX(loadOrder), 0) FROM addons")
    suspend fun maxLoadOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AddonEntity): Long

    @Update
    suspend fun update(entity: AddonEntity)

    @Query("UPDATE addons SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE addons SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE addons SET loadOrder = :loadOrder WHERE id = :id")
    suspend fun setLoadOrder(id: Long, loadOrder: Int)

    @Query("UPDATE addons SET latestVersion = :latestVersion, updateUrl = :updateUrl WHERE id = :id")
    suspend fun setUpdateInfo(id: Long, latestVersion: String?, updateUrl: String?)

    @Delete
    suspend fun delete(entity: AddonEntity)
}

@Dao
interface ForgeFavoriteDao {
    @Query("SELECT itemId FROM forge_favorites")
    fun observeIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ForgeFavoriteEntity)

    @Query("DELETE FROM forge_favorites WHERE itemId = :itemId")
    suspend fun delete(itemId: String)
}

@Dao
interface NewsDao {
    @Query("SELECT * FROM cached_news ORDER BY date DESC LIMIT 25")
    fun observeAll(): Flow<List<NewsCacheEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<NewsCacheEntity>)

    @Query("DELETE FROM cached_news")
    suspend fun clear()
}

@Dao
interface SocialDao {
    @Query("SELECT * FROM direct_messages WHERE peerId = :peerId ORDER BY createdAt ASC")
    fun observeMessages(peerId: String): Flow<List<DirectMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: DirectMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<DirectMessageEntity>)

    @Query("SELECT * FROM friends_cache ORDER BY online DESC, displayName ASC")
    fun observeFriends(): Flow<List<FriendCacheEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFriends(friends: List<FriendCacheEntity>)

    @Query("DELETE FROM friends_cache")
    suspend fun clearFriends()

    @Query("SELECT * FROM app_notifications ORDER BY createdAt DESC LIMIT 100")
    fun observeNotifications(): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM app_notifications WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotification(notification: NotificationEntity)

    @Query("UPDATE app_notifications SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM app_notifications")
    suspend fun clearNotifications()
}
