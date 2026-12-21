package com.mrwind.vn.dailywidget.data

import kotlinx.serialization.Serializable

@Serializable
data class WeatherData(val temperatureC: Int, val city: String, val weatherCode: Int)

@Serializable
data class ExchangeRateData(val usd: Double?, val eur: Double?)

@Serializable
data class AttendanceData(val checkIn: String?, val checkOut: String?, val status: String, val late: Boolean)

@Serializable
data class WorkTicketData(val openCount: Int, val ticketId: String?, val title: String?)

@Serializable
data class DailyData(
    val attendance: AttendanceData? = null,
    val tickets: WorkTicketData? = null,
    val attendanceDay: String? = null,
    val stale: Set<String> = emptySet()
)

object Samples {
    val attendance = AttendanceData("08:25", null, "Đúng giờ", false)
    val tickets = WorkTicketData(3, "#104", "Tích hợp API")
}
