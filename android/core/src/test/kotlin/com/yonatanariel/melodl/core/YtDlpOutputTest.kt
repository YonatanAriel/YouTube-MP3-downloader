package com.yonatanariel.melodl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YtDlpOutputTest {
    @Test fun stages() {
        assertEquals(Stage.DOWNLOADING, YtDlpOutput.stageOf("[download]  42.0% of 3.2MiB at 1.0MiB/s ETA 00:02"))
        assertEquals(Stage.CONVERTING, YtDlpOutput.stageOf("[ExtractAudio] Destination: /x/a.mp3"))
        assertEquals(Stage.EMBEDDING, YtDlpOutput.stageOf("[EmbedThumbnail] ffmpeg: Adding thumbnail"))
        assertNull(YtDlpOutput.stageOf("[youtube] Extracting URL"))
    }

    @Test fun titleFromDestination() {
        assertEquals("Me at the zoo",
            YtDlpOutput.titleFromLine("[download] Destination: /data/cache/dl/1/Me at the zoo [jNQXAC9IVRw].webm"))
        assertEquals("שיר בעברית - Artist",
            YtDlpOutput.titleFromLine("[ExtractAudio] Destination: /c/שיר בעברית - Artist [dQw4w9WgXcQ].mp3"))
        assertNull(YtDlpOutput.titleFromLine("[download] 100% of 1MiB"))
    }

    @Test fun pathFromDestination() {
        assertEquals("/c/dl/1/Fan [abcdefghijk].mp3",
            YtDlpOutput.pathFromLine("[ExtractAudio] Destination: /c/dl/1/Fan [abcdefghijk].mp3"))
        assertNull(YtDlpOutput.pathFromLine("[Metadata] Adding metadata to \"x.mp3\""))
    }

    @Test fun friendlyErrors() {
        assertEquals("This video is private.",
            YtDlpOutput.friendlyError("ERROR: [youtube] abc: Private video. Sign in if you've been granted access"))
        assertEquals(
            "YouTube is asking to confirm you're not a bot. Switch network (Wi-Fi/mobile data) or try again later.",
            YtDlpOutput.friendlyError("ERROR: [youtube] abc: Sign in to confirm you’re not a bot. Use --cookies"))
        assertEquals("Something else broke",
            YtDlpOutput.friendlyError("WARNING: x\nERROR: [youtube] dQw4w9WgXcQ: Something else broke"))
        assertEquals("Download failed. Tap \"Update yt-dlp\" and try again.", YtDlpOutput.friendlyError(null))
    }
}
