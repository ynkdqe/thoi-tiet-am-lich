package com.mrwind.vn.dailywidget.data

import kotlinx.coroutines.CancellationException

fun interface AttendanceRepository { suspend fun fetch(): AttendanceData }
fun interface WorkTicketRepository { suspend fun fetch(): WorkTicketData }

internal class DailyRepositories(
    val attendance: AttendanceRepository,
    val tickets: WorkTicketRepository
) {
    suspend fun refresh(previous: DailyData, day: String): DailyData {
        val stale = mutableSetOf<String>()
        suspend fun <T> load(key: String, cached: T?, fetch: suspend () -> T): T? {
            return try {
                fetch()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                stale.add(key)
                cached
            }
        }

        val today = previous.attendance.takeIf { previous.attendanceDay == day }
        return DailyData(
            attendance = load("attendance", today) { attendance.fetch().also { require(it.status.isNotBlank()) } },
            tickets = load("tickets", previous.tickets) { tickets.fetch().also { require(it.openCount >= 0) } },
            attendanceDay = day,
            stale = stale
        )
    }
}

internal object MockRepositories {
    val attendance = AttendanceRepository { Samples.attendance }
    val tickets = WorkTicketRepository { Samples.tickets }
}

internal val dailyRepositories = DailyRepositories(
    attendance = MockRepositories.attendance,
    tickets = MockRepositories.tickets
)
