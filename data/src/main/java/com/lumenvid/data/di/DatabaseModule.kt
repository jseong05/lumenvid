package com.lumenvid.data.di

import android.content.Context
import com.lumenvid.data.db.LumenvidDatabase
import com.lumenvid.data.db.ProfileDao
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
            .addMigrations(LumenvidDatabase.MIGRATION_1_2, LumenvidDatabase.MIGRATION_2_3)
            .build()
    }

    @Singleton
    @Provides
    fun provideProfileDao(database: LumenvidDatabase): ProfileDao {
        return database.profileDao()
    }
}
