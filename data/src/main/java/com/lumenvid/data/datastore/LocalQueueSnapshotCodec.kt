package com.lumenvid.data.datastore

import com.lumenvid.domain.model.LocalQueueSnapshot
import com.lumenvid.domain.model.LocalQueueTrack
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Phase 8: JSON codec for the persisted local player queue (per-profile
 * DataStore string). Pure JVM, unit-testable. Malformed/blank input decodes to
 * null so a corrupt or legacy value can never crash the app.
 */
object LocalQueueSnapshotCodec {

    /** Phase 8 safety cap: a queue longer than this drops the OLDEST entries. */
    const val MAX_TRACKS = 50

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @kotlinx.serialization.Serializable
    internal data class LocalQueueTrackDto(
        val uri: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val isVideo: Boolean
    )

    @kotlinx.serialization.Serializable
    internal data class LocalQueueSnapshotDto(
        val tracks: List<LocalQueueTrackDto> = emptyList(),
        val activeIndex: Int = -1
    )

    fun encode(snapshot: LocalQueueSnapshot): String {
        val capped = snapshot.copy(
            tracks = snapshot.tracks.takeLast(MAX_TRACKS),
            activeIndex = snapshot.activeIndex
        )
        return json.encodeToString(capped.toDto())
    }

    /** @return the snapshot, or null for blank/malformed payloads. */
    fun decode(raw: String?): LocalQueueSnapshot? {
        if (raw.isNullOrBlank()) return null
        return try {
            json.decodeFromString<LocalQueueSnapshotDto>(raw).toDomain()
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun LocalQueueSnapshot.toDto() = LocalQueueSnapshotDto(
        tracks = tracks.map {
            LocalQueueTrackDto(it.uri, it.title, it.artist, it.durationMs, it.isVideo)
        },
        activeIndex = activeIndex
    )

    private fun LocalQueueSnapshotDto.toDomain() = LocalQueueSnapshot(
        tracks = tracks.map {
            LocalQueueTrack(it.uri, it.title, it.artist, it.durationMs, it.isVideo)
        },
        activeIndex = activeIndex
    )
}
