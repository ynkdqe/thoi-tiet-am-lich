package com.gggnet.gweather

import com.gggnet.gweather.shared.weather.Hourly
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WeatherServiceTest {
    @Test
    fun alertCacheKeeps48HoursAndDefaultsMissingRainToZero() {
        val hourly = Hourly(
            time = List(50) { "2025-01-01T00:00" },
            temp = listOf(24.5),
            rain = listOf(30, null),
            code = listOf(61),
            precipitation = listOf(1.2),
            uv = listOf(2.5)
        )
        val rows = JSONArray(WeatherService.buildHourlyJson(hourly))
        assertEquals(48, rows.length())
        val first = rows.getJSONObject(0)
        assertEquals("2025-01-01T00:00", first.getString("t"))
        assertEquals(24.5, first.getDouble("temp"), 0.0)
        assertEquals(61, first.getInt("code"))
        assertEquals(30, first.getInt("pop"))
        assertEquals(1.2, first.getDouble("pr"), 0.0)
        assertEquals(2.5, first.getDouble("uv"), 0.0)
        assertEquals(0, rows.getJSONObject(1).getInt("pop"))
        assertEquals(0, rows.getJSONObject(2).getInt("pop"))
        assertFalse(rows.getJSONObject(1).has("temp"))
    }
}
