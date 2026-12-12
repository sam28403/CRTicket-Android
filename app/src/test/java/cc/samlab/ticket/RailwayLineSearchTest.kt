package cc.samlab.ticket

import cc.samlab.ticket.ui.railfan.matchingRailwayLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RailwayLineSearchTest {
    @Test
    fun matchesDataPackNamesAndCommonAliases() {
        val lines = listOf("巢马高铁", "淮蚌高铁", "淮阜高铁", "京港商合段", "京沪线", "京哈线")
        assertEquals(listOf("京沪线", "京哈线", "京港商合段"), matchingRailwayLines(lines, " 京 "))
        assertEquals(listOf("巢马高铁"), matchingRailwayLines(lines, "巢马"))
        assertEquals(listOf("巢马高铁"), matchingRailwayLines(lines, "巢马城际"))
        assertEquals(listOf("淮蚌高铁"), matchingRailwayLines(lines, "淮宿蚌"))
        assertEquals(listOf("京港商合段"), matchingRailwayLines(lines, "京港高速线商合段"))
        assertTrue(matchingRailwayLines(lines, "不存在").isEmpty())
        assertTrue(matchingRailwayLines(lines, " ").isEmpty())
    }
}
