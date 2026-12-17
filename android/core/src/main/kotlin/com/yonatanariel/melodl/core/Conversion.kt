package com.yonatanariel.melodl.core

/**
 * Works out how far the MP3 conversion has got from the size of the file ffmpeg is writing.
 * A constant-bitrate MP3 grows at a fixed rate, so its size tells how much audio is done.
 */
object Conversion {
    const val MP3_BITS_PER_SECOND = 320_000L

    /** Bytes a finished 320 kbps MP3 of this length takes, without the small header and cover. */
    fun expectedMp3Bytes(durationSeconds: Double): Long = (durationSeconds * MP3_BITS_PER_SECOND / 8).toLong()

    /** Percent done, 0 to 99. It stays under 100 until ffmpeg actually finishes. */
    fun percent(writtenBytes: Long, expectedBytes: Long): Float {
        if (expectedBytes <= 0 || writtenBytes <= 0) return 0f
        return (writtenBytes.toDouble() / expectedBytes * 100).coerceIn(0.0, 99.0).toFloat()
    }

    /** Seconds left at the speed so far, or null while there's too little to go on. */
    fun secondsLeft(elapsedMs: Long, percent: Float): Int? {
        if (elapsedMs < 3_000 || percent < 1f) return null
        val total = elapsedMs / (percent / 100.0)
        return ((total - elapsedMs) / 1000).toInt().coerceAtLeast(0)
    }
}
