package cc.samlab.ticket

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.railfan.RailfanPreferences
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoutingQueryTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun detailReturnKeepsLatestRouting() {
        val fixture = TabletPageFixture(compose)
        val railfanEnabled = RailfanPreferences.enabled(fixture.activity)
        try {
            fixture.instrumentation.runOnMainSync { RailfanPreferences.setEnabled(fixture.activity, true) }
            fixture.navigate("/search")
            val field = compose.onNodeWithTag("global-search-field")
            field.performTextInput("V5")
            field.performImeAction()
            val results = compose.onNodeWithTag("global-search-results")
            compose.waitUntil(90_000) {
                runCatching { results.performScrollToNode(hasTestTag("search-routing-card")) }.isSuccess
            }
            compose.onNode(hasAnyAncestor(hasTestTag("search-routing-card")) and
                hasText("V5") and hasClickAction()).performClick()
            val input = compose.onNodeWithTag("routing-search")
            input.assert(hasText("V5"))
            fixture.evaluate(
                "window.routingCount=0;window.addEventListener('crticket-routing-request'," +
                    "()=>window.routingCount++)",
            )
            input.performTextReplacement("V7")
            input.performImeAction()
            val v8 = hasText("V8") and hasAnyAncestor(hasTestTag("routing-results"))
            compose.waitUntil(45_000) {
                runCatching { compose.onNodeWithTag("routing-results").performScrollToNode(v8) }.isSuccess
            }
            compose.onAllNodes(v8).onFirst().performClick()
            compose.waitUntil(30_000) {
                compose.onAllNodesWithTag("train-query-content").fetchSemanticsNodes().isNotEmpty()
            }
            androidx.test.espresso.Espresso.pressBack()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("routing-results").fetchSemanticsNodes().isNotEmpty()
            }
            input.assert(hasText("V7"))
            compose.onAllNodes(v8).onFirst().assertIsDisplayed()
            org.junit.Assert.assertEquals("1", fixture.evaluate("window.routingCount"))
        } finally {
            fixture.instrumentation.runOnMainSync {
                RailfanPreferences.setEnabled(fixture.activity, railfanEnabled)
            }
            fixture.close()
        }
    }

    @Test fun globalSearchOpensFullRouting() {
        val fixture = TabletPageFixture(compose)
        val railfanEnabled = RailfanPreferences.enabled(fixture.activity)
        try {
            fixture.instrumentation.runOnMainSync { RailfanPreferences.setEnabled(fixture.activity, true) }
            fixture.navigate("/search")
            val field = compose.onNodeWithTag("global-search-field")
            field.performTextInput("G1")
            field.performImeAction()
            val results = compose.onNodeWithTag("global-search-results")
            compose.waitUntil(90_000) {
                runCatching {
                    results.performScrollToNode(hasTestTag("search-routing-title"))
                }.isSuccess
            }
            val title = fixture.activity.getString(R.string.railfan_routing)
            compose.onNodeWithTag("search-routing-title").assertTextEquals(
                fixture.activity.getString(R.string.search_group_count, title, 1),
            )
            results.performScrollToNode(hasTestTag("search-routing-card"))
            compose.onNode(hasAnyAncestor(hasTestTag("search-routing-card")) and hasClickAction())
                .assert(hasText("G1")).performClick()
            compose.waitUntil(30_000) {
                compose.onAllNodesWithTag("routing-results").fetchSemanticsNodes().isNotEmpty()
            }
            val routing = compose.onNodeWithTag("routing-results")
            routing.performScrollToNode(hasText("G1") and isSelected())
            routing.performScrollToNode(isNotSelected())
            fixture.capture("search-g1-full-routing")
        } finally {
            fixture.instrumentation.runOnMainSync {
                RailfanPreferences.setEnabled(fixture.activity, railfanEnabled)
            }
            fixture.close()
        }
    }
    @Test fun queryInputsAreEmptyOnNewEntry() {
        val fixture = TabletPageFixture(compose)
        try {
            listOf(
                Triple("/station", "station-query", "北京南"),
                Triple("/railfan/routing", "routing-search", "G1"),
            ).forEach { (route, tag, input) ->
                fixture.navigate(route)
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag(tag).performTextReplacement(input)
                fixture.navigate("/")
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
                }
                fixture.navigate(route)
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag(tag).assert(
                    SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")),
                )
            }
        } finally {
            fixture.close()
        }
    }

    @Test fun routingCardsExplainSpecialServices() {
        val fixture = TabletPageFixture(compose)
        try {
            fixture.evaluate("""
                const originalDispatch = window.dispatchEvent;
                window.dispatchEvent = function(event) {
                    if (event.type !== 'crticket-routing-request') {
                        return originalDispatch.call(this, event);
                    }
                    const {requestId, train, date} = event.detail;
                    const rows = ['G1', '0D55', 'DJ7446/7', '0J3204', '58901'].map(code => ({
                        train: code, from: '北京南', to: '上海虹桥',
                        duration: '04:54', stationCount: 7, mileage: 1318,
                        detailTrain: code, highlighted: code === train, clickable: code === 'G1'
                    }));
                    window.CRTicketAndroid.trainListResult(JSON.stringify({
                        kind: 'routing', requestId,
                        result: {train, date, version: '20261024',
                            groups: train === 'G1' ? [{id: 696, model: 'CR400BF-S 型重联', rows}] : []}
                    }));
                    return true;
                };
            """.trimIndent())
            fixture.navigate("/railfan/routing")
            compose.waitUntil(10_000) {
                runCatching {
                    compose.onAllNodesWithTag("routing-search").fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
            }
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            compose.onNodeWithTag("routing-empty").assertIsDisplayed()
            fixture.capture("routing-before-search")
            compose.onNodeWithTag("routing-search").performTextInput("G99999")
            compose.onNodeWithTag("routing-search").performImeAction()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("routing-empty").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("routing-empty").assertIsDisplayed()
            fixture.capture("routing-no-results")
            compose.onNodeWithTag("routing-search").performTextClearance()
            compose.onNodeWithTag("routing-search").performTextInput("g1")
            compose.onNodeWithTag("routing-search").performImeAction()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("routing-results").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(hasText("G1") and isSelected()).assertIsSelected().assertIsEnabled()
            fixture.capture("routing-special-services")
            val services = listOf(
                Triple("0D55", R.string.routing_transfer, R.string.routing_transfer_info),
                Triple("DJ7446/7", R.string.routing_dj, R.string.routing_dj_info),
                Triple("0J3204", R.string.routing_0j, R.string.routing_0j_info),
                Triple("58901", R.string.routing_internal, R.string.routing_internal_info),
            )
            for ((code, label, info) in services) {
                compose.onNodeWithTag("routing-results").performScrollToNode(hasText(code))
                compose.onNodeWithTag("train-card:$code")
                    .assertTextEquals(code, fixture.activity.getString(label))
                    .performClick()
                compose.onNodeWithText(fixture.activity.getString(info)).assertIsDisplayed()
                fixture.capture("routing-service-${code.replace('/', '-')}")
                compose.onNodeWithText(fixture.activity.getString(R.string.action_confirm)).performClick()
            }
            fixture.capture("routing-special-services")
            compose.onNodeWithTag("routing-results").performScrollToNode(hasText("G1"))
            compose.onNode(hasText("G1") and isSelected()).performClick()
            compose.waitUntil(10_000) {
                fixture.evaluate("location.hash.includes('/train?')") == "true"
            }
            assertTrue(fixture.evaluate("location.hash.includes('train=G1')") == "true")
        } finally {
            fixture.close()
        }
    }
}
