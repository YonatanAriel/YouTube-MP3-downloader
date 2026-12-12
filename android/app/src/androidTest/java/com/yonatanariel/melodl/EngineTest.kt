package com.yonatanariel.melodl

import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yonatanariel.melodl.core.AudioFormat
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * Runs the real on-phone yt-dlp + ffmpeg against YouTube: update, search, and both download formats.
 * "Me at the zoo" (19 s) keeps the downloads small.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class EngineTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val videoId = "jNQXAC9IVRw"
    private val url = "https://www.youtube.com/watch?v=$videoId"

    @Before
    fun setUp() = runBlocking {
        Engine.start(ctx)
        withTimeout(300_000) { Engine.awaitReady() }
    }

    /** YouTube bot-blocks GitHub's datacenter IPs (not phones); report that as skipped, not broken. */
    private suspend fun <T> youtube(block: suspend () -> T): T = try {
        withTimeout(600_000) { block() }
    } catch (e: EngineException) {
        assumeFalse("YouTube bot check on this network: ${e.message}", e.message?.contains("not a bot") == true)
        throw e
    }

    /** The full on-phone pipeline (Python, yt-dlp, ffmpeg, 320 kbps MP3, Music folder) on a local Opus file. */
    @Test
    fun a0_convertsOpusTo320Mp3OnDevice() = runBlocking {
        val src = File(ctx.cacheDir, "fixture/test-tone.webm")
        src.parentFile!!.mkdirs()
        InstrumentationRegistry.getInstrumentation().context.assets.open("test-tone.webm").use { input ->
            src.outputStream().use { input.copyTo(it) }
        }
        val dir = File(ctx.cacheDir, "test-local")
        val lines = mutableListOf<String>()
        val file = withTimeout(300_000) {
            Engine.download("file://${src.absolutePath}", dir, AudioFormat.MP3_320, "test-local", {}, { lines += it },
                extraOptions = listOf("--enable-file-urls"))
        }
        Log.i("MelodlTest", "local output:\n" + lines.joinToString("\n"))
        assertEquals("mp3", file.extension)
        val info = Mp3Inspector.inspect(file)
        Log.i("MelodlTest", "local mp3 info: $info size=${file.length()}")
        assertEquals(320, info.bitrateKbps)
        assertTrue("title tag missing", info.hasTitle)
        assertTrue("size ${file.length()}", file.length() in 700_000L..900_000L)

        val saved = MediaSaver.save(ctx, file, "Melodl test tone")
        assertEquals("Music/Melodl", saved.location)
        val size = ctx.contentResolver.query(saved.uri, arrayOf(MediaStore.Audio.Media.SIZE), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getLong(0) else -1L }
        assertEquals(file.length(), size)
        ctx.contentResolver.delete(saved.uri, null, null)

        val orig = withTimeout(300_000) {
            Engine.download("file://${src.absolutePath}", File(ctx.cacheDir, "test-local2"), AudioFormat.ORIGINAL, "test-local2", {}, {},
                extraOptions = listOf("--enable-file-urls"))
        }
        Log.i("MelodlTest", "local original: ${orig.name} ${orig.length()}")
        assertEquals("opus", orig.extension)
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun a_updatesYtDlpFromGitHub() = runBlocking {
        val bundled = Engine.version()
        val msg = try {
            withTimeout(300_000) { Engine.update() }
        } catch (first: EngineException) {
            Log.w("MelodlTest", "update failed once, retrying", first)
            kotlinx.coroutines.delay(20_000)
            try {
                withTimeout(300_000) { Engine.update() }
            } catch (e: EngineException) {
                Log.w("MelodlTest", "update failed twice", e)
                // The updater talks to GitHub's API and release servers. Shared CI machines often hit
                // GitHub's per-IP limit or a dropped connection; that's GitHub's network, not this app.
                // Skip in those cases only; any other failure still fails the test.
                assumeFalse("GitHub API rate limit used up on this network", githubApiRateLimited())
                assumeFalse("Network error talking to GitHub: ${e.cause?.cause}", causedByNetwork(e))
                throw e
            }
        }
        val now = Engine.version()
        Log.i("MelodlTest", "update: bundled=$bundled now=$now msg=$msg")
        assertTrue("yt-dlp should be a 2026 build after update, was $now", now.startsWith("2026"))
    }

    @Test
    fun b_searchFindsVideos() = runBlocking {
        val results = withTimeout(180_000) { Engine.search("me at the zoo jawed", 10) }
        Log.i("MelodlTest", "search: ${results.map { it.id + " " + it.title }}")
        assertTrue("search returned nothing", results.isNotEmpty())
        assertTrue("expected $videoId in results", results.any { it.id == videoId })
        assertTrue(results.all { it.id.length == 11 && it.title.isNotBlank() })
    }

    @Test
    fun c_downloadsMp3At320AndSavesToMusic() = runBlocking {
        val dir = File(ctx.cacheDir, "test-mp3")
        var lastProgress = -1f
        val lines = mutableListOf<String>()
        val file = youtube {
            Engine.download(url, dir, AudioFormat.MP3_320, "test-mp3", { lastProgress = it }, { lines += it })
        }
        Log.i("MelodlTest", "mp3 output:\n" + lines.joinToString("\n"))
        assertEquals("mp3", file.extension)
        val info = Mp3Inspector.inspect(file)
        Log.i("MelodlTest", "mp3 info: $info size=${file.length()}")
        assertEquals(320, info.bitrateKbps)
        assertTrue("title tag missing", info.hasTitle)
        assertTrue("cover art missing", info.hasCoverArt)
        assertTrue("progress never reported", lastProgress >= 0f)
        // 19 s at 320 kbps is about 760 KB.
        assertTrue("unexpected size ${file.length()}", file.length() in 600_000L..1_200_000L)

        val saved = MediaSaver.save(ctx, file, "Melodl test - Me at the zoo")
        Log.i("MelodlTest", "saved: $saved")
        assertTrue(saved.name.endsWith(".mp3"))
        val found = ctx.contentResolver.query(saved.uri, arrayOf(MediaStore.Audio.Media.SIZE), null, null, null)
            ?.use { c -> c.moveToFirst() && c.getLong(0) == file.length() }
        assertTrue("saved file not in MediaStore with the right size", found == true)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(ctx, saved.uri)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
            assertTrue("duration $ms", ms in 17_000L..21_000L)
        } finally {
            retriever.release()
        }
        ctx.contentResolver.delete(saved.uri, null, null)
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun d_downloadsOriginalAudioWithoutReencoding() = runBlocking {
        val dir = File(ctx.cacheDir, "test-orig")
        val file = youtube {
            Engine.download(url, dir, AudioFormat.ORIGINAL, "test-orig", {}, {})
        }
        Log.i("MelodlTest", "original: ${file.name} ${file.length()}")
        assertTrue("unexpected extension ${file.extension}", file.extension in setOf("opus", "m4a", "ogg"))
        assertTrue(file.length() > 50_000)
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun e_badLinkGivesReadableError() = runBlocking {
        val dir = File(ctx.cacheDir, "test-bad")
        val e = runCatching {
            withTimeout(180_000) {
                Engine.download("https://www.youtube.com/watch?v=xxxxxxxxxx0", dir, AudioFormat.MP3_320, "test-bad", {}, {})
            }
        }.exceptionOrNull()
        Log.i("MelodlTest", "bad link error: ${e?.message}")
        assertTrue("expected EngineException, got $e", e is EngineException)
        assertTrue(e!!.message!!.isNotBlank() && !e.message!!.contains("Traceback"))
        dir.deleteRecursively()
        Unit
    }

    private fun causedByNetwork(e: Throwable): Boolean =
        generateSequence(e.cause) { it.cause }.any { it is java.io.IOException }

    private fun githubApiRateLimited(): Boolean = runCatching {
        val conn = java.net.URL("https://api.github.com/rate_limit").openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        org.json.JSONObject(body).getJSONObject("resources").getJSONObject("core").getInt("remaining") == 0
    }.getOrDefault(false)
}
