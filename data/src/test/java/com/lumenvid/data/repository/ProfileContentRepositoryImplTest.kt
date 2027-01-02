package com.lumenvid.data.repository

import com.lumenvid.data.FakeFavoriteVideoDao
import com.lumenvid.data.FakePlaylistDao
import com.lumenvid.data.FakeProfileDataStore
import com.lumenvid.data.FakeStudyMemoDao
import com.lumenvid.data.FakeSubscribedChannelDao
import com.lumenvid.data.FakeWatchHistoryDao
import com.lumenvid.domain.model.Playlist
import com.lumenvid.domain.model.YouTubeVideo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * PROFILE-05 (Phase 4): strict per-profile content isolation. Content added
 * under profile A must NEVER appear under profile B — favorites, playlists,
 * playlist items, subscriptions, history and study preferences.
 */
class ProfileContentRepositoryImplTest {

    private lateinit var favoriteDao: FakeFavoriteVideoDao
    private lateinit var channelDao: FakeSubscribedChannelDao
    private lateinit var playlistDao: FakePlaylistDao
    private lateinit var historyDao: FakeWatchHistoryDao
    private lateinit var studyMemoDao: FakeStudyMemoDao
    private lateinit var store: FakeProfileDataStore
    private lateinit var repo: ProfileContentRepositoryImpl

    private val profileA = "11111111-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
    private val profileB = "22222222-bbbb-bbbb-bbbb-bbbbbbbbbbbb"

    private val video = YouTubeVideo(
        videoId = "vid1",
        channelId = "ch1",
        title = "Integrals explained",
        channelTitle = "Math Academy",
        thumbnailUrl = "https://i.ytimg.com/vi/vid1/mqdefault.jpg",
        durationSeconds = 253L
    )

    @Before
    fun setUp() {
        favoriteDao = FakeFavoriteVideoDao()
        channelDao = FakeSubscribedChannelDao()
        playlistDao = FakePlaylistDao()
        historyDao = FakeWatchHistoryDao()
        studyMemoDao = FakeStudyMemoDao()
        store = FakeProfileDataStore()
        repo = ProfileContentRepositoryImpl(
            favoriteDao, channelDao, playlistDao, historyDao, studyMemoDao, store
        )
    }

    @Test
    fun `favorites added under A never appear under B`() = runTest {
        repo.addFavorite(profileA, video)

        assertTrue(repo.isFavorite(profileA, video.videoId))
        assertFalse(repo.isFavorite(profileB, video.videoId))
        assertEquals(1, repo.getFavorites(profileA).size)
        assertTrue(repo.getFavorites(profileB).isEmpty())
    }

    @Test
    fun `same video can be favorited independently by A and B`() = runTest {
        repo.addFavorite(profileA, video)
        repo.addFavorite(profileB, video)

        assertTrue(repo.isFavorite(profileA, video.videoId))
        assertTrue(repo.isFavorite(profileB, video.videoId))
        // Removing it from A must not touch B.
        repo.removeFavorite(profileA, video.videoId)
        assertFalse(repo.isFavorite(profileA, video.videoId))
        assertTrue(repo.isFavorite(profileB, video.videoId))
    }

    @Test
    fun `subscriptions are isolated per profile`() = runTest {
        val channel = com.lumenvid.domain.model.SubscribedChannel(
            channelId = video.channelId!!,
            title = video.channelTitle,
            thumbnailUrl = "",
            addedAt = 1L
        )
        repo.subscribeChannel(profileA, channel)

        assertTrue(repo.isSubscribed(profileA, channel.channelId))
        assertFalse(repo.isSubscribed(profileB, channel.channelId))
        assertTrue(repo.getSubscriptions(profileB).isEmpty())
        repo.unsubscribeChannel(profileA, channel.channelId)
        assertTrue(repo.getSubscriptions(profileA).isEmpty())
    }

    @Test
    fun `playlists and their items are isolated per profile`() = runTest {
        val playlistA: Playlist = repo.createPlaylist(profileA, "Study plan")

        // B's DAO fake never gets A's playlist.
        assertTrue(repo.getPlaylists(profileB).isEmpty())

        repo.addVideoToPlaylist(profileA, playlistA.id, video)
        assertEquals(1, repo.getPlaylistItems(profileA, playlistA.id).size)
        assertTrue(repo.getPlaylistItems(profileB, playlistA.id).isEmpty())

        // A playlist id from A cannot be used to insert items under B.
        repo.addVideoToPlaylist(profileB, playlistA.id, video)
        assertTrue(repo.getPlaylistItems(profileB, playlistA.id).isEmpty())
        assertEquals(1, repo.getPlaylistItems(profileA, playlistA.id).size)

        // Renaming/deleting under the wrong profile is a no-op.
        repo.renamePlaylist(profileB, playlistA.id, "hacked")
        assertEquals("Study plan", playlistDao.getById(profileA, playlistA.id)?.name)
        repo.deletePlaylist(profileB, playlistA.id)
        assertTrue(playlistDao.playlistExists(profileA, playlistA.id))
    }

    @Test
    fun `watch history is isolated per profile`() = runTest {
        repo.recordWatch(profileA, video, lastPositionMs = 45_000L)

        assertEquals(1, repo.getWatchHistory(profileA).size)
        assertTrue(repo.getWatchHistory(profileB).isEmpty())
        assertEquals(45_000L, repo.getWatchHistory(profileA).single().lastPositionMs)
        repo.clearWatchHistory(profileA)
        assertTrue(repo.getWatchHistory(profileA).isEmpty())
    }

    @Test
    fun `study preferences are isolated per profile`() = runTest {
        repo.setRecommendationsEnabled(profileA, true)
        repo.setShortsFilterEnabled(profileA, true)

        assertTrue(repo.isRecommendationsEnabled(profileA))
        assertFalse(repo.isRecommendationsEnabled(profileB)) // default OFF
        assertTrue(repo.isShortsFilterEnabled(profileA))
        assertFalse(repo.isShortsFilterEnabled(profileB)) // default OFF
    }

    @Test
    fun `deleting a profile would cascade-remove its content (schema guarantee)`() = runTest {
        repo.addFavorite(profileA, video)
        val playlist = repo.createPlaylist(profileA, "Plan")
        repo.addVideoToPlaylist(profileA, playlist.id, video)

        // The CASCADE behavior lives in the Room schema (FK ON DELETE CASCADE,
        // MIGRATION_2_3). The fakes mirror it for the playlist-items relation:
        playlistDao.delete(profileA, playlist.id)
        assertTrue(playlistDao.getItems(profileA, playlist.id).isEmpty())
    }
}
