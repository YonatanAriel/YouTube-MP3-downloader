package com.yonatanariel.melodl.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

data class SearchResult(
    val id: String,
    val title: String,
    val channel: String?,
    val durationSeconds: Int?,
    val isLive: Boolean,
) {
    val url: String get() = YouTubeLinks.watchUrl(id)
    val thumbnailUrl: String get() = YouTubeLinks.thumbnailUrl(id)
    val durationText: String? get() = durationSeconds?.let(::formatDuration)
}

fun formatDuration(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Parses `yt-dlp -J --flat-playlist "ytsearchN:query"` output. */
object SearchParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(output: String): List<SearchResult> {
        val start = output.indexOf('{')
        require(start >= 0) { "yt-dlp returned no search data" }
        val root = json.parseToJsonElement(output.substring(start)).jsonObject
        val entries = root["entries"] as? JsonArray ?: return emptyList()
        return entries.mapNotNull { (it as? JsonObject)?.let(::toResult) }
    }

    private fun toResult(e: JsonObject): SearchResult? {
        val id = e.str("id") ?: return null
        // Search can also return channels or playlists; keep videos only.
        if (!Regex("[A-Za-z0-9_-]{11}").matches(id)) return null
        val ieKey = e.str("ie_key")
        if (ieKey != null && ieKey != "Youtube") return null
        val liveStatus = e.str("live_status")
        return SearchResult(
            id = id,
            title = e.str("title") ?: "Untitled",
            channel = e.str("channel") ?: e.str("uploader"),
            durationSeconds = (e["duration"] as? JsonPrimitive)?.doubleOrNull?.toInt(),
            isLive = liveStatus == "is_live" || liveStatus == "is_upcoming",
        )
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
}
