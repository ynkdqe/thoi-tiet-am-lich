package com.mrwind.vn.dailywidget.data

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.HeaderMap

interface WeatherService {
    @GET("weather/current")
    suspend fun current(): WeatherData
}

interface ExchangeRateService {
    @GET("rates/latest")
    suspend fun latest(): ExchangeRateData
}

interface AttendanceService {
    @GET("attendance/today")
    suspend fun today(@HeaderMap headers: Map<String, String>): AttendanceData
}

interface WorkTicketService {
    @GET("tickets/summary")
    suspend fun summary(@HeaderMap headers: Map<String, String>): WorkTicketData
}

internal val dailyJson = Json { ignoreUnknownKeys = true }

internal object InternalApis {
    // BASE_URL riêng cho từng hệ thống. Thay bằng địa chỉ HTTPS kết thúc bằng /.
    const val ATTENDANCE_BASE_URL = "https://attendance.invalid/"
    const val TICKETS_BASE_URL = "https://tickets.invalid/"

    fun client(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .addConverterFactory(dailyJson.asConverterFactory("application/json".toMediaType()))
        .build()

    // Authorization Header / API Key lấy từ phiên đăng nhập khi gọi, không lưu trong widget.
    fun attendance(token: () -> String): AttendanceRepository {
        val api = client(ATTENDANCE_BASE_URL).create(AttendanceService::class.java)
        return AttendanceRepository { api.today(mapOf("Authorization" to "Bearer ${token()}")) }
    }

    fun tickets(apiKey: () -> String): WorkTicketRepository {
        val api = client(TICKETS_BASE_URL).create(WorkTicketService::class.java)
        return WorkTicketRepository { api.summary(mapOf("X-API-Key" to apiKey())) }
    }
}
