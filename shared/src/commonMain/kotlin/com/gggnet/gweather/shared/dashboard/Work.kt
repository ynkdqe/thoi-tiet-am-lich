package com.gggnet.gweather.shared.dashboard

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable

private fun LocalTime.hhmm() = toString().take(5)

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
data class TicketSummary(val ticketId: String, val title: String?)

@Serializable
data class WorkTicketData(
    val openCount: Long,
    val ticketId: String?,
    val title: String?,
    val more: List<TicketSummary> = emptyList()
) {
    val rows: List<TicketSummary> get() = if (openCount > 0 && ticketId != null) {
        listOf(TicketSummary(ticketId, title)) + more
    } else emptyList()
}

@Serializable
class Holiday(val name: String? = null, val type: Int? = null) {
    fun label() = name?.trim()?.takeIf { it.isNotEmpty() } ?: when (type) {
        1 -> "Nghỉ cuối tuần"
        2 -> "Nghỉ lễ"
        3 -> "Ngày nghỉ công ty"
        4 -> "Nghỉ bù"
        else -> "Nghỉ theo lịch"
    }
}

@Serializable
class Leave(val dayPart: Int, val fromTime: String? = null, val toTime: String? = null) {
    fun label(): String {
        fun time(value: String?) = value?.let { runCatching { LocalTime.parse(it).hhmm() }.getOrNull() }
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
class AttendanceResponse(
    val date: String,
    val timeZone: String = "Asia/Ho_Chi_Minh",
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
        val zone = TimeZone.of(timeZone)
        fun local(value: String?) = value?.let { Instant.parse(it).toLocalDateTime(zone).time.hhmm() }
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
class PendingTicket(val id: Long, val code: String? = null, val title: String? = null)

@Serializable
class TicketPage(val totalCount: Long, val items: List<PendingTicket>) {
    fun display(): WorkTicketData {
        require(totalCount >= 0)
        val rows = items.take(totalCount.coerceAtMost(20).toInt()).map {
            val code = it.code?.trim()?.takeIf(String::isNotEmpty) ?: "#${it.id}"
            TicketSummary(code, it.title?.trim()?.takeIf(String::isNotEmpty))
        }
        val first = rows.firstOrNull()
        return WorkTicketData(totalCount, first?.ticketId, first?.title, rows.drop(1))
    }
}
