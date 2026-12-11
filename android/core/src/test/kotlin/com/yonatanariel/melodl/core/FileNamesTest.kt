package com.yonatanariel.melodl.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FileNamesTest {
    @Test fun sanitize() {
        assertEquals("AC_DC - Back In Black.mp3", FileNames.sanitize("AC/DC - Back In Black.mp3"))
        assertEquals("What_ Why_.mp3", FileNames.sanitize("What? Why*.MP3"))
        assertEquals("שיר.opus", FileNames.sanitize("שיר.opus"))
        assertEquals("audio.mp3", FileNames.sanitize("....mp3"))
        assertEquals(150 + 4, FileNames.sanitize("a".repeat(400) + ".mp3").length)
    }
}
