package cc.samlab.ticket

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.notice.IMPORTANT_NOTICE_SUPPRESSED
import cc.samlab.ticket.ui.railfan.*
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlobalVehicleSearchDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun vehicleResultsNavigationAndPullRefresh() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val preferences = context.getSharedPreferences("android", Context.MODE_PRIVATE)
        val enabled = RailfanPreferences.enabled(context)
        val notice = preferences.getBoolean(IMPORTANT_NOTICE_SUPPRESSED, false)
        val history = context.getSharedPreferences("vehicle-query", Context.MODE_PRIVATE)
        val saved = history.getString("history", null)
        preferences.edit().putBoolean(IMPORTANT_NOTICE_SUPPRESSED, true).commit()
        RailfanPreferences.setEnabled(context, true)
        instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_WAKEUP").close()
        val fixture = TabletPageFixture(compose)
        try {
            fixture.evaluate("""
                const dispatch = window.dispatchEvent.bind(window);
                window.dispatchEvent = event => {
                    if (event.type !== 'crticket-search-request' || event.detail.query !== 'G1') {
                        return dispatch(event);
                    }
                    window.dispatchEvent = dispatch;
                    const g1 = {train: 'G1', from: '北京南', to: '上海虹桥',
                        duration: '04:54', mileage: 1318, stationCount: 7};
                    window.releaseSearchTimetable = () => CRTicketAndroid.searchResult(JSON.stringify({
                        requestId: event.detail.requestId, trains: [g1], routing: [g1],
                    }));
                    return true;
                };
            """.trimIndent())
            fixture.navigate("/home")
            compose.onNodeWithContentDescription(fixture.activity.getString(R.string.home_search))
                .performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("global-search-field").fetchSemanticsNodes().isNotEmpty()
            }
            val field = compose.onNodeWithTag("global-search-field")
            val results = compose.onNodeWithTag("global-search-results")
            field.performTextReplacement("G1")
            field.performImeAction()
            compose.waitUntil(40_000) {
                fixture.evaluate("typeof window.releaseSearchTimetable === 'function'") == "true" &&
                    compose.onAllNodesWithTag("global-vehicle-search").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("search-trains-title").assertDoesNotExist()
            fixture.evaluate("window.releaseSearchTimetable()")
            compose.waitUntil(40_000) {
                runCatching {
                    compose.onAllNodesWithTag("train-card:G1").onFirst().assertIsDisplayed()
                }.isSuccess
            }
            compose.waitUntil(40_000) {
                runCatching { results.performScrollToNode(hasTestTag("global-vehicle-search")) }.isSuccess
            }
            val query = VehicleSearch.forTrain("G1")!!
            val latest = runBlocking {
                VehicleQueryRepository.firstPage(query, VehicleQuerySource.RailRe).rows.first()
            }
            VehicleQuerySource.entries.forEach { source ->
                val row = if (source == VehicleQuerySource.RailRe) latest else runBlocking {
                    VehicleQueryRepository.firstPage(query, source).rows.first()
                }
                val tag = "global-vehicle-latest:${source.name}"
                compose.waitUntil(40_000) {
                    runCatching { results.performScrollToNode(hasTestTag(tag)) }.isSuccess
                }
                compose.onNodeWithTag(tag).assertIsDisplayed()
                    .assertTextContains(source.label)
                    .assertTextContains(row.displayVehicle)
                    .assertTextContains(row.day.replace('-', '.'))
                    .performClick()
                compose.waitUntil(20_000) {
                    compose.onAllNodesWithTag("vehicle-search").fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag("vehicle-search").assertTextContains("G1")
                compose.onNodeWithTag("vehicle-query-source").assertTextContains(source.label)
                fixture.navigate("/search")
                compose.waitUntil(20_000) {
                    compose.onAllNodesWithTag("global-search-field").fetchSemanticsNodes().isNotEmpty()
                }
                field.performTextReplacement("G1")
                field.performImeAction()
            }
            fixture.capture("global-vehicle-preview")
            results.performScrollToNode(hasTestTag("search-routing-title"))
            results.performScrollToNode(hasTestTag("global-vehicle-search"))
            fixture.instrumentation.runOnMainSync { RailfanPreferences.setEnabled(context, false) }
            results.performScrollToIndex(0)
            compose.onNodeWithTag("train-card:G1").assertIsDisplayed()
            compose.onNodeWithTag("search-routing-title").assertDoesNotExist()
            compose.onNodeWithTag("global-vehicle-search").assertDoesNotExist()
            fixture.instrumentation.runOnMainSync { RailfanPreferences.setEnabled(context, true) }
            val liHugangCard = "global-vehicle-latest:${VehicleQuerySource.LiHugang.name}"
            results.performScrollToNode(hasTestTag(liHugangCard))
            compose.onNodeWithTag(liHugangCard).performClick()
            compose.waitUntil(20_000) {
                runCatching { compose.onNodeWithTag("vehicle-search").assertIsDisplayed() }.isSuccess
            }
            compose.onNodeWithTag("vehicle-search").assertTextContains("G1")
            awaitHistory()
            compose.onNodeWithTag("vehicle-history").performTouchInput {
                down(androidx.compose.ui.geometry.Offset(centerX, height * 0.1f))
                moveTo(androidx.compose.ui.geometry.Offset(centerX, height * 0.5f), delayMillis = 300)
                moveTo(androidx.compose.ui.geometry.Offset(centerX, height * 0.95f), delayMillis = 300)
            }
            val release = fixture.activity.getString(R.string.refresh_release)
            compose.onNodeWithContentDescription(release).assertIsDisplayed()
            fixture.capture("vehicle-pull-release")
            compose.onNodeWithTag("vehicle-history").performTouchInput { up() }
            val refreshing = fixture.activity.getString(R.string.vehicle_query_refreshing)
            compose.onNodeWithTag("vehicle-history").assertIsDisplayed()
            compose.waitUntil(35_000) {
                compose.onAllNodesWithContentDescription(refreshing).fetchSemanticsNodes().isEmpty()
            }
            compose.onNodeWithTag("vehicle-search").assertTextContains("G1")
            fixture.capture("vehicle-pull-refreshed")
            fixture.navigate("/search")
            field.performTextReplacement(latest.vehicle)
            field.performImeAction()
            awaitAssignment()
            compose.waitUntil(35_000) {
                compose.onAllNodesWithTag("global-vehicle-latest").fetchSemanticsNodes().isNotEmpty()
            }
            results.performScrollToNode(hasTestTag("global-vehicle-latest"))
            assert(compose.onAllNodesWithTag("global-vehicle-latest").fetchSemanticsNodes().isNotEmpty())
            compose.onAllNodesWithTag("global-vehicle-latest").onFirst()
                .onChildren().assertCountEquals(1)
            compose.onAllNodesWithText(latest.displayVehicle).onFirst().assertExists()
            fixture.capture("global-vehicle-train-preview")
            results.performScrollToNode(hasTestTag("global-vehicle-search"))
            compose.onNodeWithTag("global-vehicle-search").performClick()
            compose.waitUntil(20_000) {
                runCatching { compose.onNodeWithTag("vehicle-search").assertIsDisplayed() }.isSuccess
            }
            compose.onNodeWithTag("vehicle-search").assertTextContains(latest.vehicle)
            awaitHistory()
            fixture.navigate("/search")
            field.performTextReplacement("G1/G2")
            field.performImeAction()
            compose.waitUntil {
                compose.onAllNodesWithTag("global-vehicle-search").fetchSemanticsNodes().isEmpty()
            }
            org.junit.Assert.assertNotNull(VehicleSearch.forTrain("S1"))
            field.performTextReplacement("G1")
            field.performImeAction()
            compose.waitUntil(40_000) {
                runCatching { results.performScrollToNode(hasTestTag("global-vehicle-search")) }.isSuccess
            }
        } finally {
            fixture.close()
            RailfanPreferences.setEnabled(context, enabled)
            preferences.edit().putBoolean(IMPORTANT_NOTICE_SUPPRESSED, notice).commit()
            history.edit().apply {
                if (saved == null) remove("history") else putString("history", saved)
            }.commit()
        }
    }

    private fun awaitHistory() {
        compose.waitUntil(35_000) {
            compose.onAllNodesWithTag("vehicle-history").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }

    private fun awaitAssignment() {
        compose.waitUntil(35_000) {
            compose.onAllNodesWithTag("global-vehicle-search").fetchSemanticsNodes().isNotEmpty()
        }
    }
}
