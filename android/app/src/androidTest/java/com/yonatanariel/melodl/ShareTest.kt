package com.yonatanariel.melodl

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Simulates tapping Share → Melodl in the YouTube app. */
@RunWith(AndroidJUnit4::class)
class ShareTest {
    @get:Rule
    val permissions: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33)
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun cleanUp() {
        Downloads.items.value.mapNotNull { it.savedUri }.forEach { runCatching { ctx.contentResolver.delete(it, null, null) } }
        Downloads.clearFinished()
    }

    @Test
    fun shareFromYouTubeApp() {
        val share = Intent(ctx, MainActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "https://youtube.com/shorts/jNQXAC9IVRw?feature=share")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<MainActivity>(share).use {
            val done = runBlocking {
                withTimeout(600_000) {
                    Downloads.items.first { list -> list.isNotEmpty() && list.none { it.isActive } }
                }
            }
            val item = done.first()
            assumeFalse("YouTube bot check on this network: ${item.error}", item.error?.contains("not a bot") == true)
            assertEquals("download failed: ${item.error}", DownloadState.DONE, item.state)
            assertEquals("https://www.youtube.com/watch?v=jNQXAC9IVRw", item.url)
        }
    }
}
