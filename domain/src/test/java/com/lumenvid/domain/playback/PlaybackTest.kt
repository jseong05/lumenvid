package com.lumenvid.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 5: A-B loop state machine + playback speed clamping (pure JVM). */
class PlaybackTest {

    // ---- AbLoopState ----

    @Test
    fun `unset state does not loop and is not active`() {
        val state = AbLoopState()
        assertFalse(state.isActive)
        assertFalse(state.shouldLoop(0L))
        assertFalse(state.shouldLoop(1000L))
    }

    @Test
    fun `loop is active only when both anchors are set`() {
        val aOnly = AbLoopState().withA(10L)
        assertFalse(aOnly.isActive)
        val bOnly = AbLoopState().withB(20L)
        assertFalse(bOnly.isActive)
        assertTrue(aOnly.withB(20L).isActive)
    }

    @Test
    fun `shouldLoop fires at and beyond B only`() {
        val state = AbLoopState().withA(10L).withB(20L)
        assertFalse(state.shouldLoop(5L))
        assertFalse(state.shouldLoop(19L))
        assertTrue(state.shouldLoop(20L))
        assertTrue(state.shouldLoop(60L))
    }

    @Test
    fun `setting B at or before A is rejected`() {
        val state = AbLoopState().withA(30L).withB(20L)
        assertEquals(30L, state.aSeconds)
        assertNull(state.bSeconds)
        // boundary: b == a is invalid too
        val boundary = AbLoopState().withA(30L).withB(30L)
        assertNull(boundary.bSeconds)
    }

    @Test
    fun `setting B without A is allowed and becomes active once A arrives`() {
        val state = AbLoopState().withB(20L)
        assertFalse(state.isActive)
        val active = state.withA(10L)
        assertTrue(active.isActive)
        assertTrue(active.shouldLoop(20L))
    }

    @Test
    fun `moving A past an existing B releases B to keep b greater than a`() {
        val state = AbLoopState().withA(10L).withB(20L)
        val moved = state.withA(25L)
        assertEquals(25L, moved.aSeconds)
        assertNull(moved.bSeconds)
        assertFalse(moved.isActive)
    }

    @Test
    fun `negative anchors are ignored`() {
        val state = AbLoopState().withA(-1L).withB(-5L)
        assertNull(state.aSeconds)
        assertNull(state.bSeconds)
    }

    @Test
    fun `clear releases everything`() {
        val state = AbLoopState().withA(1L).withB(2L).clear()
        assertEquals(AbLoopState(), state)
        assertFalse(state.shouldLoop(99L))
    }

    // ---- PlaybackSpeed ----

    @Test
    fun `clamp bounds the value to 0_5 - 2_0`() {
        assertEquals(0.5f, PlaybackSpeed.clamp(0.1f))
        assertEquals(2.0f, PlaybackSpeed.clamp(3.0f))
        assertEquals(1.3f, PlaybackSpeed.clamp(1.3f))
        assertEquals(0.5f, PlaybackSpeed.clamp(PlaybackSpeed.MIN))
        assertEquals(2.0f, PlaybackSpeed.clamp(PlaybackSpeed.MAX))
    }

    @Test
    fun `next cycles forward through presets and wraps`() {
        assertEquals(0.75f, PlaybackSpeed.next(0.5f))
        assertEquals(1.0f, PlaybackSpeed.next(0.75f))
        assertEquals(0.5f, PlaybackSpeed.next(2.0f)) // wrap
    }

    @Test
    fun `previous cycles backward through presets and wraps`() {
        assertEquals(0.5f, PlaybackSpeed.previous(0.75f))
        assertEquals(2.0f, PlaybackSpeed.previous(0.5f)) // wrap
    }

    @Test
    fun `unknown current speed falls back to a preset instead of crashing`() {
        assertEquals(PlaybackSpeed.PRESETS.first(), PlaybackSpeed.next(1.35f))
        assertEquals(PlaybackSpeed.PRESETS.last(), PlaybackSpeed.previous(1.35f))
    }
}
