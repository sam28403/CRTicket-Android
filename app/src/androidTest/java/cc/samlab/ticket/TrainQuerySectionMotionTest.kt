package cc.samlab.ticket

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQuerySource
import cc.samlab.ticket.ui.trainquery.OperatingCalendarState
import cc.samlab.ticket.ui.trainquery.RecentTrainVehicle
import cc.samlab.ticket.ui.trainquery.TrainQuerySupplementalSections
import cc.samlab.ticket.ui.trainquery.trainOperatingDays
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TrainQuerySectionMotionTest {
    @get:Rule val compose = createEmptyComposeRule()

    private enum class Section { Calendar, Map, RecentVehicle, NextRouting }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Test fun eachResultMovesFollowingContentAcrossIntermediatePositions() {
        val fixture = TabletPageFixture(compose)
        val visibleSection = mutableStateOf<Section?>(null)
        val days = trainOperatingDays(listOf("20261210" to "1"))
        val route = JSONObject().put("points", JSONArray().put(
            JSONObject().put("name", "北京南").put("value", JSONArray().put(116.38).put(39.87)),
        ))
        val recent = RecentTrainVehicle(
            VehicleHistory("TEST1001", "G1", "2026-12-10"),
            VehicleQuerySource.LiHugang,
        )
        val next = JSONObject().put("train", "G2").put("from", "上海虹桥").put("to", "北京南")
        try {
            fixture.instrumentation.runOnMainSync {
                fixture.activity.findViewById<ComposeView>(R.id.expressive_navigation_view).setContent {
                    MaterialExpressiveTheme {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            val section = visibleSection.value
                            TrainQuerySupplementalSections(
                                train = "G1",
                                date = "2026-12-10",
                                dark = false,
                                calendar = OperatingCalendarState(
                                    days.takeIf { section == Section.Calendar }, loading = false,
                                ),
                                route = route.takeIf { section == Section.Map },
                                recentAssignment = recent.takeIf { section == Section.RecentVehicle },
                                nextRouting = next.takeIf { section == Section.NextRouting },
                                onVehicle = {},
                                onNavigate = {},
                            )
                            Spacer(Modifier.height(24.dp).testTag("after-train-sections"))
                        }
                    }
                }
            }
            val marker = compose.onNodeWithTag("after-train-sections")
            val start = marker.getUnclippedBoundsInRoot().top.value
            compose.mainClock.autoAdvance = false
            for (section in Section.entries) {
                compose.runOnIdle { visibleSection.value = section }
                compose.mainClock.advanceTimeBy(96)
                val entering = marker.getUnclippedBoundsInRoot().top.value
                compose.mainClock.advanceTimeBy(1_000)
                val settled = marker.getUnclippedBoundsInRoot().top.value
                assertTrue("$section should expand across multiple frames", entering > start && entering < settled)

                compose.runOnIdle { visibleSection.value = null }
                compose.mainClock.advanceTimeBy(96)
                val leaving = marker.getUnclippedBoundsInRoot().top.value
                assertTrue("$section should collapse across multiple frames", leaving > start && leaving < settled)
                compose.mainClock.advanceTimeBy(1_000)
                assertEquals(start, marker.getUnclippedBoundsInRoot().top.value, 0.5f)
            }
        } finally {
            compose.mainClock.autoAdvance = true
            fixture.close()
        }
    }
}
