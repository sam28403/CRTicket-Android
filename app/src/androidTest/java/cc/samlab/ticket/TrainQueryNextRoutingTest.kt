package cc.samlab.ticket

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import cc.samlab.ticket.ui.railfan.RailfanPreferences
import cc.samlab.ticket.ui.railfan.VehicleQueryRepository
import cc.samlab.ticket.ui.railfan.VehicleQuerySource
import cc.samlab.ticket.ui.railfan.VehicleSearch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue

@RunWith(AndroidJUnit4::class)
class TrainQueryNextRoutingTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun recentVehiclePrecedesNextRoutingAndRespectsQueryState() {
        val fixture = TabletPageFixture(compose)
        val previousEnabled = RailfanPreferences.enabled(fixture.activity)
        try {
            fixture.instrumentation.runOnMainSync {
                RailfanPreferences.setEnabled(fixture.activity, true)
            }
            fixture.navigate("/train")
            compose.waitUntil(10_000) {
                runCatching {
                    compose.onAllNodesWithTag("train-query-screen").fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
            }
            val result = currentTrainQueryFixture()
            val next = JSONObject().put("train", "G1956/7")
                .put("from", "上海虹桥").put("to", "太原南")
                .put("duration", "09:42").put("mileage", 1630).put("stationCount", 19)
                .put("detailTrain", "G1956/G1957").put("clickable", true)
            val snapshot = JSONObject().put("location", "/train")
                .put("train", "G1").put("date", result.getString("date"))
                .put("loading", false).put("result", result).put("nextRouting", next)
                .put("route", JSONObject().put("points", org.json.JSONArray())
                    .put("missingStations", org.json.JSONArray()))
            fun publish() {
                fixture.evaluate("window.CRTicketAndroid.trainQueryResult(${JSONObject.quote(snapshot.toString())})")
                compose.waitForIdle()
            }
            publish()
            val content = compose.onNodeWithTag("train-query-content")
            val recent = compose.onNodeWithTag("train-query-recent-vehicle")
            val recentCard = compose.onNodeWithTag("train-query-recent-vehicle-card")
            val expected = runBlocking {
                VehicleQueryRepository.firstPage(VehicleSearch("G1", true), VehicleQuerySource.LiHugang)
                    .rows.first()
            }
            fun awaitRecent() {
                compose.waitUntil(35_000) {
                    runCatching {
                        content.performScrollToNode(hasTestTag("train-query-recent-vehicle"))
                    }.isSuccess
                }
            }
            awaitRecent()
            recentCard.assertTextContains(expected.displayVehicle)
                .assertTextContains(expected.day.replace('-', '.'))
                .assertTextContains(VehicleQuerySource.LiHugang.label)
                .assertHasClickAction()
            content.performScrollToNode(hasTestTag("train-query-next-routing"))
            assertTrue(recent.fetchSemanticsNode().boundsInRoot.top <
                compose.onNodeWithTag("train-query-next-routing").fetchSemanticsNode().boundsInRoot.top)
            compose.onNodeWithText(fixture.activity.getString(R.string.train_query_next_routing))
                .assertIsDisplayed()
            compose.onNodeWithTag("train-card:G1956/7").assertIsEnabled()
            compose.onNodeWithTag("routing-disclaimer").assertIsDisplayed()
            fixture.capture("train-query-next-routing")

            snapshot.put("loading", true)
            publish()
            recent.assertDoesNotExist()
            snapshot.put("loading", false).put("error", "Test query failure")
            publish()
            recent.assertDoesNotExist()
            snapshot.remove("error")
            next.put("train", "DJ1234").put("clickable", false)
            publish()
            awaitRecent()
            content.performScrollToNode(hasTestTag("train-query-next-routing"))
            compose.onNodeWithTag("train-card:DJ1234")
                .assertTextEquals("DJ1234", fixture.activity.getString(R.string.routing_dj))
                .performClick()
            compose.onNodeWithText(fixture.activity.getString(R.string.routing_dj_info)).assertIsDisplayed()
            compose.onNodeWithText(fixture.activity.getString(R.string.action_confirm)).performClick()
            fixture.instrumentation.runOnMainSync {
                RailfanPreferences.setEnabled(fixture.activity, false)
            }
            compose.onNodeWithTag("train-query-next-routing").assertDoesNotExist()
            compose.onNodeWithTag("routing-disclaimer").assertDoesNotExist()
            recent.assertDoesNotExist()
            fixture.instrumentation.runOnMainSync {
                RailfanPreferences.setEnabled(fixture.activity, true)
            }
            compose.onNodeWithTag("train-query-next-routing").assertExists()
            snapshot.remove("nextRouting")
            publish()
            awaitRecent()
            compose.onNodeWithTag("train-query-next-routing").assertDoesNotExist()
            compose.onNodeWithTag("routing-disclaimer").assertDoesNotExist()
            recentCard.performClick()
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag("vehicle-query-source").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("vehicle-query-source").assertTextContains(VehicleQuerySource.LiHugang.label)
            compose.onNodeWithTag("vehicle-search").assertTextContains("G1")
        } finally {
            fixture.instrumentation.runOnMainSync {
                RailfanPreferences.setEnabled(fixture.activity, previousEnabled)
            }
            fixture.close()
        }
    }
}
