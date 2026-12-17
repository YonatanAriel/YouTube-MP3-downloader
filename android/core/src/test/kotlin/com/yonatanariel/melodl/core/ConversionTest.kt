package com.yonatanariel.melodl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversionTest {
    @Test fun tenHourMp3IsAbout1point4GB() {
        assertEquals(1_440_000_000L, Conversion.expectedMp3Bytes(10 * 3600.0))
    }

    @Test fun percentFollowsFileSizeAndStopsShortOf100() {
        val expected = Conversion.expectedMp3Bytes(600.0)
        assertEquals(0f, Conversion.percent(0, expected), 0.001f)
        assertEquals(25f, Conversion.percent(expected / 4, expected), 0.01f)
        assertEquals(99f, Conversion.percent(expected * 2, expected), 0.001f)
        assertEquals(0f, Conversion.percent(1000, 0), 0.001f)
    }

    @Test fun timeLeftFromSpeedSoFar() {
        assertNull(Conversion.secondsLeft(1_000, 10f))
        assertNull(Conversion.secondsLeft(10_000, 0.5f))
        // A quarter done in 60 s leaves 180 s.
        assertEquals(180, Conversion.secondsLeft(60_000, 25f))
    }
}
