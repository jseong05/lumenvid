package com.lumenvid.domain.model

/**
 * Phase 6 (PROFILE-05): a timestamped study memo attached to one media item.
 * [mediaKey] is "yt:<videoId>" for YouTube or "local:<uriHash>" for local
 * files (see [com.lumenvid.domain.model.MediaKeys]) — the profileId scoping is
 * enforced by the repository/DAO, not carried in the model.
 */
data class StudyMemo(
    val id: Long = 0,
    val mediaKey: String,
    val timestampMs: Long,
    val content: String,
    val folder: String = "",
    val createdAt: Long,
    val updatedAt: Long
)

/** Stable, human-readable media keys for memo attachment. */
object MediaKeys {
    const val YT_PREFIX = "yt:"
    const val LOCAL_PREFIX = "local:"

    fun forYouTube(videoId: String): String = "$YT_PREFIX$videoId"

    /**
     * String.hashCode has a fixed algorithm on every JVM/Android, so the same
     * content URI produces the same key across sessions and devices.
     */
    fun forLocalUri(uri: String): String = "$LOCAL_PREFIX${Integer.toHexString(uri.hashCode())}"
}
