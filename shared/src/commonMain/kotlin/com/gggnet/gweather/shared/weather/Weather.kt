package com.gggnet.gweather.shared.weather

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Place(val name: String, val lat: Double, val lon: Double)

@Serializable
data class Forecast(
    val place: Place,
    val temp: Double,
    val description: String,
    val humidity: Int?,
    val wind: Double?,
    val timezone: String,
    val hourly: List<Hour>,
    val daily: List<Day>
)

@Serializable
data class Hour(val time: String, val temp: Double?, val rain: Int?)

@Serializable
data class Day(val date: String, val min: Double?, val max: Double?, val rain: Int?)

// Keep all source columns for Android's longer forecasts, widget and alert cache.
@Serializable
data class Report(
    val current: Current,
    val timezone: String = "",
    val hourly: Hourly = Hourly(),
    val daily: Daily = Daily()
)

@Serializable
data class Current(
    val time: String? = null,
    @SerialName("temperature_2m") val temp: Double? = null,
    @SerialName("weather_code") val code: Int? = null,
    @SerialName("relative_humidity_2m") val humidity: Int? = null,
    @SerialName("wind_speed_10m") val wind: Double? = null
)

@Serializable
data class Hourly(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m") val temp: List<Double?> = emptyList(),
    @SerialName("weather_code") val code: List<Int?> = emptyList(),
    @SerialName("precipitation_probability") val rain: List<Int?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    @SerialName("uv_index") val uv: List<Double?> = emptyList()
)

@Serializable
data class Daily(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m_min") val min: List<Double?> = emptyList(),
    @SerialName("temperature_2m_max") val max: List<Double?> = emptyList(),
    @SerialName("weather_code") val code: List<Int?> = emptyList(),
    @SerialName("precipitation_probability_max") val rain: List<Int?> = emptyList()
)

@Serializable
private data class DailyRain(val daily: Daily = Daily())

@Serializable
private data class SearchResponse(val results: List<SearchResult?> = emptyList())

@Serializable
private data class SearchResult(
    val name: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val admin2: String = "",
    val admin1: String = "",
    val country: String = ""
) {
    fun toPlace(): Place? {
        if (name.isBlank() || latitude == null || longitude == null) return null
        val parts = listOf(name, admin2, admin1).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val nation = country.trim().takeUnless { it in listOf("", "Việt Nam", "Vietnam") }
        return Place((parts + listOfNotNull(nation)).joinToString(", "), latitude, longitude)
    }
}

private val json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

// One engine for the app lifetime. Tests and Android inject their own transport.
private val http by lazy {
    HttpClient {
        install(HttpTimeout) { requestTimeoutMillis = 10_000 }
    }
}

class WeatherClient(private val get: suspend (String) -> String) {
    constructor() : this({ url ->
        val response = http.get(url)
        check(response.status.isSuccess()) { "Open-Meteo HTTP ${response.status.value}" }
        response.bodyAsText()
    })

    suspend fun search(query: String): List<Place> {
        if (query.isBlank()) return emptyList()
        val url = "https://geocoding-api.open-meteo.com/v1/search" +
            "?name=${query.trim().encodeURLParameter()}&count=8&language=vi&format=json"
        return json.decodeFromString<SearchResponse>(get(url)).results.mapNotNull { it?.toPlace() }
    }

    suspend fun forecast(place: Place): Forecast {
        val report = loadReport(place, 7, "")
        val current = report.current
        val zone = try {
            TimeZone.of(report.timezone)
        } catch (_: IllegalArgumentException) {
            TimeZone.of("Asia/Ho_Chi_Minh")
        }
        // Open-Meteo returns local ISO timestamps starting at midnight, even late at night.
        val now = current.time ?: Clock.System.now().toLocalDateTime(zone).toString()
        val slot = now.take(13) + ":00"
        val hours = with(report.hourly) {
            time.indices.asSequence().filter { time[it] >= slot }.take(24)
                .map { Hour(time[it], temp.getOrNull(it), rain.getOrNull(it)) }.toList()
        }
        val days = with(report.daily) {
            time.indices.take(7).map { Day(time[it], min.getOrNull(it), max.getOrNull(it), rain.getOrNull(it)) }
        }
        return Forecast(
            place, requireNotNull(current.temp), current.code?.let(::describeWeatherCode) ?: "—",
            current.humidity, current.wind, zone.id, hours, days
        )
    }

    suspend fun loadReport(place: Place, days: Int, modelId: String): Report {
        val base = "https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}"
        val options = "&timezone=auto&forecast_days=${days.coerceIn(2, 14)}"
        val url = base +
            "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,precipitation,uv_index" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            options

        val selected = if (modelId.isEmpty()) null else optional {
            json.decodeFromString<Report>(get("$url&models=${modelId.encodeURLParameter()}"))
                .also { candidate -> candidate.daily.time.forEach { LocalDate.parse(it) } }
                .takeIf { it.current.temp != null && it.current.code != null }
        }
        val report = selected ?: json.decodeFromString<Report>(get(url))
        val daily = report.daily
        if (daily.time.isEmpty() || daily.rain.any { it != null && it >= 0 }) return report

        // Preserve the Android fallback order. Only supplement a completely absent column.
        val maxima = mutableMapOf<String, Int>()
        report.hourly.time.forEachIndexed { index, time ->
            val rain = report.hourly.rain.getOrNull(index) ?: return@forEachIndexed
            val date = time.take(10)
            if (rain >= 0) maxima[date] = maxOf(maxima[date] ?: 0, rain)
        }
        val hourlyRain = daily.time.map { maxima[it] }
        val rain = if (hourlyRain.any { it != null }) hourlyRain else optional {
            val body = get("$base&daily=precipitation_probability_max$options")
            json.decodeFromString<DailyRain>(body).daily.rain
        } ?: return report
        return report.copy(daily = daily.copy(rain = rain))
    }

    private inline fun <T> optional(request: () -> T): T? = try {
        request()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}

fun describeWeatherCode(code: Int): String = when (code) {
    0 -> "Trời quang"
    1 -> "Ít mây"
    2 -> "Mây rải rác"
    3 -> "Nhiều mây"
    45, 48 -> "Có sương mù"
    51, 53, 55 -> "Mưa phùn"
    56, 57 -> "Mưa phùn lạnh"
    61, 63, 65 -> "Có mưa"
    66, 67 -> "Mưa lạnh"
    71, 73, 75, 77 -> "Tuyết / Mưa đá"
    80, 81, 82 -> "Mưa rào"
    85, 86 -> "Mưa rào tuyết"
    95 -> "Có dông"
    96, 99 -> "Dông kèm mưa đá"
    else -> "Thời tiết ổn định"
}
