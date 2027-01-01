package com.lumenvid.data.datastore

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.lumenvidDataStore by preferencesDataStore(name = "lumenvid_preferences")

@Singleton
class ProfileDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.lumenvidDataStore

    private fun namespacedKey(profileId: String, key: String) = "${profileId}:$key"

    suspend fun saveString(profileId: String, key: String, value: String) {
        dataStore.edit { preferences ->
            preferences[stringPreferencesKey(namespacedKey(profileId, key))] = value
        }
    }

    suspend fun readString(profileId: String, key: String, default: String = ""): String {
        val preferences = dataStore.data.first()
        return preferences[stringPreferencesKey(namespacedKey(profileId, key))] ?: default
    }

    suspend fun clearNamespace(profileId: String) {
        val prefix = "${profileId}:"
        dataStore.edit { preferences ->
            preferences.asMap().keys
                .filter { it.name.startsWith(prefix) }
                .forEach { preferences.remove(it) }
        }
    }
}
