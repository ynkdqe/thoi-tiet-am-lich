package com.gggnet.gweather.shared.dashboard

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import kotlin.math.roundToInt

@Serializable
data class TripSummary(
    val title: String, val duration: String, val distance: String,
    val arrival: String, val delay: String, val stamp: Long, val validUntil: Long
)

private val clockPattern = Regex("""([01]\d|2[0-3]):[0-5]\d""")
private fun minutes(text: String): Int {
    require(clockPattern.matches(text))
    return text.take(2).toInt() * 60 + text.takeLast(2).toInt()
}

// Pick the closest scheduled departure on the 24-hour clock, including night shifts.
internal fun returning(now: Int, start: String, end: String): Boolean {
    val span = (minutes(end) - minutes(start) + 1440) % 1440
    require(span != 0)
    val elapsed = (now - minutes(start) + 1440) % 1440
    return elapsed * 2 in span until (span + 1440)
}

private fun point(lat: Double, lon: Double): String {
    require(lat in -90.0..90.0 && lon in -180.0..180.0)
    return "$lat,$lon"
}

internal fun coordinates(text: String): String? {
    val parts = text.split(',')
    if (parts.size != 2) return null
    val lat = parts.first().trim().toDoubleOrNull() ?: return null
    val lon = parts.last().trim().toDoubleOrNull() ?: return null
    return point(lat, lon)
}

private class TripFailure(val reason: String) : Exception()

internal suspend fun calculateTrip(
    home: String, office: String, start: String, end: String, bike: Boolean,
    now: Instant, zone: TimeZone, fetch: suspend (String) -> String
): TripSummary {
    fun minute(at: Instant) = at.toLocalDateTime(zone).time.let { it.hour * 60 + it.minute }
    val local = minute(now)
    val back = returning(local, start, end)
    suspend fun locate(text: String): String {
        coordinates(text)?.let { return it }
        require(text.length in 2..250)
        val json = fetch("search/2/geocode/" + text.encodeURLPathPart() + ".json?countrySet=VN&limit=1")
        val pos = Json.parseToJsonElement(json).jsonObject["results"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("position")?.jsonObject ?: throw TripFailure("Không tìm thấy địa chỉ")
        return point(pos.getValue("lat").jsonPrimitive.double, pos.getValue("lon").jsonPrimitive.double)
    }
    val a = locate(home)
    val b = locate(office)
    if (a == b) throw TripFailure("Hai điểm trùng nhau")
    val path = if (back) "$b:$a" else "$a:$b"
    val mode = if (bike) "motorcycle" else "car"
    val body = fetch("routing/1/calculateRoute/$path/json?traffic=true&departAt=now&routeRepresentation=summaryOnly&travelMode=$mode")
    val summary = Json.parseToJsonElement(body).jsonObject["routes"]?.jsonArray?.firstOrNull()
        ?.jsonObject?.get("summary")?.jsonObject ?: throw TripFailure("Không tìm thấy đường đi")
    val seconds = summary.getValue("travelTimeInSeconds").jsonPrimitive.int
    val meters = summary.getValue("lengthInMeters").jsonPrimitive.int
    val delay = summary["trafficDelayInSeconds"]?.jsonPrimitive?.intOrNull
    require(seconds in 1..86400 && meters > 0 && (delay == null || delay in 0..seconds))
    val tenths = (meters / 100.0).roundToInt()
    val eta = Instant.fromEpochSeconds(now.epochSeconds + seconds).toLocalDateTime(zone).time
    val untilSwitch = (1..30).firstOrNull { returning((local + it) % 1440, start, end) != back }
    val expires = if (untilSwitch == null) now.epochSeconds + 1800 else now.epochSeconds / 60 * 60 + untilSwitch * 60
    return TripSummary(if (back) "Về nhà" else "Đi làm", ((seconds + 59) / 60).toString() + " phút",
        if (meters < 1000) "$meters m" else (tenths / 10).toString() + "," + tenths % 10 + " km",
        eta.toString().take(5), when {
            delay == null -> ""
            delay == 0 -> "Không trễ"
            else -> "+" + ((delay + 59) / 60) + " phút"
        }, now.epochSeconds, expires)
}

object CommuteClient {
    private val client by lazy {
        HttpClient {
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = 8000 }
        }
    }

    fun valid(home: String, office: String, start: String, end: String): Boolean = runCatching {
        val from = coordinates(home)
        val to = coordinates(office)
        home.length in 2..250 && office.length in 2..250 && home != office &&
            minutes(start) != minutes(end) && (from == null || from != to)
    }.getOrDefault(false)

    fun goingHome(start: String, end: String): Boolean = runCatching {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time
        returning(now.hour * 60 + now.minute, start, end)
    }.getOrDefault(false)

    // Swift and Android receive only display fields or a sanitized message, never a raw HTTP error.
    suspend fun load(home: String, office: String, start: String, end: String, key: String, bike: Boolean): String {
        return try {
            val result = calculateTrip(home, office, start, end, bike, Clock.System.now(), TimeZone.currentSystemDefault()) { path ->
                val response = client.get("https://api.tomtom.com/$path") { parameter("key", key) }
                when (response.status.value) {
                    200 -> response.bodyAsText()
                    401, 403 -> throw TripFailure("Kiểm tra key và quyền TomTom")
                    429 -> throw TripFailure("Hết hạn mức TomTom")
                    400, 404 -> throw TripFailure("Kiểm tra địa chỉ và tuyến đường")
                    else -> throw TripFailure("TomTom chưa phản hồi")
                }
            }
            Json.encodeToString(result)
        } catch (e: CancellationException) { throw e }
        catch (e: TripFailure) { e.reason }
        catch (_: Exception) { "Không cập nhật được tuyến đường" }
    }
}
