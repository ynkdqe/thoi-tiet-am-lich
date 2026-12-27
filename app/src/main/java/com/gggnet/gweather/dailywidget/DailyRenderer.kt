package com.gggnet.gweather.dailywidget

import com.gggnet.gweather.shared.dashboard.airAdvice
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import com.gggnet.gweather.AppTz
import com.gggnet.gweather.LunarCalendar
import com.gggnet.gweather.R
import com.gggnet.gweather.StyleRenderer
import com.gggnet.gweather.WidgetSnapshot
import com.gggnet.gweather.AppPrefs
import com.gggnet.gweather.Market
import com.gggnet.gweather.dailywidget.data.DailyData
import com.gggnet.gweather.dailywidget.data.attendanceDay
import com.gggnet.gweather.dailywidget.data.forDailyWidget
import com.gggnet.gweather.dailywidget.data.sellingRates
import com.gggnet.gweather.dailywidget.data.sjcGold
import com.gggnet.gweather.dailywidget.data.worldGold
import com.gggnet.gweather.trueCalendar
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

internal fun dailyDate(): LocalDate {
    val now = trueCalendar(AppTz.local())
    return LocalDate.of(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
}

internal fun lunarLabel(context: Context, date: LocalDate): String {
    val lunar = LunarCalendar.convertSolarToLunar(date.dayOfMonth, date.monthValue, date.year)
    val month = lunar.month.toString() + if (lunar.isLeap) " nhuận" else ""
    return context.getString(R.string.daily_lunar, lunar.day.toString(), month)
}

object DailyRenderer : StyleRenderer {
    override val layoutRes = R.layout.widget_daily

    override fun build(context: Context) = build(context, SlideSettings.read(context))

    internal fun build(context: Context, settings: SlideSettings, clicks: PageClicks? = null): RemoteViews =
        RemoteViews(context.packageName, layoutRes).also { display(context, it, settings, clicks) }

    override fun bind(context: Context, views: RemoteViews, d: WidgetSnapshot) {
        display(context, views, SlideSettings.read(context))
    }

    internal fun dots(context: Context, color: Int, count: Int, selected: Int): Bitmap {
        val density = context.resources.displayMetrics.density
        val bitmap = Bitmap.createBitmap((64 * density).toInt(), (6 * density).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(density, density)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = context.getColor(color) }
        val step = if (count > 6) 7f else 9f
        var x = (64f - 14f - (count - 1) * step) / 2
        repeat(count) { i ->
            val width = if (i == selected) 14f else step - 3f
            paint.alpha = if (i == selected) 255 else 90
            canvas.drawRoundRect(x, 0f, x + width, 6f, 3f, 3f, paint)
            x += width + 3
        }
        return bitmap
    }

    internal fun flipper(seconds: Int) = when (seconds) {
        5 -> R.layout.daily_flip_5
        10 -> R.layout.daily_flip_10
        15 -> R.layout.daily_flip_15
        30 -> R.layout.daily_flip_30
        else -> R.layout.daily_flip_0
    }

    private fun display(context: Context, views: RemoteViews, settings: SlideSettings, clicks: PageClicks? = null) = with(views) {
        val today = dailyDate()
        val snapshot = runCatching { NdaStore.read(context) }.getOrNull()
        val data = snapshot?.data ?: DailyData()
        fun missing(source: String) = when {
            snapshot == null -> "Kiểm tra cài đặt GWeather"
            snapshot.config == null -> "Cấu hình GWeather trong Cài đặt"
            data.errors.values.any { it == 401 || it == 403 } -> "Kiểm tra quyền truy cập"
            source in data.errors -> "Chưa cập nhật được"
            else -> "Chưa có dữ liệu"
        }
        val unknown = context.getString(R.string.daily_unavailable)
        fun label(text: String, stale: Boolean): String =
            if (stale) context.getString(R.string.daily_cached, text) else text
        val cache = AppPrefs.getWeather(context)
        val weather = cache.forDailyWidget()
        val staleWeather = System.currentTimeMillis() - cache.lastUpdated >= 2 * 60 * 60_000L
        setTextViewText(R.id.daily_date, today.format(DateTimeFormatter.ofPattern("dd/MM", Locale.US)))
        setTextViewText(R.id.daily_lunar, lunarLabel(context, today))
        setTextViewText(R.id.daily_temp, weather?.let { "${it.temperatureC}°C" } ?: "—°C")
        setTextViewText(R.id.daily_city, label(weather?.city ?: unknown, weather != null && staleWeather))
        val partlyCloudy = weather?.weatherCode == 1 || weather?.weatherCode == 2
        setViewVisibility(R.id.daily_weather_icon, if (partlyCloudy) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.daily_weather_outline, if (partlyCloudy) View.GONE else View.VISIBLE)
        setImageViewResource(R.id.daily_weather_outline, when (weather?.weatherCode) {
            0 -> R.drawable.ic_w_sun
            3, 45, 48, null -> R.drawable.ic_w_cloud
            else -> R.drawable.ic_w_rain
        })
        setInt(R.id.daily_weather_outline, "setColorFilter", when (weather?.weatherCode) {
            0 -> 0xFFF6B32E.toInt()
            else -> context.getColor(R.color.daily_blue_accent)
        })

        val tickets = data.tickets
        val rows = tickets?.rows.orEmpty()
        val pages = settings.pages(rows.size).let { all ->
            if (CommuteStore.enabled(context) || all.size == 1) all else all.filterNot { it.slide == Slide.COMMUTE }
        }
        val layout = flipper(if (pages.size == 1) 0 else settings.seconds)
        val carousel = RemoteViews(context.packageName, layout)
        carousel.removeAllViews(R.id.daily_flipper)
        pages.forEachIndexed { index, page ->
            val card = RemoteViews(context.packageName, page.slide.layout)
            with(card) {
                val air = if (page.slide == Slide.AIR) Feed.air(context) else null
                val style = AirStyle.forBand(air?.band)
                val accent = if (page.slide == Slide.AIR) style.accent else page.slide.color
                if (pages.size == 1) setViewVisibility(R.id.daily_dots, View.GONE)
                else setImageViewBitmap(R.id.daily_dots, dots(context, accent, pages.size, index))
                when (page.slide) {
                    Slide.COMMUTE -> {
                        val trip = CommuteStore.card(context)
                        setTextViewText(R.id.trip_title, listOfNotNull(trip.title, trip.value, trip.first).joinToString(" · "))
                        setTextViewText(R.id.trip_detail, trip.detail + " · TomTom")
                    }
                    Slide.FUEL -> bindFuel(context, settings.region, false)
                    Slide.AIR -> {
                        setInt(R.id.air_container, "setBackgroundResource", style.background)
                        applyAirAccent(context, accent, R.id.air_icon, R.id.air_index)
                        val stale = Feed.AIR.stale(context)
                        if (air != null && !stale) {
                            setTextViewText(R.id.air_advice, airAdvice(air.band))
                            setViewVisibility(R.id.air_advice, View.VISIBLE)
                        } else setViewVisibility(R.id.air_advice, View.GONE)
                        setTextViewText(R.id.air_title, air?.label ?: "Chất lượng không khí")
                        setTextViewText(R.id.air_index, air?.let { "US AQI ${it.aqi}" } ?: "—")
                        setTextViewText(R.id.air_detail, if (cache.airKey() == null) "Chọn địa điểm thời tiết"
                            else air?.let { label(it.pmLabel(), stale) } ?: unknown)
                    }
                    Slide.RATES -> {
                        val money = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).apply {
                            maximumFractionDigits = 2
                        }
                        fun price(value: Double?) = value?.let { money.format(it) } ?: "—"
                        val rates = sellingRates(Market.RATES.read(context))
                        setTextViewText(R.id.daily_rates, rates?.let {
                            context.getString(R.string.daily_values, price(it.usd), price(it.eur))
                        } ?: unknown)
                        setTextViewText(R.id.daily_rates_title, label(context.getString(R.string.daily_rates), rates != null && Market.RATES.isStale(context)))
                    }
                    Slide.GOLD -> {
                        val board = Market.GOLD.read(context)
                        val sjc = sjcGold(board)
                        val world = worldGold(board)
                        setTextViewText(R.id.daily_sjc_buy, sjc?.buy ?: "—")
                        setTextViewText(R.id.daily_sjc_sell, sjc?.sell ?: "—")
                        setTextViewText(R.id.daily_world_buy, world?.buy ?: "—")
                        setTextViewText(R.id.daily_world_sell, world?.sell ?: "—")
                        setTextViewText(R.id.daily_gold_title, label(context.getString(R.string.daily_gold),
                            board != null && Market.GOLD.isStale(context)))
                    }
                    Slide.ATTENDANCE -> {
                        val attendance = data.attendance?.takeIf { data.attendanceDay == attendanceDay() }
                        setTextViewText(R.id.daily_attendance, attendance?.let {
                            when {
                                it.hasHours -> context.getString(R.string.daily_hours, it.checkIn ?: "--:--", it.checkOut ?: "--:--")
                                it.detail != null -> it.detail
                                it.status.isNotBlank() -> context.getString(R.string.daily_no_punch)
                                else -> context.getString(R.string.daily_no_attendance)
                            }
                        } ?: missing("attendance"))
                        val late = attendance?.late == true
                        setTextViewText(if (late) R.id.daily_late_badge else R.id.daily_attendance_badge, attendance?.status)
                        setViewVisibility(R.id.daily_late_badge, if (late) View.VISIBLE else View.GONE)
                        setViewVisibility(R.id.daily_attendance_badge, if (!attendance?.status.isNullOrBlank() && !late) View.VISIBLE else View.GONE)

                        // Keep recorded punches visible even when a holiday or leave applies.
                        val title = attendance?.detail?.takeIf { attendance.hasHours }
                            ?: context.getString(R.string.daily_attendance)
                        setTextViewText(R.id.daily_attendance_title, label(title, attendance != null && "attendance" in data.stale))
                    }
                    Slide.TICKETS -> {
                        val row = rows.getOrNull(page.ticket)
                        val title = if (tickets != null && tickets.openCount > 0)
                            context.getString(R.string.daily_open, tickets.openCount)
                        else context.getString(R.string.daily_tickets)
                        setTextViewText(R.id.daily_tickets_title, label(title, tickets != null && "tickets" in data.stale))
                        val detail = when {
                            tickets == null -> missing("tickets")
                            tickets.openCount == 0L -> "Không có ticket cần xử lý"
                            row == null -> "Chưa có chi tiết ticket"
                            else -> row.title ?: "Chưa có tiêu đề"
                        }
                        setTextViewText(R.id.daily_tickets, detail)
                        setTextViewText(R.id.daily_tickets_badge, row?.ticketId)
                        setViewVisibility(R.id.daily_tickets_badge, if (row == null) View.GONE else View.VISIBLE)
                    }
                }
            }
            clicks?.attach(card, index, pages.size)
            carousel.addView(R.id.daily_flipper, card)
        }
        removeAllViews(R.id.daily_pages)
        addView(R.id.daily_pages, carousel)
        setContentDescription(R.id.daily_open_weather, listOfNotNull(
            weather?.city, weather?.let { "${it.temperatureC}°C" }, context.getString(R.string.daily_open_weather)
        ).joinToString(", "))
        setContentDescription(R.id.daily_open_calendar, listOfNotNull(
            today.toString(), lunarLabel(context, today), context.getString(R.string.daily_open_calendar)
        ).joinToString(", "))
    }
}
