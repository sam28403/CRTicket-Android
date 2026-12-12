package cc.samlab.ticket

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VehicleQueryBackDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun trainDetailBackKeepsLiVehicleResultsAndScroll() {
        val fixture = TabletPageFixture(compose)
        val search = compose.onNodeWithTag("vehicle-search")
        val cards = SemanticsMatcher("vehicle train card") {
            it.config.getOrNull(SemanticsProperties.TestTag)
                ?.startsWith("train-card:") == true
        }
        try {
            fixture.navigate("/")
            fixture.navigate("/railfan/vehicle")
            compose.onNodeWithText("Li Hugang").assertIsDisplayed()
            search.performTextReplacement("380B-3626")
            search.performImeAction()
            compose.waitUntil(35_000) {
                compose.onAllNodes(cards).fetchSemanticsNodes().isNotEmpty()
            }
            // A fresh search would overwrite this unsubmitted draft.
            search.performTextReplacement("380B-3627")
            compose.onNodeWithTag("vehicle-history").performScrollToIndex(16)
            val results = compose.onAllNodes(cards)
            val card = results.fetchSemanticsNodes().indices
                .map { results[it] }
                .first { it.isDisplayed() }
            val tag = card.fetchSemanticsNode()
                .config[SemanticsProperties.TestTag]
            card.performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(15_000) {
                fixture.evaluate("location.hash.startsWith('#/train?')") == "true" &&
                    compose.onAllNodesWithTag("vehicle-search").fetchSemanticsNodes().isEmpty()
            }
            fixture.shell("input keyevent KEYCODE_BACK")
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("vehicle-search").fetchSemanticsNodes().isNotEmpty()
            }
            compose.waitForIdle()
            search.assertTextContains("380B-3627")
            compose.waitUntil(5_000) {
                val matches = compose.onAllNodesWithTag(tag)
                matches.fetchSemanticsNodes().indices.any { matches[it].isDisplayed() }
            }
            val scroll = compose.onNodeWithTag("vehicle-history").fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange]
            compose.runOnIdle { assertTrue(scroll.value() > 0f) }
            fixture.shell("input keyevent KEYCODE_BACK")
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("vehicle-welcome").fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            fixture.close()
        }
    }

    @Test fun backRestoresVehicleThenTrainThenSearchThenHome() {
        val fixture = TabletPageFixture(compose)
        fun keyword() = compose.onNodeWithTag("vehicle-search").fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text
        fun search(value: String) {
            compose.onNodeWithTag("vehicle-search").performTextReplacement(value)
            compose.onNodeWithTag("vehicle-search").performImeAction()
        }
        fun backTo(value: String) {
            fixture.shell("input keyevent KEYCODE_BACK")
            compose.waitUntil(10_000) { runCatching { keyword() == value }.getOrDefault(false) }
        }
        try {
            fixture.navigate("/")
            fixture.navigate("/railfan/vehicle")
            search("G1")
            // Assignments change over time. Follow a vehicle in the current results.
            val vehicles = hasClickAction() and hasAnyAncestor(hasTestTag("vehicle-history")) and
                SemanticsMatcher("vehicle number") { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.matches(Regex("CR[A-Z0-9-]+-[0-9]{4}"))
                    } == true
                }
            compose.waitUntil(30_000) {
                compose.onAllNodes(vehicles).fetchSemanticsNodes().isNotEmpty()
            }
            val card = compose.onAllNodes(vehicles).onFirst()
            val number = card.fetchSemanticsNode().config[SemanticsProperties.Text].first().text
            card.performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(10_000) { keyword() == number }
            search(number.takeLast(4))
            backTo(number)
            backTo("G1")
            compose.onAllNodesWithText(number).onFirst().assertExists()
            backTo("")
            compose.onNodeWithTag("vehicle-welcome").assertIsDisplayed()
            // In two-pane mode the menu is already visible at the root of this feature.
            if (compose.onAllNodesWithTag("navigation-menu").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("navigation-menu").assertIsDisplayed()
                assertEquals("true", fixture.evaluate("location.hash === '#/railfan/vehicle'"))
                return
            }
            fixture.shell("input keyevent KEYCODE_BACK")
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("vehicle-search").fetchSemanticsNodes().isEmpty()
            }
            assertEquals("true", fixture.evaluate("location.hash === '#/'"))
        } finally {
            fixture.close()
        }
    }
}
