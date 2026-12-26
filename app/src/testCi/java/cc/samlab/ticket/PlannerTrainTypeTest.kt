package cc.samlab.ticket

import cc.samlab.ticket.ui.planner.PlannerTrainType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlannerTrainTypeTest {
    @Test fun classifiesByFirstLetterOnly() {
        for (prefix in "XGTKCS") {
            assertEquals(PlannerTrainType.HIGH_SPEED, PlannerTrainType.classify("${prefix}100"))
        }
        assertEquals(PlannerTrainType.POWER_CONCENTRATED, PlannerTrainType.classify("D83"))
        for (prefix in "ZNVY") {
            assertEquals(PlannerTrainType.CONVENTIONAL, PlannerTrainType.classify("${prefix}999"))
        }
        assertEquals(PlannerTrainType.HIGH_SPEED, PlannerTrainType.classify(" k1/D2"))
        for (train in listOf("", "1461", "L20", "A1")) {
            assertNull(PlannerTrainType.classify(train))
        }
    }
}
