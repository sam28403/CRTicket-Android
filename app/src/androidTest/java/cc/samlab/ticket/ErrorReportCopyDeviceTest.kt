package cc.samlab.ticket

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.diagnostics.ErrorReportActivity
import cc.samlab.ticket.diagnostics.ErrorReports
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ErrorReportCopyDeviceTest {
    @Test
    fun copyButtonWrapsTheLogInAMarkdownCodeBlock() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val automation = instrumentation.uiAutomation
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val reportId = ErrorReports.save(
            context, "CI copy test", Thread.currentThread(),
            IllegalStateException("test line\n".repeat(100)),
        )
        try {
            val report = checkNotNull(ErrorReports.read(context, reportId))
            val expected = "```\n$report```"
            context.startActivity(ErrorReportActivity.intent(context, reportId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

            val deadline = SystemClock.uptimeMillis() + 10_000
            val copyLabels = listOf(Locale.ENGLISH, Locale.SIMPLIFIED_CHINESE).map { locale ->
                val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
                context.createConfigurationContext(configuration).getString(R.string.failure_copy)
            }
            var copyButton: AccessibilityNodeInfo? = null
            var observedWindow = "no active window"
            while (copyButton == null && SystemClock.uptimeMillis() < deadline) {
                val root = automation.rootInActiveWindow
                if (root != null) observedWindow = root.packageName.toString()
                if (root?.packageName?.toString() == context.packageName) {
                    val nodes = descendants(root).toList()
                    observedWindow += " (${nodes.size} nodes, ${nodes.count { it.isClickable }} clickable)"
                    copyButton = nodes.asSequence()
                        .filter { it.text?.toString() in copyLabels || it.contentDescription?.toString() in copyLabels }
                        .mapNotNull { node -> generateSequence(node) { it.parent }.firstOrNull { it.isClickable } }
                        .firstOrNull()
                }
                if (copyButton == null) SystemClock.sleep(100)
            }
            val button = checkNotNull(copyButton) { "Error report copy button did not appear in $observedWindow" }
            val download = context.getString(R.string.failure_download_latest)
            fun visible(label: String) = descendants(automation.rootInActiveWindow).any {
                it.isVisibleToUser && it.text?.toString() == label
            }
            check(visible(context.getString(R.string.failure_title)))
            check(!visible(download)) { "Download should be below the long report" }
            val previousClip = clipboard.primaryClip
            try {
                check(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                val clipboardDeadline = SystemClock.uptimeMillis() + 5_000
                var copiedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                while (copiedText != expected && SystemClock.uptimeMillis() < clipboardDeadline) {
                    SystemClock.sleep(100)
                    copiedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                }
                assertEquals(expected, copiedText)
            } finally {
                if (previousClip == null) clipboard.clearPrimaryClip() else clipboard.setPrimaryClip(previousClip)
            }
            val scrollDeadline = SystemClock.uptimeMillis() + 10_000
            while (!visible(download) && SystemClock.uptimeMillis() < scrollDeadline) {
                descendants(automation.rootInActiveWindow).firstOrNull { it.isScrollable }
                    ?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                SystemClock.sleep(350)
            }
            check(visible(download)) { "Missing download at the end of the report" }
        } finally {
            File(ErrorReports.directory(context), "$reportId.txt").delete()
        }
    }

    private fun descendants(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { yieldAll(descendants(it)) }
        }
    }
}
