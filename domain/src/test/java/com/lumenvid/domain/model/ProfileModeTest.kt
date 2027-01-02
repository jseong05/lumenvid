package com.lumenvid.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Phase 7: ProfileMode lenient parsing (per-profile DataStore values). */
class ProfileModeTest {

    @Test
    fun `valid names parse back`() {
        assertEquals(ProfileMode.GENERAL, ProfileMode.fromStored("GENERAL"))
        assertEquals(ProfileMode.STUDY, ProfileMode.fromStored("STUDY"))
        assertEquals(ProfileMode.MUSIC, ProfileMode.fromStored("MUSIC"))
    }

    @Test
    fun `parsing is case and whitespace tolerant`() {
        assertEquals(ProfileMode.STUDY, ProfileMode.fromStored("study"))
        assertEquals(ProfileMode.MUSIC, ProfileMode.fromStored("  Music "))
        assertEquals(ProfileMode.GENERAL, ProfileMode.fromStored("General"))
    }

    @Test
    fun `null blank and garbage default to GENERAL`() {
        assertEquals(ProfileMode.GENERAL, ProfileMode.fromStored(null))
        assertEquals(ProfileMode.GENERAL, ProfileMode.fromStored(""))
        assertEquals(ProfileMode.GENERAL, ProfileMode.fromStored("   "))
        assertEquals(ProfileMode.GENERAL, ProfileMode.fromStored("bogus"))
        assertEquals(ProfileMode.GENERAL, ProfileMode.fromStored("STUDY; DROP TABLE"))
    }

    @Test
    fun `stored round trip survives`() {
        ProfileMode.entries.forEach { mode ->
            assertEquals(mode, ProfileMode.fromStored(mode.name))
        }
    }
}
