package com.mrwind.vn.dailywidget.data

import kotlinx.serialization.Serializable

@Serializable
data class WeatherData(val temperatureC: Int, val city: String, val weatherCode: Int)

@Serializable
data class ExchangeRateData(val usd: Double?, val eur: Double?)

@Serializable
data class AttendanceData(
    val checkIn: String?,
    val checkOut: String?,
    val status: String,
    val late: Boolean,
    val detail: String? = null
) {
    val hasHours get() = checkIn != null || checkOut != null
}

@Serializable
data class WorkTicketData(val openCount: Long, val ticketId: String?, val title: String?)

@Serializable
data class DailyData(
    val attendance: AttendanceData? = null,
    val tickets: WorkTicketData? = null,
    val attendanceDay: String? = null,
    val errors: Map<String, Int> = emptyMap()
) {
    val stale get() = errors.keys
}
