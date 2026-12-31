package cc.samlab.ticket

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.generator.NativeGeneratorController
import cc.samlab.ticket.ui.history.stationSuggestions
import cc.samlab.ticket.ui.monitor.NativeTicketMonitorController
import cc.samlab.ticket.ui.station.NativeStationBoardController
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StationCatalogDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun supplementalStationsAreSearchableOutsideTicketMonitoring() {
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate("/")
            val generator = fixture.activity.testController<NativeGeneratorController>()
            compose.waitUntil(15_000) { generator.stations.isNotEmpty() }
            for ((query, name) in listOf(
                "CHE" to "岔河", "MSH" to "牟山", "dda" to "迪荡", "qianqing" to "钱清", "福安南" to "福安南",
            )) {
                assertTrue(query, generator.stations.stationSuggestions(query).any { it.name == name })
            }

            fixture.navigate("/station")
            val board = fixture.activity.testController<NativeStationBoardController>().stateFor("/station")
            compose.runOnIdle { board.editStation("msh") }
            compose.waitUntil(10_000) { "牟山" in board.suggestions }

            fixture.navigate("/monitor")
            val monitor = fixture.activity.testController<NativeTicketMonitorController>()
            compose.waitUntil(15_000) { monitor.state.has("restoring") && !monitor.state.optBoolean("restoring") }
            compose.runOnIdle { monitor.suggest("from", "dda") }
            compose.waitUntil(10_000) { "滴道" in monitor.suggestions }
            assertTrue("迪荡" !in monitor.suggestions)
            compose.runOnIdle { monitor.suggest("from", "fuannan") }
            compose.waitUntil(10_000) { "福安南" in monitor.suggestions }
        } finally {
            fixture.close()
        }
    }
}
