package cc.samlab.ticket

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.graphics.toPixelMap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.sale.SaleTime
import cc.samlab.ticket.ui.sale.SaleTimeCard
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Rule
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaleTimeDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Before fun wakeDevice() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("input keyevent KEYCODE_WAKEUP").close()
    }

    @Test fun westKowloonCardCorrectsPreviouslySavedBureau() {
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate("/sale-time")
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag("sale-query").fetchSemanticsNodes().isNotEmpty()
            }
            fixture.instrumentation.runOnMainSync {
                fixture.activity.findViewById<ComposeView>(R.id.expressive_navigation_view).setContent {
                    MaterialTheme {
                        SaleTimeCard(
                            row = SaleTime("香港西九龙", LocalTime.of(8, 0)),
                            bureau = "广铁",
                            now = Instant.now(),
                            date = LocalDate.now(),
                        )
                    }
                }
            }
            compose.onNodeWithText(fixture.activity.getString(R.string.station_bureau_mtr))
                .assertIsDisplayed()
            compose.onNodeWithText("广铁").assertDoesNotExist()
            fixture.capture("sale-time-west-kowloon-bureau")
        } finally {
            fixture.close()
        }
    }

    @Test fun vientianeWithoutSaleTimesShowsExpressiveEmptyState() {
        val fixture = TabletPageFixture(compose)
        val preferences = fixture.activity.getSharedPreferences("sale-time-query", 0)
        val savedHistory = preferences.getString("history", null)
        try {
            fixture.navigate("/sale-time")
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag("sale-query").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("sale-query").performTextReplacement("万象")
            compose.waitUntil(20_000) {
                compose.onAllNodes(hasText("万象") and hasClickAction())
                    .fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodes(hasText("万象") and hasClickAction()).onLast().performClick()
            compose.onNodeWithTag("sale-search").assertIsEnabled().performClick()
            compose.waitUntil(40_000) {
                compose.onAllNodesWithTag("sale-empty").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("sale-empty-artwork", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText(fixture.activity.getString(R.string.sale_empty)).assertIsDisplayed()
            fixture.capture("sale-time-vientiane-empty")
        } finally {
            preferences.edit().apply {
                if (savedHistory == null) remove("history") else putString("history", savedHistory)
            }.commit()
            fixture.close()
        }
    }

    @Test fun bundledDirectorySuggestsRongxianSouth() {
        val fixture = TabletPageFixture(compose)
        try {
            fixture.navigate("/sale-time")
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag("sale-query").fetchSemanticsNodes().isNotEmpty()
            }
            val query = compose.onNodeWithTag("sale-query")
            query.performClick()
            query.performTextReplacement("rongxiannan")
            val suggestion = hasText("容县南") and hasClickAction()
            compose.waitUntil(15_000) {
                compose.onAllNodes(suggestion).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodes(suggestion).onLast().performClick()
            query.assertTextContains("容县南")
            compose.onNodeWithTag("sale-search").assertIsEnabled()
        } finally {
            fixture.close()
        }
    }

    @Test fun alxaStationsShareSaleTime() {
        val fixture = TabletPageFixture(compose)
        val preferences = fixture.activity.getSharedPreferences("sale-time-query", 0)
        val history = preferences.getString("history", null)
        val sameCity = preferences.getBoolean("sameCity", true)
        try {
            preferences.edit().putBoolean("sameCity", true).commit()
            fixture.navigate("/sale-time")
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag("sale-query").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("sale-query").performTextReplacement("bayanhaote")
            val suggestion = hasText("巴彦浩特") and hasClickAction()
            compose.waitUntil(15_000) {
                compose.onAllNodes(suggestion).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodes(suggestion).onLast().performClick()
            compose.onNodeWithTag("sale-search").performClick()
            compose.waitUntil(15_000) {
                compose.onAllNodesWithTag("sale-card:巴彦浩特").fetchSemanticsNodes().isNotEmpty()
            }
            for (name in listOf("巴彦浩特", "巴润别立")) {
                val card = hasTestTag("sale-card:$name")
                compose.onNodeWithTag("sale-results").performScrollToNode(card)
                compose.onNode(hasText("11:30") and hasAnyAncestor(card)).assertIsDisplayed()
            }
        } finally {
            preferences.edit().putString("history", history).putBoolean("sameCity", sameCity).commit()
            fixture.close()
        }
    }

    @Test fun queryValidationCityToggleAndHistory() {
        val fixture = TabletPageFixture(compose)
        val preferences = fixture.activity.getSharedPreferences("sale-time-query", 0)
        val saved = preferences.getString("history", null)
        val savedSameCity = preferences.getBoolean("sameCity", true)
        try {
            preferences.edit().remove("history").putBoolean("sameCity", true).commit()
            fixture.evaluate("""
                window.addEventListener('crticket-visited-stations-request', event => {
                    if (event.detail?.saleCatalog) {
                        event.stopImmediatePropagation();
                        CRTicketAndroid.stationBoardResult(JSON.stringify({
                            kind: 'saleCatalog', stations: [],
                            names: [
                                {name:'北京南', abbr:'bjn', en:'beijingnan', city:'北京', bureau:'京局'},
                                {name:'北京西', abbr:'bjx', en:'beijingxi', city:'北京', bureau:'京局'},
                                {name:'北京', abbr:'bj', en:'beijing', city:'北京', bureau:'京局'}
                            ]
                        }));
                    }
                }, true);
            """.trimIndent())
            // Native destinations intentionally mirror the web home route.
            fixture.evaluate("window.crticketNavigate('/sale-time')")
            compose.waitUntil(15_000) {
                compose.onAllNodesWithTag("sale-query").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("sale-same-city").assertIsOn()
            compose.onNodeWithTag("sale-query").performTextReplacement("不存在的车站")
            compose.onNodeWithTag("sale-search").assertIsNotEnabled()
            compose.onNodeWithTag("sale-query").performTextReplacement("北京南")
            compose.onAllNodes(hasText("北京南") and hasClickAction()).onLast().performClick()
            compose.onNodeWithTag("sale-search").assertIsEnabled().performClick()
            compose.waitUntil(30_000) {
                compose.onAllNodesWithTag("sale-card:北京").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("sale-results").performScrollToNode(hasTestTag("sale-card:北京西"))
            compose.onNodeWithTag("sale-card:北京西").assertExists()
            fun stationBackground(name: String): androidx.compose.ui.graphics.Color {
                compose.onNodeWithTag("sale-results")
                    .performScrollToNode(hasTestTag("sale-card:$name"))
                val pixels = compose.onNodeWithTag("sale-card:$name").captureToImage().toPixelMap()
                return pixels[pixels.width / 2, 5]
            }
            val targetColor = stationBackground("北京南")
            val relatedColor = stationBackground("北京西")
            org.junit.Assert.assertNotEquals(targetColor, relatedColor)
            org.junit.Assert.assertEquals(relatedColor, stationBackground("北京"))
            val systemAccentBackgrounds = listOf(false, true).map { dark ->
                cc.samlab.ticket.ui.home.homeColorScheme(fixture.activity, dark).primaryContainer
            }
            org.junit.Assert.assertTrue(
                "Target background must match the system theme accent container",
                targetColor in systemAccentBackgrounds,
            )
            compose.onNodeWithTag("sale-results")
                .performScrollToNode(hasTestTag("sale-card:北京南"))
            fixture.capture("sale-time-city")
            compose.onNodeWithTag("sale-same-city").performClick().assertIsOff()
            compose.onNodeWithTag("sale-card:北京南").assertExists()
            compose.onNodeWithTag("sale-card:北京西").assertDoesNotExist()
            org.junit.Assert.assertEquals(targetColor, stationBackground("北京南"))
            fixture.capture("sale-time-exact")
            compose.onNodeWithText("清空", substring = false).performClick()
            org.junit.Assert.assertNull(preferences.getString("history", null))
        } catch (failure: Throwable) {
            fixture.capture("sale-time-failure")
            runCatching { compose.onRoot(useUnmergedTree = true).printToLog("SaleTimeTest") }
            throw failure
        } finally {
            preferences.edit().apply {
                if (saved == null) remove("history") else putString("history", saved)
                putBoolean("sameCity", savedSameCity)
            }.commit()
            fixture.close()
        }
    }
}
