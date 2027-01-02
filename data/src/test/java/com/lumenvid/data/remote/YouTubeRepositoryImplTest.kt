package com.lumenvid.data.remote

import com.lumenvid.domain.model.YouTubeError
import com.lumenvid.domain.model.YouTubeResult
import com.lumenvid.domain.repository.YouTubeApiKeyProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 4: repository-level behavior without network. The blank-key path must
 * return a clean MissingApiKey state BEFORE any HTTP call happens (so this test
 * never touches the network); the HTTP paths are exercised on device/CI only.
 */
private class FakeApiKeyProvider(private val key: String) : YouTubeApiKeyProvider {
    override suspend fun getApiKey(): String = key
    override suspend fun saveApiKey(key: String) { /* not under test */ }
    override suspend fun clearApiKey() { /* not under test */ }
}

class YouTubeRepositoryImplTest {

    @Test
    fun `blank api key returns MissingApiKey without crashing`() = runTest {
        val repository = YouTubeRepositoryImpl(FakeApiKeyProvider(""))

        val result = repository.searchVideos("linear algebra")
        val error = (result as? YouTubeResult.Failure)?.error

        assertTrue(result is YouTubeResult.Failure)
        assertEquals(YouTubeError.MissingApiKey, error)
    }

    @Test
    fun `whitespace-only api key also returns MissingApiKey`() = runTest {
        val repository = YouTubeRepositoryImpl(FakeApiKeyProvider("   "))

        val result = repository.searchVideos("calculus")

        assertEquals(YouTubeError.MissingApiKey, (result as YouTubeResult.Failure).error)
    }
}
