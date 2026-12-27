package cc.samlab.ticket

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaleTimeReturnDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun returningFromRemindersKeepsResultsDraftAndScrollWithoutReloading() {
        val fixture = TabletPageFixture(compose)
        val prefs = fixture.activity.getSharedPreferences("sale-time-query", 0)
        val history = prefs.getString("history", null)
        val city = prefs.getBoolean("sameCity", true)
        try {
            prefs.edit().putBoolean("sameCity", true).commit()
            fixture.navigate("/sale-time")
            val query = compose.onNodeWithTag("sale-query")
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag("sale-query").fetchSemanticsNodes().isNotEmpty()
            }
            query.performTextReplacement("北京南")
            compose.waitUntil(20_000) {
                compose.onAllNodes(hasText("北京南") and hasClickAction())
                    .fetchSemanticsNodes().size >= 2
            }
            compose.onAllNodes(hasText("北京南") and hasClickAction()).onLast().performClick()
            compose.onNodeWithTag("sale-search").performClick()
            val grid = compose.onNodeWithTag("sale-results")
            fun offset() = grid.fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange].value()
            compose.waitUntil(15_000) {
                grid.fetchSemanticsNode()
                    .config[SemanticsProperties.VerticalScrollAxisRange].maxValue() > 0f
            }
            query.performTextReplacement("draft123")
            fixture.shell("input keyevent KEYCODE_ESCAPE")
            compose.waitForIdle()
            grid.performTouchInput { swipeUp() }
            compose.waitForIdle()
            val before = offset()
            assertTrue("Expected scrolled city results", before > 0f)
            fixture.evaluate("""
                window.saleReloads = 0
                window.addEventListener('crticket-visited-stations-request', event => {
                    if (event.detail?.saleCatalog) window.saleReloads++
                })
            """.trimIndent())
            compose.onNodeWithTag("sale-reminders-open").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("sale-reminder-list").fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithTag("sale-query").fetchSemanticsNodes().isEmpty()
            }
            fixture.shell("input keyevent KEYCODE_BACK")
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("sale-query").fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithTag("sale-reminder-list").fetchSemanticsNodes().isEmpty()
            }
            compose.waitForIdle()
            query.assertTextContains("draft123")
            compose.onNodeWithTag("sale-same-city").assertIsOn()
            assertEquals(before, offset(), 1f)
            assertEquals("0", fixture.evaluate("window.saleReloads"))
            grid.performScrollToIndex(0)
            compose.onNodeWithText("返回推荐").performClick()
            compose.onNodeWithText("返回推荐").assertDoesNotExist()
            assertEquals("", query.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
            compose.onNodeWithText("查询结果").assertDoesNotExist()
        } finally {
            prefs.edit().putString("history", history).putBoolean("sameCity", city).commit()
            fixture.close()
        }
    }
}
