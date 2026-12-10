package cc.samlab.ticket

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQuerySource
import cc.samlab.ticket.ui.search.LoadSearchVehicle
import cc.samlab.ticket.ui.search.SearchVehicleState
import cc.samlab.ticket.ui.search.searchVehicleLookups
import cc.samlab.ticket.ui.search.searchVehicleResults
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class SearchVehicleFailureTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun loadingAndFailedSourcesStayHiddenWhileSuccessfulSourceShowsOnlyFirstRow() {
        val responses = VehicleQuerySource.entries.associateWith { CompletableDeferred<List<VehicleHistory>>() }
        val states = searchVehicleLookups("G1").associateWith { SearchVehicleState() }
        var route = ""
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("input keyevent KEYCODE_WAKEUP").close()
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate("/search")
            fixture.instrumentation.runOnMainSync {
                val view = fixture.activity.findViewById<ComposeView>(R.id.expressive_navigation_view)
                view.setContent {
                    MaterialTheme {
                        states.forEach { (lookup, state) ->
                            LoadSearchVehicle(lookup, true, state, search = {
                                responses.getValue(it.source).await()
                            })
                        }
                        LazyColumn(Modifier.testTag("assignment-test-results")) {
                            item { Text("Other search results") }
                            searchVehicleResults(states, "Vehicles", null, false, {}) { route = it }
                        }
                    }
                }
            }
            compose.onNodeWithTag("global-vehicle-search").assertDoesNotExist()
            responses.getValue(VehicleQuerySource.LiHugang)
                .completeExceptionally(IOException("Simulated lookup failure"))
            compose.waitUntil(5_000) { !states.values.first().loading.value }
            compose.onNodeWithTag("global-vehicle-search").assertDoesNotExist()
            responses.getValue(VehicleQuerySource.RailRe).complete(listOf(
                VehicleHistory("CR400AF-1001", "G1", "2026-01-02T13:00:00"),
                VehicleHistory("CR400AF-1002", "G1", "2026-01-01T13:00:00"),
            ))
            val railReCard = "global-vehicle-latest:RailRe"
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag(railReCard).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag(railReCard)
                .assertTextContains("rail.re")
                .assertTextContains("2026.01.02")
                .assertTextContains("CR400AF-1001")
                .performClick()
            compose.onNodeWithText("CR400AF-1002").assertDoesNotExist()
            compose.onNodeWithTag("global-vehicle-latest:LiHugang").assertDoesNotExist()
            compose.onNodeWithText("Other search results").assertExists()
            compose.runOnIdle { assertEquals("/railfan/vehicle?train=G1&source=RailRe", route) }
        } finally {
            fixture.close()
        }
    }
}
