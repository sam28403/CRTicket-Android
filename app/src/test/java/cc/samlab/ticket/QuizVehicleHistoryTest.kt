package cc.samlab.ticket

import cc.samlab.ticket.ui.quiz.quizVehicleHistory
import cc.samlab.ticket.ui.quiz.quizVehicleQuestions
import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQuerySource
import cc.samlab.ticket.ui.railfan.VehicleQuerySource.LiHugang
import cc.samlab.ticket.ui.railfan.VehicleQuerySource.RailRe
import cc.samlab.ticket.ui.railfan.VehicleSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

class QuizVehicleHistoryTest {
    private val day = LocalDate.of(2026, 12, 13)
    private val today = VehicleHistory("CR400AF-1001", "G3", "$day 08:00")
    private val older = today.copy(date = day.minusDays(1).toString())

    @Test fun currentLiRecordWinsEvenWhenNotFirst() = runBlocking {
        val rows = listOf(older, today.copy(date = day.toString()))
        val result = quizVehicleHistory("G3", day) { query, source ->
            assertEquals(VehicleSearch("G3", true), query)
            assertEquals(LiHugang, source)
            rows
        }
        assertEquals(rows, result)
    }

    @Test fun missingCurrentAssignmentFallsBackPerTrain() = runBlocking {
        for (primary in listOf(
            emptyList(), listOf(older), listOf(today.copy(train = "G4")),
            listOf(today.copy(vehicle = " ")), null,
        )) {
            val calls = mutableListOf<VehicleQuerySource>()
            val result = quizVehicleHistory("G3", day) { query, source ->
                assertEquals(VehicleSearch("G3", true), query)
                calls += source
                if (source == LiHugang) primary ?: throw IOException() else listOf(today)
            }
            assertEquals(listOf(LiHugang, RailRe), calls)
            assertEquals(listOf(today), result)
        }
    }

    @Test fun conflictsAreNotReplacedByAnotherSource() = runBlocking {
        val conflict = listOf(today, today.copy(vehicle = "CR400AF-1002"))
        val result = quizVehicleHistory("G3", day) { _, source ->
            assertEquals(LiHugang, source)
            conflict
        }
        assertEquals(conflict, result)
    }

    @Test fun noDataOrFailedFallbackLeavesNoQuestion() = runBlocking {
        for (failed in listOf(false, true)) {
            val result = quizVehicleHistory("G3", day) { _, source ->
                if (source == RailRe && failed) throw IOException()
                emptyList()
            }
            assertTrue(result.isEmpty())
            assertTrue(quizVehicleQuestions(mapOf("G3" to result), day).isEmpty())
        }
    }

    @Test fun stalledPrimaryLeavesTimeForRailRe() = runBlocking {
        val result = quizVehicleHistory("G3", day) { _, source ->
            if (source == LiHugang) awaitCancellation()
            listOf(today)
        }
        assertEquals(listOf(today), result)
    }

    @Test fun externalCancellationStopsBeforeFallback() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                quizVehicleHistory("G3", day) { _, source ->
                    assertEquals(LiHugang, source)
                    throw CancellationException()
                }
            }
        }
    }
}
