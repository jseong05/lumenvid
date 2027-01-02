package com.lumenvid.domain.model

/**
 * Phase 8: one entry of the persisted local player queue (per-profile
 * DataStore JSON). URIs are SAF content URIs; revoked ones are skipped
 * gracefully at restore time by the player.
 */
data class LocalQueueTrack(
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val isVideo: Boolean
)

/**
 * Persisted queue snapshot: the track list plus the active (highlighted)
 * index, so reopening the app restores exactly where the queue was. Active
 * index -1 = nothing active (empty queue).
 */
data class LocalQueueSnapshot(
    val tracks: List<LocalQueueTrack> = emptyList(),
    val activeIndex: Int = -1
)
