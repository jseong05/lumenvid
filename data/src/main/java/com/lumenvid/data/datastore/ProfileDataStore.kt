package com.lumenvid.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * TEST-01: seam for unit-testing ProfileRepositoryImpl. The repository depends on
 * this interface, so tests swap in a fake to simulate DataStore failures
 * (IOException absorbed, CancellationException rethrown) without Robolectric.
 */
interface ProfileDataStore {
    suspend fun saveString(profileId: String, key: String, value: String)
    suspend fun readString(profileId: String, key: String, default: String): String

    /** All "${profileId}:key" -> value entries with the namespace prefix stripped
     *  (used by profile backup export; only String values are returned). */
    suspend fun readNamespace(profileId: String): Map<String, String>

    suspend fun clearNamespace(profileId: String)
}

/**
 * Preferences DataStore-backed implementation. One physical DataStore file holds
 * every profile's preferences behind "${profileId}:$key" namespaced keys
 * (TEST-02 covers the isolation + cleanup contract against a real DataStore).
 */
class ProfileDataStoreImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : ProfileDataStore {

    private fun namespacedKey(profileId: String, key: String) = "${profileId}:$key"

    override suspend fun saveString(profileId: String, key: String, value: String) {
        dataStore.edit { preferences ->
            preferences[stringPreferencesKey(namespacedKey(profileId, key))] = value
        }
    }

    override suspend fun readString(profileId: String, key: String, default: String): String {
        val preferences = dataStore.data.first()
        return preferences[stringPreferencesKey(namespacedKey(profileId, key))] ?: default
    }

    override suspend fun readNamespace(profileId: String): Map<String, String> {
        val prefix = "${profileId}:"
        return dataStore.data.first().asMap()
            .mapNotNull { (key, value) ->
                val stringValue = value as? String ?: return@mapNotNull null
                if (key.name.startsWith(prefix)) key.name.removePrefix(prefix) to stringValue else null
            }
            .toMap()
    }

    override suspend fun clearNamespace(profileId: String) {
        val prefix = "${profileId}:"
        dataStore.edit { preferences ->
            preferences.asMap().keys
                .filter { it.name.startsWith(prefix) }
                .forEach { preferences.remove(it) }
        }
    }
}
