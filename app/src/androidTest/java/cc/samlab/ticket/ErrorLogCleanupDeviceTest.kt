package cc.samlab.ticket

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.diagnostics.ErrorReports
import cc.samlab.ticket.ui.settings.StorageKind
import cc.samlab.ticket.ui.settings.StorageRepository
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ErrorLogCleanupDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun errorLogsCanBeCancelledClearedAndRecreatedWithoutDeletingSavedData() {
        val fixture = TabletPageFixture(compose)
        val context = fixture.activity
        val directory = ErrorReports.directory(context)
        val original = File(context.filesDir, "error-log-cleanup-${UUID.randomUUID()}")
        val saved = File.createTempFile("error-log-cleanup-", ".keep", context.filesDir)
        var isolated = false
        try {
            if (directory.exists()) check(directory.renameTo(original))
            isolated = true
            saved.writeText("retained")
            val repository = StorageRepository(context)
            val before = repository.scan(0).savedBytes
            ErrorReports.file(context).apply { parentFile!!.mkdirs() }.writeText("CI cleanup test report")
            val archived = ErrorReports.save(context, "CI archived report", Thread.currentThread(), null)
            assertTrue(repository.scan(0).sizes.getValue(StorageKind.ERROR_LOGS) > 0)
            assertEquals(before, repository.scan(0).savedBytes)
            fixture.navigate("/settings")
            compose.onNode(hasText(context.getString(R.string.settings_storage)) and hasClickAction())
                .performScrollTo().performClick()
            val row = compose.onNode(hasText(context.getString(R.string.storage_error_logs)) and hasClickAction())
            compose.waitUntil(10_000) {
                runCatching { row.assertIsEnabled() }.isSuccess
            }
            row.performScrollTo().performClick()
            compose.onNodeWithText(context.getString(android.R.string.cancel)).performClick()
            assertTrue(ErrorReports.file(context).exists())
            assertNotNull(ErrorReports.read(context, archived))
            row.performScrollTo().performClick()
            compose.onNodeWithTag("storage-confirm").performClick()
            compose.waitUntil(10_000) { !directory.exists() }
            assertEquals(0L, repository.scan(0).sizes.getValue(StorageKind.ERROR_LOGS))
            assertTrue(ErrorReports.history(context).isEmpty())
            assertEquals("retained", saved.readText())
            fixture.capture("storage-error-logs-cleared")
            fixture.evaluate("window.crticketNavigate('/home')")
            val homeSearch = hasContentDescription(context.getString(R.string.home_search))
            compose.waitUntil(10_000) { compose.onAllNodes(homeSearch).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(homeSearch).performClick()
            val field = compose.onNodeWithTag("global-search-field")
            field.performTextReplacement("G9999")
            field.performImeAction()
            val empty = hasText(context.getString(R.string.failure_history_empty))
            compose.waitUntil(10_000) { compose.onAllNodes(empty).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(empty).assertIsDisplayed()
            compose.onNodeWithTag("error-report-history-empty-artwork").assertIsDisplayed()
            fixture.capture("error-report-history-empty")
            val recreated = ErrorReports.save(context, "CI recreation test", Thread.currentThread(), RuntimeException("test"))
            assertTrue(checkNotNull(ErrorReports.read(context, recreated)).contains("CI recreation test"))
        } finally {
            try {
                if (isolated) {
                    StorageRepository(context).clear(StorageKind.ERROR_LOGS)
                    if (original.exists()) check(original.renameTo(directory))
                }
            } finally {
                saved.delete()
                fixture.close()
            }
        }
    }
}
