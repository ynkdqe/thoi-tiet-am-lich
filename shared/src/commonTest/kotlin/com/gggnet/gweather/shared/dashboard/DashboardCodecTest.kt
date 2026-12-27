package com.gggnet.gweather.shared.dashboard

import kotlin.test.*
import kotlinx.serialization.json.*

class DashboardCodecTest {
    @Test fun readsOnlyDisplayFieldsAcrossMidnight() {
        val raw = """{"date":"2026-12-21","employeeId":999,"checkIn":"2026-12-21T16:00:00Z","checkOut":"2026-12-21T17:30:00Z","isLate":false}"""
        val result = assertNotNull(DashboardCodec.attendance(raw, "2026-12-21"))
        assertFalse(result.contains("employeeId"))
        assertTrue(result.contains("23:00") && result.contains("00:30"))
        assertNull(DashboardCodec.attendance(raw, "2026-12-22"))
    }

    @Test fun ticketsGoldAndOfflineCalendar() {
        val tickets = assertNotNull(DashboardCodec.tickets("""{"totalCount":9,"items":[{"id":2,"title":"Kiểm thử"}]}"""))
        assertTrue(tickets.contains("#2") && tickets.contains("\"openCount\":9"))
        assertNull(DashboardCodec.tickets("""{"items":[]}"""))
        assertNull(DashboardCodec.gold("{}"))
        val week = Json.parseToJsonElement(assertNotNull(DashboardCodec.week("2023-03-21"))).jsonArray
        assertEquals(7, week.size)
        assertEquals("1/2 nhuận", week[1].jsonObject["lunar"]?.jsonPrimitive?.content)
        assertTrue(assertNotNull(DashboardCodec.week("2024-02-09")).contains("\"lunar\":\"1/1\""))
    }
}
