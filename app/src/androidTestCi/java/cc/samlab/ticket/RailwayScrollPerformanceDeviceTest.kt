package cc.samlab.ticket

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RailwayScrollPerformanceDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun measureTrainListAndTimetableSwipes() {
        val fixture = TabletPageFixture(compose)
        val recorder = FramePerformanceRecorder(fixture.activity.window)
        fixture.instrumentation.runOnMainSync { recorder.attach() }
        try {
            if (compose.onAllNodesWithTag("important-notice-confirm").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("important-notice-confirm").performClick()
            }
            installResponses(fixture)
            val report = JSONObject()
            for ((name, route, list, card) in listOf(
                listOf("list", "/list", "train-list", "train-card:G1"),
                listOf("timetable", "/train?train=G1&date=2026-12-02&source=llt",
                    "train-query-content", "train-query-stop-0"),
            )) {
                fixture.navigate(route)
                compose.waitUntil(30_000) {
                    compose.onAllNodesWithTag(card).fetchSemanticsNodes().isNotEmpty()
                }
                Thread.sleep(750)
                val node = compose.onNodeWithTag(list)
                val before = scrollPosition(node)
                swipe(fixture, node, up = true)
                Thread.sleep(700)
                assertTrue("$name should move during the warm-up swipe", scrollPosition(node) > before)
                recorder.reset()
                repeat(8) { index ->
                    swipe(fixture, node, up = index < 4)
                    Thread.sleep(250)
                }
                Thread.sleep(600)
                report.put(name, recorder.summary())
            }
            val phase = InstrumentationRegistry.getArguments().getString("phase", "run")
            val folder = File(fixture.activity.getExternalFilesDir(null), "logs/railway-scroll")
                .apply { mkdirs() }
            File(folder, "$phase.json").writeText(report.toString(2))
        } finally {
            fixture.instrumentation.runOnMainSync { recorder.close() }
            fixture.close()
        }
    }

    private fun scrollPosition(node: SemanticsNodeInteraction): Float =
        node.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun swipe(fixture: TabletPageFixture, node: SemanticsNodeInteraction, up: Boolean) {
        val bounds = node.fetchSemanticsNode().boundsInWindow
        val upper = bounds.top + bounds.height * 0.25f
        val lower = bounds.top + bounds.height * 0.8f
        injectTimedSwipe(
            fixture.instrumentation, bounds.center.x,
            startY = if (up) lower else upper,
            endY = if (up) upper else lower,
        )
    }

    private fun installResponses(fixture: TabletPageFixture) {
        fixture.evaluate("""
            const entry = document.querySelector('script[type=module][src]');
            import(entry.src).then(module => {
                const api = Object.values(module).find(value => value?.defaults?.withCredentials === true);
                const cities = ['北京南', '南京南', '上海虹桥', '济南西', '天津南'];
                const trains = Array.from({ length: 5000 }, (_, index) => ({
                    train: 'G' + (index + 1), from: cities[index % cities.length],
                    to: cities[(index + 1) % cities.length], duration: '04:52',
                    mileage: 1011 + index, stationCount: 12,
                }));
                const stops = Array.from({ length: 45 }, (_, index) => ({
                    no: String(index + 1), train: 'G1', station: cities[index % cities.length],
                    arrival: index ? '09:12' : null, departure: index === 44 ? null : '09:17',
                    stay: index && index < 44 ? 5 : null, arrivalDay: 0, mileage: index * 50,
                }));
                api.defaults.adapter = async config => {
                    const date = config.params?.date;
                    const data = config.url === '/llt-trains/detail'
                        ? { success: true, train: 'G1', source: '路路通', date,
                            from: cities[0], to: cities[4], stops }
                        : { success: true, date, trains };
                    return { status: 200, statusText: 'OK', headers: {}, config, data };
                };
                window.railwayScrollFixtureReady = true;
            }).catch(error => { window.railwayScrollFixtureError = String(error); });
        """.trimIndent())
        compose.waitUntil(10_000) {
            fixture.evaluate("Boolean(window.railwayScrollFixtureReady || window.railwayScrollFixtureError)") == "true"
        }
        assertEquals(fixture.evaluate("window.railwayScrollFixtureError"), "true",
            fixture.evaluate("window.railwayScrollFixtureReady"))
    }
}
