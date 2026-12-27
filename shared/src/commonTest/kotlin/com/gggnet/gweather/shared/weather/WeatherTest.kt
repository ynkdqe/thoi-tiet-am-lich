package com.gggnet.gweather.shared.weather

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeatherTest {
    private val place = Place("Tỉnh A", 1.0, 2.0)

    @Test
    fun searchTrimsAndEncodesNamesAndSkipsIncompleteRows() = runTest {
        var request = ""
        val client = WeatherClient { url ->
            request = url
            """{"results":[
              {"name":" A ","admin2":"A","admin1":"Tỉnh A","country":"Việt Nam","latitude":1,"longitude":2},
              {"name":"B","country":"Canada","latitude":3,"longitude":4},
              {"name":"C","longitude":5},null
            ]}"""
        }
        assertTrue(client.search("  ").isEmpty())
        assertEquals("", request)
        assertEquals(
            listOf(Place("A, Tỉnh A", 1.0, 2.0), Place("B, Canada", 3.0, 4.0)),
            client.search(" Đà & B ")
        )
        assertTrue(request.contains("%26"))
        assertTrue(request.contains("language=vi"))
        assertTrue(WeatherClient { "{}" }.search("none").isEmpty())
    }

    @Test
    fun forecastUsesLocalCurrentHourAndPreservesUnknowns() = runTest {
        val forecast = WeatherClient { url ->
            assertTrue(url.contains("timezone=auto&forecast_days=7"))
            assertFalse(url.contains("models="))
            """{
              "timezone":"America/New_York",
              "current":{"time":"2025-01-01T23:45","temperature_2m":-1.2,"weather_code":71},
              "hourly":{
                "time":["2025-01-01T22:00","2025-01-01T23:00","2025-01-02T00:00"],
                "temperature_2m":[-2,-1],
                "precipitation_probability":[80,null,0]
              },
              "daily":{"time":["2025-01-01","2025-01-02"],"temperature_2m_min":[-4]}
            }"""
        }.forecast(place)
        assertEquals("America/New_York", forecast.timezone)
        assertEquals("Tuyết / Mưa đá", forecast.description)
        assertNull(forecast.humidity)
        assertNull(forecast.wind)
        assertEquals(
            listOf(Hour("2025-01-01T23:00", -1.0, null), Hour("2025-01-02T00:00", null, 0)),
            forecast.hourly
        )
        assertEquals(listOf(Day("2025-01-01", -4.0, null, 80), Day("2025-01-02", null, null, 0)), forecast.daily)
        assertEquals(forecast, Json.decodeFromString<Forecast>(Json.encodeToString(Forecast.serializer(), forecast)))
    }

    @Test
    fun forecastLimitsRowsToOneDayOfHoursAndSevenDays() = runTest {
        val dates = (1..8).map { "2025-01-0$it" }
        val times = dates.take(2).flatMap { date ->
            (0..23).map { hour -> "${date}T${hour.toString().padStart(2, '0')}:00" }
        }
        val forecast = WeatherClient {
            """{"current":{"time":"2025-01-01T06:15","temperature_2m":25,"weather_code":0},
                "hourly":{"time":${Json.encodeToString(times)}},
                "daily":{"time":${Json.encodeToString(dates)},"precipitation_probability_max":[0]}}"""
        }.forecast(place)
        assertEquals(times.subList(6, 30), forecast.hourly.map { it.time })
        assertEquals(dates.take(7), forecast.daily.map { it.date })
    }

    @Test
    fun selectedModelKeepsPartiallyAvailableDailyRain() = runTest {
        var attempts = 0
        val report = WeatherClient { url ->
            attempts++
            assertTrue(url.endsWith("&models=icon_seamless"))
            """{"current":{"temperature_2m":25,"weather_code":0},
                "hourly":{"time":["2025-01-02T00:00"],"precipitation_probability":[50]},
                "daily":{"time":["2025-01-01","2025-01-02"],"precipitation_probability_max":[0,null]}}"""
        }.loadReport(place, 8, "icon_seamless")
        assertEquals(1, attempts)
        assertEquals(listOf(0, null), report.daily.rain)
    }

    @Test
    fun invalidCurrentConditionsFailInsteadOfOverwritingCachedForecast() = runTest {
        for (response in listOf("", "{}", """{"current":{"temperature_2m":null}}""")) {
            assertFailsWith<IllegalArgumentException> { WeatherClient { response }.forecast(place) }
        }
    }

    @Test
    fun unavailableModelFallsBackToAutomaticAndOnlyThenRequestsDailyRain() = runTest {
        for (failure in listOf(null, """{"current":{"temperature_2m":24,"weather_code":0},"daily":{"time":["bad"]}}""", """{"current":{"temperature_2m":24,"weather_code":null}}""")) {
            val requests = mutableListOf<String>()
            val report = WeatherClient { url ->
                requests.add(url)
                when (requests.size) {
                    1 -> failure ?: error("HTTP 400")
                    2 -> """{"current":{"temperature_2m":23,"weather_code":3},
                             "daily":{"time":["2025-01-01","2025-01-02"]}}"""
                    else -> """{"daily":{"precipitation_probability_max":[25,null]}}"""
                }
            }.loadReport(place, 18, "icon_seamless")
            assertEquals(3, requests.size)
            assertTrue(requests.first().endsWith("&models=icon_seamless"))
            assertFalse(requests[1].contains("models="))
            assertTrue(requests.last().contains("daily=precipitation_probability_max"))
            assertTrue(requests.all { it.contains("forecast_days=14") })
            assertEquals(23.0, report.current.temp)
            assertEquals(listOf(25, null), report.daily.rain)
        }
    }

    @Test
    fun optionalRainFailureKeepsForecastAndUnknownProbabilities() = runTest {
        val forecast = WeatherClient { url ->
            if (url.contains("current=")) {
                """{"timezone":"Bad/Zone","current":{"temperature_2m":24,"weather_code":3},
                     "daily":{"time":["2025-01-01"]}}"""
            } else error("HTTP 500")
        }.forecast(place)
        assertEquals("Asia/Ho_Chi_Minh", forecast.timezone)
        assertNull(forecast.daily.single().rain)
    }

    @Test
    fun cancellationDoesNotRetry() = runTest {
        var attempts = 0
        val client = WeatherClient { url ->
            assertTrue(url.contains("forecast_days=2"))
            attempts++
            throw CancellationException()
        }
        assertFailsWith<CancellationException> { client.loadReport(place, 1, "icon_seamless") }
        assertEquals(1, attempts)
    }
}
