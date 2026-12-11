package com.yonatanariel.melodl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeLinksTest {
    private val id = "dQw4w9WgXcQ"
    private val clean = "https://www.youtube.com/watch?v=$id"

    @Test fun watchLinks() {
        listOf(
            "https://www.youtube.com/watch?v=$id",
            "http://youtube.com/watch?v=$id&t=42s",
            "https://m.youtube.com/watch?feature=share&v=$id",
            "https://music.youtube.com/watch?v=$id&list=RDAMVM$id",
            "https://www.youtube.com/watch?v=$id&list=PLabc&index=3",
            "www.youtube.com/watch?v=$id",
            "HTTPS://WWW.YOUTUBE.COM/watch?v=$id",
        ).forEach { assertEquals(it, clean, YouTubeLinks.extractUrl(it)) }
    }

    @Test fun shortAndOtherForms() {
        listOf(
            "https://youtu.be/$id",
            "https://youtu.be/$id?si=AbCdEf123",
            "youtu.be/$id",
            "https://www.youtube.com/shorts/$id",
            "https://youtube.com/shorts/$id?feature=share",
            "https://www.youtube.com/live/$id",
            "https://www.youtube.com/embed/$id",
            "https://www.youtube-nocookie.com/embed/$id",
        ).forEach { assertEquals(it, clean, YouTubeLinks.extractUrl(it)) }
    }

    @Test fun linkInsideSharedText() {
        val shared = "Check this out! https://youtu.be/$id?si=xyz shared from YouTube"
        assertEquals(clean, YouTubeLinks.extractUrl(shared))
        assertEquals(clean, YouTubeLinks.extractUrl("Song name\n\nhttps://www.youtube.com/watch?v=$id"))
    }

    @Test fun rejectsNonVideos() {
        assertNull(YouTubeLinks.extractUrl("never gonna give you up"))
        assertNull(YouTubeLinks.extractUrl("https://www.youtube.com/@RickAstleyYT"))
        assertNull(YouTubeLinks.extractUrl("https://www.youtube.com/playlist?list=PL1234567890"))
        assertNull(YouTubeLinks.extractUrl("https://www.youtube.com/watch?v=short"))
        assertNull(YouTubeLinks.extractUrl("https://www.youtube.com/watch?v=${id}TOOLONG"))
        assertNull(YouTubeLinks.extractUrl("https://evil.com/watch?v=$id"))
        assertNull(YouTubeLinks.extractUrl("https://notyoutu.be.example/$id"))
    }

    @Test fun looksLikeLink() {
        assertTrue(YouTubeLinks.looksLikeLink("https://example.com"))
        assertTrue(YouTubeLinks.looksLikeLink("youtube.com/@channel"))
        assertFalse(YouTubeLinks.looksLikeLink("lofi hip hop"))
    }

    @Test fun thumbnail() {
        assertEquals("https://i.ytimg.com/vi/$id/hqdefault.jpg", YouTubeLinks.thumbnailUrl(id))
    }
}
