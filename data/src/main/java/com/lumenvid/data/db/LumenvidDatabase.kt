package com.lumenvid.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * DATA-01: fallbackToDestructiveMigration removed. Every schema change from now on
 * requires an explicit Migration registered in DatabaseModule.addMigrations().
 *
 * Schema export decision: exportSchema stays FALSE for now. Phase 4's v3 tables
 * are hand-written SQL (MIGRATION_2_3) and Room verifies table shape at runtime
 * (TableInfo identity/foreign-key/index comparison), so correctness relies on
 * exact SQL; committing generated schema JSONs is scheduled before the next
 * migration so future v3->v4 steps can be machine-verified in tests.
 *
 * Version note: colorKey/iconKey were introduced at "v2" via destructive
 * migration in Phase 3 Part 1 (MIGRATION_1_2 covers installs still on v1).
 * Phase 4 (PROFILE-05) adds five per-profile content tables at v3 — the
 * existing `profiles` table and its rows are untouched.
 */
@Database(
    entities = [
        ProfileEntity::class,
        FavoriteVideoEntity::class,
        SubscribedChannelEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        WatchHistoryEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class LumenvidDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun favoriteVideoDao(): FavoriteVideoDao
    abstract fun subscribedChannelDao(): SubscribedChannelDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun watchHistoryDao(): WatchHistoryDao

    companion object {
        /**
         * v1 -> v2 (DATA-01): add per-profile customization columns with defaults.
         * SQLite requires a DEFAULT clause when adding a NOT NULL column to a table
         * that may already hold rows. The entity declares no @ColumnInfo defaultValue,
         * so Room tolerates this DB-side default during migration validation.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE profiles ADD COLUMN colorKey TEXT NOT NULL DEFAULT 'violet'"
                )
                db.execSQL(
                    "ALTER TABLE profiles ADD COLUMN iconKey TEXT NOT NULL DEFAULT 'person'"
                )
            }
        }

        /**
         * v2 -> v3 (PROFILE-05): five per-profile content tables. Every table has
         * a profileId foreign key -> profiles(id) ON DELETE CASCADE (AGENTS.md
         * PROFILE-05 rule) and a profileId index; unique composite indexes
         * prevent duplicate favorites/playlist entries/subscriptions. Column
         * order, names, types and index names must match the @Entity definitions
         * exactly (Room validates via TableInfo at open time).
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorite_videos` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` TEXT NOT NULL, " +
                        "`videoId` TEXT NOT NULL, " +
                        "`channelId` TEXT, " +
                        "`title` TEXT NOT NULL, " +
                        "`channelTitle` TEXT NOT NULL, " +
                        "`thumbnailUrl` TEXT NOT NULL, " +
                        "`durationSeconds` INTEGER NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_favorite_videos_profileId` " +
                        "ON `favorite_videos` (`profileId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_favorite_videos_profileId_videoId` " +
                        "ON `favorite_videos` (`profileId`, `videoId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subscribed_channels` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` TEXT NOT NULL, " +
                        "`channelId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`thumbnailUrl` TEXT NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_subscribed_channels_profileId` " +
                        "ON `subscribed_channels` (`profileId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_subscribed_channels_profileId_channelId` " +
                        "ON `subscribed_channels` (`profileId`, `channelId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playlists` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlists_profileId` " +
                        "ON `playlists` (`profileId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playlist_items` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` TEXT NOT NULL, " +
                        "`playlistId` INTEGER NOT NULL, " +
                        "`videoId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`channelTitle` TEXT NOT NULL, " +
                        "`thumbnailUrl` TEXT NOT NULL, " +
                        "`durationSeconds` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`playlistId`) REFERENCES `playlists`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_items_profileId` " +
                        "ON `playlist_items` (`profileId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_items_playlistId` " +
                        "ON `playlist_items` (`playlistId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_playlist_items_playlistId_videoId` " +
                        "ON `playlist_items` (`playlistId`, `videoId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watch_history` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` TEXT NOT NULL, " +
                        "`videoId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`channelTitle` TEXT NOT NULL, " +
                        "`thumbnailUrl` TEXT NOT NULL, " +
                        "`lastPositionMs` INTEGER NOT NULL, " +
                        "`watchedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_watch_history_profileId` " +
                        "ON `watch_history` (`profileId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_watch_history_profileId_videoId` " +
                        "ON `watch_history` (`profileId`, `videoId`)"
                )
            }
        }
    }
}
