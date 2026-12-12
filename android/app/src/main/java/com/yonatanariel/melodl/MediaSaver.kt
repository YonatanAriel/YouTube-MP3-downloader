package com.yonatanariel.melodl

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.yonatanariel.melodl.core.FileNames
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

data class SavedFile(val uri: Uri, val name: String, val location: String)

/** Copies a finished file into the phone's public Music/Melodl folder. */
object MediaSaver {
    const val FOLDER = "Melodl"

    fun mimeFor(file: File): String = when (file.extension.lowercase()) {
        "mp3" -> "audio/mpeg"
        "opus", "ogg" -> "audio/ogg"
        "m4a" -> "audio/mp4"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "audio/*"
    }

    suspend fun save(context: Context, file: File, title: String): SavedFile {
        val name = FileNames.sanitize("$title.${file.extension}")
        val mime = mimeFor(file)
        return if (Build.VERSION.SDK_INT >= 29) saveScoped(context, file, name, mime) else saveLegacy(context, file, name, mime)
    }

    private fun saveScoped(context: Context, file: File, name: String, mime: String): SavedFile {
        val resolver = context.contentResolver
        val relative = "${Environment.DIRECTORY_MUSIC}/$FOLDER"
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, mime)
            put(MediaStore.Audio.Media.RELATIVE_PATH, relative)
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw EngineException("Couldn't create the file in Music/$FOLDER.")
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw EngineException("Couldn't save to Music/$FOLDER: ${t.message}", t)
        }
        // MediaStore may have renamed it (e.g. "Song (1).mp3") if the name was taken.
        val finalName = resolver.query(uri, arrayOf(MediaStore.Audio.Media.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: name
        return SavedFile(uri, finalName, "Music/$FOLDER")
    }

    @Suppress("DEPRECATION")
    private suspend fun saveLegacy(context: Context, file: File, name: String, mime: String): SavedFile {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), FOLDER)
        if (!dir.exists() && !dir.mkdirs()) throw EngineException("Couldn't create Music/$FOLDER. Allow storage access and try again.")
        var target = File(dir, name)
        var n = 1
        while (target.exists()) {
            target = File(dir, "${name.substringBeforeLast('.')} ($n).${file.extension}")
            n++
        }
        file.copyTo(target)
        suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mime)) { _, _ ->
                if (cont.isActive) cont.resume(Unit)
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", target)
        return SavedFile(uri, target.name, "Music/$FOLDER")
    }
}
