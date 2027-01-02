package com.lumenvid.domain.repository

import com.lumenvid.domain.model.FavoriteVideo
import com.lumenvid.domain.model.LocalQueueSnapshot
import com.lumenvid.domain.model.Playlist
import com.lumenvid.domain.model.PlaylistItemVideo
import com.lumenvid.domain.model.ProfileMode
import com.lumenvid.domain.model.StudyMemo
import com.lumenvid.domain.model.SubscribedChannel
import com.lumenvid.domain.model.WatchHistoryItem
import com.lumenvid.domain.model.YouTubeVideo

/**
 * PROFILE-05: strict per-profile content storage. EVERY method takes the
 * owning [profileId] and must never return or modify data belonging to any
 * other profile; the Room schema backs this with a CASCADE foreign key +
 * profileId index on every content table.
 */
interface ProfileContentRepository {

    // ---- Favorites ----
    suspend fun getFavorites(profileId: String): List<FavoriteVideo>
    suspend fun isFavorite(profileId: String, videoId: String): Boolean
    suspend fun addFavorite(profileId: String, video: YouTubeVideo)
    suspend fun removeFavorite(profileId: String, videoId: String)

    // ---- Subscriptions (local, per-profile) ----
    suspend fun getSubscriptions(profileId: String): List<SubscribedChannel>
    suspend fun isSubscribed(profileId: String, channelId: String): Boolean
    suspend fun subscribeChannel(profileId: String, channel: SubscribedChannel)
    suspend fun unsubscribeChannel(profileId: String, channelId: String)

    // ---- Playlists ----
    suspend fun getPlaylists(profileId: String): List<Playlist>
    suspend fun createPlaylist(profileId: String, name: String): Playlist
    suspend fun renamePlaylist(profileId: String, playlistId: Long, name: String)
    suspend fun deletePlaylist(profileId: String, playlistId: Long)
    suspend fun getPlaylistItems(profileId: String, playlistId: Long): List<PlaylistItemVideo>
    suspend fun addVideoToPlaylist(profileId: String, playlistId: Long, video: YouTubeVideo)
    suspend fun removePlaylistItem(profileId: String, playlistId: Long, itemId: Long)

    // ---- Watch history ----
    suspend fun getWatchHistory(profileId: String): List<WatchHistoryItem>
    suspend fun recordWatch(profileId: String, video: YouTubeVideo, lastPositionMs: Long = 0L)
    suspend fun clearWatchHistory(profileId: String)

    // ---- Study preferences (Phase 4, per-profile) ----

    /** Recommendations feed toggle — default OFF for study focus. */
    suspend fun isRecommendationsEnabled(profileId: String): Boolean
    suspend fun setRecommendationsEnabled(profileId: String, enabled: Boolean)

    /** Heuristic Shorts filter — ON hides likely-Shorts from search results. */
    suspend fun isShortsFilterEnabled(profileId: String): Boolean
    suspend fun setShortsFilterEnabled(profileId: String, enabled: Boolean)

    // ---- Study memos (Phase 6, per-profile) ----

    suspend fun getMemos(profileId: String): List<StudyMemo>
    suspend fun getMemosForMedia(profileId: String, mediaKey: String): List<StudyMemo>

    /** Inserts a memo; returns the stored memo with its generated id. */
    suspend fun addMemo(
        profileId: String,
        mediaKey: String,
        timestampMs: Long,
        content: String,
        folder: String
    ): StudyMemo

    suspend fun updateMemoContent(
        profileId: String,
        memoId: Long,
        content: String,
        folder: String
    )

    suspend fun deleteMemo(profileId: String, memoId: Long)

    // ---- Study usage (Phase 6, per-profile DataStore) ----

    /** 0 = the daily watch limit is OFF. */
    suspend fun getDailyWatchLimitMinutes(profileId: String): Int
    suspend fun setDailyWatchLimitMinutes(profileId: String, minutes: Int)

    /** Seconds watched today per the stored day key; 0 when the day rolled over. */
    suspend fun getWatchSecondsToday(profileId: String, dayKey: String): Int
    suspend fun addWatchSecondsToday(profileId: String, dayKey: String, seconds: Int)

    // ---- Profile mode (Phase 7, per-profile DataStore — no Room migration) ----

    suspend fun getProfileMode(profileId: String): ProfileMode
    suspend fun setProfileMode(profileId: String, mode: ProfileMode)

    // ---- Local queue persistence (Phase 8, per-profile DataStore JSON) ----

    /** Persisted queue snapshot; empty snapshot when nothing stored / malformed. */
    suspend fun getLocalQueueState(profileId: String): LocalQueueSnapshot

    /** Saves the queue (capped safely, most recent 50 tracks) + active index. */
    suspend fun saveLocalQueueState(profileId: String, snapshot: LocalQueueSnapshot)
}
