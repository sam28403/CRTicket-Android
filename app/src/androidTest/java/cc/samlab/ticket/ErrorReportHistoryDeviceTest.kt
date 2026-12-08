package cc.samlab.ticket

import android.content.ClipboardManager
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.diagnostics.ErrorReports
import cc.samlab.ticket.ui.notice.IMPORTANT_NOTICE_SUPPRESSED
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ErrorReportHistoryDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun homeSearchOpensArchivedReportsAndPreservesTheNavigationStack() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("android", 0)
        val previousNotice = prefs.all[IMPORTANT_NOTICE_SUPPRESSED] as? Boolean
        val legacy = ErrorReports.file(context)
        val previousLegacy = legacy.takeIf { it.exists() }?.let { it.readBytes() to it.lastModified() }
        val created = mutableListOf<String>()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        WelcomeTestState(context).use {
            prefs.edit().putBoolean(IMPORTANT_NOTICE_SUPPRESSED, true).commit()
            try {
                val olderId = ErrorReports.save(context, "Earlier crash", Thread.currentThread(), Exception("earlier"))
                created.add(olderId)
                SystemClock.sleep(5)
                val newerId = ErrorReports.save(context, "Recent crash", Thread.currentThread(), Exception("recent"))
                created.add(newerId)
                legacy.writeText("Legacy error report")
                assertTrue(legacy.setLastModified(System.currentTimeMillis() - 3_600_000))
                val entries = ErrorReports.history(context).filter { it.id in created || it.id == ErrorReports.LEGACY_ID }
                assertEquals(listOf(newerId, olderId, ErrorReports.LEGACY_ID), entries.map { it.id })
                assertNull(ErrorReports.read(context, "../error-reports/latest"))

                val fixture = TabletPageFixture(compose)
                try {
                    val search = compose.onNodeWithContentDescription(fixture.activity.getString(R.string.home_search))
                    search.assertIsDisplayed().performClick()
                    val field = compose.onNodeWithTag("global-search-field")
                    val result = hasTestTag("error-report-history-result")
                    field.performTextReplacement("G999")
                    compose.onNode(result).assertDoesNotExist()
                    field.performTextReplacement("G99990")
                    compose.onNode(result).assertDoesNotExist()
                    field.performTextReplacement("G9999")
                    compose.onNode(result).onChildren().filter(hasClickAction()).onFirst().performClick()
                    waitForTag("error-report:$newerId")
                    compose.onNodeWithTag("error-report:$olderId").assertIsDisplayed()
                    fixture.capture("error-report-history")
                    assertTrue(compose.onNodeWithTag("error-report:$newerId").fetchSemanticsNode().boundsInRoot.top <
                        compose.onNodeWithTag("error-report:$olderId").fetchSemanticsNode().boundsInRoot.top)
                    compose.onNodeWithTag("error-report:$olderId").onChildren().filter(hasClickAction()).onFirst()
                        .performClick()
                    waitForTag("error-report-body")
                    val older = checkNotNull(ErrorReports.read(context, olderId))
                    compose.onNodeWithText(older).assertIsDisplayed()
                    fixture.capture("error-report-detail")
                    val previousClip = clipboard.primaryClip
                    try {
                        compose.onNodeWithText(fixture.activity.getString(R.string.failure_copy)).performClick()
                        assertEquals("```\n$older```", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
                    } finally {
                        if (previousClip == null) clipboard.clearPrimaryClip() else clipboard.setPrimaryClip(previousClip)
                    }
                    val addedId = ErrorReports.save(context, "Crash recorded during detail", Thread.currentThread(), null)
                    created.add(addedId)
                    back(fixture)
                    val history = hasTestTag("error-report-history")
                    val loading = hasText(fixture.activity.getString(R.string.status_loading)) and hasAnyAncestor(history)
                    compose.waitUntil(15_000) {
                        compose.onAllNodes(loading).assertCountEquals(0)
                        compose.onAllNodesWithTag("error-report:$olderId").fetchSemanticsNodes().isNotEmpty()
                    }
                    waitForTag("error-report:$addedId")
                    compose.onNodeWithTag("error-report:$olderId").assertIsDisplayed()
                    back(fixture)
                    waitForTag("global-search-field")
                    field.assertTextContains("G9999").performImeAction()
                    waitForTag("error-report:$newerId")
                } finally {
                    fixture.close()
                }
            } finally {
                created.forEach { File(ErrorReports.directory(context), "$it.txt").delete() }
                if (previousLegacy == null) legacy.delete() else {
                    legacy.writeBytes(previousLegacy.first)
                    legacy.setLastModified(previousLegacy.second)
                }
                prefs.edit().apply {
                    if (previousNotice == null) remove(IMPORTANT_NOTICE_SUPPRESSED)
                    else putBoolean(IMPORTANT_NOTICE_SUPPRESSED, previousNotice)
                }.commit()
            }
        }
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    private fun back(fixture: TabletPageFixture) {
        fixture.instrumentation.runOnMainSync { fixture.activity.onBackPressedDispatcher.onBackPressed() }
    }
}
