package com.gggnet.gweather

internal enum class WidgetDestination(val viewId: Int, val action: String) {
    WEATHER(R.id.daily_open_weather, "com.gggnet.gweather.widget.OPEN_WEATHER"),
    CALENDAR(R.id.daily_open_calendar, "com.gggnet.gweather.widget.OPEN_CALENDAR");

    companion object {
        fun from(action: String?, fromHistory: Boolean): WidgetDestination? =
            if (fromHistory) null else entries.firstOrNull { it.action == action }
    }
}

// Use a separate event for each tap, including consecutive taps on the same half.
internal class WidgetOpen(val destination: WidgetDestination)
