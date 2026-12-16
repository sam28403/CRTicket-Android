package cc.samlab.ticket

import android.app.Instrumentation
import org.junit.Assert.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal fun evaluateWebScript(
    instrumentation: Instrumentation,
    activity: MainActivity,
    script: String,
): String {
    val done = CountDownLatch(1)
    var result = "null"
    instrumentation.runOnMainSync {
        activity.webView.evaluateJavascript(script) {
            result = it
            done.countDown()
        }
    }
    assertTrue(done.await(10, TimeUnit.SECONDS))
    return result
}
