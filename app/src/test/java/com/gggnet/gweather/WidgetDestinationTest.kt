package com.gggnet.gweather

import org.junit.Assert.*
import org.junit.Test

class WidgetDestinationTest {
    @Test fun halvesHaveSeparateViewAndPendingIntentIdentities() {
        val weather = WidgetDestination.WEATHER
        val calendar = WidgetDestination.CALENDAR
        assertEquals(R.id.daily_open_weather, weather.viewId)
        assertEquals(R.id.daily_open_calendar, calendar.viewId)
        assertNotEquals(weather.action, calendar.action)
        for (target in WidgetDestination.entries) {
            assertEquals(target, WidgetDestination.from(target.action, false))
            assertNull(WidgetDestination.from(target.action, true))
        }
    }

    @Test fun normalLaunchDoesNotOverrideSelectedTab() {
        assertNull(WidgetDestination.from(null, false))
        assertNull(WidgetDestination.from("android.intent.action.MAIN", false))
    }
}
