package com.yonatanariel.melodl

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real screen: search and download, paste a link and search, Paste & download. */
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33)
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val saved: SemanticsMatcher = hasText("Saved to Music/Melodl/", substring = true)

    @After
    fun cleanUp() {
        // Remove files the test saved so repeated runs start clean.
        Downloads.items.value.mapNotNull { it.savedUri }.forEach { runCatching { ctx.contentResolver.delete(it, null, null) } }
        Downloads.clearFinished()
    }

    private fun waitForSaved(timeoutMs: Long = 600_000) {
        // Wait on the app's own download state, not on screen nodes: reading semantics from the
        // test thread inside waitUntil races Compose's main-thread observer and crashes the app.
        compose.waitUntil(timeoutMs) {
            Downloads.items.value.let { list -> list.isNotEmpty() && list.none { it.isActive } }
        }
        compose.waitForIdle()
        val failed = Downloads.items.value.filter { it.state == DownloadState.FAILED }
        // GitHub's servers are datacenter IPs that YouTube bot-blocks; phones aren't. Skip, don't fail.
        assumeFalse("YouTube bot check on this network: ${failed.map { it.error }}",
            failed.any { it.error?.contains("not a bot") == true })
        assertTrue("download failed: ${failed.map { it.error }}", failed.isEmpty())
        compose.onNode(hasTestTag("dl_status") and saved, useUnmergedTree = true).assertExists()
        Log.i("MelodlTest", "saved: ${Downloads.items.value.map { it.savedName }}")
    }

    @Test
    fun progressBarFillsWithOverallProgress() {
        // No network needed: put a half-downloaded song in the list and check the card shows a filled bar and its percent.
        val item = DownloadItem(url = "https://youtu.be/jNQXAC9IVRw", title = "Progress check", format = com.yonatanariel.melodl.core.AudioFormat.MP3_320,
            state = DownloadState.DOWNLOADING, progress = 50f)
        Downloads.add(item)
        try {
            compose.onNodeWithTag("tab_downloads").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("progress_bar", useUnmergedTree = true).assertExists()
            // 12% for finding the audio + half of the 70% download share = 47%.
            compose.onNode(hasText("47%"), useUnmergedTree = true).assertExists()
            Downloads.change(item.id) { it.copy(state = DownloadState.PREPARING, progress = 0f) }
            compose.waitForIdle()
            compose.onNode(hasText("Finding the audio"), useUnmergedTree = true).assertExists()
            // A long MP3 conversion: 82% after the download, plus 40% of the 15% conversion share = 88%, with time left.
            Downloads.change(item.id) { it.copy(state = DownloadState.CONVERTING, progress = 40f, secondsLeft = 720) }
            compose.waitForIdle()
            compose.onNode(hasText("88%"), useUnmergedTree = true).assertExists()
            compose.onNode(hasText("Converting to MP3 320 kbps, about 12 min left"), useUnmergedTree = true).assertExists()
        } finally {
            Downloads.remove(item.id)
        }
    }

    @Test
    fun searchThenDownloadMp3() {
        compose.onNodeWithTag("query").performTextInput("me at the zoo jawed")
        compose.onNodeWithTag("go").performClick()
        compose.waitUntil(300_000) {
            compose.onAllNodesWithTag("download_jNQXAC9IVRw").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithTag("hint").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("download_jNQXAC9IVRw").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab_downloads").performClick()
        waitForSaved()
        val item = Downloads.items.value.first()
        assertEquals("Me at the zoo", item.title)
        assertTrue(item.savedName!!.endsWith(".mp3"))
        compose.onNode(hasTestTag("play")).assertExists()
    }

    @Test
    fun pasteLinkThenGo() {
        compose.onNodeWithTag("query").performTextInput("https://youtu.be/jNQXAC9IVRw?si=shared123")
        compose.onNodeWithTag("go").performClick()
        waitForSaved()
        assertEquals("Me at the zoo", Downloads.items.value.first().title)
        compose.onNode(hasText("Me at the zoo")).assertExists()
    }

    @Test
    fun pasteAndDownloadButton() {
        val shared = "Check this out https://youtu.be/jNQXAC9IVRw?si=shared123"
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("link", shared))
        }
        compose.onNodeWithTag("paste_download").performClick()
        compose.waitUntil(10_000) { Downloads.items.value.isNotEmpty() }
        assertEquals("https://www.youtube.com/watch?v=jNQXAC9IVRw", Downloads.items.value.first().url)
        compose.waitForIdle()
        compose.onAllNodesWithTag("download_item").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        waitForSaved()
    }
}
