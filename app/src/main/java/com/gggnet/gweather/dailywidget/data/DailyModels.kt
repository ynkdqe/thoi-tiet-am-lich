package com.gggnet.gweather.dailywidget.data

import kotlinx.serialization.Serializable

@Serializable
data class WeatherData(val temperatureC: Int, val city: String, val weatherCode: Int)

@Serializable
data class ExchangeRateData(val usd: Double?, val eur: Double?)

typealias AttendanceData = com.gggnet.gweather.shared.dashboard.AttendanceData
typealias WorkTicketData = com.gggnet.gweather.shared.dashboard.WorkTicketData

@Serializable
data class DailyData(
    val attendance: AttendanceData? = null,
    val tickets: WorkTicketData? = null,
    val attendanceDay: String? = null,
    val errors: Map<String, Int> = emptyMap()
) {
    val stale get() = errors.keys
}
