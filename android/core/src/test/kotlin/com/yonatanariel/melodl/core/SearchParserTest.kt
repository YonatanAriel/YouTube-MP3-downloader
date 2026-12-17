package com.yonatanariel.melodl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchParserTest {
    private fun fixture() = javaClass.getResource("/ytsearch.json")!!.readText()

    @Test fun parsesVideosAndSkipsChannelsAndPlaylists() {
        val results = SearchParser.parse(fixture())
        assertEquals(listOf("jNQXAC9IVRw", "dQw4w9WgXcQ", "liveLIVE123"), results.map { it.id })

        val first = results[0]
        assertEquals("Me at the zoo", first.title)
        assertEquals("jawed", first.channel)
        assertEquals(19, first.durationSeconds)
        assertEquals("0:19", first.durationText)
        assertEquals("https://www.youtube.com/watch?v=jNQXAC9IVRw", first.url)
        assertFalse(first.isLive)

        val second = results[1]
        assertEquals("Rick Astley", second.channel) // falls back to uploader
        assertEquals("3:33", second.durationText)

        val live = results[2]
        assertTrue(live.isLive)
        assertNull(live.durationSeconds)
        assertEquals("Untitled", live.title)
    }

    @Test fun toleratesWarningsBeforeJson() {
        val out = "WARNING: something odd\n" + fixture()
        assertEquals(3, SearchParser.parse(out).size)
    }

    @Test fun emptySearch() {
        assertEquals(emptyList<SearchResult>(), SearchParser.parse("""{"_type":"playlist","entries":[]}"""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun noJsonAtAll() {
        SearchParser.parse("ERROR: nothing")
    }

    @Test fun durations() {
        assertEquals("1:00:05", formatDuration(3605))
        assertEquals("10:00", formatDuration(600))
    }
}
