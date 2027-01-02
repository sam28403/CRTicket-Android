package cc.samlab.ticket

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.trainlist.NativeTrainListController
import cc.samlab.ticket.ui.trainquery.NativeTrainQueryController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RunningRecommendationsDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun switchingVisibilityPreservesRunningRecommendations() {
        val fixture = TabletPageFixture(compose)
        val timetable = TravelTimetableFixture(fixture)
        val prefs = fixture.activity.getSharedPreferences("developer-options", 0)
        val key = "showNonRunningTrains"
        val old = if (prefs.contains(key)) prefs.getBoolean(key, false) else null
        val saved = fixture.evaluate("localStorage.getItem('crticket-daily-trains')")
        fun switch(enabled: Boolean) {
            prefs.edit().putBoolean(key, enabled).commit()
            fixture.evaluate("window.dispatchEvent(new Event('crticket-timetable-visibility-changed'))")
            assertEquals(enabled.toString(), fixture.evaluate("CRTicketDeveloper.showNonRunningTrains()"))
        }
        try {
            timetable.installBundle(compose, true)
            fixture.evaluate("""
                localStorage.removeItem('crticket-daily-trains')
                window.originalNow = Date.now
                Date.now = () => Date.parse('2026-12-27T04:00:00Z')
            """.trimIndent())
            switch(true)
            fixture.navigate("/list")
            val list = fixture.activity.testController<NativeTrainListController>()
            compose.waitUntil(20_000) { list.rows.any { it.train == "C395" && it.notRunning } }
            val running = list.rows.filterNot { it.notRunning }.map { it.train }
            fixture.navigate("/train")
            val query = fixture.activity.testController<NativeTrainQueryController>()
            fun picks() = query.state.optJSONArray("recommendations")
            compose.waitUntil(20_000) { picks()?.length() == 3 }
            val cards = requireNotNull(picks())
            for (index in 0 until cards.length()) {
                val card = cards.getJSONObject(index)
                assertTrue(card.getString("train") in running)
                assertTrue(!card.optBoolean("notRunning"))
            }
            val cache = fixture.evaluate("localStorage.getItem('crticket-daily-trains')")
            assertTrue(cache != "null")
            switch(false)
            fixture.navigate("/list")
            compose.waitUntil(20_000) { !list.loading && list.rows.map { it.train } == running }
            fixture.navigate("/train")
            assertEquals(cards.toString(), picks().toString())
            assertEquals(cache, fixture.evaluate("localStorage.getItem('crticket-daily-trains')"))
        } finally {
            prefs.edit().apply {
                if (old == null) remove(key) else putBoolean(key, old)
            }.commit()
            fixture.evaluate("""
                if (window.originalNow) Date.now = window.originalNow
                if ($saved === null) localStorage.removeItem('crticket-daily-trains')
                else localStorage.setItem('crticket-daily-trains', $saved)
            """.trimIndent())
            timetable.restore()
            fixture.close()
        }
    }
}
