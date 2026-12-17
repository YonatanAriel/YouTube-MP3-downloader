package com.yonatanariel.melodl

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class MelodlApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                DownloadService.CHANNEL_ID,
                getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        // Unpack Python, yt-dlp and ffmpeg in the background, then refresh yt-dlp if it's stale.
        Engine.start(this)
    }
}
