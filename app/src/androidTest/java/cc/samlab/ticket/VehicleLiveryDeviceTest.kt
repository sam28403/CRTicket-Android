package cc.samlab.ticket

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.notice.IMPORTANT_NOTICE_SUPPRESSED
import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQueryRepository
import cc.samlab.ticket.ui.railfan.VehicleTrainHistoryCard
import cc.samlab.ticket.speedometer.SpeedRecording
import cc.samlab.ticket.ui.speedometer.SpeedometerHistoryItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VehicleLiveryDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun crh6BadgesAreRedOrangeInVehicleAndSpeedometerHistory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        WelcomeTestState(context).use {
            val fixture = TabletPageFixture(compose)
            try {
                val history = VehicleHistory("CRH6A4136", "C1", "2026-12-25")
                val record = SpeedRecording(
                    "badge", "C2", "北京南", "天津", 0, vehicle = "CRH6F-A-0673",
                )
                fixture.instrumentation.runOnMainSync {
                    fixture.activity.findViewById<ComposeView>(R.id.expressive_navigation_view).setContent {
                        Column {
                            VehicleTrainHistoryCard(history, null, {}, {})
                            SpeedometerHistoryItem(record, onClick = {}, onDelete = {})
                        }
                    }
                }
                for (number in listOf(history.displayVehicle, record.vehicle)) {
                    val pixels = compose.onNodeWithTag("vehicle-number:$number")
                        .assertIsDisplayed().captureToImage().toPixelMap()
                    var orange = 0
                    var darkText = false
                    for (y in 0 until pixels.height) {
                        for (x in 0 until pixels.width) {
                            when (pixels[x, y].toArgb()) {
                                0xFFED7039.toInt() -> orange++
                                0xFF321800.toInt() -> darkText = true
                            }
                        }
                    }
                    assertTrue(number, orange > pixels.width * pixels.height / 2)
                    assertTrue(number, darkText)
                }
            } finally {
                fixture.close()
            }
        }
    }

    @Test
    fun specialLiveriesAndCr200ImagesLoadAndBadgesOpenServiceHistory() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val target = instrumentation.targetContext
        val preferences = target.getSharedPreferences("android", Context.MODE_PRIVATE)
        val notice = preferences.getBoolean(IMPORTANT_NOTICE_SUPPRESSED, false)
        val history = target.getSharedPreferences("vehicle-query", Context.MODE_PRIVATE)
        val saved = history.getString("history", null)
        preferences.edit().putBoolean(IMPORTANT_NOTICE_SUPPRESSED, true).commit()
        instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_WAKEUP").close()
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate("/railfan/vehicle")
            compose.waitUntil(20_000) {
                runCatching { compose.onNodeWithTag("vehicle-search").assertIsDisplayed() }.isSuccess
            }
            listOf("CR400BFZ0524", "CR400BFC5162", "CR200J1001", "CR200JC0501").forEach { number ->
                val vehicle = VehicleHistory(number, "", "")
                val image = runBlocking {
                    VehicleQueryRepository.image(target, vehicle.modelKey, number)
                }
                assertNotNull("Missing artwork for $number", image)
                compose.onNodeWithTag("vehicle-search").performTextReplacement(number)
                compose.onNodeWithTag("vehicle-search").performImeAction()
                awaitHistory()
                compose.onAllNodesWithTag("vehicle-number:${vehicle.displayVehicle}")
                    .onFirst().assertIsDisplayed()
                fixture.capture("vehicle-livery-badge-$number")
                compose.onAllNodesWithTag("vehicle-number:${vehicle.displayVehicle}")
                    .onFirst().performClick()
                awaitHistory()
                compose.onNodeWithTag("vehicle-history")
                    .performScrollToNode(hasText(vehicle.displayVehicle))
                compose.onAllNodesWithText(vehicle.displayVehicle).onFirst().assertIsDisplayed()
                fixture.capture("vehicle-livery-image-$number")
            }
        } finally {
            fixture.close()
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
}
