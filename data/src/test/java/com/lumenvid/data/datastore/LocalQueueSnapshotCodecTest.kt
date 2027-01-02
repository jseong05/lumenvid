package com.lumenvid.data.datastore

import com.lumenvid.domain.model.LocalQueueSnapshot
import com.lumenvid.domain.model.LocalQueueTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 8: local queue persistence codec (pure JVM, malformed-input safe). */
class LocalQueueSnapshotCodecTest {

    private val track = LocalQueueTrack(
        uri = "content://media/1",
        title = "Song",
        artist = "Artist",
        durationMs = 1234L,
        isVideo = false
    )

    @Test
    fun `encode and decode round-trip`() {
        val snapshot = LocalQueueSnapshot(tracks = listOf(track), activeIndex = 0)

        val decoded = LocalQueueSnapshotCodec.decode(LocalQueueSnapshotCodec.encode(snapshot))

        assertEquals(snapshot, decoded)
    }

    @Test
    fun `blank and null payloads decode to null`() {
        assertNull(LocalQueueSnapshotCodec.decode(null))
        assertNull(LocalQueueSnapshotCodec.decode(""))
        assertNull(LocalQueueSnapshotCodec.decode("   "))
    }

    @Test
    fun `malformed json decodes to null instead of crashing`() {
        assertNull(LocalQueueSnapshotCodec.decode("{not json"))
        assertNull(LocalQueueSnapshotCodec.decode("[]"))
        assertNull(LocalQueueSnapshotCodec.decode("""{"tracks": "oops"}"""))
    }

    @Test
    fun `unknown json fields are ignored (forward compatibility)`() {
        val legacy = """{"tracks":[],"activeIndex":3,"someFutureField":7}"""

        assertEquals(
            LocalQueueSnapshot(activeIndex = 3),
            LocalQueueSnapshotCodec.decode(legacy)
        )
    }

    @Test
    fun `encode caps the queue to the most recent 50 tracks`() {
        val many = (1..60).map {
            LocalQueueTrack("uri:$it", "t$it", "", 0L, false)
        }

        val decoded = LocalQueueSnapshotCodec.decode(
            LocalQueueSnapshotCodec.encode(LocalQueueSnapshot(tracks = many, activeIndex = 59))
        )!!

        assertEquals(LocalQueueSnapshotCodec.MAX_TRACKS, decoded.tracks.size)
        // The OLDEST 10 entries were dropped; the kept head is uri:11.
        assertEquals("uri:11", decoded.tracks.first().uri)
        assertEquals("uri:60", decoded.tracks.last().uri)
        assertTrue(decoded.tracks.size <= LocalQueueSnapshotCodec.MAX_TRACKS)
    }

    @Test
    fun `empty snapshot encodes and decodes`() {
        val decoded = LocalQueueSnapshotCodec.decode(
            LocalQueueSnapshotCodec.encode(LocalQueueSnapshot())
        )!!

        assertTrue(decoded.tracks.isEmpty())
        assertEquals(-1, decoded.activeIndex)
    }
}
