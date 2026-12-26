package cc.samlab.ticket

import cc.samlab.ticket.ui.sale.parseSaleAnnouncement
import cc.samlab.ticket.ui.sale.SaleStation
import cc.samlab.ticket.ui.sale.supplementSaleStations
import cc.samlab.ticket.sale.SaleReminder
import cc.samlab.ticket.sale.reservableSaleAt
import cc.samlab.ticket.sale.isPendingSale
import cc.samlab.ticket.sale.reminderGroups
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalTime

class SaleAnnouncementTest {
    private fun fixture(): String = checkNotNull(javaClass.getResource("/sale-announcement.html")).readText()

    @Test fun parsesAllSlotsIncludingNestedMarkupWithoutFooterOrCommentStations() {
        val rows = parseSaleAnnouncement(fixture() + "<!-- 8:00 起售车站 假车站。 -->")
        assertEquals(3219, rows.size)
        assertEquals(LocalTime.of(8, 30), rows["成都龙泉驿"])
        assertEquals(LocalTime.of(15, 30), rows["寿安"])
        assertEquals(41, rows.values.toSet().size)
        assertEquals(LocalTime.of(17, 0), rows["南通东"])
        assertEquals(LocalTime.of(9, 15), rows["深圳北"])
        assertEquals(LocalTime.of(9, 45), rows["青岛"])
        assertEquals(LocalTime.of(12, 45), rows["北京南"])
        assertFalse("假车站" in rows)
    }

    @Test fun supplementsNewSearchableStationsUntilTheMainDirectoryIncludesThem() {
        val schedule = parseSaleAnnouncement(fixture())
        val directoryStation = SaleStation("马鞍山南", "masn", "maanshannan", "上局", "马鞍山")
        val stations = supplementSaleStations(listOf(directoryStation), schedule.keys)

        val addedByTime = mapOf(
            LocalTime.of(10, 0) to listOf("马鞍山南", "郑蒲港", "含山"),
            LocalTime.of(13, 0) to listOf("利辛", "蒙城", "颍泉北"),
            LocalTime.of(18, 0) to listOf("固镇南", "宿州西", "双堆集", "淮北西"),
        )
        assertEquals(addedByTime.values.flatten().toSet(), stations.map { it.name }.toSet())
        assertEquals(10, stations.size)
        assertSame(directoryStation, stations.first { it.name == directoryStation.name })
        addedByTime.forEach { (time, names) ->
            names.forEach { assertEquals(it, time, schedule[it]) }
        }
        assertEquals(listOf(directoryStation), supplementSaleStations(listOf(directoryStation), emptySet()))
    }

    @Test fun rejectsPartialResponsesInsteadOfReplacingCompleteCache() {
        assertThrows(IllegalArgumentException::class.java) { parseSaleAnnouncement(fixture().take(4000)) }
    }

    @Test fun remindersDeduplicateAndMergeByExactSaleInstantInTimeOrder() {
        val first = SaleReminder("北京南", 2000, "京局")
        val peer = SaleReminder("北京西", 2000, "京局")
        val later = SaleReminder("广州南", 3000, "广铁")
        val groups = reminderGroups(listOf(later, peer, first, first))
        assertEquals(listOf(2000L, 3000L), groups.keys.toList())
        assertEquals(2, groups.getValue(2000).size)
        assertEquals(1, groups.getValue(3000).size)
    }

    @Test fun nextDayReservationsOpenAtBeijingTwentyAndSurviveMidnight() {
        val opening = Instant.parse("2026-12-31T12:00:00Z")
        val first = LocalTime.of(8, 0)
        val sale = Instant.parse("2027-01-01T00:00:00Z")
        val row = SaleReminder("北京南", sale.toEpochMilli(), "京局")
        assertNull(reservableSaleAt(first, opening.minusMillis(1)))
        assertEquals(row.saleAt, reservableSaleAt(first, opening))
        assertTrue(isPendingSale(row, Instant.parse("2026-12-31T15:59:59Z")))
        assertTrue(isPendingSale(row, Instant.parse("2026-12-31T16:00:00Z")))
        assertFalse(isPendingSale(row, sale))
        assertNull(reservableSaleAt(LocalTime.of(18, 1), opening))
        assertNull(reservableSaleAt(LocalTime.of(7, 59), opening))
    }

    @Test fun daytimeSubscriptionsOnlyAcceptPendingSalesAndClearAtEighteen() {
        val now = Instant.parse("2026-10-23T02:00:00Z")
        assertNull(reservableSaleAt(LocalTime.of(10, 0), now))
        assertEquals(Instant.parse("2026-10-23T02:15:00Z").toEpochMilli(),
            reservableSaleAt(LocalTime.of(10, 15), now))
        assertNull(reservableSaleAt(LocalTime.of(8, 0), Instant.parse("2026-10-23T10:00:00Z")))
        val today = SaleReminder("北京南", Instant.parse("2026-10-23T04:45:00Z").toEpochMilli(), "京局")
        assertTrue(isPendingSale(today, now))
        assertFalse(isPendingSale(today.copy(saleAt = today.saleAt + 86_400_000), now))
        assertFalse(isPendingSale(today, Instant.parse("2026-10-23T10:00:00Z")))
    }
}
