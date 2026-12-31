package com.lumenvid.data.di

import android.content.Context
import com.lumenvid.data.db.LumenvidDatabase
import com.lumenvid.data.db.ProfileDao
import dagger.Module
import dagger.Provides
import dagger.hilt.android.InstallIn
import dagger.hilt.android.components.SingletonComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Singleton
    @Provides
    fun provideDatabase(@ApplicationContext context: Context): LumenvidDatabase {
        return androidx.room.Room.databaseBuilder(
            context.applicationContext,
            LumenvidDatabase::class.java,
            "lumenvid_database"
        ).build()
    }

    @Singleton
    @Provides
    fun provideProfileDao(database: LumenvidDatabase): ProfileDao {
        return database.profileDao()
    }
}
