package com.gggnet.gweather.dailywidget.data

import java.time.Instant
import java.time.ZoneId

private val vietnam = ZoneId.of("Asia/Ho_Chi_Minh")
internal fun attendanceDay(now: Instant = Instant.now()) = now.atZone(vietnam).toLocalDate().toString()

internal typealias Holiday = com.gggnet.gweather.shared.dashboard.Holiday
internal typealias Leave = com.gggnet.gweather.shared.dashboard.Leave
internal typealias AttendanceResponse = com.gggnet.gweather.shared.dashboard.AttendanceResponse
internal typealias PendingTicket = com.gggnet.gweather.shared.dashboard.PendingTicket
internal typealias TicketPage = com.gggnet.gweather.shared.dashboard.TicketPage
