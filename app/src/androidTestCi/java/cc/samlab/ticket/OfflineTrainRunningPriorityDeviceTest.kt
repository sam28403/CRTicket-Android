package cc.samlab.ticket

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.station.NativeStationBoardController
import cc.samlab.ticket.ui.station.StationTab
import cc.samlab.ticket.ui.trainlist.NativeTrainListController
import cc.samlab.ticket.ui.trainquery.NativeTrainQueryController
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineTrainRunningPriorityDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun bundledArchiveIncludesHangzhouNingboSupplement() = checkSupplement(true)

    @Test fun supplementsWorkWithoutArchive() = checkSupplement(false)

    @Test fun wuhanSearchAndStationBoard() {
        val fixture = TabletPageFixture(compose)
        val timetable = TravelTimetableFixture(fixture)
        try {
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            timetable.installBundle(compose, true)
            fixture.evaluate("window.realNow = Date.now; Date.now = () => Date.parse('2027-01-05T04:00:00Z')")
            fixture.navigate("/search")
            val field = compose.onNodeWithTag("global-search-field")
            compose.waitUntil(10_000) { field.isDisplayed() }
            field.performTextReplacement("C1404")
            compose.waitUntil(20_000) {
                compose.onNodeWithTag("train-card:C1401/C1404").isDisplayed()
            }
            val location = "/station?station=武汉东"
            fixture.navigate("/station")
            fixture.evaluate("window.crticketNavigate(${JSONObject.quote(location)})")
            val controller = fixture.activity.testController<NativeStationBoardController>()
            val state = compose.runOnIdle { controller.stateFor(location) }
            compose.waitUntil(30_000) { !state.loading && state.tabs[StationTab.ALL].orEmpty().isNotEmpty() }
            fun codes(tab: StationTab) = state.tabs.getValue(tab).map { it.train }
                .filter { it.startsWith("C14") }
            assertEquals(63, codes(StationTab.ALL).distinct().size)
            assertEquals(31, codes(StationTab.DEPARTURE).size)
            assertEquals(32, codes(StationTab.ARRIVAL).size)
            assertEquals(true, "C1401" in codes(StationTab.ARRIVAL))
        } finally {
            fixture.evaluate("if (window.realNow) Date.now = window.realNow")
            timetable.restore()
            fixture.close()
        }
    }

    private fun checkSupplement(hasBundle: Boolean) {
        val fixture = TabletPageFixture(compose)
        val timetable = TravelTimetableFixture(fixture)
        try {
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            timetable.installBundle(compose, hasBundle)
            if (!hasBundle) {
                fixture.navigate("/list")
                val list = fixture.activity.testController<NativeTrainListController>()
                compose.waitUntil(20_000) { compose.onNodeWithTag("train-list").isDisplayed() }
                compose.runOnIdle { list.request("2027-01-05") }
                compose.waitUntil(20_000) {
                    list.date == "2027-01-05" && list.rows.any { it.train == "C395" }
                }
                val codes = list.rows.filterNot { it.notRunning }.map { it.train }
                assertEquals(84, codes.size)
                assertEquals(84, codes.toSet().size)
                assertEquals(63, codes.count { it.startsWith("C14") })
                assertEquals(true, "C85" in codes && "C400" in codes)
            }
            val location = "/train?train=C395&date=2027-01-05&source=llt"
            fixture.navigate(location)
            val controller = fixture.activity.testController<NativeTrainQueryController>()
            fun stops() = controller.stateFor(location).optJSONObject("result")?.optJSONArray("stops")
            compose.waitUntil(30_000) { stops()?.length() == 8 }
            val rows = requireNotNull(stops())
            assertEquals("杭州南", rows.getJSONObject(0).getString("station"))
            assertEquals("10:16", rows.getJSONObject(0).getString("departure"))
            assertEquals("宁波", rows.getJSONObject(7).getString("station"))
            assertEquals("12:24", rows.getJSONObject(7).getString("arrival"))
            assertEquals(144, rows.getJSONObject(7).getInt("mileage"))
        } finally {
            timetable.restore()
            fixture.close()
        }
    }

    @Test fun manualSearchPrefersRunningSchemeAndListCanOpenInactiveRecord() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manifest = runCatching {
            context.assets.open("web/offline/manifest.json").bufferedReader().use { JSONObject(it.readText()) }
        }.getOrNull()
        assumeTrue("Requires the 20261212 timetable snapshot", manifest?.optString("version") == "20261212")
        val preferences = context.getSharedPreferences("developer-options", 0)
        val key = "showNonRunningTrains"
        val original = if (preferences.contains(key)) preferences.getBoolean(key, false) else null
        preferences.edit().putBoolean(key, true).commit()
        try {
            val fixture = TabletPageFixture(compose)
            try {
                if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                    compose.onNodeWithTag("important-notice-confirm").performClick()
                }
                useBundledArchive(fixture)
                assertEquals("true", fixture.evaluate("CRTicketDeveloper.showNonRunningTrains()"))
                val manual = "/train?train=G3&date=2026-12-31&source=llt"
                fixture.navigate(manual)
                val controller = fixture.activity.testController<NativeTrainQueryController>()
                fun departure(location: String): String = controller.stateFor(location)
                    .optJSONObject("result")?.optJSONArray("stops")?.optJSONObject(0)
                    ?.optString("departure").orEmpty()
                compose.waitUntil(30_000) { departure(manual) == "09:20" }
                val stops = controller.stateFor(manual).getJSONObject("result").getJSONArray("stops")
                assertEquals(2, stops.length())
                assertEquals("13:28", stops.getJSONObject(1).getString("arrival"))

                fixture.navigate("/list")
                val list = compose.onNodeWithTag("train-list")
                compose.waitUntil(30_000) { list.isDisplayed() }
                val trainList = fixture.activity.testController<NativeTrainListController>()
                compose.runOnIdle { trainList.request("2026-12-31") }
                compose.waitUntil(30_000) {
                    trainList.date == "2026-12-31" && trainList.rows.any { it.train == "G3" && it.notRunning }
                }
                val old = hasTestTag("train-card:G3")
                list.performScrollToIndex(trainList.rows.indexOfFirst { it.train == "G3" })
                compose.onNode(old).performClick()
                compose.waitUntil(20_000) { departure("$manual&record=G3") == "06:52" }
            } finally {
                fixture.close()
            }
        } finally {
            preferences.edit().apply {
                if (original == null) remove(key) else putBoolean(key, original)
            }.commit()
        }
    }

    private fun useBundledArchive(fixture: TabletPageFixture) {
        fixture.evaluate("""
            fetch('/offline/an.db').then(async response => {
                if (!response.ok) throw new Error('Missing bundled timetable');
                const current = { bytes: await response.arrayBuffer(), checkedAt: Date.now() };
                const open = indexedDB.open.bind(indexedDB);
                function request(result) {
                    const request = { result };
                    queueMicrotask(() => request.onsuccess());
                    return request;
                }
                indexedDB.open = (name, version) => name !== 'crticket-phone-timetable' ? open(name, version) : request({
                    close() {},
                    transaction: () => ({ objectStore: () => ({
                        get: key => request(key === 'current' ? current : undefined),
                    }) }),
                });
                window.bundledPriorityTestReady = true;
            }).catch(error => { window.bundledPriorityTestError = String(error); });
        """.trimIndent())
        compose.waitUntil(15_000) {
            fixture.evaluate("Boolean(window.bundledPriorityTestReady || window.bundledPriorityTestError)") == "true"
        }
        assertEquals(fixture.evaluate("window.bundledPriorityTestError"), "true", fixture.evaluate("window.bundledPriorityTestReady"))
    }
}
