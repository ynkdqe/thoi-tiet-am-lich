package com.gggnet.gweather.shared.ui

import com.gggnet.gweather.shared.weather.*
import kotlinx.datetime.*
import kotlinx.serialization.json.*
import kotlin.test.*

class HomeTest {
    private val a = Place("A", 21.01234, 105.12345)
    private val b = Place("B", 12.0, 33.0)
    private val now = Instant.parse("2025-01-28T18:00:00Z")
    private val zone = TimeZone.of("Asia/Ho_Chi_Minh")
    private fun forecast(place: Place) =
        Forecast(place, 21.0, "Mưa", null, null, "America/New_York", emptyList(), emptyList())

    @Test fun latestPlaceWinsAndRestoresOffline() {
        val home = HomeStore(null)
        val first = home.begin(a)
        val second = home.begin(b)
        assertTrue(home.accept(second, forecast(b), now))
        assertFalse(home.accept(first, forecast(a), now))
        val restored = HomeStore(home.encode())
        assertEquals(b, restored.place)
        assertEquals(b, restored.state(now, zone).forecast?.place)
        assertFalse(restored.state(now, zone).stale)
        assertTrue(restored.state(Instant.fromEpochSeconds(now.epochSeconds + 7200), zone).stale)
        restored.begin(a)
        assertNull(restored.state(now, zone).forecast)
        assertEquals(a, HomeStore(restored.encode()).place)
    }

    @Test fun newerRefreshOfSameLocationWins() {
        val home = HomeStore("{!")
        assertNull(home.place)
        val previous = home.begin(a)
        home.begin(a)
        assertFalse(home.accept(previous, forecast(a), now))
    }

    @Test fun widgetUsesDeviceCalendarAndOmitsCoordinates() {
        val home = HomeStore(null)
        assertEquals("", home.widget(now, zone))
        home.accept(home.begin(a), forecast(a), now)
        val json = home.widget(now, zone)
        val data = Json.parseToJsonElement(json).jsonObject
        assertEquals(1, data.getValue("version").jsonPrimitive.int)
        assertEquals(7, data.getValue("days").jsonArray.size)
        val first = data.getValue("days").jsonArray.first().jsonObject
        assertEquals("2025-01-29", first.getValue("date").jsonPrimitive.content)
        assertTrue(first.getValue("lunar").jsonPrimitive.content.contains("1/1"))
        assertFalse(json.contains("21.01234"))
        assertFalse(json.contains("105.12345"))
        assertEquals(LocalDate(2025, 1, 28), home.state(now, TimeZone.UTC).today)
    }
}
