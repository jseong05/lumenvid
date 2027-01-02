package com.lumenvid.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Phase 5: manual "open by URL/id" helper — pure JVM, no API key needed. */
class YouTubeUrlParserTest {

    private val id = "dQw4w9WgXcQ"

    // ---- accepted shapes ----

    @Test
    fun `watch url with extra query params`() {
        assertEquals(
            id,
            YouTubeUrlParser.extractVideoId(
                "https://www.youtube.com/watch?v=$id&t=42s&list=PL123"
            )
        )
    }

    @Test
    fun `watch url where v is not the first param`() {
        assertEquals(
            id,
            YouTubeUrlParser.extractVideoId("https://www.youtube.com/watch?list=PL123&v=$id")
        )
    }

    @Test
    fun `watch url without scheme`() {
        assertEquals(id, YouTubeUrlParser.extractVideoId("youtube.com/watch?v=$id"))
        assertEquals(id, YouTubeUrlParser.extractVideoId("www.youtube.com/watch?v=$id"))
    }

    @Test
    fun `short youtu_be url with share param`() {
        assertEquals(id, YouTubeUrlParser.extractVideoId("https://youtu.be/$id?si=abc-123"))
    }

    @Test
    fun `embed url`() {
        assertEquals(id, YouTubeUrlParser.extractVideoId("https://www.youtube.com/embed/$id"))
    }

    @Test
    fun `embed url with autoplay param`() {
        assertEquals(
            id,
            YouTubeUrlParser.extractVideoId("https://www.youtube.com/embed/$id?autoplay=1")
        )
    }

    @Test
    fun `shorts url`() {
        assertEquals(id, YouTubeUrlParser.extractVideoId("https://www.youtube.com/shorts/$id"))
    }

    @Test
    fun `mobile and nocookie hosts accepted`() {
        assertEquals(id, YouTubeUrlParser.extractVideoId("https://m.youtube.com/watch?v=$id"))
        assertEquals(
            id,
            YouTubeUrlParser.extractVideoId("https://www.youtube-nocookie.com/embed/$id")
        )
    }

    @Test
    fun `uppercase host accepted`() {
        assertEquals(id, YouTubeUrlParser.extractVideoId("HTTPS://WWW.YOUTUBE.COM/watch?v=$id"))
    }

    @Test
    fun `bare video id and surrounding whitespace`() {
        assertEquals(id, YouTubeUrlParser.extractVideoId(id))
        assertEquals(id, YouTubeUrlParser.extractVideoId("  $id\n"))
    }

    // ---- rejected shapes ----

    @Test
    fun `empty blank and null-ish inputs`() {
        assertNull(YouTubeUrlParser.extractVideoId(""))
        assertNull(YouTubeUrlParser.extractVideoId("   "))
        assertNull(YouTubeUrlParser.extractVideoId("\t\n"))
    }

    @Test
    fun `wrong length ids rejected`() {
        assertNull(YouTubeUrlParser.extractVideoId("dQw4w9WgXc")) // 10 chars
        assertNull(YouTubeUrlParser.extractVideoId("dQw4w9WgXcQx")) // 12 chars
    }

    @Test
    fun `invalid characters rejected`() {
        assertNull(YouTubeUrlParser.extractVideoId("dQw4w9WgXc!")) // 11 chars, bad symbol
        assertNull(YouTubeUrlParser.extractVideoId("dQw4w9WgXc ")) // trims to 10 chars
    }

    @Test
    fun `non youtube hosts rejected`() {
        assertNull(YouTubeUrlParser.extractVideoId("https://vimeo.com/$id"))
        assertNull(YouTubeUrlParser.extractVideoId("https://evil.example.com/watch?v=$id"))
        assertNull(YouTubeUrlParser.extractVideoId("https://fakyoutube.com/watch?v=$id"))
        assertNull(YouTubeUrlParser.extractVideoId("https://youtube.com.evil.com/watch?v=$id"))
    }

    @Test
    fun `non video paths rejected`() {
        assertNull(YouTubeUrlParser.extractVideoId("https://www.youtube.com/channel/UC123"))
        assertNull(YouTubeUrlParser.extractVideoId("https://www.youtube.com/playlist?list=PL123"))
        assertNull(YouTubeUrlParser.extractVideoId("https://www.youtube.com"))
    }

    @Test
    fun `watch without v or with short v rejected`() {
        assertNull(YouTubeUrlParser.extractVideoId("https://www.youtube.com/watch"))
        assertNull(YouTubeUrlParser.extractVideoId("https://www.youtube.com/watch?list=PL123"))
        assertNull(YouTubeUrlParser.extractVideoId("https://www.youtube.com/watch?v=shortid"))
    }

    @Test
    fun `garbage and other schemes rejected`() {
        assertNull(YouTubeUrlParser.extractVideoId("total garbage"))
        assertNull(YouTubeUrlParser.extractVideoId("ftp://youtu.be/$id"))
        assertNull(YouTubeUrlParser.extractVideoId("https://"))
        assertNull(YouTubeUrlParser.extractVideoId("https://youtu.be/")) // no id
        assertNull(YouTubeUrlParser.extractVideoId("https://youtu.be/shortid")) // bad length
    }
}
