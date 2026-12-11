package com.yonatanariel.melodl

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yausername.youtubedl_android.YoutubeDL
import com.yonatanariel.melodl.core.AudioFormat
import com.yonatanariel.melodl.core.SearchResult
import com.yonatanariel.melodl.core.YouTubeLinks
import com.yonatanariel.melodl.core.YtDlpOutput
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val query: String, val items: List<SearchResult>) : SearchState
    data class Error(val message: String) : SearchState
}

data class UiState(
    val query: String = "",
    val search: SearchState = SearchState.Idle,
    val format: AudioFormat = AudioFormat.MP3_320,
    val tab: Int = 0,
    val message: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = Settings(app)
    private val _ui = MutableStateFlow(UiState(format = settings.audioFormat))
    val ui: StateFlow<UiState> = _ui
    val downloads = Downloads.items
    val engine = Engine.status

    private var searchJob: Job? = null

    fun onQueryChange(q: String) = _ui.update { it.copy(query = q) }

    fun selectTab(tab: Int) = _ui.update { it.copy(tab = tab) }

    fun setFormat(format: AudioFormat) {
        settings.audioFormat = format
        _ui.update { it.copy(format = format) }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    /** The Go button: a YouTube link downloads right away, anything else is searched. */
    fun submit() {
        val text = _ui.value.query.trim()
        if (text.isEmpty()) return
        val url = YouTubeLinks.extractUrl(text)
        when {
            url != null -> {
                download(url, url, showDownloads = true)
                _ui.update { it.copy(query = "") }
            }
            YouTubeLinks.looksLikeLink(text) ->
                _ui.update { it.copy(message = "That isn't a YouTube video link.") }
            else -> search(text)
        }
    }

    fun search(query: String) {
        searchJob?.cancel()
        _ui.update { it.copy(search = SearchState.Loading, tab = 0) }
        searchJob = viewModelScope.launch {
            val next = try {
                val items = Engine.search(query)
                SearchState.Results(query, items)
            } catch (e: YoutubeDL.CanceledException) {
                return@launch
            } catch (e: Exception) {
                SearchState.Error(e.message ?: YtDlpOutput.friendlyError(null))
            }
            _ui.update { it.copy(search = next) }
        }
    }

    /**
     * Queues a song. From the results list we stay put, so several songs can be queued in a row
     * (each row's button shows its own progress); links jump to the Downloads tab.
     */
    fun download(url: String, title: String, showDownloads: Boolean = false) {
        DownloadService.enqueue(getApplication(), url, title, _ui.value.format)
        if (showDownloads) _ui.update { it.copy(tab = 1) }
    }

    /** The Paste & download button: downloads the YouTube link on the clipboard right away. */
    fun pasteAndDownload(clipboard: String?) {
        val text = clipboard?.trim().orEmpty()
        val url = YouTubeLinks.extractUrl(text)
        when {
            text.isEmpty() -> _ui.update { it.copy(message = "Your clipboard is empty. Copy a YouTube link first.") }
            url == null -> _ui.update { it.copy(message = "There's no YouTube link on your clipboard.") }
            else -> download(url, url, showDownloads = true)
        }
    }

    /** Text shared from another app (usually the YouTube app's Share button). */
    fun handleShared(text: String) {
        val url = YouTubeLinks.extractUrl(text)
        if (url != null) download(url, url, showDownloads = true)
        else _ui.update { it.copy(query = text, message = "No YouTube video link in what was shared.") }
    }

    fun updateYtDlp() {
        viewModelScope.launch {
            val msg = try { Engine.update() } catch (e: Exception) { e.message ?: "Update failed" }
            _ui.update { it.copy(message = msg) }
        }
    }

    fun cancel(id: String) = DownloadService.cancel(getApplication(), id)
    fun retry(id: String) = DownloadService.retry(getApplication(), id)
    fun remove(id: String) = Downloads.remove(id)
    fun clearFinished() = Downloads.clearFinished()
}
