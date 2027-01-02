package com.lumenvid.data.remote

import com.lumenvid.data.datastore.ProfileDataStore
import com.lumenvid.domain.repository.YouTubeApiKeyProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phase 4: per-device YouTube API key storage. Lives in the device-global
 * "app_global" DataStore namespace (not a profile namespace), so profile
 * backups (which export per-profile namespaces only) NEVER contain the key.
 * Never logged anywhere.
 */
@Singleton
class DataStoreApiKeyProvider @Inject constructor(
    private val profileDataStore: ProfileDataStore
) : YouTubeApiKeyProvider {

    override suspend fun getApiKey(): String =
        profileDataStore.readString(API_KEY_SCOPE, API_KEY_KEY, DEFAULT)

    override suspend fun saveApiKey(key: String) {
        profileDataStore.saveString(API_KEY_SCOPE, API_KEY_KEY, key.trim())
    }

    override suspend fun clearApiKey() {
        profileDataStore.saveString(API_KEY_SCOPE, API_KEY_KEY, "")
    }

    private companion object {
        const val API_KEY_SCOPE = "app_global"
        const val API_KEY_KEY = "youtube_api_key"
        const val DEFAULT = ""
    }
}
