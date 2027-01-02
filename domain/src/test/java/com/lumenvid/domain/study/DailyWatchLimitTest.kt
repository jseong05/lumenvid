package com.lumenvid.domain.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 6: gentle daily watch-limit math (pure JVM). */
class DailyWatchLimitTest {

    @Test
    fun `limit disabled when zero or negative`() {
        val off = DailyWatchLimit.status(10 * 60 * 60, 0)
        assertFalse(off.enabled)
        assertFalse(off.limitReached)
        assertNull(off.remainingMinutes)
    }

    @Test
    fun `below limit is not reached and reports remaining`() {
        val status = DailyWatchLimit.status(watchedSecondsToday = 20 * 60, limitMinutes = 45)
        assertTrue(status.enabled)
        assertEquals(20, status.watchedMinutes)
        assertEquals(25, status.remainingMinutes)
        assertFalse(status.limitReached)
    }

    @Test
    fun `exactly at the limit counts as reached`() {
        val status = DailyWatchLimit.status(watchedSecondsToday = 45 * 60, limitMinutes = 45)
        assertTrue(status.limitReached)
        assertEquals(0, status.remainingMinutes)
    }

    @Test
    fun `over the limit clamps remaining to zero`() {
        val status = DailyWatchLimit.status(watchedSecondsToday = 90 * 60, limitMinutes = 45)
        assertTrue(status.limitReached)
        assertEquals(0, status.remainingMinutes)
    }

    @Test
    fun `negative watched seconds are floored to zero`() {
        val status = DailyWatchLimit.status(-100, 45)
        assertEquals(0, status.watchedMinutes)
        assertFalse(status.limitReached)
    }

    @Test
    fun `dayKey is a UTC yyyy-mm-dd string`() {
        // 2027-01-02T00:00:00Z = 1798848000000 ms; +86399 s is still the same UTC day.
        assertEquals("2027-01-02", DailyWatchLimit.dayKey(1798848000000L))
        assertEquals("2027-01-02", DailyWatchLimit.dayKey(1798934399000L))
        // Next UTC day differs.
        assertEquals("2027-01-03", DailyWatchLimit.dayKey(1798934400000L))
        assertEquals(10, DailyWatchLimit.dayKey(0L).length)
    }
}
