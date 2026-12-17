package com.yonatanariel.melodl.core

enum class AudioFormat(val label: String) {
    MP3_320("MP3 320 kbps"),
    ORIGINAL("Original audio (no re-encode)"),
}

/** The exact yt-dlp arguments the app runs, kept here so they can be unit-tested. */
object YtDlpArgs {
    /** Opus (itag 251) is YouTube's best audio; fall back to any audio, then anything. */
    const val AUDIO_SELECTOR = "bestaudio[acodec=opus]/bestaudio/best"

    /** Extra ffmpeg output arguments for the MP3 step only. */
    const val FAST_MP3_ENCODE = "ExtractAudio+ffmpeg_o:-compression_level 7"

    fun searchTarget(query: String, count: Int = 15): String =
        "ytsearch$count:${query.trim()}"

    fun searchOptions(): List<String> = listOf("--flat-playlist", "-J", "--no-warnings")

    /**
     * [cacheDir] lets yt-dlp keep YouTube's player code and its solved stream challenges between
     * downloads, which saves several seconds on every song after the first.
     */
    fun downloadOptions(outputDir: String, format: AudioFormat, cacheDir: String? = null): List<String> {
        val cache = if (cacheDir != null) listOf("--cache-dir", cacheDir) else emptyList()
        val common = cache + listOf(
            "-f", AUDIO_SELECTOR,
            "--no-playlist",
            "--no-mtime",
            "--no-part",
            "-x",
            "--embed-metadata",
            "-o", "$outputDir/%(title).150B [%(id)s].%(ext)s",
        )
        return when (format) {
            AudioFormat.MP3_320 -> common + listOf(
                "--audio-format", "mp3",
                "--audio-quality", "320K",
                // LAME's faster mode: about 1.7x quicker to encode, and at 320 kbps the result sounds the same.
                // Matters most on long videos, where encoding on the phone can take many minutes.
                "--postprocessor-args", FAST_MP3_ENCODE,
                "--embed-thumbnail",
                "--convert-thumbnails", "jpg",
            )
            // -x with no --audio-format keeps the source codec (Opus stays Opus).
            AudioFormat.ORIGINAL -> common
        }
    }

    /** Same download without cover art, used as a retry if embedding the cover fails. */
    fun withoutThumbnail(options: List<String>): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < options.size) {
            when (options[i]) {
                "--embed-thumbnail" -> i += 1
                "--convert-thumbnails" -> i += 2
                else -> { out += options[i]; i += 1 }
            }
        }
        return out
    }
}
