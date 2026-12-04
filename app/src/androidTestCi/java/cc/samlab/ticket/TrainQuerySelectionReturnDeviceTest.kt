package cc.samlab.ticket

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.trainquery.NativeTrainQueryController
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrainQuerySelectionReturnDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun selectsOfflineSchemesWithIdenticalEndpoints() {
        val fixture = TabletPageFixture(compose)
        try {
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            overrideQueries(fixture)
            val controller = fixture.activity.testController<NativeTrainQueryController>()
            val location = "/train?train=G3&date=2026-12-31&source=llt"
            fixture.navigate(location)
            compose.waitUntil(20_000) {
                controller.stateFor(location).optJSONArray("routeOptions")?.length() == 2
            }
            val options = controller.stateFor(location).getJSONArray("routeOptions")
            assertEquals("北京南 → 上海虹桥（路路通 G3B）", options.getString(0))
            assertEquals("北京南 → 上海虹桥（路路通 G3C）", options.getString(1))
            val routeMenu = hasTestTag("train-query-route")
            compose.onNodeWithTag("train-query-content").performScrollToNode(routeMenu)
            compose.onNode(routeMenu).performClick()
            compose.onNodeWithText(options.getString(1)).performClick()
            compose.waitUntil(10_000) {
                controller.stateFor(location).optJSONObject("result")?.optString("record") == "G3C"
            }
        } finally {
            fixture.close()
        }
    }

    @Test fun restoresSelectedTimetableAndTimeZoneAfterOpeningStation() {
        val fixture = TabletPageFixture(compose)
        try {
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            overrideQueries(fixture)
            val controller = fixture.activity.testController<NativeTrainQueryController>()
            val date = LocalDate.now(ZoneId.of("Asia/Shanghai"))
            for ((train, station, zone) in listOf(
                Triple("V3", "北京", ""),
                Triple("V3701", "南宁", "hanoi"),
                Triple("C85", "万象", "beijing"),
            )) {
                val location = "/train?train=$train&date=$date&source=llt"
                val content = compose.onNodeWithTag("train-query-content")
                fixture.navigate(location)
                compose.waitUntil(20_000) {
                    controller.stateFor(location).optJSONArray("routeOptions")?.length() == 2
                }
                assertEquals(0, controller.stateFor(location).optInt("selectedRoute"))
                val routeMenu = hasTestTag("train-query-route")
                val alternative = controller.stateFor(location).getJSONArray("routeOptions").getString(1)
                content.performScrollToNode(routeMenu)
                compose.onNode(routeMenu).performClick()
                compose.onNodeWithText(alternative).performClick()
                compose.waitUntil(10_000) {
                    controller.stateFor(location).optInt("selectedRoute") == 1
                }
                if (zone.isNotEmpty()) {
                    val zoneMenu = hasTestTag("train-query-time-zone")
                    val options = controller.stateFor(location).getJSONArray("timeZoneOptions")
                    val label = (0 until options.length())
                        .map(options::getJSONObject)
                        .first { it.getString("value") == zone }.getString("label")
                    content.performScrollToNode(zoneMenu)
                    compose.onNode(zoneMenu).performClick()
                    compose.onNodeWithText(label).performClick()
                    compose.waitUntil(10_000) {
                        controller.stateFor(location).optString("selectedTimeZone") == zone
                    }
                }
                val firstStop = hasTestTag("train-query-stop-0")
                content.performScrollToNode(firstStop)
                compose.onNode(firstStop and hasText(station)).performClick()
                val stationHash = JSONObject.quote("#/station?station=$station")
                compose.waitUntil(10_000) {
                    fixture.evaluate("decodeURIComponent(location.hash) === $stationHash") == "true"
                }
                val beforeReturn = controller.stateFor(location)
                pressBack()
                val trainHash = JSONObject.quote("#$location")
                compose.waitUntil(10_000) {
                    fixture.evaluate("location.hash === $trainHash") == "true" &&
                        controller.stateFor(location) !== beforeReturn
                }
                compose.waitForIdle()
                content.performScrollToNode(routeMenu)
                compose.onNode(routeMenu and hasText(alternative)).assertIsDisplayed()
                val restored = controller.stateFor(location)
                assertEquals(1, restored.optInt("selectedRoute"))
                assertEquals(zone, restored.optString("selectedTimeZone"))
                assertEquals("1", fixture.evaluate("window.selectionReturnRequests['$train']"))
            }
        } finally {
            fixture.close()
        }
    }

    private fun overrideQueries(fixture: TabletPageFixture) {
        fixture.evaluate("""
            import(document.querySelector('script[type=module][src]').src).then(module => {
                const api = Object.values(module).find(value => value?.defaults?.withCredentials);
                const previous = api.defaults.adapter;
                const variants = {
                    G3: ['北京南', '上海虹桥'],
                    V3: ['北京', '莫斯科', 'international'],
                    V3701: ['南宁', '嘉林', 'international', 'hanoi'],
                    C85: ['万象', '磨丁', 'lcr'],
                };
                window.selectionReturnRequests = {};
                api.defaults.adapter = async config => {
                    const { train, date, station } = config.params || {};
                    const reply = data => ({ status: 200, statusText: 'OK', headers: {}, config, data });
                    if (config.url === '/station') {
                        return reply({ success: true, station, date, source: '路路通', trains: [] });
                    }
                    if (config.url === '/station/discovery') return reply({ success: true, date, stations: [] });
                    if (config.url === '/llt-trains') return reply({ success: true, date, trains: [] });
                    if (config.url !== '/llt-trains/detail' || !variants[train]) return previous(config);
                    window.selectionReturnRequests[train] = (window.selectionReturnRequests[train] || 0) + 1;
                    const [from, to, dataset, foreignTimeZone] = variants[train];
                    const makeRoute = (destination, source) => ({
                        train, date, from, to: destination, source, stops: [
                            { station: from, train, departure: '18:05', utcOffsetMinutes: 480 },
                            { station: destination, train, arrival: '20:00', utcOffsetMinutes: 420 },
                        ],
                    });
                    if (train === 'G3') {
                        const route = makeRoute(to, '路路通');
                        return reply({ success: true, ...route, record: 'G3B', alternatives: [
                            { ...route, record: 'G3C' },
                        ] });
                    }
                    return reply({ success: true, ...makeRoute('境内终点', 'Domestic'), alternatives: [{
                        ...makeRoute(to, 'Reference'), dataset, foreignTimeZone,
                        timeZone: dataset === 'lcr' ? 'vientiane' : foreignTimeZone ? 'local' : undefined,
                    }] });
                };
                window.selectionReturnReady = true;
            }).catch(error => { window.selectionReturnError = String(error); });
        """.trimIndent())
        compose.waitUntil(10_000) {
            fixture.evaluate("Boolean(window.selectionReturnReady || window.selectionReturnError)") == "true"
        }
        assertEquals(fixture.evaluate("window.selectionReturnError"), "true", fixture.evaluate("window.selectionReturnReady"))
    }
}
