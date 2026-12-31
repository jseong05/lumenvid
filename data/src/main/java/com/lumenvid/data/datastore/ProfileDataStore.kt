package com.lumenvid.data.datastore

import android.content.Context
import androidx.datastore.preferences.PreferencesDataStore
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileDataStore @Inject constructor(
    private val context: Context
) {
    private val dataStore: PreferencesDataStore = context.dataStore

    private fun namespacedKey(profileId: String, key: String) = "${profileId}:$key"

    suspend fun saveString(profileId: String, key: String, value: String) {
        dataStore.edit { preferences ->
            preferences[stringPreferencesKey(namespacedKey(profileId, key))] = value
        }
    }

    suspend fun readString(profileId: String, key: String, default: String = ""): String {
        return dataStore.data.first().map { preferences ->
            preferences[stringPreferencesKey(namespacedKey(profileId, key))] ?: default
        }
    }
}
