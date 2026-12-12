package com.yonatanariel.melodl.core

/** Finds a YouTube video in pasted or shared text and turns it into one clean watch URL. */
object YouTubeLinks {
    private const val ID = "([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])"
    private const val HOST = "(?:https?://)?(?:www\\.|m\\.|music\\.)?"

    private val patterns = listOf(
        Regex("${HOST}youtube\\.com/watch\\?(?:[^\\s#]*&)?v=$ID", RegexOption.IGNORE_CASE),
        Regex("${HOST}youtube\\.com/(?:shorts|live|embed|v)/$ID", RegexOption.IGNORE_CASE),
        Regex("(?:https?://)?(?:www\\.)?youtu\\.be/$ID", RegexOption.IGNORE_CASE),
        Regex("(?:https?://)?(?:www\\.)?youtube-nocookie\\.com/embed/$ID", RegexOption.IGNORE_CASE),
    )

    fun extractVideoId(text: String): String? =
        patterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1) }

    /** Clean watch URL (drops playlist, timestamp and tracking parameters), or null. */
    fun extractUrl(text: String): String? = extractVideoId(text)?.let(::watchUrl)

    fun watchUrl(id: String) = "https://www.youtube.com/watch?v=$id"

    fun thumbnailUrl(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    /** True when the text looks like a link at all, even one we can't use. */
    fun looksLikeLink(text: String): Boolean {
        val t = text.trim()
        return t.startsWith("http://", true) || t.startsWith("https://", true) ||
            t.contains("youtube.com", true) || t.contains("youtu.be", true)
    }
}
