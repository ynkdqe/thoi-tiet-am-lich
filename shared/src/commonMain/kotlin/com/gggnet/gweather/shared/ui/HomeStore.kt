package com.gggnet.gweather.shared.ui

import com.gggnet.gweather.shared.lunar.lunar
import com.gggnet.gweather.shared.weather.Forecast
import com.gggnet.gweather.shared.weather.Place
import kotlinx.datetime.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

data class HomeState(
    val today: LocalDate,
    val forecast: Forecast?,
    val loading: Boolean = false,
    val message: String? = null,
    val results: List<Place> = emptyList(),
    val updated: String? = null,
    val stale: Boolean = false,
    val canRefresh: Boolean = forecast != null
)

@Serializable
private data class SavedPlace(val place: Place, val forecast: Forecast? = null, val updatedAt: Long = 0)

// Mutations run on the UI dispatcher. A late response must not replace a newer selection.
internal class HomeStore(cache: String?) {
    private var saved = cache?.let {
        runCatching { Json.decodeFromString<SavedPlace>(it) }.getOrNull()
    }?.takeIf { it.forecast == null || it.forecast.place == it.place }
    private var generation = 0L
    val place get() = saved?.place

    fun begin(next: Place): Long {
        if (place != next) saved = SavedPlace(next)
        return ++generation
    }

    fun accept(request: Long, forecast: Forecast, now: Instant): Boolean {
        if (generation != request || forecast.place != place) return false
        saved = SavedPlace(forecast.place, forecast, now.epochSeconds)
        return true
    }

    fun encode(): String = Json.encodeToString(saved)

    fun state(now: Instant, zone: TimeZone): HomeState {
        val current = saved
        val stamp = current?.takeIf { it.forecast != null }?.updatedAt
        val updated = stamp?.let { Instant.fromEpochSeconds(it).toLocalDateTime(zone) }
        return HomeState(
            today = now.toLocalDateTime(zone).date,
            forecast = current?.forecast,
            updated = updated?.let { "${it.time.toString().take(5)} · ${it.dayOfMonth}/${it.monthNumber}" },
            stale = stamp != null && now.epochSeconds - stamp >= 7200
        )
    }

    fun widget(now: Instant, zone: TimeZone): String {
        val entry = saved ?: return ""
        val forecast = entry.forecast ?: return ""
        val today = now.toLocalDateTime(zone).date
        return buildJsonObject {
            put("version", 1)
            put("place", entry.place.name)
            put("temp", forecast.temp)
            put("description", forecast.description)
            put("updatedAt", entry.updatedAt)
            putJsonArray("days") {
                repeat(7) { offset ->
                    val date = today.plus(offset, DateTimeUnit.DAY)
                    val moon = lunar(date)
                    addJsonObject {
                        put("date", date.toString())
                        val leap = if (moon.isLeap) " nhuận" else ""
                        put("lunar", "${moon.day}/${moon.month}$leap · ${moon.yearCanChi}")
                    }
                }
            }
        }.toString()
    }
}
