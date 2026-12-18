package cc.samlab.ticket

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.trainlist.NativeTrainListController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TimetableRefreshDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun pullRefreshReturnsTimetableForSelectedDay() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val live = InstrumentationRegistry.getArguments().getString("verifyDownload") == "true"
        WelcomeTestState(context).use {
            val fixture = TabletPageFixture(compose)
            try {
                fixture.navigate("/list")
                val list = fixture.activity.testController<NativeTrainListController>()
                compose.waitUntil(150_000) { !list.loading && list.rows.isNotEmpty() }
                if (live) {
                    assertEquals("true", fixture.evaluate("CRTicketDeveloper.networkEnabled()"))
                    assertEquals("true", fixture.evaluate("CRTicketDeveloper.lltAutoUpdate()"))
                    fixture.evaluate("""
                        window.lltResponses = [];
                        const previousResult = window.crticketApiResult;
                        window.crticketApiResult = (id, result) => {
                            const version = result.body?.match(/"data"\s*:\s*"(\d{8})"/)?.[1];
                            const directory = result.body?.includes('CRTicket-Android/contents/data/');
                            if (version || result.binary || result.error || directory) {
                                window.lltResponses.push({
                                    status: result.status, version, binary: result.binary, etag: result.etag,
                                    directory, error: result.error?.slice(0, 90)
                                });
                            }
                            previousResult(id, result);
                        };
                    """.trimIndent())
                }
                val day = list.date
                val before = list.snapshotRevision
                compose.onNodeWithTag("train-list").performTouchInput {
                    swipeDown(durationMillis = 600)
                }
                compose.waitUntil(150_000) {
                    !list.loading && (list.snapshotRevision > before || list.error.isNotEmpty())
                }
                assertEquals("", list.error)
                assertEquals(day, list.date)
                assertTrue(list.rows.isNotEmpty())
                if (live) {
                    val responses = fixture.evaluate("window.lltResponses")
                    assertEquals(responses, "true", fixture.evaluate(
                        "window.lltResponses.every(r => !r.version) && " +
                            "window.lltResponses.some(r => r.binary && [200, 304].includes(r.status))"
                    ))
                    fixture.evaluate("""
                        indexedDB.open('crticket-phone-timetable').onsuccess = event => {
                            const db = event.target.result;
                            const read = db.transaction('archives').objectStore('archives').get('current');
                            read.onsuccess = () => {
                                window.savedTimetable = read.result?.version;
                                window.downloadAge = Date.now() - read.result?.downloadedAt;
                                db.close();
                            };
                        };
                    """.trimIndent())
                    compose.waitUntil(5_000) { fixture.evaluate("!!window.savedTimetable") == "true" }
                    assertEquals("true", fixture.evaluate(
                        "window.lltResponses.some(r => r.status === 304) || " +
                            "(window.downloadAge >= 0 && window.downloadAge < 60000)"
                    ))
                    val version = fixture.evaluate("window.savedTimetable || null")
                    val result = android.os.Bundle().apply {
                        putString("timetable", "network=true auto=true responses=$responses " +
                            "rows=${list.rows.size} saved=$version")
                    }
                    InstrumentationRegistry.getInstrumentation().sendStatus(2, result)
                }
            } finally {
                fixture.close()
            }
        }
    }
}
