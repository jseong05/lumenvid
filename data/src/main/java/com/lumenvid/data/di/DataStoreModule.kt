package com.lumenvid.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.lumenvid.data.datastore.ProfileDataStore
import com.lumenvid.data.datastore.ProfileDataStoreImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import androidx.datastore.preferences.preferencesDataStore
import javax.inject.Singleton

/** Application-wide single DataStore file (moved here when ProfileDataStore was
 *  split into interface + impl for TEST-01/02). */
internal val Context.lumenvidDataStore by preferencesDataStore(name = "lumenvid_preferences")

@Module
@InstallIn(SingletonComponent::class)
object PreferencesDataStoreModule {

    @Singleton
    @Provides
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return context.lumenvidDataStore
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ProfileDataStoreBindingModule {

    @Binds
    @Singleton
    abstract fun bindProfileDataStore(impl: ProfileDataStoreImpl): ProfileDataStore
}
