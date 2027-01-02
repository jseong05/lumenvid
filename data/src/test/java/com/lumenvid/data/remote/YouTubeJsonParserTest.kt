package com.lumenvid.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 4: YouTube Data API v3 JSON parsing (pure JVM, no network). */
class YouTubeJsonParserTest {

    @Test
    fun `parses search response with videos and page token`() {
        val body = """
            {
              "kind": "youtube#searchListResponse",
              "nextPageToken": "CBQQAA",
              "items": [
                {
                  "id": {"kind": "youtube#video", "videoId": "vid1"},
                  "snippet": {
                    "title": "Linear Algebra Done Right",
                    "channelId": "ch1",
                    "channelTitle": "Math Academy",
                    "thumbnails": {"medium": {"url": "https://i.ytimg.com/vi/vid1/mqdefault.jpg"}}
                  }
                },
                {
                  "id": {"kind": "youtube#channel", "channelId": "chOnly"},
                  "snippet": {"title": "a channel"}
                }
              ]
            }
        """.trimIndent()

        val page = YouTubeJsonParser.parseSearchResponse(body)

        assertEquals("CBQQAA", page.nextPageToken)
        assertEquals(1, page.videos.size) // channel-only items are skipped
        val video = page.videos.single()
        assertEquals("vid1", video.videoId)
        assertEquals("Linear Algebra Done Right", video.title)
        assertEquals("Math Academy", video.channelTitle)
        assertEquals("ch1", video.channelId)
        assertEquals("https://i.ytimg.com/vi/vid1/mqdefault.jpg", video.thumbnailUrl)
        assertNull(video.durationSeconds)
    }

    @Test
    fun `thumbnail falls back when medium is missing`() {
        val body = """
            {"items":[{"id":{"videoId":"v2"},"snippet":{"title":"T",
              "thumbnails":{"default":{"url":"https://i.ytimg.com/vi/v2/default.jpg"}}}}]}
        """.trimIndent()

        val video = YouTubeJsonParser.parseSearchResponse(body).videos.single()

        assertEquals("https://i.ytimg.com/vi/v2/default.jpg", video.thumbnailUrl)
    }

    @Test
    fun `parses contentDetails durations as seconds`() {
        val body = """
            {"items":[
              {"id":"vid1","contentDetails":{"duration":"PT4M13S"}},
              {"id":"vid2","contentDetails":{"duration":"PT1H2M3S"}},
              {"id":"vid3","contentDetails":{"duration":"P1DT2H"}},
              {"id":"vid4","contentDetails":{"duration":"garbage"}}
            ]}
        """.trimIndent()

        val durations = YouTubeJsonParser.parseVideoDurations(body)

        assertEquals(253L, durations["vid1"])
        assertEquals(3723L, durations["vid2"])
        assertEquals(93600L, durations["vid3"])
        assertTrue("vid4" !in durations)
    }

    @Test
    fun `parses api error with quota reason`() {
        val body = """
            {"error":{"code":403,"message":"The request cannot be completed",
              "errors":[{"reason":"quotaExceeded","domain":"youtube.global"}]}}
        """.trimIndent()

        val (code, reason, message) = YouTubeJsonParser.parseError(body)!!

        assertEquals(403, code)
        assertEquals("quotaExceeded", reason)
        assertTrue(message!!.contains("cannot be completed"))
    }

    @Test
    fun `error parsing returns null for non-error bodies`() {
        assertNull(YouTubeJsonParser.parseError("""{"items":[]}"""))
        assertNull(YouTubeJsonParser.parseError("total garbage"))
    }
}
