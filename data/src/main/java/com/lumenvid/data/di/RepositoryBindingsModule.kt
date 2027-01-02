package com.lumenvid.data.di

import com.lumenvid.data.repository.ProfileBackupRepositoryImpl
import com.lumenvid.data.repository.ProfileLockRepositoryImpl
import com.lumenvid.domain.repository.ProfileBackupRepository
import com.lumenvid.domain.repository.ProfileLockRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Phase 3 Part 2: interface bindings for the lock + backup repositories. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindingsModule {

    @Binds
    @Singleton
    abstract fun bindProfileLockRepository(impl: ProfileLockRepositoryImpl): ProfileLockRepository

    @Binds
    @Singleton
    abstract fun bindProfileBackupRepository(impl: ProfileBackupRepositoryImpl): ProfileBackupRepository
}
