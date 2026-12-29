package cc.samlab.ticket

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.monitor.TicketMonitorClient
import cc.samlab.ticket.monitor.TicketMonitorConfig
import cc.samlab.ticket.monitor.TicketMonitorMatches
import cc.samlab.ticket.monitor.TicketMonitorNotifications
import cc.samlab.ticket.monitor.TicketMonitorService
import cc.samlab.ticket.monitor.TicketMonitorStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TicketMonitorDataTest {
    @Test fun airMarkerUsesCurrentTicketFeatureAndTrainPrefix() {
        fun marked(train: String, feature: String): Boolean {
            val fields = MutableList(56) { "" }
            fields[2] = "fixture"
            fields[3] = train
            fields[14] = feature
            val data = JSONObject().put("map", JSONObject())
                .put("result", JSONArray().put(fields.joinToString("|")))
            return TicketMonitorClient.parseTrains(data).getJSONObject(0).optBoolean("noAirConditioning")
        }
        assertTrue(marked("V7553", "0"))
        assertTrue(marked("Y711", "0"))
        assertFalse(marked("V7553", "3"))
        assertFalse(marked("Y711", ""))
        assertFalse(marked("G900", "0"))
        assertFalse(marked("T311", "0"))
    }

    @Test fun upstreamRowsKeepStationNamesAndSeatCounts() {
        val fields = MutableList(56) { "" }
        fields[1] = "<span>预订</span>"
        fields[2] = "240000G0970A"
        fields[3] = "G97"
        fields[6] = "VNP"
        fields[7] = "AOH"
        fields[8] = "09:00"
        fields[9] = "13:30"
        fields[10] = "04:30"
        fields[11] = "Y"
        fields[26] = "无"
        fields[30] = "3"
        fields[31] = "无"
        fields[32] = "有"
        val data = JSONObject()
            .put("map", JSONObject().put("VNP", "北京南").put("AOH", "上海虹桥"))
            .put("result", JSONArray().put(fields.joinToString("|")))

        val row = TicketMonitorClient.parseTrains(data).getJSONObject(0)
        assertEquals("240000G0970A-VNP-AOH", row.getString("id"))
        assertEquals("北京南", row.getString("from"))
        assertEquals("上海虹桥", row.getString("to"))
        assertEquals("预订", row.getString("status"))
        assertTrue(row.getBoolean("canBuy"))
        assertEquals("3", row.getJSONObject("seats").getString("second"))
        assertEquals("0", row.getJSONObject("seats").getString("first"))
        assertEquals(">20", row.getJSONObject("seats").getString("business"))
        assertEquals("0", row.getJSONObject("seats").getString("standing"))
        assertEquals("--", row.getJSONObject("seats").getString("softSleeper"))
        assertEquals(0, row.getJSONObject("fares").length())
        assertEquals(0, row.getJSONObject("berthFares").length())
    }

    @Test fun upstreamPricesKeepMultipleFaresAndBerthPositions() {
        val fields = MutableList(56) { "" }.apply {
            this[2] = "fixture"
            this[3] = "V6061"
            this[22] = "有"
            this[28] = "无"
            this[30] = "有"
            this[31] = "有"
            this[35] = "7OS35Q"
            this[39] = "7006050021O057600021S060000021O05760002130283500005022400021Q010500021"
            this[53] = "33028353103045320294553022405102330"
        }
        fun parse() = TicketMonitorClient.parseTrains(
            JSONObject().put("map", JSONObject()).put("result", JSONArray().put(fields.joinToString("|"))),
        ).getJSONObject(0)
        val row = parse()
        val seats = row.getJSONObject("seats")
        assertEquals("0", seats.getString("hardSleeper"))
        assertEquals(">20", seats.getString("5"))
        assertEquals(">20", seats.getString("Q"))
        assertEquals("7", row.getJSONObject("seatLabelCodes").getString("first"))
        val fares = row.getJSONObject("fares")
        fun prices(key: String) = fares.getJSONArray(key).let { values ->
            List(values.length()) { values.getDouble(it) }
        }
        assertEquals(listOf(576.0, 600.0), prices("second"))
        assertEquals(listOf(60.5), prices("first"))
        assertEquals(listOf(105.0), prices("Q"))
        val berths = row.getJSONObject("berthFares")
        val hard = berths.getJSONArray("hardSleeper")
        assertEquals(listOf(3 to 283.5, 2 to 294.5, 1 to 304.5), List(hard.length()) { index ->
            val berth = hard.getJSONObject(index)
            berth.getInt("level") to berth.getDouble("price")
        })
        assertEquals(2, berths.getJSONArray("5").length())
        fields[53] += "broken"
        assertEquals(0, parse().getJSONObject("berthFares").length())
    }

    @Test fun availabilityChangesAlertOnceAndRespectSeatAndTrainFilters() {
        val configJson = JSONObject(MonitorTestPayloads.tickets())
        configJson.put("filters", JSONObject()
            .put("trainFilters", JSONArray().put(" g97 "))
            .put("seatFilters", JSONArray().put("second"))
            .put("selectedDepartureStations", JSONArray().put("北京南"))
            .put("selectedArrivalStations", JSONArray().put("上海虹桥"))
            .put("timeRange", JSONArray().put(8).put(12)))
        val config = TicketMonitorConfig.parse(
            configJson.toString(), InstrumentationRegistry.getInstrumentation().targetContext,
        )
        val state = JSONObject().put("queriedAt", "2026-10-13T12:00:00Z")
        val rows = JSONArray().put(row("G97", "3"))

        val first = TicketMonitorMatches.collect(state, rows, config)
        assertEquals(1, first.size)
        assertTrue(first.single().contains("二等座：3"))
        assertTrue(TicketMonitorMatches.collect(state, rows, config).isEmpty())
        rows.getJSONObject(0).getJSONObject("seats").put("second", "2")
        assertEquals(1, TicketMonitorMatches.collect(state, rows, config).size)
        assertEquals(2, state.getJSONArray("events").length())
        assertTrue(TicketMonitorMatches.collect(state, JSONArray().put(row("G98", "3")), config).isEmpty())
        assertTrue(TicketMonitorMatches.collect(state, JSONArray().put(row("G97", "0")), config).isEmpty())
        assertEquals(1, TicketMonitorMatches.collect(state, JSONArray().put(row("G97", "2")), config).size)
        assertEquals(3, state.getJSONArray("events").length())
        assertTrue(TicketMonitorMatches.collect(state,
            JSONArray().put(row("G97", "2").put("canBuy", false)), config).isEmpty())
    }

    @Test fun trainTypeAndTimeFiltersApplyBeforeAvailabilityAlerts() {
        val filter = JSONObject().put("highSpeedOnly", true)
            .put("timeRange", JSONArray().put(8).put(12))
        assertTrue(TicketMonitorMatches.matches(row("G97", "3"), filter))
        assertTrue(TicketMonitorMatches.matches(row("K97", "3"), filter))
        assertFalse(TicketMonitorMatches.matches(row("D101", "3"), filter))
        assertFalse(TicketMonitorMatches.matches(row("G97", "3").put("departure", "12:00"), filter))
        filter.put("highSpeedOnly", false).put("ordinaryOnly", true)
        assertTrue(TicketMonitorMatches.matches(row("D101", "3"), filter))
        assertFalse(TicketMonitorMatches.matches(row("G97", "3"), filter))
    }

    @Test fun availabilityAlertsUseSpeedCategoriesOnEveryDate() {
        val filters = JSONObject().put("ordinaryOnly", true)
        val config = TicketMonitorConfig("VNP", "AOH", "2026-12-27", "北京南", "上海虹桥", 60, filters)
        val rows = JSONArray().put(row("D301", "3"))
        val state = JSONObject().put("queriedAt", "2026-12-11T12:00:00Z")

        assertTrue(TicketMonitorMatches.collect(JSONObject(state.toString()), rows, config)
            .single().startsWith("D301 "))
        assertTrue(TicketMonitorMatches.collect(state, rows, config.copy(date = "2026-12-28"))
            .single().startsWith("D301 "))
    }

    @Test fun stationFiltersMatchTheSameNamesShownInQueryResults() {
        val filters = JSONObject()
            .put("selectedDepartureStations", JSONArray().put("北京南"))
            .put("selectedArrivalStations", JSONArray().put("上海虹桥"))
        assertTrue(TicketMonitorMatches.matches(row("G97", "3"), filters))
        assertFalse(TicketMonitorMatches.matches(row("G97", "3").put("from", "北京"), filters))
        assertFalse(TicketMonitorMatches.matches(row("G97", "3").put("to", "上海"), filters))
    }

    @Test fun changingNativeFiltersClearsPreviousSignaturesAndAlertHistory() {
        val fixture = MonitorLifecycleDeviceFixture(InstrumentationRegistry.getInstrumentation())
        fixture.withSnapshot {
            fixture.onMain { TicketMonitorService.stop(fixture.context) }
            fixture.await("Original ticket service did not stop") {
                fixture.notice(TicketMonitorNotifications.ID) == null
            }
            val config = JSONObject(MonitorTestPayloads.tickets())
            fixture.onMain {
                TicketMonitorStore.save(fixture.context, JSONObject()
                    .put("active", true)
                    .put("config", config)
                    .put("previous", JSONObject().put("old-train", "old-signature"))
                    .put("events", JSONArray().put(JSONObject().put("text", "旧提醒"))))
                config.getJSONObject("filters").put("seatFilters", JSONArray().put("business"))
                TicketMonitorService.update(fixture.context, config.toString())
            }
            fixture.await("Updated monitor did not enter the foreground") {
                fixture.notice(TicketMonitorNotifications.ID) != null
            }
            val changed = TicketMonitorStore.read(fixture.context)
            assertTrue(changed.getBoolean("active"))
            assertEquals(0, changed.getJSONObject("previous").length())
            assertEquals(0, changed.getJSONArray("events").length())
            assertEquals("business", changed.getJSONObject("config").getJSONObject("filters")
                .getJSONArray("seatFilters").getString(0))
        }
    }

    private fun row(train: String, second: String): JSONObject = JSONObject()
        .put("id", "$train-VNP-AOH")
        .put("train", train)
        .put("from", "北京南")
        .put("to", "上海虹桥")
        .put("departure", "09:00")
        .put("canBuy", true)
        .put("seats", JSONObject().put("second", second).put("first", "5"))
}
