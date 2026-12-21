package cc.samlab.ticket

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.railfan.RailfanPreferences
import cc.samlab.ticket.ui.welcome.WelcomeState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GettingStartedDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun closeInvitation() = runFirstVisit(closeOnly = true)

    @Test fun firstVisitAndReplay() = runFirstVisit(closeOnly = false)

    private fun runFirstVisit(closeOnly: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val welcome = context.getSharedPreferences("welcome", 0)
        val fan = RailfanPreferences.enabled(context)
        WelcomeTestState(context).use {
            try {
                RailfanPreferences.setEnabled(context, false)
                cc.samlab.ticket.ui.help.GuideProgress(context).clear()
                welcome.edit().remove("terms").commit()
                val fixture = TabletPageFixture(compose, offerGuide = true)
                try {
                    fun show(page: Int) {
                        compose.waitUntil(10000) {
                            compose.onAllNodesWithTag("guide-$page").fetchSemanticsNodes().isNotEmpty()
                        }
                        compose.waitForIdle()
                        compose.onNodeWithTag("guide-$page").assertIsDisplayed()
                    }
                    fun back() {
                        fixture.instrumentation.runOnMainSync {
                            fixture.activity.onBackPressedDispatcher.onBackPressed()
                        }
                        compose.waitForIdle()
                    }
                    fun next() = compose.onNodeWithTag("guide-next").performClick()
                    compose.onNodeWithTag("guide-invitation").assertIsDisplayed()
                    if (closeOnly) {
                        val search = compose.onNodeWithContentDescription(
                            fixture.activity.getString(R.string.home_search),
                        )
                        fun searchTop() = search.fetchSemanticsNode().boundsInRoot.top
                        val start = searchTop()
                        val middle: Float
                        compose.mainClock.autoAdvance = false
                        try {
                            compose.onNodeWithTag("guide-dismiss").performTouchInput { click() }
                            compose.mainClock.advanceTimeBy(144)
                            middle = searchTop()
                            compose.onNodeWithTag("guide-invitation").assertIsNotEnabled()
                        } finally {
                            compose.mainClock.autoAdvance = true
                        }
                        compose.waitForIdle()
                        val end = searchTop()
                        assertTrue("Search position: $start, $middle, $end", start > middle && middle > end)
                        compose.onNodeWithTag("guide-invitation").assertDoesNotExist()
                        compose.onNodeWithTag("guide-next").assertDoesNotExist()
                        assertFalse(welcome.getBoolean(WelcomeState.GUIDE_PENDING, false))
                        return
                    }
                    fixture.capture("guide-invitation")
                    compose.onNodeWithTag("guide-invitation").performClick()
                    show(0)
                    fixture.capture("guide-start")
                    next()
                    show(1)
                    back()
                    compose.onNodeWithTag("guide-invitation").assertIsDisplayed().performClick()
                    show(1)
                    compose.onNodeWithTag("guide-prev").performClick()
                    show(0)
                    for (page in 1..4) {
                        next()
                        show(page)
                    }
                    val toggle = compose.onNodeWithContentDescription(
                        fixture.activity.getString(R.string.railfan_tools),
                    )
                    toggle.performScrollTo().assertIsOff().performClick()
                    compose.waitForIdle()
                    assertTrue(RailfanPreferences.enabled(context))
                    toggle.assertIsOn().performClick()
                    compose.waitForIdle()
                    assertFalse(RailfanPreferences.enabled(context))
                    compose.onNodeWithText(fixture.activity.getString(R.string.guide_more_settings))
                        .performScrollTo().assertIsDisplayed()
                    fixture.capture("guide-end")
                    next()
                    compose.waitForIdle()
                    compose.onNodeWithTag("guide-next").assertDoesNotExist()
                    compose.onNodeWithTag("guide-invitation").assertDoesNotExist()
                    assertFalse(welcome.getBoolean(WelcomeState.GUIDE_PENDING, false))
                    compose.onNodeWithText(fixture.activity.getString(R.string.home_help))
                        .performScrollTo().performClick()
                    compose.onNodeWithText(fixture.activity.getString(R.string.guide_title))
                        .performScrollTo().performClick()
                    show(0)
                    next()
                    show(1)
                    next()
                    show(2)
                    back()
                    compose.onNodeWithTag("help-index").assertIsDisplayed()
                    if (compose.onAllNodesWithTag("navigation-menu").fetchSemanticsNodes().isEmpty()) {
                        back()
                    }
                    compose.onNodeWithTag("guide-invitation").performScrollTo().performClick()
                    show(2)
                    compose.onNodeWithText(fixture.activity.getString(R.string.welcome_backup_skip))
                        .performClick()
                    compose.waitForIdle()
                    compose.onNodeWithTag("guide-invitation").assertDoesNotExist()
                    assertFalse(welcome.getBoolean(WelcomeState.GUIDE_PENDING, false))
                    assertFalse(RailfanPreferences.enabled(context))
                } finally {
                    fixture.close()
                }
            } finally {
                RailfanPreferences.setEnabled(context, fan)
            }
        }
    }
}
