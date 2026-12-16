package com.yonatanariel.melodl

import android.Manifest
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.SemanticsMatcher
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.yonatanariel.melodl.core.AudioFormat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Takes full-screen pictures of the main screens, system bars included, so a design change can be
 * looked at without a phone. CI pulls them from the emulator. Nothing here asserts on looks.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33)
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx = instrumentation.targetContext

    /** Saves a full-screen picture where the test run's cleanup won't delete it, for CI to pull. */
    private fun shot(name: String) {
        compose.waitForIdle()
        Thread.sleep(1_500) // let thumbnails and animations settle
        shell("mkdir -p $DIR")
        shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
        Thread.sleep(300)
        shell("screencap -p $DIR/$name.png")
        Log.i("MelodlTest", "screenshot $name")
    }

    private fun shell(command: String) {
        val fd = instrumentation.uiAutomation.executeShellCommand(command)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
    }

    private companion object {
        const val DIR = "/data/local/tmp/melodl-shots"
    }

    @Test
    fun screens() {
        val fake = mutableListOf<String>()
        try {
            shot("1-home")

            // Search, then show two results mid-download and saved.
            compose.onNodeWithTag("query").performTextInput("lofi hip hop")
            compose.onNodeWithTag("go").performClick()
            runCatching {
                compose.waitUntil(120_000) {
                    compose.onAllNodesWithTag("result").fetchSemanticsNodes().isNotEmpty() ||
                        compose.onAllNodesWithTag("hint").fetchSemanticsNodes().isNotEmpty()
                }
            }
            val ids = compose.onAllNodes(SemanticsMatcher("download button") {
                it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("download_") == true
            }).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag)?.removePrefix("download_") }
            ids.getOrNull(1)?.let { id ->
                DownloadItem(url = "https://www.youtube.com/watch?v=$id", title = "Song", format = AudioFormat.MP3_320,
                    state = DownloadState.DOWNLOADING, progress = 55f).also { Downloads.add(it); fake += it.id }
            }
            ids.getOrNull(2)?.let { id ->
                DownloadItem(url = "https://www.youtube.com/watch?v=$id", title = "Song", format = AudioFormat.MP3_320,
                    state = DownloadState.DONE, progress = 100f).also { Downloads.add(it); fake += it.id }
            }
            shot("2-results")

            // The downloads tab with one card in each look.
            fake.forEach { Downloads.remove(it) }
            fake.clear()
            val cards = listOf(
                DownloadItem(url = "https://youtu.be/jNQXAC9IVRw", title = "Didn't make it", format = AudioFormat.MP3_320,
                    state = DownloadState.FAILED, error = "This video isn't available."),
                DownloadItem(url = "https://youtu.be/dQw4w9WgXcQ", title = "Rick Astley - Never Gonna Give You Up (Official Video)",
                    format = AudioFormat.MP3_320, state = DownloadState.DONE, savedUri = Uri.parse("content://media/external/audio/media/1"),
                    savedName = "Never Gonna Give You Up.mp3", savedLocation = "Music/Melodl"),
                DownloadItem(url = "https://youtu.be/jfKfPfyJRdk", title = "lofi hip hop radio - beats to relax/study to",
                    format = AudioFormat.MP3_320, state = DownloadState.CONVERTING, progress = 40f, secondsLeft = 720),
                DownloadItem(url = "https://youtu.be/kJQP7kiw5Fk", title = "Luis Fonsi - Despacito ft. Daddy Yankee",
                    format = AudioFormat.MP3_320, state = DownloadState.DOWNLOADING, progress = 62f),
            )
            cards.forEach { Downloads.add(it); fake += it.id }
            compose.onNodeWithTag("tab_downloads").performClick()
            shot("3-downloads")

            compose.onNodeWithTag("format").performClick()
            shot("4-format")
        } finally {
            fake.forEach { Downloads.remove(it) }
        }
    }
}
