package cc.samlab.ticket

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripPlannerDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun noDirectTrainsShowEmptyResultsAndReturnToDate() {
        if (InstrumentationRegistry.getArguments().getString("plannerLive") != "true") return
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate("/settings/developer/trip-planner")
            val next = compose.onNodeWithTag("quiz-next")
            for ((page, station) in listOf("三亚", "喀什").withIndex()) {
                compose.onNodeWithTag("planner-station-$page").performTextReplacement(station)
                compose.waitUntil(5_000) {
                    compose.onAllNodes(hasText(station) and hasClickAction() and !hasSetTextAction())
                        .fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNode(hasText(station) and hasClickAction() and !hasSetTextAction()).performClick()
                compose.waitUntil(5_000) {
                    compose.onAllNodes(hasTestTag("quiz-next") and isEnabled())
                        .fetchSemanticsNodes().isNotEmpty()
                }
                next.performClick()
            }
            compose.onNodeWithTag("planner-date").assertIsDisplayed()
            next.performClick()
            compose.waitUntil(55_000) {
                compose.onAllNodes(hasTestTag("planner-empty") or hasTestTag("planner-error"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            fixture.capture("planner-empty")
            compose.onNodeWithTag("planner-empty").assertIsDisplayed()
            compose.onNodeWithText(fixture.activity.getString(R.string.quiz_previous)).performClick()
            compose.onNodeWithTag("planner-date").assertIsDisplayed()
        } finally {
            fixture.close()
        }
    }

    @Test fun exactStationsAndTicketCards() {
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate("/settings/developer/trip-planner")
            val next = compose.onNodeWithTag("quiz-next")
            for ((page, station) in listOf("北京南", "上海虹桥").withIndex()) {
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithTag("planner-station-$page").fetchSemanticsNodes().isNotEmpty()
                }
                if (page == 0) fixture.capture("planner-start")
                compose.onNodeWithTag("planner-station-$page").performTextReplacement(
                    if (page == 0) "beijingn" else "上海虹",
                )
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText(station).fetchSemanticsNodes().isNotEmpty()
                }
                if (page == 0) fixture.capture("planner-input")
                compose.onNodeWithText(station).performClick()
                compose.waitUntil(5_000) {
                    compose.onAllNodes(hasTestTag("quiz-next") and isEnabled())
                        .fetchSemanticsNodes().isNotEmpty()
                }
                compose.waitForIdle()
                next.performClick()
            }
            compose.onNodeWithTag("planner-date").assertIsDisplayed()
            if (InstrumentationRegistry.getArguments().getString("plannerLive") != "true") return
            InstrumentationRegistry.getArguments().getString("plannerDate")?.let { date ->
                val field = compose.onNodeWithTag("planner-date")
                field.performClick()
                val toggle = compose.onNodeWithTag("date-picker-wheel-toggle")
                toggle.performClick()
                val wheel = compose.onNodeWithTag("date-wheel-day")
                val current = wheel.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
                val day = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).dayOfMonth
                wheel.performSemanticsAction(SemanticsActions.SetProgress) {
                    check(it(current + java.time.LocalDate.parse(date).dayOfMonth - day))
                }
                compose.waitForIdle()
                toggle.performClick()
                compose.onNodeWithText(fixture.activity.getString(R.string.action_confirm)).performClick()
                field.assertTextEquals(date)
            }
            fixture.capture("planner-date")
            next.performClick()
            compose.waitUntil(55_000) {
                compose.onAllNodes(hasTestTag("quiz-question-3") or hasTestTag("planner-error"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val header = compose.onNodeWithTag("planner-header")
            val bounds = header.fetchSemanticsNode().boundsInRoot
            compose.onNodeWithTag("quiz-question-3").performTouchInput { swipeDown() }
            compose.waitForIdle()
            check(header.fetchSemanticsNode().boundsInRoot == bounds)
            fixture.capture("planner-departures")
            compose.onNodeWithTag("planner-choice-北京南").assertIsOn().performClick()
            next.assertIsNotEnabled()
            val extra = "planner-choice-北京"
            if (compose.onAllNodesWithTag(extra).fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag(extra).assertIsOff().performClick()
                compose.onNodeWithTag("planner-choice-北京南").performClick()
                compose.onNodeWithTag(extra).assertIsOn()
                compose.onNodeWithTag("planner-choice-北京南").assertIsOn().performClick()
                compose.onNodeWithTag(extra).performClick()
            }
            compose.onNodeWithTag("planner-choice-北京南").performClick()
            next.performClick()
            compose.onNodeWithTag("planner-choice-上海虹桥").assertIsOn()
            fixture.capture("planner-arrivals")
            next.performClick()
            // 北京南至上海虹桥只有高速动车时，车型题应自动跳过。
            if (compose.onAllNodesWithTag("quiz-question-5").fetchSemanticsNodes().isNotEmpty()) {
                val types = listOf(
                    R.string.monitor_train_high_speed,
                    R.string.trip_power_concentrated,
                    R.string.trip_green_train,
                ).map { "planner-choice-${fixture.activity.getString(it)}" }
                    .filter { compose.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }
                check(types.size > 1)
                types.forEach { compose.onNodeWithTag(it).assertIsOn().performClick() }
                next.assertIsNotEnabled()
                compose.onNodeWithTag(types.first()).performClick()
                next.performClick()
            } else {
                compose.onNodeWithText(fixture.activity.getString(R.string.quiz_previous)).performClick()
                compose.onNodeWithTag("planner-choice-上海虹桥").assertIsOn()
                next.performClick()
            }
            if (compose.onAllNodesWithTag("planner-night-true").fetchSemanticsNodes().isNotEmpty()) {
                next.assertIsNotEnabled()
                compose.onNodeWithText("00:00–06:00").assertIsDisplayed()
                val yes = compose.onNodeWithTag("planner-night-true")
                val no = compose.onNodeWithTag("planner-night-false")
                yes.performClick().assertIsSelected()
                no.performClick().assertIsSelected()
                yes.assertIsNotSelected()
                fixture.capture("planner-night")
                next.performClick()
            }
            compose.onNodeWithTag("planner-results").assertIsDisplayed()
            compose.onAllNodesWithText("北京南").onFirst().assertIsDisplayed()
            compose.onAllNodesWithText("上海虹桥").onFirst().assertIsDisplayed()
            fixture.capture("planner-results")
        } finally {
            fixture.close()
        }
    }
}
