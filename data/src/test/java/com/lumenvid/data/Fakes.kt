package com.lumenvid.data

import com.lumenvid.data.datastore.ProfileDataStore
import com.lumenvid.data.db.FavoriteVideoDao
import com.lumenvid.data.db.FavoriteVideoEntity
import com.lumenvid.data.db.PlaylistDao
import com.lumenvid.data.db.PlaylistEntity
import com.lumenvid.data.db.PlaylistItemEntity
import com.lumenvid.data.db.ProfileDao
import com.lumenvid.data.db.ProfileEntity
import com.lumenvid.data.db.StudyMemoDao
import com.lumenvid.data.db.StudyMemoEntity
import com.lumenvid.data.db.SubscribedChannelDao
import com.lumenvid.data.db.SubscribedChannelEntity
import com.lumenvid.data.db.WatchHistoryDao
import com.lumenvid.data.db.WatchHistoryEntity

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

// ---- Phase 4 content DAO fakes (PROFILE-05 isolation testing) ----

/** Mirrors the (profileId, videoId) unique index + REPLACE semantics. */
internal class FakeFavoriteVideoDao : FavoriteVideoDao {
    val rows = linkedMapOf<Long, FavoriteVideoEntity>()
    private var nextId = 1L

    override suspend fun getAll(profileId: String): List<FavoriteVideoEntity> =
        rows.values.filter { it.profileId == profileId }.sortedByDescending { it.addedAt }

    override suspend fun exists(profileId: String, videoId: String): Boolean =
        rows.values.any { it.profileId == profileId && it.videoId == videoId }

    override suspend fun insert(entity: FavoriteVideoEntity) {
        val existing = rows.values.firstOrNull {
            it.profileId == entity.profileId && it.videoId == entity.videoId
        }
        if (existing != null) {
            rows[existing.id] = entity.copy(id = existing.id)
        } else {
            rows[nextId] = entity.copy(id = nextId)
            nextId++
        }
    }

    override suspend fun delete(profileId: String, videoId: String) {
        rows.entries.removeIf { it.value.profileId == profileId && it.value.videoId == videoId }
    }
}

internal class FakeSubscribedChannelDao : SubscribedChannelDao {
    val rows = linkedMapOf<Long, SubscribedChannelEntity>()
    private var nextId = 1L

    override suspend fun getAll(profileId: String): List<SubscribedChannelEntity> =
        rows.values.filter { it.profileId == profileId }.sortedByDescending { it.addedAt }

    override suspend fun exists(profileId: String, channelId: String): Boolean =
        rows.values.any { it.profileId == profileId && it.channelId == channelId }

    override suspend fun insert(entity: SubscribedChannelEntity) {
        if (rows.values.any { it.profileId == entity.profileId && it.channelId == entity.channelId }) {
            return // IGNORE conflict policy
        }
        rows[nextId] = entity.copy(id = nextId)
        nextId++
    }

    override suspend fun delete(profileId: String, channelId: String) {
        rows.entries.removeIf { it.value.profileId == profileId && it.value.channelId == channelId }
    }
}

internal class FakePlaylistDao : PlaylistDao {
    val playlists = linkedMapOf<Long, PlaylistEntity>()
    val items = linkedMapOf<Long, PlaylistItemEntity>()
    private var nextPlaylistId = 1L
    private var nextItemId = 1L

    override suspend fun getAll(profileId: String): List<PlaylistEntity> =
        playlists.values.filter { it.profileId == profileId }.sortedByDescending { it.createdAt }

    override suspend fun getById(profileId: String, playlistId: Long): PlaylistEntity? =
        playlists[playlistId]?.takeIf { it.profileId == profileId }

    override suspend fun insert(entity: PlaylistEntity): Long {
        val id = nextPlaylistId++
        playlists[id] = entity.copy(id = id)
        return id
    }

    override suspend fun rename(profileId: String, playlistId: Long, name: String) {
        playlists[playlistId]?.takeIf { it.profileId == profileId }?.let {
            playlists[playlistId] = it.copy(name = name)
        }
    }

    override suspend fun delete(profileId: String, playlistId: Long) {
        playlists[playlistId]?.takeIf { it.profileId == profileId } ?: return
        playlists.remove(playlistId)
        items.entries.removeIf { it.value.playlistId == playlistId } // CASCADE
    }

    override suspend fun getItems(profileId: String, playlistId: Long): List<PlaylistItemEntity> =
        items.values
            .filter { it.profileId == profileId && it.playlistId == playlistId }
            .sortedWith(compareBy({ it.position }, { it.addedAt }))

    override suspend fun nextPosition(profileId: String, playlistId: Long): Int =
        (items.values
            .filter { it.profileId == profileId && it.playlistId == playlistId }
            .maxOfOrNull { it.position } ?: -1) + 1

    override suspend fun insertItem(entity: PlaylistItemEntity) {
        if (items.values.any {
                it.playlistId == entity.playlistId && it.videoId == entity.videoId
            }
        ) {
            return // IGNORE conflict policy
        }
        val id = nextItemId++
        items[id] = entity.copy(id = id)
    }

    override suspend fun deleteItem(profileId: String, playlistId: Long, itemId: Long) {
        val row = items[itemId] ?: return
        if (row.profileId == profileId && row.playlistId == playlistId) items.remove(itemId)
    }

    override suspend fun playlistExists(profileId: String, playlistId: Long): Boolean =
        playlists[playlistId]?.profileId == profileId
}

internal class FakeWatchHistoryDao : WatchHistoryDao {
    val rows = linkedMapOf<Long, WatchHistoryEntity>()
    private var nextId = 1L

    override suspend fun getRecent(profileId: String): List<WatchHistoryEntity> =
        rows.values.filter { it.profileId == profileId }.sortedByDescending { it.watchedAt }

    override suspend fun upsert(entity: WatchHistoryEntity) {
        val existing = rows.values.firstOrNull {
            it.profileId == entity.profileId && it.videoId == entity.videoId
        }
        if (existing != null) {
            rows[existing.id] = entity.copy(id = existing.id)
        } else {
            rows[nextId] = entity.copy(id = nextId)
            nextId++
        }
    }

    override suspend fun clear(profileId: String) {
        rows.entries.removeIf { it.value.profileId == profileId }
    }
}

/** Mirrors the real StudyMemoDao SQL: every statement is profileId-scoped. */
internal class FakeStudyMemoDao : StudyMemoDao {
    val rows = linkedMapOf<Long, StudyMemoEntity>()
    private var nextId = 1L

    override suspend fun getAll(profileId: String): List<StudyMemoEntity> =
        rows.values
            .filter { it.profileId == profileId }
            .sortedByDescending { it.createdAt }

    override suspend fun getByMedia(profileId: String, mediaKey: String): List<StudyMemoEntity> =
        rows.values
            .filter { it.profileId == profileId && it.mediaKey == mediaKey }
            .sortedBy { it.timestampMs }

    override suspend fun insert(entity: StudyMemoEntity): Long {
        val id = nextId
        nextId++
        rows[id] = entity.copy(id = id)
        return id
    }

    override suspend fun updateContent(
        profileId: String,
        memoId: Long,
        content: String,
        folder: String,
        updatedAt: Long
    ) {
        val existing = rows[memoId] ?: return
        if (existing.profileId != profileId) return // scoping contract under test
        rows[memoId] = existing.copy(content = content, folder = folder, updatedAt = updatedAt)
    }

    override suspend fun delete(profileId: String, memoId: Long) {
        val existing = rows[memoId] ?: return
        if (existing.profileId != profileId) return // scoping contract under test
        rows.remove(memoId)
    }
}
