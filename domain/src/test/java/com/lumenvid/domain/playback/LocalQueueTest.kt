package com.lumenvid.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 7: local queue index bookkeeping (prev/next bounds, remove clamping). */
class LocalQueueTest {

    private val a = "content://media/a"
    private val b = "content://media/b"
    private val c = "content://media/c"

    @Test
    fun `append to empty queue activates index 0`() {
        val state = LocalQueue.append(LocalQueueState(), listOf(a, b))
        assertEquals(listOf(a, b), state.uris)
        assertEquals(0, state.activeIndex)
    }

    @Test
    fun `append to a playing queue keeps the active index`() {
        val state = LocalQueueState(uris = listOf(a, b), activeIndex = 1)
        val appended = LocalQueue.append(state, listOf(c))
        assertEquals(listOf(a, b, c), appended.uris)
        assertEquals(1, appended.activeIndex)
    }

    @Test
    fun `append with nothing to add is a no-op`() {
        val state = LocalQueueState(uris = listOf(a), activeIndex = 0)
        assertEquals(state, LocalQueue.append(state, emptyList()))
    }

    @Test
    fun `previous and next respect bounds`() {
        val state = LocalQueue.append(LocalQueueState(), listOf(a, b, c))
        assertEquals(null, LocalQueue.previous(state)) // at 0
        assertEquals(1, LocalQueue.next(state))
        val atEnd = LocalQueue.setActive(state, 2)
        assertEquals(1, LocalQueue.previous(atEnd))
        assertNull(LocalQueue.next(atEnd))
    }

    @Test
    fun `next on an empty queue is null`() {
        assertNull(LocalQueue.next(LocalQueueState()))
        assertNull(LocalQueue.previous(LocalQueueState()))
    }

    @Test
    fun `remove before active shifts the index left`() {
        val state = LocalQueue.append(LocalQueueState(), listOf(a, b, c)).let {
            LocalQueue.setActive(it, 2)
        }
        val removed = LocalQueue.remove(state, 0)
        assertEquals(listOf(b, c), removed.uris)
        assertEquals(1, removed.activeIndex)
    }

    @Test
    fun `remove after active keeps the index`() {
        val state = LocalQueue.append(LocalQueueState(), listOf(a, b, c)).let {
            LocalQueue.setActive(it, 0)
        }
        val removed = LocalQueue.remove(state, 2)
        assertEquals(listOf(a, b), removed.uris)
        assertEquals(0, removed.activeIndex)
    }

    @Test
    fun `remove the active track stays in place on the next track`() {
        val state = LocalQueue.append(LocalQueueState(), listOf(a, b, c)).let {
            LocalQueue.setActive(it, 1)
        }
        val removed = LocalQueue.remove(state, 1)
        assertEquals(listOf(a, c), removed.uris)
        assertEquals(1, removed.activeIndex) // now points at c
    }

    @Test
    fun `removing the last active track clamps`() {
        val state = LocalQueue.append(LocalQueueState(), listOf(a, b)).let {
            LocalQueue.setActive(it, 1)
        }
        val removed = LocalQueue.remove(state, 1)
        assertEquals(listOf(a), removed.uris)
        assertEquals(0, removed.activeIndex)
    }

    @Test
    fun `removing the only track empties the queue`() {
        val state = LocalQueue.append(LocalQueueState(), listOf(a))
        val removed = LocalQueue.remove(state, 0)
        assertTrue(removed.uris.isEmpty())
        assertEquals(-1, removed.activeIndex)
    }

    @Test
    fun `out of bounds remove and setActive are no-ops`() {
        val state = LocalQueue.append(LocalQueueState(), listOf(a))
        assertEquals(state, LocalQueue.remove(state, 5))
        assertEquals(state, LocalQueue.remove(state, -1))
        assertEquals(state, LocalQueue.setActive(state, 3))
        assertEquals(state, LocalQueue.setActive(state, -2))
    }
}
