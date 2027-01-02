package com.lumenvid.data

import com.lumenvid.data.datastore.ProfileDataStore
import com.lumenvid.data.db.ProfileDao
import com.lumenvid.data.db.ProfileEntity

/**
 * Shared in-memory fakes for :data unit tests. FakeProfileDao deliberately does
 * NOT override the @Transaction default methods (setActiveProfile /
 * deleteAndPromoteActive) so the real transaction logic is executed in tests.
 */
internal class FakeProfileDao : ProfileDao {
    val rows = linkedMapOf<String, ProfileEntity>()

    override suspend fun insert(profile: ProfileEntity) {
        rows[profile.id] = profile // OnConflictStrategy.REPLACE semantics
    }

    override suspend fun delete(id: String) {
        rows.remove(id)
    }

    override suspend fun getById(id: String): ProfileEntity? = rows[id]

    override suspend fun getActive(): ProfileEntity? = rows.values.firstOrNull { it.isActive }

    override suspend fun getAll(): List<ProfileEntity> =
        rows.values.sortedByDescending { it.createdAt }

    override suspend fun clearActive() {
        rows.keys.toList().forEach { id ->
            rows[id] = rows.getValue(id).copy(isActive = false)
        }
    }

    override suspend fun activate(id: String) {
        rows[id]?.let { rows[id] = it.copy(isActive = true) }
    }

    override suspend fun getLatest(): ProfileEntity? = rows.values.maxByOrNull { it.createdAt }
}

/** Records calls and injects failures on demand. */
internal class FakeProfileDataStore : ProfileDataStore {
    val saved = mutableMapOf<String, String>()
    val clearedNamespaces = mutableListOf<String>()
    var clearError: Exception? = null

    override suspend fun saveString(profileId: String, key: String, value: String) {
        saved["$profileId:$key"] = value
    }

    override suspend fun readString(profileId: String, key: String, default: String): String =
        saved["$profileId:$key"] ?: default

    override suspend fun readNamespace(profileId: String): Map<String, String> =
        saved.mapNotNull { (fullKey, value) ->
            val rest = fullKey.removePrefix("$profileId:")
            if (rest != fullKey) rest to value else null
        }.toMap()

    override suspend fun clearNamespace(profileId: String) {
        clearError?.let { throw it }
        clearedNamespaces += profileId
        saved.keys.filter { it.startsWith("$profileId:") }.forEach { saved.remove(it) }
    }
}
