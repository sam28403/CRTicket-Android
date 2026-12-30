package cc.samlab.ticket

import cc.samlab.ticket.speedometer.*
import org.junit.Assert.*
import org.junit.Test

class SpeedRecordingTest {
    @Test fun maximumFollowsTrainTypeAndNumber() {
        mapOf(
            "G9998" to 350, "C1" to 200, "C2998" to 200, "C7998" to 200,
            "D1" to 160, "D2000" to 160, "d2001" to 200,
            "D3000" to 200, "D3001" to 160, "D9998" to 160,
            "Y1" to 160, "Y300" to 160, "y301" to 120,
            "Y9000" to 120, "Y9001" to 160, "Y9998" to 160,
            "S1" to 160, "S2998" to 160, "Z1" to 160,
            "N1" to 140, "N1998" to 140, "n1" to 140,
            "V1" to 120, "V7998" to 120, "v6501" to 120,
            "T1" to 300, "K1" to 250, "X1" to 400, "x9998" to 400,
            "L1" to 120, "1234" to 120,
        ).forEach { (train, maximum) -> assertEquals(train, maximum, speedometerMaximum(train)) }
    }

    @Test fun newRecordTrainNumberFollowsSpeedometerRules() {
        for (prefix in "GCDTKYSXZNV") {
            val maximum = when (prefix) {
                'C' -> 7998
                'S' -> 2998
                'Z', 'N' -> 1998
                'V' -> 7998
                else -> 9998
            }
            for (digits in listOf("1", maximum.toString())) {
                val code = "$prefix$digits"
                assertTrue(code, isSpeedometerTrainValid(code))
                assertTrue(code, isSpeedometerTrainValid(code.lowercase()))
            }
            for (digits in listOf("", "0", "01", "0001", "10000", (maximum + 1).toString())) {
                val code = "$prefix$digits"
                assertFalse(code, isSpeedometerTrainValid(code))
            }
        }
        listOf("C2998", "C7001", "C7500", "C7799", "V5998", "V6001", "V6998", "V7001").forEach {
            assertTrue(it, isSpeedometerTrainValid(it))
        }
        listOf(
            "", "L1", "l9999", "1234", "59999", "X+1", "G3B", "Y999", "Y1000",
            "C2999", "C7000", "S7001", "V5999", "V6000", "V6999", "V7000",
        ).forEach {
            assertFalse(it, isSpeedometerTrainValid(it))
        }
    }

    @Test fun signalGapConnectsStraightLineAndCountsDistance() {
        val record = journey().append(SpeedPoint(0.0, 0.0, 1000, 0))
            .append(SpeedPoint(0.0, 0.01, 61_000, 0))
        assertEquals(1111.95, record.meters, 0.1)
        assertEquals(2, record.points.size)
        assertEquals(66.717, record.copy(elapsed = 60_000).average, 0.01)
    }

    @Test fun pauseDoesNotCountMovementBetweenSegments() {
        val record = journey().append(SpeedPoint(0.0, 0.0, 1000, 0))
            .append(SpeedPoint(0.0, 1.0, 61_000, 1))
            .append(SpeedPoint(0.0, 1.01, 62_000, 1))
        assertEquals(1111.95, record.meters, 0.1)
    }

    @Test fun staleFixDoesNotChangeDistanceOrTrack() {
        val record = journey().append(SpeedPoint(0.0, 0.0, 1000, 0))
        assertEquals(record, record.append(SpeedPoint(0.0, 1.0, 999, 0)))
        assertEquals(0.0, record.average, 0.0)
    }

    @Test fun elapsedTimeIncludesSecondsAndLongJourneys() {
        assertEquals("00:00:00", recordingTime(0))
        assertEquals("01:01:01", recordingTime(3_661_000))
        assertEquals("25:00:00", recordingTime(90_000_000))
    }

    @Test fun recordingsRequireAtLeastOneMinuteOfActiveTimeAndALocationPoint() {
        val track = journey().append(SpeedPoint(0.0, 0.0, 1000, 0))
        assertFalse(track.copy(elapsed = 0).canSave)
        assertFalse(track.copy(elapsed = 59_999).canSave)
        assertFalse(journey().copy(elapsed = 60_000).canSave)
        assertTrue(track.copy(elapsed = 60_000).canSave)
        assertTrue(track.copy(elapsed = 60_001).canSave)
    }

    private fun journey() = SpeedRecording("test", "G1", "北京南", "上海虹桥", 0)
}
