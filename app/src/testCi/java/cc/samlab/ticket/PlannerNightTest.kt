package cc.samlab.ticket

import cc.samlab.ticket.ui.planner.PlannerNight
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerNightTest {
    @Test fun midnightAndCutoffs() {
        val normal = PlannerNight("VNP", "AOH")
        assertFalse(normal.allows("00:00", "12:00"))
        assertFalse(normal.allows("23:59", "05:59"))
        assertTrue(normal.allows("06:00", "06:00"))
        val xinjiang = PlannerNight("WAR", "KSR")
        assertFalse(xinjiang.allows("07:59", "08:00"))
        assertFalse(xinjiang.allows("08:00", "07:59"))
        assertTrue(xinjiang.allows("08:00", "08:00"))
    }

    @Test fun crossBorderTimesAreIndependent() {
        val eastbound = PlannerNight("HMR", "LNR")
        assertTrue(eastbound.allows("08:00", "06:00"))
        assertFalse(eastbound.allows("07:00", "09:00"))
        val westbound = PlannerNight("DHR", "WAR")
        assertTrue(westbound.allows("06:00", "08:00"))
        assertFalse(westbound.allows("10:00", "07:59"))
    }
}
