package cc.samlab.ticket

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import cc.samlab.ticket.ui.welcome.WelcomeActivity
import org.json.JSONObject
import org.junit.Assert.assertTrue
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal class TabletPageFixture(
    private val compose: ComposeTestRule,
    dismissWebViewWarning: Boolean = false,
    private val offerGuide: Boolean = false,
) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val activity = launch()

    private fun launch(): MainActivity {
        cc.samlab.ticket.ui.welcome.WelcomeState.complete(instrumentation.targetContext, offerGuide)
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        return instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as MainActivity
    }

    init {
        if (dismissWebViewWarning) {
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("webview-version-warning").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(activity.getString(R.string.action_confirm)).performClick()
        }
        instrumentation.runOnMainSync {
            activity.setShowWhenLocked(true)
            activity.setTurnScreenOn(true)
            activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        compose.waitUntil(60_000) {
            var ready = false
            instrumentation.runOnMainSync {
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<WelcomeActivity>()
                    .filter { it.intent.getBooleanExtra("announcement", false) }
                    .forEach { it.finish() }
                ready = activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                    activity.window.decorView.hasWindowFocus()
            }
            ready
        }
        compose.waitUntil(20_000) { evaluate("Boolean(window.crticketNavigate && window.crticketSettings)") == "true" }
    }

    fun navigate(route: String) {
        evaluate("window.crticketNavigate(${JSONObject.quote(route)})")
        val expectedPath = JSONObject.quote("#${route.substringBefore('?')}")
        compose.waitUntil(20_000) {
            evaluate("location.hash.split('?')[0] === $expectedPath") == "true"
        }
        compose.waitForIdle()
        Thread.sleep(400)
    }

    fun evaluate(script: String): String {
        val latch = CountDownLatch(1)
        var value = "null"
        instrumentation.runOnMainSync {
            activity.webView.evaluateJavascript(script) { value = it; latch.countDown() }
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        return value
    }

    fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(500)
        val folder = File(activity.getExternalFilesDir(null), "tablet-native-pages").apply { mkdirs() }
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    fun shell(command: String): String =
        instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { it.readText() }
        }

    fun close() {
        instrumentation.runOnMainSync { activity.finish() }
        val deadline = android.os.SystemClock.uptimeMillis() + 10_000
        while (!activity.isDestroyed && android.os.SystemClock.uptimeMillis() < deadline) {
            android.os.SystemClock.sleep(20)
        }
        assertTrue("Activity did not finish before the next fixture", activity.isDestroyed)
    }
}
