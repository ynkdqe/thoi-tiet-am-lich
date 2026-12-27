package com.gggnet.gweather.shared.dashboard

import com.gggnet.gweather.shared.finance.parseGold
import com.gggnet.gweather.shared.lunar.lunar
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

// The Swift host passes bodies in memory. Only the display fields cross back to Swift.
object DashboardCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun air(body: String): String? = runCatching { json.encodeToString(parseAir(body)) }.getOrNull()

    fun fuel(body: String): String? = runCatching { json.encodeToString(parseFuel(body)) }.getOrNull()

    fun gold(body: String): String? = runCatching {
        json.encodeToString(parseGold(body))
    }.getOrNull()

    fun attendance(body: String, day: String): String? = runCatching {
        json.encodeToString(json.decodeFromString<AttendanceResponse>(body).display(day))
    }.getOrNull()

    fun tickets(body: String): String? = runCatching {
        json.encodeToString(json.decodeFromString<TicketPage>(body).display())
    }.getOrNull()

    fun week(today: String): String? = runCatching {
        val first = LocalDate.parse(today)
        buildJsonArray {
            repeat(7) { index ->
                val date = first.plus(index, DateTimeUnit.DAY)
                val moon = lunar(date)
                addJsonObject {
                    put("date", date.toString())
                    put("lunar", "${moon.day}/${moon.month}" + if (moon.isLeap) " nhuận" else "")
                }
            }
        }.toString()
    }.getOrNull()
}
