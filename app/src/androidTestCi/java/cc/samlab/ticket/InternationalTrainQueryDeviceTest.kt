package cc.samlab.ticket

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InternationalTrainQueryDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun offlineReferenceAllowsTimeZoneSwitchButNoForeignStationBoard() {
        val fixture = TabletPageFixture(compose)
        val preferences = fixture.activity.getSharedPreferences("developer-options", 0)
        val autoUpdate = preferences.getBoolean("lltAutoUpdate", true)
        try {
            preferences.edit().putBoolean("lltAutoUpdate", false).apply()
            fixture.evaluate("""
                (() => {
                    const open = indexedDB.open.bind(indexedDB);
                    indexedDB.open = (name, version) => open(
                        name === 'crticket-phone-timetable' ? 'international-train-test' : name, version);
                    const fetchNormally = window.fetch.bind(window);
                    window.fetch = (url, options) => url === '/offline/an.db'
                        ? Promise.resolve(new Response(null, {status: 404}))
                        : fetchNormally(url, options);
                })();
            """.trimIndent())
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            fixture.navigate("/train?train=V3701&date=2026-12-02&source=llt")
            val firstStop = hasTestTag("train-query-stop-0")
            val content = compose.onNodeWithTag("train-query-content")
            compose.waitUntil(30_000) {
                compose.onAllNodesWithTag("train-query-summary").fetchSemanticsNodes().isNotEmpty()
            }
            content.performScrollToIndex(0)
            val routeTag = "train-query-route"
            if (compose.onAllNodesWithTag(routeTag).fetchSemanticsNodes().isNotEmpty()) {
                val reference = fixture.activity.getString(R.string.train_query_international_reference)
                compose.onNodeWithTag(routeTag).performClick()
                compose.onNodeWithText(reference, substring = true).performClick()
            }
            val zone = fixture.activity.getString(R.string.train_query_hanoi_time)
            val zoneMenu = hasTestTag("train-query-time-zone")
            content.performScrollToNode(zoneMenu)
            compose.onNode(zoneMenu).performClick()
            compose.onNodeWithText(zone).performClick()
            content.performScrollToNode(firstStop)
            compose.waitUntil(10_000) {
                compose.onAllNodes(firstStop and hasText("17:05")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(firstStop).assertHasClickAction()
            val foreignStop = hasTestTag("train-query-stop-3")
            content.performScrollToNode(foreignStop)
            compose.onNode(foreignStop).assertIsDisplayed().assertHasNoClickAction()
            compose.onNode(hasText("01:55") and hasAnyAncestor(foreignStop), useUnmergedTree = true)
                .assertIsDisplayed()
            compose.onAllNodes(hasText("+1") and hasAnyAncestor(foreignStop), useUnmergedTree = true)
                .assertCountEquals(0)

            val nextDayStop = hasTestTag("train-query-stop-4")
            content.performScrollToNode(nextDayStop)
            compose.onNode(hasText("04:33") and hasAnyAncestor(nextDayStop), useUnmergedTree = true)
                .assertIsDisplayed()
            compose.onNode(hasText("04:36") and hasAnyAncestor(nextDayStop), useUnmergedTree = true)
                .assertIsDisplayed()
            compose.onAllNodes(hasText("+1") and hasAnyAncestor(nextDayStop), useUnmergedTree = true)
                .assertCountEquals(1)
            compose.onNode(
                hasText("+1") and hasAnyAncestor(nextDayStop),
                useUnmergedTree = true,
            ).assertIsDisplayed()
        } finally {
            fixture.evaluate("indexedDB.deleteDatabase('international-train-test'); null")
            preferences.edit().putBoolean("lltAutoUpdate", autoUpdate).apply()
            fixture.close()
        }
    }
}
