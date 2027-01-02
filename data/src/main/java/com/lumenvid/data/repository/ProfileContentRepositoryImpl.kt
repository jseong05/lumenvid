package com.lumenvid.data.repository

import com.lumenvid.data.datastore.LocalQueueSnapshotCodec
import com.lumenvid.data.datastore.ProfileDataStore
import com.lumenvid.data.db.FavoriteVideoDao
import com.lumenvid.data.db.FavoriteVideoEntity
import com.lumenvid.data.db.PlaylistDao
import com.lumenvid.data.db.PlaylistEntity
import com.lumenvid.data.db.PlaylistItemEntity
import com.lumenvid.data.db.StudyMemoDao
import com.lumenvid.data.db.StudyMemoEntity
import com.lumenvid.data.db.SubscribedChannelDao
import com.lumenvid.data.db.SubscribedChannelEntity
import com.lumenvid.data.db.WatchHistoryDao
import com.lumenvid.data.db.WatchHistoryEntity
import com.lumenvid.domain.model.FavoriteVideo
import com.lumenvid.domain.model.LocalQueueSnapshot
import com.lumenvid.domain.model.Playlist
import com.lumenvid.domain.model.PlaylistItemVideo
import com.lumenvid.domain.model.ProfileMode
import com.lumenvid.domain.model.StudyMemo
import com.lumenvid.domain.model.SubscribedChannel
import com.lumenvid.domain.model.WatchHistoryItem
import com.lumenvid.domain.model.YouTubeVideo
import com.lumenvid.domain.repository.ProfileContentRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PROFILE-05 implementation: thin DAO delegation — every DAO statement is
 * already scoped to profileId, so no cross-profile access is possible here.
 * This profileId scoping is covered by dedicated isolation unit tests.
 */
@Singleton
class ProfileContentRepositoryImpl @Inject constructor(
    private val favoriteVideoDao: FavoriteVideoDao,
    private val subscribedChannelDao: SubscribedChannelDao,
    private val playlistDao: PlaylistDao,
    private val watchHistoryDao: WatchHistoryDao,
    private val studyMemoDao: StudyMemoDao,
    private val profileDataStore: ProfileDataStore
) : ProfileContentRepository {

    // ---- Favorites ----

    override suspend fun getFavorites(profileId: String): List<FavoriteVideo> =
        favoriteVideoDao.getAll(profileId).map { it.toDomain() }

    override suspend fun isFavorite(profileId: String, videoId: String): Boolean =
        favoriteVideoDao.exists(profileId, videoId)

    override suspend fun addFavorite(profileId: String, video: YouTubeVideo) {
        favoriteVideoDao.insert(
            FavoriteVideoEntity(
                profileId = profileId,
                videoId = video.videoId,
                channelId = video.channelId,
                title = video.title,
                channelTitle = video.channelTitle,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds ?: 0L,
                addedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun removeFavorite(profileId: String, videoId: String) {
        favoriteVideoDao.delete(profileId, videoId)
    }

    // ---- Subscriptions ----

    override suspend fun getSubscriptions(profileId: String): List<SubscribedChannel> =
        subscribedChannelDao.getAll(profileId).map { it.toDomain() }

    override suspend fun isSubscribed(profileId: String, channelId: String): Boolean =
        subscribedChannelDao.exists(profileId, channelId)

    override suspend fun subscribeChannel(profileId: String, channel: SubscribedChannel) {
        subscribedChannelDao.insert(
            SubscribedChannelEntity(
                profileId = profileId,
                channelId = channel.channelId,
                title = channel.title,
                thumbnailUrl = channel.thumbnailUrl,
                addedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun unsubscribeChannel(profileId: String, channelId: String) {
        subscribedChannelDao.delete(profileId, channelId)
    }

    // ---- Playlists ----

    override suspend fun getPlaylists(profileId: String): List<Playlist> =
        playlistDao.getAll(profileId).map { it.toDomain() }

    override suspend fun createPlaylist(profileId: String, name: String): Playlist {
        val now = System.currentTimeMillis()
        val id = playlistDao.insert(
            PlaylistEntity(profileId = profileId, name = name, createdAt = now)
        )
        return Playlist(id = id, name = name, createdAt = now)
    }

    override suspend fun renamePlaylist(profileId: String, playlistId: Long, name: String) {
        playlistDao.rename(profileId, playlistId, name)
    }

    override suspend fun deletePlaylist(profileId: String, playlistId: Long) {
        playlistDao.delete(profileId, playlistId)
    }

    override suspend fun getPlaylistItems(
        profileId: String,
        playlistId: Long
    ): List<PlaylistItemVideo> =
        playlistDao.getItems(profileId, playlistId).map { it.toDomain() }

    override suspend fun addVideoToPlaylist(
        profileId: String,
        playlistId: Long,
        video: YouTubeVideo
    ) {
        // Guard: the playlist must belong to this profile (id alone is not a scope).
        if (!playlistDao.playlistExists(profileId, playlistId)) return
        val position = playlistDao.nextPosition(profileId, playlistId)
        playlistDao.insertItem(
            PlaylistItemEntity(
                profileId = profileId,
                playlistId = playlistId,
                videoId = video.videoId,
                title = video.title,
                channelTitle = video.channelTitle,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds ?: 0L,
                position = position,
                addedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun removePlaylistItem(
        profileId: String,
        playlistId: Long,
        itemId: Long
    ) {
        playlistDao.deleteItem(profileId, playlistId, itemId)
    }

    // ---- Watch history ----

    override suspend fun getWatchHistory(profileId: String): List<WatchHistoryItem> =
        watchHistoryDao.getRecent(profileId).map { it.toDomain() }

    override suspend fun recordWatch(
        profileId: String,
        video: YouTubeVideo,
        lastPositionMs: Long
    ) {
        watchHistoryDao.upsert(
            WatchHistoryEntity(
                profileId = profileId,
                videoId = video.videoId,
                title = video.title,
                channelTitle = video.channelTitle,
                thumbnailUrl = video.thumbnailUrl,
                lastPositionMs = lastPositionMs,
                watchedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun clearWatchHistory(profileId: String) {
        watchHistoryDao.clear(profileId)
    }

    // ---- Study preferences (Phase 4) ----

    override suspend fun isRecommendationsEnabled(profileId: String): Boolean =
        profileDataStore.readString(profileId, KEY_RECOMMENDATIONS, DEFAULT_OFF) == "true"

    override suspend fun setRecommendationsEnabled(profileId: String, enabled: Boolean) {
        profileDataStore.saveString(profileId, KEY_RECOMMENDATIONS, enabled.toString())
    }

    override suspend fun isShortsFilterEnabled(profileId: String): Boolean =
        profileDataStore.readString(profileId, KEY_SHORTS_FILTER, DEFAULT_OFF) == "true"

    override suspend fun setShortsFilterEnabled(profileId: String, enabled: Boolean) {
        profileDataStore.saveString(profileId, KEY_SHORTS_FILTER, enabled.toString())
    }

    // ---- Study memos (Phase 6, PROFILE-05) ----

    override suspend fun getMemos(profileId: String): List<StudyMemo> =
        studyMemoDao.getAll(profileId).map { it.toDomain() }

    override suspend fun getMemosForMedia(profileId: String, mediaKey: String): List<StudyMemo> =
        studyMemoDao.getByMedia(profileId, mediaKey).map { it.toDomain() }

    override suspend fun addMemo(
        profileId: String,
        mediaKey: String,
        timestampMs: Long,
        content: String,
        folder: String
    ): StudyMemo {
        val now = System.currentTimeMillis()
        val id = studyMemoDao.insert(
            StudyMemoEntity(
                profileId = profileId,
                mediaKey = mediaKey,
                timestampMs = timestampMs.coerceAtLeast(0L),
                content = content.trim(),
                folder = folder.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
        return StudyMemo(
            id = id,
            mediaKey = mediaKey,
            timestampMs = timestampMs.coerceAtLeast(0L),
            content = content.trim(),
            folder = folder.trim(),
            createdAt = now,
            updatedAt = now
        )
    }

    override suspend fun updateMemoContent(
        profileId: String,
        memoId: Long,
        content: String,
        folder: String
    ) {
        studyMemoDao.updateContent(
            profileId = profileId,
            memoId = memoId,
            content = content.trim(),
            folder = folder.trim(),
            updatedAt = System.currentTimeMillis()
        )
    }

    override suspend fun deleteMemo(profileId: String, memoId: Long) {
        studyMemoDao.delete(profileId, memoId)
    }

    // ---- Study usage (Phase 6, per-profile DataStore) ----

    override suspend fun getDailyWatchLimitMinutes(profileId: String): Int =
        profileDataStore.readString(profileId, KEY_DAILY_LIMIT, DEFAULT_LIMIT)
            .toIntOrNull()?.coerceAtLeast(0) ?: 0

    override suspend fun setDailyWatchLimitMinutes(profileId: String, minutes: Int) {
        profileDataStore.saveString(profileId, KEY_DAILY_LIMIT, minutes.coerceAtLeast(0).toString())
    }

    override suspend fun getWatchSecondsToday(profileId: String, dayKey: String): Int {
        if (profileDataStore.readString(profileId, KEY_WATCH_DAY, "") != dayKey) return 0
        return profileDataStore.readString(profileId, KEY_WATCH_SECONDS, "0")
            .toIntOrNull()?.coerceAtLeast(0) ?: 0
    }

    override suspend fun addWatchSecondsToday(profileId: String, dayKey: String, seconds: Int) {
        val storedDay = profileDataStore.readString(profileId, KEY_WATCH_DAY, "")
        val current = if (storedDay == dayKey) {
            profileDataStore.readString(profileId, KEY_WATCH_SECONDS, "0").toIntOrNull() ?: 0
        } else {
            0 // day rolled over -> fresh counter
        }
        profileDataStore.saveString(profileId, KEY_WATCH_DAY, dayKey)
        profileDataStore.saveString(
            profileId,
            KEY_WATCH_SECONDS,
            (current + seconds.coerceAtLeast(0)).toString()
        )
    }

    // ---- Profile mode (Phase 7, per-profile DataStore) ----

    override suspend fun getProfileMode(profileId: String): ProfileMode =
        ProfileMode.fromStored(profileDataStore.readString(profileId, KEY_PROFILE_MODE, ProfileMode.DEFAULT_NAME))

    override suspend fun setProfileMode(profileId: String, mode: ProfileMode) {
        profileDataStore.saveString(profileId, KEY_PROFILE_MODE, mode.name)
    }

    // ---- Local queue persistence (Phase 8, per-profile DataStore JSON) ----

    override suspend fun getLocalQueueState(profileId: String): LocalQueueSnapshot =
        LocalQueueSnapshotCodec.decode(
            profileDataStore.readString(profileId, KEY_LOCAL_QUEUE, "")
        ) ?: LocalQueueSnapshot()

    override suspend fun saveLocalQueueState(profileId: String, snapshot: LocalQueueSnapshot) {
        profileDataStore.saveString(
            profileId,
            KEY_LOCAL_QUEUE,
            LocalQueueSnapshotCodec.encode(snapshot)
        )
    }

    private companion object {
        const val KEY_RECOMMENDATIONS = "study_recommendations_enabled"
        const val KEY_SHORTS_FILTER = "study_shorts_filter_enabled"
        const val KEY_DAILY_LIMIT = "study_daily_watch_limit_minutes"
        const val KEY_WATCH_DAY = "study_watch_day"
        const val KEY_WATCH_SECONDS = "study_watch_seconds"
        const val KEY_PROFILE_MODE = "profile_mode"
        const val KEY_LOCAL_QUEUE = "local_queue_json_v1"
        const val DEFAULT_OFF = "false"
        const val DEFAULT_LIMIT = "0"
    }

    // ---- mappers ----

    private fun FavoriteVideoEntity.toDomain() = FavoriteVideo(
        videoId = videoId,
        channelId = channelId,
        title = title,
        channelTitle = channelTitle,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        addedAt = addedAt
    )

    private fun SubscribedChannelEntity.toDomain() = SubscribedChannel(
        channelId = channelId,
        title = title,
        thumbnailUrl = thumbnailUrl,
        addedAt = addedAt
    )

    private fun PlaylistEntity.toDomain() = Playlist(
        id = id, name = name, createdAt = createdAt
    )

    private fun PlaylistItemEntity.toDomain() = PlaylistItemVideo(
        itemId = id,
        position = position,
        videoId = videoId,
        title = title,
        channelTitle = channelTitle,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
        addedAt = addedAt
    )

    private fun WatchHistoryEntity.toDomain() = WatchHistoryItem(
        videoId = videoId,
        title = title,
        channelTitle = channelTitle,
        thumbnailUrl = thumbnailUrl,
        lastPositionMs = lastPositionMs,
        watchedAt = watchedAt
    )

    private fun StudyMemoEntity.toDomain() = StudyMemo(
        id = id,
        mediaKey = mediaKey,
        timestampMs = timestampMs,
        content = content,
        folder = folder,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
