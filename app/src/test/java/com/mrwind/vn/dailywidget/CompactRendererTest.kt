package com.mrwind.vn.dailywidget

import com.mrwind.vn.dailywidget.data.*
import org.junit.Assert.*
import org.junit.Test

class CompactRendererTest {
    @Test fun fixedPagesAndCountOnly() {
        assertEquals("DATE WEATHER GOLD RATES WORK COUNT", SmallPage.entries.joinToString(" ") { it.name })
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
