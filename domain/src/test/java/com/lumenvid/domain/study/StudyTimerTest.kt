package com.lumenvid.domain.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 6: Pomodoro state machine (pure JVM). */
class StudyTimerTest {

    @Test
    fun `create builds a paused focus phase`() {
        val state = StudyTimer.create(25, 5)!!
        assertEquals(StudyPhase.FOCUS, state.phase)
        assertEquals(25 * 60, state.remainingSeconds)
        assertFalse(state.running)
        assertEquals(0, state.completedFocusSessions)
    }

    @Test
    fun `create rejects non-positive lengths`() {
        assertNull(StudyTimer.create(0, 5))
        assertNull(StudyTimer.create(25, 0))
        assertNull(StudyTimer.create(-1, 5))
    }

    @Test
    fun `tick is a no-op while paused`() {
        val state = StudyTimer.create(25, 5)!!
        assertEquals(state, StudyTimer.tick(state))
    }

    @Test
    fun `toggleRunning flips running`() {
        var state = StudyTimer.create(25, 5)!!
        state = StudyTimer.toggleRunning(state)
        assertTrue(state.running)
        state = StudyTimer.toggleRunning(state)
        assertFalse(state.running)
    }

    @Test
    fun `tick counts down while running`() {
        var state = StudyTimer.create(25, 5)!!.copy(running = true)
        state = StudyTimer.tick(state)
        assertEquals(25 * 60 - 1, state.remainingSeconds)
        assertEquals(StudyPhase.FOCUS, state.phase)
    }

    @Test
    fun `focus completion flips to break and counts the session`() {
        var state = StudyTimer.create(25, 5)!!
            .copy(running = true, remainingSeconds = 1)
        state = StudyTimer.tick(state)
        assertEquals(StudyPhase.BREAK, state.phase)
        assertEquals(5 * 60, state.remainingSeconds)
        assertEquals(1, state.completedFocusSessions)
        assertFalse("auto-pause between phases", state.running)
    }

    @Test
    fun `break completion flips back to focus without counting a session`() {
        var state = StudyTimer.create(25, 5)!!
            .copy(
                phase = StudyPhase.BREAK,
                remainingSeconds = 1,
                running = true,
                completedFocusSessions = 2
            )
        state = StudyTimer.tick(state)
        assertEquals(StudyPhase.FOCUS, state.phase)
        assertEquals(25 * 60, state.remainingSeconds)
        assertEquals(2, state.completedFocusSessions)
        assertFalse(state.running)
    }

    @Test
    fun `reset restores a full paused focus and keeps completed sessions`() {
        val state = StudyTimer.create(50, 10)!!
            .copy(
                phase = StudyPhase.BREAK,
                remainingSeconds = 7,
                running = true,
                completedFocusSessions = 3
            )
        val reset = StudyTimer.reset(state)
        assertEquals(StudyPhase.FOCUS, reset.phase)
        assertEquals(50 * 60, reset.remainingSeconds)
        assertFalse(reset.running)
        assertEquals(3, reset.completedFocusSessions)
    }

    @Test
    fun `formatClock renders m-ss and h-mm-ss`() {
        assertEquals("0:00", StudyTimer.formatClock(0))
        assertEquals("0:59", StudyTimer.formatClock(59))
        assertEquals("1:00", StudyTimer.formatClock(60))
        assertEquals("25:00", StudyTimer.formatClock(25 * 60))
        assertEquals("1:00:00", StudyTimer.formatClock(3600))
        assertEquals("1:02:03", StudyTimer.formatClock(3723))
        assertEquals("0:00", StudyTimer.formatClock(-5))
    }
}
