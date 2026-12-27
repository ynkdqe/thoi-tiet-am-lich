package com.gggnet.gweather.dailywidget

import com.gggnet.gweather.dailywidget.data.*
import com.gggnet.gweather.shared.finance.MarketBoard
import com.gggnet.gweather.shared.finance.Quote
import com.gggnet.gweather.WeatherCache
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class DailyRepositoriesTest {
    private val day = "2026-12-21"
    private val dailyRepositories = DailyRepositories(
        AttendanceRepository { AttendanceData("08:25", null, "Đúng giờ", false) },
        WorkTicketRepository { WorkTicketData(3, "#104", "Tích hợp API") }
    )
    private val offline = DailyRepositories(
        AttendanceRepository { throw IOException() },
        WorkTicketRepository { throw IOException() }
    )

    @Test fun samplesSurviveCacheRoundTrip() = runBlocking {
        val result = dailyRepositories.refresh(DailyData(), day)
        assertEquals(AttendanceData("08:25", null, "Đúng giờ", false), result.attendance)
        assertEquals(WorkTicketData(3, "#104", "Tích hợp API"), result.tickets)
        assertEquals(result, dailyJson.decodeFromString<DailyData>(dailyJson.encodeToString(result)))
    }

    @Test fun offlineUsesOnlySameDayAttendance() = runBlocking {
        val saved = dailyRepositories.refresh(DailyData(), day)
        val sameDay = offline.refresh(saved, day)
        assertEquals(saved.attendance, sameDay.attendance)
        assertEquals(2, sameDay.stale.size)
        val next = offline.refresh(saved, "2026-12-22")
        assertNull(next.attendance)
        assertEquals(saved.tickets, next.tickets)
        assertNull(offline.refresh(DailyData(), day).tickets)
    }

    @Test fun oldMocksAreIgnoredWhenRestoringInternalData() {
        val old = """{"weather":{"temperatureC":24},"rates":{"usd":25450},"tickets":{"openCount":3,"ticketId":"#104","title":"API"}}"""
        val restored = dailyJson.decodeFromString<DailyData>(old)
        assertEquals(3L, restored.tickets?.openCount)
        assertFalse(dailyJson.encodeToString(restored).contains("25450"))
    }

    @Test fun widgetUsesSelectedPlaceAndWaitsForNewForecast() {
        val place = WeatherCache(locationName = "Thành phố thử, Vùng thử")
        assertNull(place.forDailyWidget())
        val saved = place.copy(currentTemp = "-2°C", weatherCode = 3, lastUpdated = 10)
        assertEquals(WeatherData(-2, "Thành phố thử", 3), saved.forDailyWidget())
    }

    @Test fun worldGoldKeepsUsdPerOunceAndMissingPrices() {
        val sjc = Quote("Miếng SJC", 131_500_000.0, 135_500_000.0)
        val world = Quote("XAU/USD", 3650.82, 3651.0)
        val board = MarketBoard("10:00", listOf(sjc, world))
        assertEquals("3.650,82", worldGold(board)?.buy)
        assertEquals("3.651,00", worldGold(board)?.sell)
        assertEquals("131,50", sjcGold(board)?.buy)
        assertEquals("—", worldGold(MarketBoard("10:00", listOf(world.copy(sell = null))))?.sell)
        assertNull(worldGold(MarketBoard("10:00", listOf(sjc))))
        assertNull(worldGold(null))
    }

    @Test fun pricesUseSellingRatesAndOnlyDomesticSjcBars() {
        val rates = MarketBoard("10:00", listOf(Quote("EUR", 25.0, null), Quote("USD", 23.0, 26.0)))
        assertEquals(ExchangeRateData(26.0, null), sellingRates(rates))
        val ring = Quote("Nhẫn SJC", 98_000_000.0, 99_000_000.0)
        assertNull(sjcGold(MarketBoard("10:00", listOf(ring))))
        val bars = Quote("Miếng SJC", 99_500_000.0, 101_000_000.0)
        val gold = sjcGold(MarketBoard("10:00", listOf(ring, bars)))
        assertEquals("99,50", gold?.buy)
        assertEquals("101,00", gold?.sell)
        assertNull(sellingRates(null))
    }
}
