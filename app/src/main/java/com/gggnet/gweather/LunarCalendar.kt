package com.gggnet.gweather

import java.util.Calendar

data class LunarDateInfo(
    val day: Int,
    val month: Int,
    val year: Int,
    val isLeap: Boolean,
    val dayCanChi: String,
    val monthCanChi: String,
    val yearCanChi: String
) {
    fun shortSummary(): String {
        val leapText = if (isLeap) " nhuận" else ""
        val dStr = day.toString().padStart(2, '0')
        val mStr = month.toString().padStart(2, '0')
        return "Âm: $dStr/$mStr$leapText - Ngày $dayCanChi, $yearCanChi"
    }

    fun fullSummary(): String {
        val leapText = if (isLeap) " (Nhuận)" else ""
        return "Âm lịch: Ngày $day tháng $month$leapText • Ngày $dayCanChi • Tháng $monthCanChi • Năm $yearCanChi"
    }
}

object LunarCalendar {
    fun resolveSolarDateForLunar(
        lunarDay: Int,
        lunarMonth: Int,
        targetSolarYear: Int,
        lunarLeap: Boolean = false,
        timeZone: Double = 7.0
    ): Triple<Int, Int, Int>? = com.gggnet.gweather.shared.lunar.resolveSolarDateForLunar(
        lunarDay, lunarMonth, targetSolarYear, lunarLeap, timeZone
    )

    fun convertSolarToLunar(dd: Int, mm: Int, yy: Int, timeZone: Double = 7.0): LunarDateInfo {
        val date = com.gggnet.gweather.shared.lunar.convertSolarToLunar(dd, mm, yy, timeZone)
        return LunarDateInfo(
            date.day, date.month, date.year, date.isLeap,
            date.dayCanChi, date.monthCanChi, date.yearCanChi
        )
    }

    fun canChiOfDay(jd: Int): String = com.gggnet.gweather.shared.lunar.canChiOfDay(jd)

    fun canChiOfMonth(lunarYear: Int, lunarMonth: Int): String =
        com.gggnet.gweather.shared.lunar.canChiOfMonth(lunarYear, lunarMonth)

    fun canChiOfYear(lunarYear: Int): String = com.gggnet.gweather.shared.lunar.canChiOfYear(lunarYear)

    fun todayLunar(): LunarDateInfo {
        val cal = trueCalendar(AppTz.local())
        return convertSolarToLunar(
            dd = cal.get(Calendar.DAY_OF_MONTH),
            mm = cal.get(Calendar.MONTH) + 1,
            yy = cal.get(Calendar.YEAR),
            timeZone = 7.0
        )
    }

    fun formatVietnameseSolarDate(cal: Calendar = trueCalendar(AppTz.local())): String {
        val thu = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> "Ch\u1EE7 Nh\u1EADt"
            Calendar.MONDAY -> "Th\u1EE9 Hai"
            Calendar.TUESDAY -> "Th\u1EE9 Ba"
            Calendar.WEDNESDAY -> "Th\u1EE9 T\u01B0"
            Calendar.THURSDAY -> "Th\u1EE9 N\u0103m"
            Calendar.FRIDAY -> "Th\u1EE9 S\u00E1u"
            else -> "Th\u1EE9 B\u1EA3y"
        }
        val d = cal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
        val m = (cal.get(Calendar.MONTH) + 1).toString().padStart(2, '0')
        val y = cal.get(Calendar.YEAR)
        return "$thu • $d/$m/$y"
    }
}
