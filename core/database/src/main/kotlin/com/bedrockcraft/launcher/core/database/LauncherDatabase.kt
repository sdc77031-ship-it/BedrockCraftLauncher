package com.bedrockcraft.launcher.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ServerEntity::class,
        AddonEntity::class,
        NewsCacheEntity::class,
        DirectMessageEntity::class,
        NotificationEntity::class,
        FriendCacheEntity::class,
        ForgeFavoriteEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao
    abstract fun addonDao(): AddonDao
    abstract fun newsDao(): NewsDao
    abstract fun socialDao(): SocialDao
    abstract fun forgeFavoriteDao(): ForgeFavoriteDao

    companion object {
        @Volatile
        private var INSTANCE: LauncherDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE addons ADD COLUMN author TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE addons ADD COLUMN loadOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE addons ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE addons ADD COLUMN sourceUrl TEXT")
                db.execSQL("ALTER TABLE addons ADD COLUMN subCategory TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE addons ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE addons ADD COLUMN latestVersion TEXT")
                db.execSQL("ALTER TABLE addons ADD COLUMN updateUrl TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS forge_favorites (itemId TEXT NOT NULL PRIMARY KEY, savedAt INTEGER NOT NULL)"
                )
            }
        }

        fun getInstance(context: Context): LauncherDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LauncherDatabase::class.java,
                    "bedrockcraft_launcher.db"
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
