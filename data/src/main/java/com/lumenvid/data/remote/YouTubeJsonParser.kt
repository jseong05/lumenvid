package com.lumenvid.data.remote

import com.lumenvid.domain.model.YouTubePage
import com.lumenvid.domain.model.YouTubeVideo
import com.lumenvid.domain.util.DurationParser
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Phase 4: pure JSON parsing for YouTube Data API v3 responses. Unit-testable
 * on the JVM (CI), no network involved. Unknown fields are ignored so minor API
 * additions never break parsing.
 */
object YouTubeJsonParser {

    private val json = Json { ignoreUnknownKeys = true }

    // ---- wire DTOs ----

    @Serializable
    internal data class SearchResponseDto(
        val items: List<SearchItemDto> = emptyList(),
        @SerialName("nextPageToken") val nextPageToken: String? = null,
        val error: ApiErrorDto? = null
    )

    @Serializable
    internal data class SearchItemDto(
        val id: SearchIdDto? = null,
        val snippet: SnippetDto? = null
    )

    @Serializable
    internal data class SearchIdDto(
        @SerialName("videoId") val videoId: String? = null,
        @SerialName("channelId") val channelId: String? = null
    )

    @Serializable
    internal data class SnippetDto(
        val title: String? = null,
        @SerialName("channelId") val channelId: String? = null,
        @SerialName("channelTitle") val channelTitle: String? = null,
        val thumbnails: ThumbnailsDto? = null
    )

    @Serializable
    internal data class ThumbnailsDto(
        val medium: ThumbnailDto? = null,
        @SerialName("default") val defaultQuality: ThumbnailDto? = null,
        val high: ThumbnailDto? = null
    )

    @Serializable
    internal data class ThumbnailDto(val url: String? = null)

    @Serializable
    internal data class VideosResponseDto(
        val items: List<VideoItemDto> = emptyList()
    )

    @Serializable
    internal data class VideoItemDto(
        val id: String? = null,
        @SerialName("contentDetails") val contentDetails: ContentDetailsDto? = null
    )

    @Serializable
    internal data class ContentDetailsDto(val duration: String? = null)

    @Serializable
    internal data class ApiErrorDto(
        val code: Int? = null,
        val message: String? = null,
        val errors: List<ErrorItemDto> = emptyList()
    )

    /** Real error bodies are wrapped: {"error": {"code": .., "message": .., "errors": [...]}}. */
    @Serializable
    internal data class ApiErrorResponseDto(val error: ApiErrorDto? = null)

    @Serializable
    internal data class ErrorItemDto(val reason: String? = null)

    // ---- parsing entry points ----

    /** search.list response -> page of videos (duration filled later). */
    fun parseSearchResponse(body: String): YouTubePage {
        val response = json.decodeFromString(SearchResponseDto.serializer(), body)
        val videos = response.items.mapNotNull { item ->
            val videoId = item.id?.videoId ?: return@mapNotNull null
            val snippet = item.snippet
            YouTubeVideo(
                videoId = videoId,
                channelId = snippet?.channelId,
                title = snippet?.title.orEmpty(),
                channelTitle = snippet?.channelTitle.orEmpty(),
                thumbnailUrl = bestUrl(snippet?.thumbnails, videoId)
            )
        }
        return YouTubePage(videos = videos, nextPageToken = response.nextPageToken)
    }

    /** videos.list (part=contentDetails) response -> videoId -> duration seconds. */
    fun parseVideoDurations(body: String): Map<String, Long> {
        val response = json.decodeFromString(VideosResponseDto.serializer(), body)
        return response.items.mapNotNull { item ->
            val id = item.id ?: return@mapNotNull null
            val seconds = DurationParser.parseIso8601Seconds(item.contentDetails?.duration)
                ?: return@mapNotNull null
            id to seconds
        }.toMap()
    }

    /** Error body -> (http-ish code, reason, human message). Null when not an API error. */
    fun parseError(body: String): Triple<Int, String?, String?>? {
        val error = try {
            json.decodeFromString(ApiErrorResponseDto.serializer(), body).error
        } catch (_: Exception) {
            return null
        } ?: return null
        return Triple(
            error.code ?: 0,
            error.errors.firstOrNull()?.reason,
            error.message
        )
    }

    /** medium -> high -> default -> static mqdefault fallback. Never null, even without a snippet. */
    private fun bestUrl(thumbnails: ThumbnailsDto?, videoId: String): String =
        thumbnails?.medium?.url
            ?: thumbnails?.high?.url
            ?: thumbnails?.defaultQuality?.url
            ?: "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
}
