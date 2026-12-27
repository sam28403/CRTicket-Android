package cc.samlab.ticket

import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQuerySource
import cc.samlab.ticket.ui.railfan.VehicleSearch
import cc.samlab.ticket.ui.trainquery.RecentTrainVehicle
import cc.samlab.ticket.ui.trainquery.loadRecentTrainVehicle
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class TrainQueryRecentVehicleTest {
    private val query = VehicleSearch("G1", true)
    private val latest = VehicleHistory("CR400AF-1001", "G1", "2026-12-10 08:00")
    private val older = VehicleHistory("CR400AF-1002", "G1", "2026-12-09 08:00")

    @Test
    fun explicitTrainRoutePreservesTrainLookupForOtherTrainTypes() {
        listOf("K123", "C7001", "V6061", "0G1").forEach { train ->
            assertEquals("train/$train", VehicleSearch.forTrainRoute(train)?.path)
        }
        assertNull(VehicleSearch.forTrainRoute("1461"))
        assertNull(VehicleSearch.forTrainRoute("CR400AF-1001"))
    }

    @Test
    fun usesOnlyFirstLiHugangRecordWhenAvailable() = runBlocking {
        val result = loadRecentTrainVehicle(query) { request, source ->
            assertEquals(query, request)
            assertEquals(VehicleQuerySource.LiHugang, source)
            listOf(latest, older)
        }
        assertEquals(RecentTrainVehicle(latest, VehicleQuerySource.LiHugang), result)
    }

    @Test
    fun fallsBackWhenLiHugangIsEmptyOrFails() = runBlocking {
        for (fail in listOf(false, true)) {
            val sources = mutableListOf<VehicleQuerySource>()
            val result = loadRecentTrainVehicle(query) { _, source ->
                sources += source
                when (source) {
                    VehicleQuerySource.LiHugang -> if (fail) throw IOException() else emptyList()
                    VehicleQuerySource.RailRe -> listOf(latest, older)
                }
            }
            assertEquals(listOf(VehicleQuerySource.LiHugang, VehicleQuerySource.RailRe), sources)
            assertEquals(RecentTrainVehicle(latest, VehicleQuerySource.RailRe), result)
        }
    }

    @Test
    fun returnsNothingWhenNeitherSourceHasAnAssignment() = runBlocking {
        assertNull(loadRecentTrainVehicle(query) { _, source ->
            if (source == VehicleQuerySource.RailRe) throw IOException()
            emptyList()
        })
    }

    @Test
    fun cancellationDoesNotStartTheFallback() = runBlocking {
        val cancelled = CancellationException("query changed")
        val failure = runCatching {
            loadRecentTrainVehicle(query) { _, source ->
                assertEquals(VehicleQuerySource.LiHugang, source)
                throw cancelled
            }
        }.exceptionOrNull()
        assertSame(cancelled, failure)
    }
}
