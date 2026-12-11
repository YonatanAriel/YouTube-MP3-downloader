package com.yonatanariel.melodl

import android.net.Uri
import com.yonatanariel.melodl.core.AudioFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** PREPARING is the stretch before any audio arrives: yt-dlp reads the video page and unlocks the stream. */
enum class DownloadState { QUEUED, PREPARING, DOWNLOADING, CONVERTING, SAVING, DONE, FAILED, CANCELED }

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val title: String,
    val format: AudioFormat,
    val state: DownloadState = DownloadState.QUEUED,
    val progress: Float = 0f,
    val error: String? = null,
    val savedUri: Uri? = null,
    val savedName: String? = null,
    val savedLocation: String? = null,
) {
    val isActive get() = state in setOf(DownloadState.QUEUED, DownloadState.PREPARING, DownloadState.DOWNLOADING, DownloadState.CONVERTING, DownloadState.SAVING)
}

/** In-memory list of this session's downloads, shared by the screen and the service. */
object Downloads {
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items

    fun add(item: DownloadItem) = _items.update { listOf(item) + it }

    fun get(id: String) = _items.value.firstOrNull { it.id == id }

    fun change(id: String, transform: (DownloadItem) -> DownloadItem) =
        _items.update { list -> list.map { if (it.id == id) transform(it) else it } }

    fun remove(id: String) = _items.update { list -> list.filterNot { it.id == id } }

    fun nextQueued(): DownloadItem? = _items.value.lastOrNull { it.state == DownloadState.QUEUED }

    /** Takes the oldest queued item and marks it PREPARING in one step, so two workers never take the same one. */
    fun claimNext(): DownloadItem? {
        var claimed: DownloadItem? = null
        _items.update { list ->
            val next = list.lastOrNull { it.state == DownloadState.QUEUED }
            claimed = next?.copy(state = DownloadState.PREPARING, progress = 0f, error = null)
            if (next == null) list else list.map { if (it.id == next.id) claimed!! else it }
        }
        return claimed
    }

    fun clearFinished() = _items.update { list -> list.filter { it.isActive } }
}
