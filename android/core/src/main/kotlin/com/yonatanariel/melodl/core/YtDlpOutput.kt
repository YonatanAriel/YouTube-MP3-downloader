package com.yonatanariel.melodl.core

enum class Stage { DOWNLOADING, CONVERTING, EMBEDDING }

object YtDlpOutput {
    private val destination = Regex("""^\[(?:download|ExtractAudio)\] Destination: (.+)$""")

    /** Which step a yt-dlp output line belongs to, or null if it doesn't say. */
    fun stageOf(line: String): Stage? = when {
        line.startsWith("[ExtractAudio]") -> Stage.CONVERTING
        line.startsWith("[EmbedThumbnail]") || line.startsWith("[Metadata]") ||
            line.startsWith("[ThumbnailsConvertor]") -> Stage.EMBEDDING
        line.startsWith("[download]") -> Stage.DOWNLOADING
        else -> null
    }

    /** The file path in a "[download] Destination:" or "[ExtractAudio] Destination:" line. */
    fun pathFromLine(line: String): String? = destination.find(line.trim())?.groupValues?.get(1)

    /** Video title from a "Destination:" line, using the app's output template. */
    fun titleFromLine(line: String): String? {
        val path = pathFromLine(line) ?: return null
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        return name.replace(Regex("""\s*\[[A-Za-z0-9_-]{11}]$"""), "").ifBlank { null }
    }

    /** Turns yt-dlp's error text into one sentence a person can act on. */
    fun friendlyError(stderr: String?): String {
        val err = stderr.orEmpty()
        val e = err.lowercase()
        return when {
            "confirm you" in e && "bot" in e ->
                "YouTube is asking to confirm you're not a bot. Switch network (Wi-Fi/mobile data) or try again later."
            "private video" in e -> "This video is private."
            "sign in to confirm your age" in e || "age-restricted" in e ->
                "This video is age-restricted and needs a signed-in account."
            "video unavailable" in e || "not available" in e -> "This video isn't available."
            "members-only" in e || "join this channel" in e -> "This video is for channel members only."
            "is live" in e || "live event" in e -> "Live streams can't be downloaded until they end."
            "unable to download webpage" in e || "failed to resolve" in e ||
                "network is unreachable" in e || "timed out" in e ->
                "Network problem. Check your connection and try again."
            "requested format is not available" in e ->
                "YouTube didn't offer an audio stream. Tap \"Update yt-dlp\" and try again."
            "no space left" in e -> "Your phone is out of storage space."
            else -> err.lineSequence().map { it.trim() }
                .lastOrNull { it.startsWith("ERROR:") }
                ?.removePrefix("ERROR:")?.trim()
                ?.replace(Regex("""^\[[^]]+] [A-Za-z0-9_-]+: """), "")
                ?: "Download failed. Tap \"Update yt-dlp\" and try again."
        }
    }
}
