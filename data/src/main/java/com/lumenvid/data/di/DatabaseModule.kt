package com.lumenvid.data.di

import android.content.Context
import com.lumenvid.data.db.FavoriteVideoDao
import com.lumenvid.data.db.LumenvidDatabase
import com.lumenvid.data.db.PlaylistDao
import com.lumenvid.data.db.ProfileDao
import com.lumenvid.data.db.StudyMemoDao
import com.lumenvid.data.db.SubscribedChannelDao
import com.lumenvid.data.db.WatchHistoryDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Singleton
    @Provides
    fun provideDatabase(@ApplicationContext context: Context): LumenvidDatabase {
        // DATA-01: destructive migration removed; user data survives schema changes.
        return androidx.room.Room.databaseBuilder(
            context.applicationContext,
            LumenvidDatabase::class.java,
            "lumenvid_database"
        )
            .addMigrations(
                LumenvidDatabase.MIGRATION_1_2,
                LumenvidDatabase.MIGRATION_2_3,
                LumenvidDatabase.MIGRATION_3_4
            )
            .build()
    }

    @Singleton
    @Provides
    fun provideProfileDao(database: LumenvidDatabase): ProfileDao {
        return database.profileDao()
    }

    @Singleton
    @Provides
    fun provideFavoriteVideoDao(database: LumenvidDatabase): FavoriteVideoDao {
        return database.favoriteVideoDao()
    }

    @Singleton
    @Provides
    fun provideSubscribedChannelDao(database: LumenvidDatabase): SubscribedChannelDao {
        return database.subscribedChannelDao()
    }

    @Singleton
    @Provides
    fun providePlaylistDao(database: LumenvidDatabase): PlaylistDao {
        return database.playlistDao()
    }

    @Singleton
    @Provides
    fun provideWatchHistoryDao(database: LumenvidDatabase): WatchHistoryDao {
        return database.watchHistoryDao()
    }

    @Singleton
    @Provides
    fun provideStudyMemoDao(database: LumenvidDatabase): StudyMemoDao {
        return database.studyMemoDao()
    }
}
