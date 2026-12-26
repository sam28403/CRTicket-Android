package cc.samlab.ticket

import androidx.test.ext.junit.runners.AndroidJUnit4
import cc.samlab.ticket.ui.planner.PlannerTrainType
import cc.samlab.ticket.ui.planner.QUESTIONS
import cc.samlab.ticket.ui.planner.TripPlannerState
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlannerFlowDeviceTest {
    private fun train(code: String, from: String = "A", to: String = "B") =
        JSONObject().put("train", code).put("from", from).put("to", to)
            .put("departure", "05:59").put("arrival", "12:00")

    @Test fun daytimeOnlySkipsAllOptionalQuestions() {
        val state = TripPlannerState()
        state.accept(listOf(train("G1").put("departure", "06:00")))
        assertEquals(QUESTIONS, state.page)
        assertEquals(1, state.results.size)
    }

    @Test fun nightQuestionDependsOnRemainingTypesAndArrivalTime() {
        val state = TripPlannerState()
        val day = train("G1").put("departure", "08:00")
        val night = train("D2").put("departure", "22:00").put("arrival", "00:01")
        state.accept(listOf(day, night))
        assertEquals(5, state.page)
        state.types = setOf(PlannerTrainType.HIGH_SPEED)
        state.next()
        assertEquals(QUESTIONS, state.page)
        assertEquals(listOf(day), state.results)
        state.previous()
        assertEquals(5, state.page)
        state.types = state.typeOptions.toSet()
        state.next()
        assertEquals(6, state.page)
        state.acceptNight = false
        state.next()
        assertEquals(listOf(day), state.results)
    }

    @Test fun skipsThreeSingleChoicesAndHandlesNightExclusion() {
        val state = TripPlannerState()
        state.accept(listOf(train("G1"), train("T2")))
        assertEquals(6, state.page)
        assertEquals(setOf("A"), state.departures)
        assertEquals(setOf("B"), state.arrivals)
        assertEquals(setOf(PlannerTrainType.HIGH_SPEED), state.types)
        state.acceptNight = false
        state.next()
        assertEquals(QUESTIONS, state.page)
        assertTrue(state.results.isEmpty())
        state.previous()
        assertEquals(6, state.page)
        state.acceptNight = true
        state.next()
        assertEquals(2, state.results.size)
    }

    @Test fun previousSkipsAutomaticQuestionsAndRecomputesOptions() {
        val state = TripPlannerState()
        state.accept(listOf(train("G1"), train("D2", "C"), train("Z3", "C", "E")))
        assertEquals(3, state.page)
        state.chooseDepartures(setOf("A"))
        state.next()
        assertEquals(6, state.page)
        state.previous()
        assertEquals(3, state.page)
        state.chooseDepartures(setOf("C"))
        state.next()
        assertEquals(4, state.page)
        state.chooseArrivals(setOf("B", "E"))
        state.next()
        assertEquals(5, state.page)
        assertEquals(
            listOf(PlannerTrainType.POWER_CONCENTRATED, PlannerTrainType.CONVENTIONAL),
            state.typeOptions,
        )
        state.previous()
        state.chooseArrivals(setOf("E"))
        state.next()
        assertEquals(6, state.page)
        assertEquals(setOf(PlannerTrainType.CONVENTIONAL), state.types)
        state.previous()
        assertEquals(4, state.page)
    }

    @Test fun noUsableTrainsGoStraightToResults() {
        val state = TripPlannerState()
        for (trains in listOf(emptyList(), listOf(train("1461")))) {
            state.accept(trains)
            assertEquals(QUESTIONS, state.page)
            assertTrue(state.results.isEmpty())
            assertEquals(0, state.error)
            state.previous()
        }
    }
}
