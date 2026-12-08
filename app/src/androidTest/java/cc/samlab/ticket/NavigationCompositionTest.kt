package cc.samlab.ticket

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.navigation.ExpressiveNavHost
import cc.samlab.ticket.ui.navigation.ExpressiveNavigator
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationCompositionTest {
    @get:Rule val compose = createEmptyComposeRule()
    private lateinit var welcomeState: WelcomeTestState

    @Before fun prepareWelcome() {
        welcomeState = WelcomeTestState(
            InstrumentationRegistry.getInstrumentation().targetContext,
        )
    }

    @After fun restoreWelcome() {
        welcomeState.close()
    }

    @Test fun immediateReturnAfterOfflineReplacementKeepsTrainList() {
        val navigator = ExpressiveNavigator()
        val online = "/train?train=G1&date=2026-12-08"
        val offline = "$online&source=llt"
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.findViewById<ComposeView>(R.id.expressive_navigation_view).setContent {
                    ExpressiveNavHost(navigator, false, { _, _, _ -> }) { location, active ->
                        val modifier = Modifier.fillMaxSize()
                        Box(if (active) modifier.testTag("active:$location") else modifier)
                    }
                }
                navigator.navigate("/list")
            }
            compose.waitForIdle()
            compose.onNodeWithTag("active:/list").assertExists()
            compose.mainClock.autoAdvance = false
            try {
                for (framesBetweenReplaceAndBack in 0..2) {
                    scenario.onActivity {
                        assertTrue(navigator.navigate(online, fromWeb = true))
                        assertEquals(online, navigator.currentLocation)
                    }
                    compose.mainClock.advanceTimeBy(96)
                    compose.onNodeWithTag("active:$online").assertExists()

                    scenario.onActivity {
                        assertTrue(navigator.navigate(offline, fromWeb = true, replace = true))
                        assertEquals(offline, navigator.currentLocation)
                    }
                    repeat(framesBetweenReplaceAndBack) { compose.mainClock.advanceTimeByFrame() }
                    scenario.onActivity {
                        assertTrue(navigator.pop())
                        assertEquals("/list", navigator.currentLocation)
                    }
                    compose.mainClock.advanceTimeBy(800)
                    compose.onNodeWithTag("active:/list").assertExists()
                    compose.onNodeWithTag("navigation-page:$online").assertDoesNotExist()
                    compose.onNodeWithTag("navigation-page:$offline").assertDoesNotExist()
                }
            } finally {
                compose.mainClock.autoAdvance = true
            }
        }
    }

    @Test fun entryRetainsSourceAndAnimatesWithoutRecomposingPages() {
        val navigator = ExpressiveNavigator()
        val mounts = mutableMapOf<String, Int>()
        val disposals = mutableMapOf<String, Int>()
        var compositions = 0
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.findViewById<ComposeView>(R.id.expressive_navigation_view).setContent {
                    ExpressiveNavHost(navigator, false, { _, _, _ -> }) { location, _ ->
                        DisposableEffect(location) {
                            mounts[location] = mounts.getOrDefault(location, 0) + 1
                            onDispose {
                                disposals[location] = disposals.getOrDefault(location, 0) + 1
                            }
                        }
                        SideEffect { compositions++ }
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            try {
                scenario.onActivity { navigator.navigate("/about") }
                compose.mainClock.advanceTimeBy(96)
                compose.waitForIdle()
                assertEquals("Source was mounted again at entry", 1, mounts["/home"])
                assertEquals("Source was disposed before animation", null, disposals["/home"])
                assertEquals(1, mounts["/about"])
                val before = compositions
                compose.mainClock.advanceTimeBy(160)
                compose.waitForIdle()
                assertEquals("Animation recomposed page content", before, compositions)
                compose.mainClock.advanceTimeBy(600)
                compose.waitForIdle()
                assertEquals(1, disposals["/home"])
            } finally {
                compose.mainClock.autoAdvance = true
            }
        }
    }
}
