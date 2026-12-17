package com.yonatanariel.melodl

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yonatanariel.melodl.core.AudioFormat
import com.yonatanariel.melodl.core.SearchParser
import com.yonatanariel.melodl.core.SearchResult
import com.yonatanariel.melodl.core.YtDlpArgs
import com.yonatanariel.melodl.core.YtDlpOutput
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface EngineStatus {
    data object Preparing : EngineStatus
    data object Updating : EngineStatus
    data class Ready(val version: String) : EngineStatus
    data class Failed(val message: String) : EngineStatus
}

class EngineException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Runs yt-dlp (with its own Python and ffmpeg) entirely on the phone. */
object Engine {
    private const val TAG = "MelodlEngine"
    private const val UPDATE_EVERY_MS = 24L * 60 * 60 * 1000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ready = CompletableDeferred<Unit>()
    // Updating swaps the yt-dlp file, so it must never overlap a running command.
    private val updateLock = Mutex()
    private var running = 0
    private val runningLock = Any()

    private val _status = MutableStateFlow<EngineStatus>(EngineStatus.Preparing)
    val status: StateFlow<EngineStatus> = _status

    private lateinit var appContext: Context

    fun start(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        scope.launch {
            try {
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)
                ready.complete(Unit)
                _status.value = EngineStatus.Ready(version())
            } catch (t: Throwable) {
                Log.e(TAG, "init failed", t)
                ready.completeExceptionally(t)
                _status.value = EngineStatus.Failed("Couldn't start the downloader: ${t.message}")
                return@launch
            }
            val settings = Settings(appContext)
            if (settings.autoUpdate && System.currentTimeMillis() - settings.lastUpdateCheck > UPDATE_EVERY_MS) {
                runCatching { update() }.onFailure { Log.w(TAG, "auto update failed", it) }
            }
        }
    }

    suspend fun awaitReady() {
        try {
            ready.await()
        } catch (t: Throwable) {
            throw EngineException("The downloader couldn't start: ${t.message}", t)
        }
    }

    fun version(): String = runCatching { YoutubeDL.getInstance().version(appContext) }.getOrNull() ?: "unknown"

    /** Downloads the newest stable yt-dlp from its official GitHub releases. Returns a message. */
    suspend fun update(): String = withContext(Dispatchers.IO) {
        awaitReady()
        updateLock.withLock {
            _status.value = EngineStatus.Updating
            while (synchronized(runningLock) { running } > 0) delay(500)
            try {
                val result = YoutubeDL.getInstance().updateYoutubeDL(appContext, YoutubeDL.UpdateChannel.STABLE)
                Settings(appContext).lastUpdateCheck = System.currentTimeMillis()
                val v = version()
                if (result == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) "yt-dlp is up to date ($v)"
                else "yt-dlp updated to $v"
            } catch (t: Throwable) {
                throw EngineException("Couldn't update yt-dlp: ${t.message ?: "network error"}", t)
            } finally {
                _status.value = EngineStatus.Ready(version())
            }
        }
    }

    private suspend fun <T> withEngine(block: () -> T): T = withContext(Dispatchers.IO) {
        awaitReady()
        // Wait for a running update to finish before starting yt-dlp.
        updateLock.withLock { synchronized(runningLock) { running++ } }
        try {
            block()
        } finally {
            synchronized(runningLock) { running-- }
        }
    }

    suspend fun search(query: String, count: Int = 15): List<SearchResult> = withEngine {
        val request = YoutubeDLRequest(YtDlpArgs.searchTarget(query, count))
            .addCommands(YtDlpArgs.searchOptions())
        val response = try {
            YoutubeDL.getInstance().execute(request)
        } catch (t: YoutubeDL.CanceledException) {
            throw t
        } catch (t: Throwable) {
            throw EngineException(YtDlpOutput.friendlyError(t.message), t)
        }
        SearchParser.parse(response.out)
    }

    /**
     * Downloads [url] into [workDir] and converts it. Returns the finished audio file.
     * [onLine] gets each yt-dlp output line, [onProgress] the download percentage.
     */
    suspend fun download(
        url: String,
        workDir: File,
        format: AudioFormat,
        processId: String,
        onProgress: (Float) -> Unit,
        onLine: (String) -> Unit,
        extraOptions: List<String> = emptyList(),
    ): File = withEngine {
        workDir.deleteRecursively()
        workDir.mkdirs()
        val cache = File(appContext.cacheDir, "yt-dlp").apply { mkdirs() }.absolutePath
        val options = YtDlpArgs.downloadOptions(workDir.absolutePath, format, cache) + extraOptions
        try {
            run(url, options, processId, onProgress, onLine)
        } catch (e: YoutubeDL.CanceledException) {
            throw e
        } catch (e: Exception) {
            // If only the cover-art step failed, the audio is fine: retry without it.
            val msg = e.message.orEmpty()
            if (format == AudioFormat.MP3_320 && ("EmbedThumbnail" in msg || "thumbnail" in msg.lowercase())) {
                Log.w(TAG, "retrying without thumbnail", e)
                workDir.listFiles()?.forEach { it.delete() }
                run(url, YtDlpArgs.withoutThumbnail(options), processId, onProgress, onLine)
            } else {
                throw EngineException(YtDlpOutput.friendlyError(msg), e)
            }
        }
        val audioExt = setOf("mp3", "opus", "m4a", "ogg", "webm", "aac", "flac", "wav")
        workDir.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in audioExt && it.length() > 0 }
            ?.maxByOrNull { it.length() }
            ?: throw EngineException("yt-dlp finished but no audio file was made.")
    }

    private fun run(
        url: String,
        options: List<String>,
        processId: String,
        onProgress: (Float) -> Unit,
        onLine: (String) -> Unit,
    ) {
        val request = YoutubeDLRequest(url).addCommands(options)
        YoutubeDL.getInstance().execute(request, processId) { progress, _, line ->
            if (progress >= 0) onProgress(progress)
            if (line.isNotBlank()) onLine(line)
        }
    }

    fun cancel(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }
}
