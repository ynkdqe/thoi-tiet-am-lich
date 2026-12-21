package com.mrwind.vn.dailywidget.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.Serializable
import java.time.LocalTime

internal val vietnam = ZoneId.of("Asia/Ho_Chi_Minh")
internal fun attendanceDay(now: Instant = Instant.now()) = now.atZone(vietnam).toLocalDate().toString()
private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

@Serializable
internal class Holiday(val name: String? = null, val type: Int? = null) {
    fun label() = name?.trim()?.takeIf { it.isNotEmpty() } ?: when (type) {
        1 -> "Nghỉ cuối tuần"
        2 -> "Nghỉ lễ"
        3 -> "Ngày nghỉ công ty"
        4 -> "Nghỉ bù"
        else -> "Nghỉ theo lịch"
    }
}

@Serializable
internal class Leave(val dayPart: Int, val fromTime: String? = null, val toTime: String? = null) {
    fun label(): String {
        fun time(value: String?) = value?.let { runCatching { LocalTime.parse(it).format(clock) }.getOrNull() }
        val start = time(fromTime)
        val end = time(toTime)
        return when (dayPart) {
            0 -> "Nghỉ cả ngày"
            1 -> "Nghỉ buổi sáng"
            2 -> "Nghỉ buổi chiều"
            3 -> if (start != null && end != null) "Nghỉ $start–$end" else "Nghỉ theo giờ"
            else -> "Nghỉ đã duyệt"
        }
    }
}

@Serializable
internal class AttendanceResponse(
    val date: String,
    val timeZone: String = vietnam.id,
    val checkIn: String?,
    val checkOut: String?,
    val holiday: Holiday? = null,
    val approvedLeave: List<Leave> = emptyList(),
    val isLate: Boolean? = null,
    val isAbsent: Boolean? = null,
    val isMissing: Boolean? = null
) {
    fun display(day: String): AttendanceData {
        require(date == day)
        val zone = ZoneId.of(timeZone)
        fun local(value: String?) = value?.let { Instant.parse(it).atZone(zone).format(clock) }
        val parts = approvedLeave.map { it.dayPart }.toSet()
        val fullDay = 0 in parts || (1 in parts && 2 in parts)
        val detail = when {
            holiday != null -> holiday.label()
            fullDay -> "Nghỉ cả ngày"
            approvedLeave.size > 1 -> "Nghỉ nhiều khung giờ"
            else -> approvedLeave.firstOrNull()?.label()
        }
        val status = when {
            holiday != null -> "Ngày nghỉ"
            fullDay -> "Nghỉ phép"
            isAbsent == true -> "Vắng mặt"
            isLate == true -> "Đi muộn"
            isMissing == true -> "Thiếu lượt"
            approvedLeave.isNotEmpty() -> "Nghỉ phép"
            isLate == false && checkIn != null -> "Đúng giờ"
            else -> ""
        }
        val warning = status in setOf("Vắng mặt", "Đi muộn", "Thiếu lượt")
        return AttendanceData(local(checkIn), local(checkOut), status, warning, detail)
    }
}

@Serializable
internal class PendingTicket(val id: Long, val code: String? = null, val title: String? = null)

@Serializable
internal class TicketPage(val totalCount: Long, val items: List<PendingTicket>) {
    fun display(): WorkTicketData {
        require(totalCount >= 0)
        val first = items.firstOrNull()?.takeIf { totalCount > 0 }
        val code = first?.let { it.code?.trim()?.takeIf(String::isNotEmpty) ?: "#${it.id}" }
        return WorkTicketData(totalCount, code, first?.title?.trim()?.take(120))
    }
}
