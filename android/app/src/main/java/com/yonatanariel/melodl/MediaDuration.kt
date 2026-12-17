package com.yonatanariel.melodl

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.io.File

/** Length of an audio file in seconds, read from its header, or null if Android can't tell. */
object MediaDuration {
    fun seconds(file: File): Double? = fromExtractor(file) ?: fromRetriever(file)

    private fun fromExtractor(file: File): Double? = runCatching {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(file.absolutePath)
            (0 until ex.trackCount).asSequence()
                .map { ex.getTrackFormat(it) }
                .filter { it.containsKey(MediaFormat.KEY_DURATION) }
                .map { it.getLong(MediaFormat.KEY_DURATION) / 1_000_000.0 }
                .firstOrNull { it > 0 }
        } finally {
            ex.release()
        }
    }.getOrNull()

    private fun fromRetriever(file: File): Double? = runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.div(1000.0)?.takeIf { it > 0 }
        } finally {
            r.release()
        }
    }.getOrNull()
}
