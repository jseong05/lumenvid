package com.lumenvid.data.di

import com.lumenvid.data.repository.ProfileBackupRepositoryImpl
import com.lumenvid.data.repository.ProfileContentRepositoryImpl
import com.lumenvid.data.repository.ProfileLockRepositoryImpl
import com.lumenvid.data.remote.DataStoreApiKeyProvider
import com.lumenvid.data.remote.YouTubeRepositoryImpl
import com.lumenvid.domain.repository.ProfileBackupRepository
import com.lumenvid.domain.repository.ProfileContentRepository
import com.lumenvid.domain.repository.ProfileLockRepository
import com.lumenvid.domain.repository.YouTubeApiKeyProvider
import com.lumenvid.domain.repository.YouTubeRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Repository interface bindings (lock/backup: Phase 3, content/YouTube: Phase 4). */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindingsModule {

    @Binds
    @Singleton
    abstract fun bindProfileLockRepository(impl: ProfileLockRepositoryImpl): ProfileLockRepository

    @Binds
    @Singleton
    abstract fun bindProfileBackupRepository(impl: ProfileBackupRepositoryImpl): ProfileBackupRepository

    @Binds
    @Singleton
    abstract fun bindProfileContentRepository(impl: ProfileContentRepositoryImpl): ProfileContentRepository

    @Binds
    @Singleton
    abstract fun bindYouTubeRepository(impl: YouTubeRepositoryImpl): YouTubeRepository

    @Binds
    @Singleton
    abstract fun bindYouTubeApiKeyProvider(impl: DataStoreApiKeyProvider): YouTubeApiKeyProvider
}
