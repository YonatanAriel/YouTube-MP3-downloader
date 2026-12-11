package com.yonatanariel.melodl

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yonatanariel.melodl.core.AudioFormat
import com.yonatanariel.melodl.core.Conversion
import com.yonatanariel.melodl.core.Stage
import com.yonatanariel.melodl.core.YtDlpOutput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** Works through the download queue, two songs at a time, even with the app in the background. */
class DownloadService : Service() {
    companion object {
        const val CHANNEL_ID = "downloads"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "MelodlService"
        private const val ACTION_CANCEL = "cancel"
        private const val EXTRA_ID = "id"
        /** Two at once keeps the connection busy while the other song is being converted. */
        private const val PARALLEL = 2

        /** Adds a download to the queue and makes sure the service is running. */
        fun enqueue(context: Context, url: String, title: String, format: AudioFormat): DownloadItem {
            val item = DownloadItem(url = url, title = title, format = format)
            Downloads.add(item)
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
            return item
        }

        fun cancel(context: Context, id: String) {
            val item = Downloads.get(id) ?: return
            if (!item.isActive) return
            Downloads.change(id) { it.copy(state = DownloadState.CANCELED) }
            Engine.cancel(id)
        }

        fun retry(context: Context, id: String) {
            if (Downloads.get(id) == null) return
            Downloads.change(id) { it.copy(state = DownloadState.QUEUED, progress = 0f, error = null) }
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var worker: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification("Starting…", null),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (intent?.action == ACTION_CANCEL) intent.getStringExtra(EXTRA_ID)?.let { cancel(this, it) }
        if (worker?.isActive != true) {
            worker = scope.launch { processQueue() }
        }
        return START_NOT_STICKY
    }

    private suspend fun processQueue() {
        // Keep the CPU awake while the screen is off, or a long MP3 conversion can stall for hours.
        val wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "melodl:downloads")
            .apply { setReferenceCounted(false); acquire(6 * 60 * 60 * 1000L) }
        try {
            coroutineScope {
                repeat(PARALLEL) {
                    launch {
                        while (true) {
                            val item = Downloads.claimNext() ?: break
                            runOne(item)
                        }
                    }
                }
            }
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun runOne(item: DownloadItem) {
        val id = item.id
        updateNotification(id)
        val workDir = File(cacheDir, "downloads/$id")
        var downloadedPath: String? = null
        var watcher: Job? = null
        try {
            var lastNotified = 0L
            val file = Engine.download(
                url = item.url,
                workDir = workDir,
                format = item.format,
                processId = id,
                onProgress = { p ->
                    Downloads.change(id) {
                        if (it.state == DownloadState.PREPARING || it.state == DownloadState.DOWNLOADING) {
                            it.copy(state = DownloadState.DOWNLOADING, progress = p)
                        } else it
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastNotified > 700) { lastNotified = now; updateNotification(id) }
                },
                onLine = { line ->
                    YtDlpOutput.pathFromLine(line)?.let { path ->
                        if (line.startsWith("[download]")) downloadedPath = path
                        else if (line.startsWith("[ExtractAudio]") && item.format == AudioFormat.MP3_320 && watcher?.isActive != true) {
                            watcher = watchConversion(id, downloadedPath?.let(::File), File(path))
                        }
                    }
                    YtDlpOutput.titleFromLine(line)?.let { t ->
                        Downloads.change(id) { if (it.title.startsWith("http")) it.copy(title = t) else it }
                    }
                    when (YtDlpOutput.stageOf(line)) {
                        Stage.DOWNLOADING -> Downloads.change(id) {
                            if (it.state == DownloadState.PREPARING) it.copy(state = DownloadState.DOWNLOADING) else it
                        }
                        Stage.CONVERTING -> {
                            Downloads.change(id) {
                                if (it.state != DownloadState.CONVERTING) it.copy(state = DownloadState.CONVERTING, progress = 0f, secondsLeft = null) else it
                            }
                            updateNotification(id)
                        }
                        Stage.EMBEDDING -> {
                            // The encode is done once yt-dlp moves on to tags and cover art.
                            watcher?.cancel()
                            Downloads.change(id) { it.copy(state = DownloadState.CONVERTING, progress = 100f, secondsLeft = null) }
                            updateNotification(id)
                        }
                        else -> Unit
                    }
                },
            )
            watcher?.cancel()
            Downloads.change(id) { it.copy(state = DownloadState.SAVING, progress = 100f, secondsLeft = null) }
            val title = Downloads.get(id)?.title?.takeUnless { it.startsWith("http") }
                ?: file.nameWithoutExtension.replace(Regex("""\s*\[[A-Za-z0-9_-]{11}]$"""), "")
            val saved = MediaSaver.save(this, file, title)
            Downloads.change(id) {
                it.copy(state = DownloadState.DONE, title = title, savedUri = saved.uri, savedName = saved.name, savedLocation = saved.location)
            }
            notifyFinished("Saved: ${saved.name}", "In ${saved.location}")
        } catch (e: YoutubeDL.CanceledException) {
            Downloads.change(id) { it.copy(state = DownloadState.CANCELED) }
        } catch (e: Throwable) {
            Log.e(TAG, "download failed", e)
            val wasCanceled = Downloads.get(id)?.state == DownloadState.CANCELED
            if (!wasCanceled) {
                val msg = (e as? EngineException)?.message ?: YtDlpOutput.friendlyError(e.message)
                Downloads.change(id) { it.copy(state = DownloadState.FAILED, error = msg) }
                notifyFinished("Download failed", msg)
            }
        } finally {
            watcher?.cancel()
            workDir.deleteRecursively()
        }
    }

    /**
     * Follows the MP3 as ffmpeg writes it. At a fixed 320 kbps the file grows at a steady rate,
     * so its size against the expected size gives the percent done and a time left.
     */
    private fun watchConversion(id: String, input: File?, output: File): Job? {
        val seconds = input?.let { MediaDuration.seconds(it) } ?: return null
        val expected = Conversion.expectedMp3Bytes(seconds)
        val started = System.currentTimeMillis()
        return scope.launch {
            var lastNotified = 0L
            while (isActive) {
                delay(500)
                val item = Downloads.get(id) ?: break
                if (item.state == DownloadState.DOWNLOADING || item.state == DownloadState.PREPARING) continue
                if (item.state != DownloadState.CONVERTING || item.progress >= 100f) break
                val pct = Conversion.percent(output.length(), expected)
                val left = Conversion.secondsLeft(System.currentTimeMillis() - started, pct)
                Downloads.change(id) {
                    if (it.state == DownloadState.CONVERTING && it.progress < 100f) it.copy(progress = pct, secondsLeft = left) else it
                }
                val now = System.currentTimeMillis()
                if (now - lastNotified > 1500) { lastNotified = now; updateNotification(id) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun updateNotification(id: String) {
        val item = Downloads.get(id) ?: return
        val text = when (item.state) {
            DownloadState.QUEUED, DownloadState.PREPARING -> "Finding the audio…"
            DownloadState.CONVERTING -> if (item.progress in 1f..99.9f) {
                "Converting ${item.progress.toInt()}%" + (timeLeftText(item.secondsLeft)?.let { " · $it" } ?: "")
            } else "Converting…"
            DownloadState.SAVING -> "Saving…"
            else -> "Downloading ${item.progress.toInt()}%"
        }
        val progress = when {
            item.state == DownloadState.DOWNLOADING -> item.progress.toInt()
            item.state == DownloadState.CONVERTING && item.progress in 1f..99.9f -> item.progress.toInt()
            else -> null
        }
        val queued = Downloads.items.value.count { it.state == DownloadState.QUEUED }
        val title = if (queued > 0) "${item.title} (+$queued queued)" else item.title
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification(text, progress, title, id))
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notification(text: String, progress: Int?, title: String = "Melodl", cancelId: String? = null): Notification {
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_melodl)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
        if (progress != null) b.setProgress(100, progress, false) else b.setProgress(0, 0, true)
        if (cancelId != null) {
            val cancel = PendingIntent.getService(
                this, cancelId.hashCode(),
                Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_ID, cancelId),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            b.addAction(0, "Cancel", cancel)
        }
        return b.build()
    }

    @SuppressLint("MissingPermission")
    private fun notifyFinished(title: String, text: String) {
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_melodl)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(System.currentTimeMillis().toInt(), n) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
