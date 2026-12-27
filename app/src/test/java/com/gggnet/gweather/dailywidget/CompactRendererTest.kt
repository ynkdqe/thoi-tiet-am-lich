package com.gggnet.gweather.dailywidget

import com.gggnet.gweather.dailywidget.data.*
import org.junit.Assert.*
import org.junit.Test

class CompactRendererTest {
    @Test fun airPaletteTracksUsAqi() {
        val expected = listOf(AirStyle.GOOD, AirStyle.MODERATE, AirStyle.SENSITIVE,
            AirStyle.UNHEALTHY, AirStyle.VERY_UNHEALTHY, AirStyle.HAZARDOUS)
        listOf(50, 82, 101, 151, 201, 301).forEachIndexed { index, value ->
            val reading = com.gggnet.gweather.shared.dashboard.parseAir("""{"current":{"us_aqi":$value}}""")
            assertEquals(expected[index], AirStyle.forBand(reading.band))
            assertTrue(reading.advice.isNotBlank())
        }
        assertEquals(AirStyle.UNKNOWN, AirStyle.forBand(null))
        assertEquals(AirStyle.UNKNOWN, AirStyle.forBand(99))
        assertEquals(6, expected.map { it.background }.distinct().size)
        assertEquals(6, expected.map { it.accent }.distinct().size)
    }

    @Test fun fixedPagesAndCountOnly() {
        assertEquals("DATE WEATHER AIR GOLD RATES FUEL WORK COUNT COMMUTE", SmallPage.entries.joinToString(" ") { it.name })
        for (count in listOf(0L, 127L)) {
            val data = DailyData(tickets = WorkTicketData(count, "PRIVATE", "Secret"))
            assertEquals(SmallCard("Ticket", count.toString(), "Cần xử lý"),
                workCard(SmallPage.COUNT, data, "today", "missing"))
        }
        assertEquals("—", workCard(SmallPage.COUNT, DailyData(), "today", "missing").value)
    }

    @Test fun punchesExpireAndLateStatusIsShown() {
        val data = DailyData(AttendanceData("09:12", null, "Đi muộn", true), attendanceDay = "today")
        val card = workCard(SmallPage.WORK, data, "today", "missing")
        assertTrue(card.late)
        assertEquals("09:12 – --:--", card.value)
        assertEquals("—", workCard(SmallPage.WORK, data, "tomorrow", "missing").value)
    }
}
