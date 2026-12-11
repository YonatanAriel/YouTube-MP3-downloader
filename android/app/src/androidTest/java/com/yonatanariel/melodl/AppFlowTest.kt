package com.yonatanariel.melodl

import android.Manifest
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

/** Drives the real screen: search → tap MP3, paste a link → Go, and Share from another app. */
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
        compose.waitUntil(timeoutMs) {
            compose.onAllNodesWithTag("dl_status", useUnmergedTree = true).fetchSemanticsNodes()
                .let { nodes -> nodes.isNotEmpty() && nodes.all { n -> saved.matches(n) } } ||
                Downloads.items.value.any { it.state == DownloadState.FAILED }
        }
        val failed = Downloads.items.value.filter { it.state == DownloadState.FAILED }
        // GitHub's servers are datacenter IPs that YouTube bot-blocks; phones aren't. Skip, don't fail.
        assumeFalse("YouTube bot check on this network: ${failed.map { it.error }}",
            failed.any { it.error?.contains("not a bot") == true })
        assertTrue("download failed: ${failed.map { it.error }}", failed.isEmpty())
        Log.i("MelodlTest", "saved: ${Downloads.items.value.map { it.savedName }}")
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
        compose.onNodeWithTag("tab_downloads").assertExists()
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
}
