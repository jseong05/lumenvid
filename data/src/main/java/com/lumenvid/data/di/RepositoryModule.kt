package com.lumenvid.data.di

import com.lumenvid.data.repository.ProfileRepositoryImpl
import com.lumenvid.domain.repository.ProfileRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.android.InstallIn
import dagger.hilt.android.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Singleton
    @Provides
    fun provideProfileRepository(impl: ProfileRepositoryImpl): ProfileRepository = impl
}
