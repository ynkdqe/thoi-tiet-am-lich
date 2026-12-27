package com.gggnet.gweather.dailywidget.data

import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException

fun interface AttendanceRepository { suspend fun fetch(): AttendanceData }
fun interface WorkTicketRepository { suspend fun fetch(): WorkTicketData }

internal class DailyRepositories(
    val attendance: AttendanceRepository,
    val tickets: WorkTicketRepository
) {
    suspend fun refresh(previous: DailyData, day: String, retryOnly: Boolean = false): DailyData {
        val errors = previous.errors.toMutableMap()
        suspend fun <T> load(key: String, cached: T?, fetch: suspend () -> T): T? {
            if (retryOnly && errors[key]?.let(::temporary) != true) return cached
            return try {
                fetch().also { errors.remove(key) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val code = when (e) {
                    is HttpException -> e.code()
                    is IOException -> 0
                    else -> -1
                }
                errors[key] = code
                cached.takeIf { temporary(code) }
            }
        }

        val today = previous.attendance.takeIf { previous.attendanceDay == day }
        val times = load("attendance", today) { attendance.fetch() }
        val tasks = load("tickets", previous.tickets) { tickets.fetch() }
        if (errors.values.any { it == 401 || it == 403 }) return DailyData(errors = errors)
        return DailyData(times, tasks, day, errors)
    }
}

internal fun temporary(code: Int) = code == 0 || code in 500..599 || code == 429

internal fun ndaError(code: Int): String = when (code) {
    400 -> "Kiểm tra tham số yêu cầu"
    401 -> "Kiểm tra môi trường, khóa và tài khoản được phép"
    403 -> "Nhờ quản trị viên kiểm tra quyền của tenant và tài khoản"
    404 -> "Kiểm tra môi trường, API và liên kết nhân viên"
    0 -> "Không kết nối được máy chủ"
    429 -> "Quá nhiều yêu cầu"
    in 500..599 -> "Máy chủ tạm thời gặp lỗi"
    -1 -> "Phản hồi không đúng định dạng JSON. Kiểm tra địa chỉ API NDA."
    else -> "Phản hồi không hợp lệ"
}
