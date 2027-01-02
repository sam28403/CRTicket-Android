package cc.samlab.ticket

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.station.NativeStationBoardController
import cc.samlab.ticket.ui.trainlist.NativeTrainListController
import cc.samlab.ticket.ui.trainquery.NativeTrainQueryController
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiscoveryLoadingDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun pendingBridgeAndSortNeverPublishAnEmptyResult() {
        val fixture = TabletPageFixture(compose)
        val activity = fixture.activity
        val tasks = LinkedBlockingQueue<Runnable>()
        val worker = object : ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, tasks) {
            override fun execute(command: Runnable) {
                tasks.add(command)
            }
        }
        val list = NativeTrainListController(activity, activity.webView, worker)
        val station = NativeStationBoardController(activity, activity.webView, worker)
        val query = NativeTrainQueryController(activity, activity.webView)
        fun runStage() {
            tasks.remove().run()
            fixture.instrumentation.runOnMainSync {}
        }
        try {
            assertTrue(query.stateFor("/train").getBoolean("recommendationLoading"))
            assertTrue(query.stateFor("/train?train=G1").getBoolean("loading"))
            assertTrue(station.stateFor("/station").discovery.getBoolean("loading"))
            assertTrue(station.stateFor("/station?station=武汉东").loading)
            list.receive(
                """{"date":"2027-01-05","loading":false,"result":{"trains":[{"train":"G1"}]}}""",
            )
            runStage()
            assertTrue(list.rows.isEmpty())
            assertTrue(list.loading)
            runStage()
            assertEquals("G1", list.rows.single().train)
            assertFalse(list.loading)
            list.receive("""{"date":"2027-01-06","loading":false,"result":{"trains":[]}}""")
            runStage()
            assertTrue(list.loading)
            runStage()
            assertTrue(list.rows.isEmpty())
            assertFalse(list.loading)
        } finally {
            worker.shutdownNow()
            fixture.instrumentation.runOnMainSync {
                list.close()
                station.close()
                query.close()
            }
            fixture.close()
        }
    }
}
