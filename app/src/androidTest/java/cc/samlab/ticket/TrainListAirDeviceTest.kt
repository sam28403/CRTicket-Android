package cc.samlab.ticket

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.trainlist.NativeTrainListController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TrainListAirDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun changingEquipmentPreservesCardBounds() {
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate("/list")
            val controller = fixture.activity.testController<NativeTrainListController>()
            compose.waitUntil(120_000) { !controller.loading }
            val label = fixture.activity.getString(R.string.fare_air_none)
            val card = compose.onNodeWithTag("train-card:V6811")
            fun show(noAc: Boolean) {
                fixture.evaluate("""
                    CRTicketAndroid.trainListResult(JSON.stringify({
                        date: new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10),
                        loading: false, error: '', result: {trains: [{
                            train: 'V6811', from: '太原', to: '阳泉曲',
                            duration: '03:21', stationCount: 11, mileage: 183,
                            noAirConditioning: $noAc
                        }]}
                    }))
                """.trimIndent())
                compose.waitUntil(15_000) {
                    controller.rows.singleOrNull()?.let {
                        it.train == "V6811" && it.noAirConditioning == noAc
                    } == true
                }
                compose.waitForIdle()
            }
            show(false)
            val original = card.fetchSemanticsNode().boundsInRoot
            compose.onNodeWithContentDescription(label).assertDoesNotExist()
            show(true)
            compose.onNodeWithContentDescription(label).assertIsDisplayed()
            assertEquals(original, card.fetchSemanticsNode().boundsInRoot)
            val marked = card.captureToImage().asAndroidBitmap()
            show(true)
            assertTrue(marked.sameAs(card.captureToImage().asAndroidBitmap()))
            val file = File(fixture.activity.getExternalFilesDir(null), "train-no-ac.png")
            file.outputStream().use {
                marked.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            show(false)
            compose.onNodeWithContentDescription(label).assertDoesNotExist()
        } finally {
            fixture.close()
        }
    }

    @Test fun boardTabsKeepIconAndCardBoundsOnRefresh() {
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate("/station")
            val label = fixture.activity.getString(R.string.fare_air_none)
            val card = compose.onNodeWithTag("station-card-v6811")
            fun show(noAc: Boolean) {
                fixture.evaluate("""
                    (() => {
                        const rows = [{
                            id: 'v6811', displayTrain: 'V6811', route: '/train?train=V6811',
                            from: '太原', to: '阳泉曲', arrivalLabel: '07:18',
                            departureLabel: '07:20', stayLabel: '2 分钟', noAirConditioning: $noAc
                        }]
                        CRTicketAndroid.stationBoardResult(JSON.stringify({
                            kind: 'board', station: '', resultStation: '太原南', date: '2027-01-02',
                            tabs: {all: rows, departure: rows, arrival: rows}
                        }))
                    })()
                """.trimIndent())
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag("station-card-v6811").fetchSemanticsNodes().size == 1 &&
                        compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() == noAc
                }
                compose.waitForIdle()
            }
            show(false)
            for (tab in listOf("all", "departure", "arrival")) {
                compose.onNodeWithTag("station-tab-$tab").performClick()
                compose.waitForIdle()
                val original = card.fetchSemanticsNode().boundsInRoot
                show(true)
                assertEquals(original, card.fetchSemanticsNode().boundsInRoot)
                val marked = card.captureToImage().asAndroidBitmap()
                show(true)
                Thread.sleep(1100)
                assertTrue(marked.sameAs(card.captureToImage().asAndroidBitmap()))
                val file = File(fixture.activity.getExternalFilesDir(null), "station-$tab.png")
                file.outputStream().use { marked.compress(Bitmap.CompressFormat.PNG, 100, it) }
                show(false)
            }
        } finally {
            fixture.close()
        }
    }
}
