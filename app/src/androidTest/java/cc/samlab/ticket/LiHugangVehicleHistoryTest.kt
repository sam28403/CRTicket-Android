package cc.samlab.ticket

import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.railfan.LiHugangVehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleSearch
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LiHugangVehicleHistoryTest {
    @Test
    fun coupledTrainsetsAcrossPagesStayOnTheSameServiceDate() = runBlocking {
        val first = LiHugangVehicleHistory.search(VehicleSearch("D2212", true)) { url ->
            val cursor = url.toHttpUrl().queryParameter("cursor")
            if (cursor == null) """
                {"ok":true,"data":{"trainCode":{"prefix":"D","number":2212},"nextCursor":"20730:2",
                "items":[{"serviceDay":20730,"timetableId":1,"emuId":10,"status":5}],
                "emuCodeMappings":{"10":"CRH2A-2182"},"timetableMappings":{"1":{"startOffset":23580}}}}
            """.trimIndent() else """
                {"ok":true,"data":{"trainCode":{"prefix":"D","number":2212},"nextCursor":"",
                "items":[{"serviceDay":20730,"timetableId":1,"emuId":11,"status":7},
                {"serviceDay":20729,"timetableId":1,"emuId":10,"status":1}],
                "emuCodeMappings":{"10":"CRH2A-2182","11":"CRH2A-2176"},
                "timetableMappings":{"1":{"startOffset":23580}}}}
            """.trimIndent().also { assertEquals("20730:2", cursor) }
        }
        val rows = first.rows
        assertEquals(listOf("CRH2A-2182", "CRH2A-2176"), rows.map { it.displayVehicle })
        assertEquals(1, rows.groupBy { it.day }.size)
        assertEquals(listOf("06:33", "06:33"), rows.map { it.time })
        assertEquals(listOf("CRH2A", "CRH2A"), rows.map { it.modelKey })
        val older = LiHugangVehicleHistory.loadMore(checkNotNull(first.continuation)) {
            error("The older records on the final API page should already be buffered")
        }
        assertEquals(listOf("2026-10-03"), older.rows.map { it.day })
        assertNull(older.continuation)
    }
}
