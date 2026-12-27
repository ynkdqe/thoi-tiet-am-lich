package com.gggnet.gweather.dailywidget.data

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
    Production("https://api.gggnda.tech/"),
    Dev("https://api-dev.anhnd.me/")
}

@Serializable
internal class NdaConfig(
    val environment: NdaEnvironment, val tenant: String, val username: String, val key: String,
    private val endpoint: String? = null
) {
    // Profiles saved before endpoint configuration only contain the environment.
    val baseUrl: String get() = if (environment == NdaEnvironment.Production &&
        endpoint == "https://admin.gggnda.tech/") environment.url else endpoint ?: environment.url

    init {
        require(tenant.isNotBlank() && username.isNotBlank())
        require(validKey(key))
        require(normalizeEndpoint(baseUrl) == baseUrl)
    }

    companion object {
        private val address = Regex(
            """(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}(?::[0-9]{1,5})?(?:/[a-z0-9_-][a-z0-9._~-]*)*/?""",
            RegexOption.IGNORE_CASE
        )

        fun normalizeEndpoint(input: String): String? {
            val text = input.trim()
            val hostAndPath = if (text.startsWith("https://", ignoreCase = true)) text.drop(8) else text
            if (!address.matches(hostAndPath)) return null
            return ("https://" + hostAndPath.trimEnd('/') + "/").toHttpUrlOrNull()?.toString()
        }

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
            .baseUrl(config.baseUrl)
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
