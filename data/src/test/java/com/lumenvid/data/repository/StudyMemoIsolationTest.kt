package com.lumenvid.data.repository

import com.lumenvid.data.FakeFavoriteVideoDao
import com.lumenvid.data.FakePlaylistDao
import com.lumenvid.data.FakeProfileDataStore
import com.lumenvid.data.FakeStudyMemoDao
import com.lumenvid.data.FakeSubscribedChannelDao
import com.lumenvid.data.FakeWatchHistoryDao
import com.lumenvid.domain.model.ProfileMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Phase 6 (PROFILE-05): study memos + daily watch usage must be strictly
 * per-profile — anything stored under profile A must NEVER be visible or
 * mutable through profile B, and the daily counter resets on day rollover.
 */
class StudyMemoIsolationTest {

    private lateinit var memoDao: FakeStudyMemoDao
    private lateinit var store: FakeProfileDataStore
    private lateinit var repo: ProfileContentRepositoryImpl

    private val profileA = "11111111-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
    private val profileB = "22222222-bbbb-bbbb-bbbb-bbbbbbbbbbbb"

    private val day1 = "2027-01-02"
    private val day2 = "2027-01-03"

    @Before
    fun setUp() {
        memoDao = FakeStudyMemoDao()
        store = FakeProfileDataStore()
        repo = ProfileContentRepositoryImpl(
            /* favoriteVideoDao = */ FakeFavoriteVideoDao(),
            /* subscribedChannelDao = */ FakeSubscribedChannelDao(),
            /* playlistDao = */ FakePlaylistDao(),
            /* watchHistoryDao = */ FakeWatchHistoryDao(),
            /* studyMemoDao = */ memoDao,
            /* profileDataStore = */ store
        )
    }

    // ---- memo isolation ----

    @Test
    fun `memos never cross profiles`() = runTest {
        val added = repo.addMemo(profileA, "yt:vid1", 42_000L, "Pay attention to proof", "")
        assertTrue(added.id > 0)

        assertEquals(1, repo.getMemos(profileA).size)
        assertEquals(0, repo.getMemos(profileB).size)

        assertEquals(
            1,
            repo.getMemosForMedia(profileA, "yt:vid1").size
        )
        assertEquals(
            0,
            repo.getMemosForMedia(profileB, "yt:vid1").size
        )
    }

    @Test
    fun `delete with wrong profile is a no-op`() = runTest {
        val added = repo.addMemo(profileA, "yt:vid1", 0L, "note", "")
        repo.deleteMemo(profileB, added.id)
        assertEquals(1, repo.getMemos(profileA).size)
        repo.deleteMemo(profileA, added.id)
        assertEquals(0, repo.getMemos(profileA).size)
    }

    @Test
    fun `update with wrong profile is a no-op`() = runTest {
        val added = repo.addMemo(profileA, "yt:vid1", 0L, "original", "")
        repo.updateMemoContent(profileB, added.id, "hijacked", "")
        assertEquals("original", repo.getMemos(profileA).single().content)
        repo.updateMemoContent(profileA, added.id, "edited", "focus")
        val updated = repo.getMemos(profileA).single()
        assertEquals("edited", updated.content)
        assertEquals("focus", updated.folder)
    }

    @Test
    fun `addMemo trims content and clamps negative timestamps`() = runTest {
        val memo = repo.addMemo(profileA, "yt:vid1", -5L, "  trimmed note  ", " folder ")
        assertEquals("trimmed note", memo.content)
        assertEquals("folder", memo.folder)
        assertEquals(0L, memo.timestampMs)
    }

    // ---- daily usage isolation + rollover ----

    @Test
    fun `watch seconds never cross profiles`() = runTest {
        repo.addWatchSecondsToday(profileA, day1, 300)
        assertEquals(300, repo.getWatchSecondsToday(profileA, day1))
        assertEquals(0, repo.getWatchSecondsToday(profileB, day1))
    }

    @Test
    fun `day rollover resets the counter`() = runTest {
        repo.addWatchSecondsToday(profileA, day1, 300)
        assertEquals(300, repo.getWatchSecondsToday(profileA, day1))
        assertEquals(0, repo.getWatchSecondsToday(profileA, day2))
        repo.addWatchSecondsToday(profileA, day2, 60)
        assertEquals(60, repo.getWatchSecondsToday(profileA, day2))
    }

    @Test
    fun `limit setting is per-profile and clamps negatives`() = runTest {
        repo.setDailyWatchLimitMinutes(profileA, 45)
        assertEquals(45, repo.getDailyWatchLimitMinutes(profileA))
        assertEquals(0, repo.getDailyWatchLimitMinutes(profileB))
        repo.setDailyWatchLimitMinutes(profileA, -10)
        assertEquals(0, repo.getDailyWatchLimitMinutes(profileA))
    }

    @Test
    fun `unknown day key reads zero`() = runTest {
        assertEquals(0, repo.getWatchSecondsToday(profileA, "1999-12-31"))
        assertNull(store.saved["nonexistent:key"])
    }

    // ---- Phase 7: profile mode is per-profile ----

    @Test
    fun `profile mode is stored and scoped per profile`() = runTest {
        assertEquals(ProfileMode.GENERAL, repo.getProfileMode(profileA))
        repo.setProfileMode(profileA, ProfileMode.STUDY)
        assertEquals(ProfileMode.STUDY, repo.getProfileMode(profileA))
        assertEquals(
            "mode of profile B must stay untouched",
            ProfileMode.GENERAL,
            repo.getProfileMode(profileB)
        )
        repo.setProfileMode(profileB, ProfileMode.MUSIC)
        assertEquals(ProfileMode.MUSIC, repo.getProfileMode(profileB))
        assertEquals(ProfileMode.STUDY, repo.getProfileMode(profileA))
    }
}
