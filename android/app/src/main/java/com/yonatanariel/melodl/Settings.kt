package com.yonatanariel.melodl

import android.content.Context
import com.yonatanariel.melodl.core.AudioFormat

class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("melodl", Context.MODE_PRIVATE)

    var audioFormat: AudioFormat
        get() = runCatching { AudioFormat.valueOf(prefs.getString("format", null)!!) }
            .getOrDefault(AudioFormat.MP3_320)
        set(value) = prefs.edit().putString("format", value.name).apply()

    var lastUpdateCheck: Long
        get() = prefs.getLong("last_update_check", 0L)
        set(value) = prefs.edit().putLong("last_update_check", value).apply()

    var autoUpdate: Boolean
        get() = prefs.getBoolean("auto_update", true)
        set(value) = prefs.edit().putBoolean("auto_update", value).apply()
}
