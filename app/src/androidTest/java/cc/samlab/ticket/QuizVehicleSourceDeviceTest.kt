package cc.samlab.ticket

import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.quiz.quizEligible
import cc.samlab.ticket.ui.quiz.quizVehicleHistory
import cc.samlab.ticket.ui.quiz.quizVehicleQuestions
import cc.samlab.ticket.ui.railfan.LiHugangVehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQuerySource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class QuizVehicleSourceDeviceTest {
    @Test fun liServiceDayDeterminesWhenToUseRailRe() = runBlocking {
        val train = "G3"
        val day = (0L..31L).map { LocalDate.of(2026, 12, 1).plusDays(it) }
            .first { quizEligible("vehicle-today:$train", it) }
        val others = (4..6).associate { number ->
            "G$number" to listOf(VehicleHistory("CR400AF-100$number", "G$number", "$day 09:00"))
        }
        for (current in listOf(true, false)) {
            val serviceDay = if (current) day else day.minusDays(1)
            var fallbackCalls = 0
            val rows = quizVehicleHistory(train, day) { query, source ->
                if (source == VehicleQuerySource.LiHugang) {
                    LiHugangVehicleHistory.search(query) {
                        """
                        {"ok":true,"data":{
                          "trainCode":{"prefix":"G","number":3},
                          "items":[{"serviceDay":${serviceDay.toEpochDay()},"emuId":1}],
                          "emuCodeMappings":{"1":"CR400AF-1001"}
                        }}
                        """.trimIndent()
                    }.rows
                } else {
                    fallbackCalls++
                    listOf(VehicleHistory("CR400AF1002", train, "$day 10:00"))
                }
            }
            assertEquals(if (current) 0 else 1, fallbackCalls)
            val question = quizVehicleQuestions(others + (train to rows), day)
                .single { it.id == "vehicle-today:$train" }
            val expected = if (current) "CR400AF-1001" else "CR400AF-1002"
            assertEquals(expected, question.options[question.correctIndex].label)
        }
    }
}
