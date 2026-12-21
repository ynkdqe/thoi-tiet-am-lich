package com.mrwind.vn.dailywidget.data

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import okhttp3.OkHttpClient
import kotlinx.serialization.Serializable
import java.util.concurrent.TimeUnit

interface WeatherService {
    @GET("weather/current")
    suspend fun current(): WeatherData
}

interface ExchangeRateService {
    @GET("rates/latest")
    suspend fun latest(): ExchangeRateData
}

internal interface AttendanceService {
    @GET("api/widgets/attendance")
    suspend fun today(
        @Header("X-Api-Key") key: String,
        @Query("tenant") tenant: String,
        @Query("username") username: String,
        @Query("date") day: String
    ): AttendanceResponse
}

internal interface WorkTicketService {
    @GET("api/widgets/tickets/pending?skipCount=0&maxResultCount=20")
    suspend fun pending(
        @Header("X-Api-Key") key: String,
        @Query("tenant") tenant: String,
        @Query("username") username: String
    ): TicketPage
}

internal val dailyJson = Json { ignoreUnknownKeys = true }

internal enum class NdaEnvironment(val url: String) {
    Production("https://api.anhnd.me/"),
    Dev("https://api-dev.anhnd.me/")
}

@Serializable
internal class NdaConfig(val environment: NdaEnvironment, val tenant: String, val username: String, val key: String) {
    init {
        require(tenant.isNotBlank() && username.isNotBlank())
        require(validKey(key))
    }

    companion object {
        fun validKey(value: String) = value.length in 32..512 && value.all { it in ' '..'~' } && value == value.trim()
    }
}

internal object InternalApis {
    val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    fun repositories(config: NdaConfig, day: String, http: OkHttpClient = client): DailyRepositories {
        val api = Retrofit.Builder()
            .baseUrl(config.environment.url)
            .client(http)
            .addConverterFactory(dailyJson.asConverterFactory("application/json".toMediaType()))
            .build()
        val attendance = api.create(AttendanceService::class.java)
        val tickets = api.create(WorkTicketService::class.java)
        return with(config) {
            DailyRepositories(
                AttendanceRepository { attendance.today(key, tenant, username, day).display(day) },
                WorkTicketRepository { tickets.pending(key, tenant, username).display() }
            )
        }
    }
}
