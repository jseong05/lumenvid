package com.lumenvid.domain.model

/**
 * PROFILE-05: per-profile content models. Every item belongs to exactly one
 * profile; the repository contract scopes every operation by profileId and the
 * Room schema enforces it with a CASCADE foreign key + index.
 */

/** Saved/bookmarked video (Library > Favorites). */
data class FavoriteVideo(
    val videoId: String,
    val channelId: String? = null,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val durationSeconds: Long = 0L,
    val addedAt: Long
)

/** Locally stored channel subscription (Library > Subscriptions). */
data class SubscribedChannel(
    val channelId: String,
    val title: String,
    val thumbnailUrl: String,
    val addedAt: Long
)

/** Per-profile playlist/folder. */
data class Playlist(
    val id: Long,
    val name: String,
    val createdAt: Long
)

/** A video entry inside a playlist, ordered by position. */
data class PlaylistItemVideo(
    val itemId: Long,
    val position: Int,
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val durationSeconds: Long = 0L,
    val addedAt: Long
)

/** Recently watched item with resume position (Library > History). */
data class WatchHistoryItem(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val lastPositionMs: Long = 0L,
    val watchedAt: Long
)
