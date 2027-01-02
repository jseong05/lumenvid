package com.lumenvid.domain.repository

import com.lumenvid.domain.model.YouTubeResult

/**
 * Phase 4: YouTube Data API v3 access. The key is provided per-device by the
 * user (Settings) — never hardcoded, never logged, never exported in backups.
 * COMPLIANCE: official API only — no scraping, no stream extraction, no ad
 * blocking, no offline downloading.
 */
interface YouTubeApiKeyProvider {

    /** @return the stored key, possibly blank when the user has not set one. */
    suspend fun getApiKey(): String

    suspend fun saveApiKey(key: String)

    suspend fun clearApiKey()
}

interface YouTubeRepository {

    /**
     * Official search endpoint + contentDetails lookup for durations.
     * Returns MissingApiKey when no key is stored (never crashes).
     * Always rethrows CancellationException.
     */
    suspend fun searchVideos(query: String, pageToken: String? = null): YouTubeResult
}
