package com.gggnet.gweather

import org.junit.Assert.*
import org.junit.Test

class CalendarAndLocationTest {
    @Test fun regularAndLeapHolidayAreDistinct() {
        val regular = HolidayDefinition("1", "Ngày lễ", 1, 2, HolidayCalendarType.LUNAR)
        assertEquals(listOf(Triple(20, 2, 2023)), BirthdayHelper.resolveAllSolarDatesForHoliday(regular, 2023))
        assertEquals(listOf(Triple(22, 3, 2023)),
            BirthdayHelper.resolveAllSolarDatesForHoliday(regular.copy(isLunarLeapMonth = true), 2023))
        assertEquals(listOf(Triple(1, 1, 2026), Triple(21, 12, 2026)),
            BirthdayHelper.resolveAllSolarDatesForHoliday(regular.copy(day = 13, month = 11), 2026))
    }

    @Test fun oldWeatherCannotOverwriteNewSelection() {
        val gate = WeatherSelection()
        val old = gate.current()
        var name = "A"
        gate.change { name = "B" }
        assertFalse(gate.publish(old) { name = "A" })
        assertEquals("B", name)
        assertTrue(gate.publish(gate.current()) { name = "B updated" })
        assertEquals("B updated", name)
    }
}
