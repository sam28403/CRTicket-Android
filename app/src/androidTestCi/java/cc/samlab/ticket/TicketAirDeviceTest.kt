package cc.samlab.ticket

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.monitor.NativeTicketMonitorController
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class TicketAirDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val today = LocalDate.now(ZoneId.of("Asia/Shanghai"))
    private val day = today.plusDays(1)

    private fun live(block: (TabletPageFixture) -> Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("airLive") == "true")
        val fixture = TabletPageFixture(compose)
        try {
            block(fixture)
        } finally {
            fixture.close()
        }
    }

    @Test fun monitor() = live { fixture ->
        fixture.navigate("/monitor")
        val controller = fixture.activity.testController<NativeTicketMonitorController>()
        compose.waitUntil(15_000) {
            controller.state.has("restoring") && !controller.state.optBoolean("restoring")
        }
        assumeTrue(!controller.monitoring)
        compose.runOnIdle {
            controller.edit("from", "淄博")
            controller.edit("to", "泰山")
            controller.edit("date", day.toString())
        }
        compose.waitUntil(5_000) {
            controller.state.optString("to") == "泰山" && controller.state.optString("date") == day.toString()
        }
        compose.onNodeWithTag("monitor-query").performClick()
        verify(fixture, "monitor")
    }

    @Test fun planner() = live { fixture ->
        fixture.navigate("/settings/developer/trip-planner")
        val next = compose.onNodeWithTag("quiz-next")
        for ((page, name) in listOf("淄博", "泰山").withIndex()) {
            val field = "planner-station-$page"
            compose.waitUntil(5_000) { present(field) }
            compose.onNodeWithTag(field).performTextReplacement(name)
            val option = hasText(name) and hasClickAction() and !hasSetTextAction()
            compose.waitUntil(5_000) { compose.onAllNodes(option).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(option).performClick()
            next.performClick()
        }
        compose.onNodeWithTag("planner-date").performClick()
        val toggle = compose.onNodeWithTag("date-picker-wheel-toggle")
        toggle.performClick()
        val wheel = compose.onNodeWithTag("date-wheel-day")
        val current = wheel.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        wheel.performSemanticsAction(SemanticsActions.SetProgress) { check(it(current + 1)) }
        compose.waitForIdle()
        toggle.performClick()
        compose.onNodeWithText(fixture.activity.getString(R.string.action_confirm)).performClick()
        compose.onNodeWithTag("planner-date").assertTextEquals(day.toString())
        next.performClick()
        compose.waitUntil(40_000) { present("planner-results") || (3..6).any { present("quiz-question-$it") } }
        for (page in 3..6) {
            compose.waitForIdle()
            if (present("quiz-question-$page")) {
                if (page == 6) compose.onNodeWithTag("planner-night-true").performClick()
                next.assertIsEnabled().performClick()
            }
        }
        verify(fixture, "planner")
    }

    private fun present(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun verify(fixture: TabletPageFixture, page: String) {
        val tag = "monitor-ticket-V7553"
        compose.waitUntil(40_000) { present(tag) }
        val card = compose.onNodeWithTag(tag)
        card.performScrollTo()
        val icon = hasContentDescription(fixture.activity.getString(R.string.fare_air_none))
        val button = compose.onNode(icon and hasAnyAncestor(hasTestTag(tag)))
        button.assertIsDisplayed().assertHasClickAction()
        val file = File(fixture.activity.getExternalFilesDir(null), "$page-air.png")
        file.outputStream().use {
            card.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        button.performClick()
        compose.onNodeWithTag("train-air-dialog").assertIsDisplayed()
        compose.onNodeWithText(fixture.activity.getString(R.string.train_air_coach)).assertExists()
        compose.onNodeWithText(fixture.activity.getString(R.string.action_confirm)).performClick()
        compose.onNodeWithTag("train-air-dialog").assertDoesNotExist()
        button.assertIsDisplayed()
    }
}
