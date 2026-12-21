package com.mrwind.vn.dailywidget.data

import java.time.Instant
import java.time.ZoneId

private val vietnam = ZoneId.of("Asia/Ho_Chi_Minh")
internal fun attendanceDay(now: Instant = Instant.now()) = now.atZone(vietnam).toLocalDate().toString()

internal typealias Holiday = com.mrwind.shared.dashboard.Holiday
internal typealias Leave = com.mrwind.shared.dashboard.Leave
internal typealias AttendanceResponse = com.mrwind.shared.dashboard.AttendanceResponse
internal typealias PendingTicket = com.mrwind.shared.dashboard.PendingTicket
internal typealias TicketPage = com.mrwind.shared.dashboard.TicketPage
