package com.gggnet.gweather.shared.dashboard

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.*
import kotlin.test.*

class CommuteTest {
    @Test fun shifts() {
        assertFalse(returning(480, "08:00", "18:00"))
        assertTrue(returning(780, "08:00", "18:00"))
        assertFalse(returning(1380, "22:00", "06:00"))
        assertTrue(returning(360, "22:00", "06:00"))
        assertFalse(CommuteClient.valid("A1","B2","27:00","17:00"))
        assertFalse(CommuteClient.valid("Test street","91,20","07:00","17:00"))
        assertFalse(CommuteClient.valid("91,20","11,22","07:00","17:00"))
        assertFalse(CommuteClient.valid("10,20","10.0,20","07:00","17:00"))
    }

    @Test fun routeAndTraffic() = runTest {
        val now = Instant.parse("2026-01-02T23:55:00Z")
        val paths = mutableListOf<String>()
        val trip = calculateTrip("Test street", "3,4", "08:00", "18:00", true, now, TimeZone.UTC) {
            paths.add(it)
            if (it.startsWith("search")) """{"results":[{"position":{"lat":1,"lon":2}}]}"""
            else """{"routes":[{"summary":{"travelTimeInSeconds":601,"trafficDelayInSeconds":61,"lengthInMeters":12500}}]}"""
        }
        assertTrue(paths.first().contains("Test%20street"))
        assertTrue(paths.last().contains("3.0,4.0:1.0,2.0"))
        assertTrue(paths.last().contains("travelMode=motorcycle"))
        assertEquals("00:05",trip.arrival)
        assertEquals("11 phút",trip.duration)
        assertEquals("12,5 km",trip.distance)
        assertEquals("+2 phút",trip.delay)
        assertEquals("Về nhà",trip.title)
    }

    @Test fun missingDataAndOffline() = runTest {
        val now = Instant.parse("2026-01-02T12:55:00Z")
        for (body in listOf("{}", """{"routes":[]}""", """{"routes":[{"summary":{}}]}""", null)) {
            assertFails { calculateTrip("1,2","3,4","08:00","18:00",false,now,TimeZone.UTC) { body ?: error("offline") } }
        }
        val trip = calculateTrip("1,2","3,4","08:00","18:00",false,now,TimeZone.UTC) {
            """{"routes":[{"summary":{"travelTimeInSeconds":600,"lengthInMeters":900}}]}"""
        }
        assertEquals("",trip.delay)
        assertEquals(now.epochSeconds + 300,trip.validUntil)
    }
}
