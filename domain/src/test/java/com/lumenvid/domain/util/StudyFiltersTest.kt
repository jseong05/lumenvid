package com.lumenvid.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 4: ISO-8601 duration parsing + Shorts heuristic (both pure JVM). */
class StudyFiltersTest {

    // ---- DurationParser ----

    @Test
    fun `parses minutes and seconds like YouTube`() {
        assertEquals(253L, DurationParser.parseIso8601Seconds("PT4M13S")) // 4*60+13
    }

    @Test
    fun `parses hours minutes seconds`() {
        assertEquals(3723L, DurationParser.parseIso8601Seconds("PT1H2M3S"))
    }

    @Test
    fun `parses seconds only and days with time`() {
        assertEquals(45L, DurationParser.parseIso8601Seconds("PT45S"))
        assertEquals(0L, DurationParser.parseIso8601Seconds("PT0S"))
        assertEquals(93784L, DurationParser.parseIso8601Seconds("P1DT2H3M4S")) // 86400+7384
    }

    @Test
    fun `floors fractional seconds`() {
        assertEquals(1L, DurationParser.parseIso8601Seconds("PT1.5S"))
    }

    @Test
    fun `rejects garbage empty and bare prefixes`() {
        assertNull(DurationParser.parseIso8601Seconds(null))
        assertNull(DurationParser.parseIso8601Seconds(""))
        assertNull(DurationParser.parseIso8601Seconds("   "))
        assertNull(DurationParser.parseIso8601Seconds("P"))
        assertNull(DurationParser.parseIso8601Seconds("PT"))
        assertNull(DurationParser.parseIso8601Seconds("banana"))
        assertNull(DurationParser.parseIso8601Seconds("4:13"))
    }

    // ---- ShortsFilter ----

    @Test
    fun `videos at or under 60 seconds are likely shorts`() {
        assertTrue(ShortsFilter.isLikelyShort("Any title", 30L))
        assertTrue(ShortsFilter.isLikelyShort("Any title", 60L)) // boundary
        assertFalse(ShortsFilter.isLikelyShort("Any title", 61L))
        assertFalse(ShortsFilter.isLikelyShort("Any title", 253L))
    }

    @Test
    fun `shorts hashtag in title is caught regardless of duration`() {
        assertTrue(ShortsFilter.isLikelyShort("study tips #shorts", null))
        assertTrue(ShortsFilter.isLikelyShort("#SHORTS quick recap", 600L)) // even long
        assertTrue(ShortsFilter.isLikelyShort("Calculus #Shorts", 300L))
    }

    @Test
    fun `long videos without shorts tag are not shorts`() {
        assertFalse(ShortsFilter.isLikelyShort("Full lecture on integrals", 3600L))
        assertFalse(ShortsFilter.isLikelyShort("Some other video", null))
    }
}
