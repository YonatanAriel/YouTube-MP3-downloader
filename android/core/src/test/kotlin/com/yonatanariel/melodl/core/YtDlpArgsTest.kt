package com.yonatanariel.melodl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpArgsTest {
    private fun valueAfter(args: List<String>, flag: String) = args[args.indexOf(flag) + 1]

    @Test fun searchTarget() {
        assertEquals("ytsearch15:lofi beats", YtDlpArgs.searchTarget("  lofi beats "))
        assertEquals("ytsearch5:x", YtDlpArgs.searchTarget("x", 5))
        assertTrue("-J" in YtDlpArgs.searchOptions())
        assertTrue("--flat-playlist" in YtDlpArgs.searchOptions())
    }

    @Test fun mp3Is320AndPrefersOpus() {
        val a = YtDlpArgs.downloadOptions("/out", AudioFormat.MP3_320)
        assertEquals("bestaudio[acodec=opus]/bestaudio/best", valueAfter(a, "-f"))
        assertTrue("-x" in a)
        assertEquals("mp3", valueAfter(a, "--audio-format"))
        assertEquals("320K", valueAfter(a, "--audio-quality"))
        assertTrue("--no-playlist" in a)
        assertTrue("--embed-thumbnail" in a)
        assertEquals("/out/%(title).150B [%(id)s].%(ext)s", valueAfter(a, "-o"))
        assertEquals("ExtractAudio+ffmpeg_o:-compression_level 7", valueAfter(a, "--postprocessor-args"))
    }

    @Test fun originalDoesNotReencode() {
        val a = YtDlpArgs.downloadOptions("/out", AudioFormat.ORIGINAL)
        assertTrue("-x" in a)
        assertFalse("--postprocessor-args" in a)
        assertFalse("--audio-format" in a)
        assertFalse("--audio-quality" in a)
    }

    @Test fun keepsYouTubeCacheBetweenDownloads() {
        val a = YtDlpArgs.downloadOptions("/out", AudioFormat.MP3_320, "/cache/yt-dlp")
        assertEquals("/cache/yt-dlp", valueAfter(a, "--cache-dir"))
        assertFalse("--cache-dir" in YtDlpArgs.downloadOptions("/out", AudioFormat.MP3_320))
    }

    @Test fun retryWithoutThumbnail() {
        val a = YtDlpArgs.withoutThumbnail(YtDlpArgs.downloadOptions("/out", AudioFormat.MP3_320))
        assertFalse("--embed-thumbnail" in a)
        assertFalse("--convert-thumbnails" in a)
        assertFalse("jpg" in a)
        assertEquals("320K", valueAfter(a, "--audio-quality"))
    }
}
