package com.gggnet.gweather.dailywidget

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.gggnet.gweather.*
import com.gggnet.gweather.dailywidget.data.*
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class SmallPage(val icon: Int, val tint: Int, val accent: Int) {
    DATE(R.drawable.daily_moon, R.drawable.daily_blue, R.color.daily_blue_accent),
    WEATHER(R.drawable.daily_weather, R.drawable.daily_blue, R.color.daily_blue_accent),
    AIR(R.drawable.daily_air, R.drawable.air_neutral, R.color.air_neutral_accent),
    GOLD(R.drawable.daily_bars, R.drawable.daily_amber, R.color.daily_amber_accent),
    RATES(R.drawable.daily_exchange, R.drawable.daily_blue, R.color.daily_blue_accent),
    FUEL(R.drawable.daily_fuel, R.drawable.daily_amber, R.color.daily_amber_accent),
    WORK(R.drawable.daily_clock, R.drawable.daily_green, R.color.daily_green_accent),
    COUNT(R.drawable.daily_tasks, R.drawable.daily_purple, R.color.daily_purple_accent),
    COMMUTE(R.drawable.daily_route, R.drawable.daily_blue, R.color.daily_blue_accent)
}

internal data class SmallCard(
    val title: String, val value: String, val detail: String,
    val first: String? = null, val second: String? = null, val late: Boolean = false
)

internal fun workCard(page: SmallPage, data: DailyData, day: String, missing: String): SmallCard {
    val count = page == SmallPage.COUNT
    val heading = if (count) "Ticket" else "Chấm công"
    val source = if (count) "tickets" else "attendance"
    val title = if (source in data.stale) "$heading · cũ" else heading
    val empty = SmallCard(heading, "—", missing)
    if (count) return data.tickets?.let {
        SmallCard(title, it.openCount.toString(), "Cần xử lý")
    } ?: empty
    val work = data.attendance?.takeIf { data.attendanceDay == day } ?: return empty
    val hours = if (work.hasHours) "${work.checkIn ?: "--:--"} – ${work.checkOut ?: "--:--"}" else null
    return SmallCard(title, hours ?: work.status.ifBlank { "—" },
        if (hours != null) work.status.ifBlank { "Vào · Ra" } else work.detail ?: "Chưa ghi nhận giờ",
        first = work.detail?.takeIf { hours != null }, late = work.late)
}

object CompactRenderer : StyleRenderer {
    override val layoutRes = R.layout.widget_ggg2
    override fun build(context: Context) = build(context, null)
    internal fun build(context: Context, clicks: PageClicks?) =
        RemoteViews(context.packageName, layoutRes).also { display(context, it, clicks) }
    override fun bind(context: Context, views: RemoteViews, d: WidgetSnapshot) = display(context, views)

    private fun display(context: Context, root: RemoteViews, clicks: PageClicks? = null) {
        val locale = Locale.forLanguageTag("vi-VN")
        val today = dailyDate()
        val cache = AppPrefs.getWeather(context)
        val weather = cache.forDailyWidget()
        val gold = Market.GOLD.read(context)
        val rates = sellingRates(Market.RATES.read(context))
        val snapshot = runCatching { NdaStore.read(context) }.getOrNull()
        val data = snapshot?.data ?: DailyData()
        val missing = when {
            snapshot == null -> "Kiểm tra cài đặt"
            snapshot.config == null -> "Cấu hình GWeather"
            data.errors.values.any { it == 401 || it == 403 } -> "Kiểm tra quyền"
            else -> "Chưa có dữ liệu"
        }
        fun price(value: Double?) = value?.let { NumberFormat.getNumberInstance(locale).format(it) + " đ" } ?: "—"
        fun pair(row: GoldRow?) = "${row?.buy ?: "—"} / ${row?.sell ?: "—"}"
        val settings = SlideSettings.read(context)
        val interval = settings.seconds
        val air = Feed.air(context)
        val carousel = RemoteViews(context.packageName, DailyRenderer.flipper(interval))
        val pages = SmallPage.entries.filter { it != SmallPage.COMMUTE || CommuteStore.enabled(context) }
        for (page in pages) {
            val style = if (page == SmallPage.AIR) AirStyle.forBand(air?.band) else null
            val accent = style?.accent ?: page.accent
            val card = when (page) {
                SmallPage.COMMUTE -> CommuteStore.card(context)
                SmallPage.FUEL -> {
                    val fuel = RemoteViews(context.packageName, R.layout.ggg2_fuel)
                    fuel.bindFuel(context, settings.region, true)
                    fuel.setImageViewBitmap(R.id.daily_dots, DailyRenderer.dots(context, accent, pages.size, page.ordinal))
                    clicks?.attach(fuel, page.ordinal, pages.size)
                    carousel.addView(R.id.daily_flipper, fuel)
                    continue
                }
                SmallPage.AIR -> SmallCard(if (air != null && Feed.AIR.stale(context)) "US AQI · cũ" else "US AQI",
                    air?.aqi?.toString() ?: "—", air?.pmLabel() ?: if (cache.airKey() == null) "Chọn vị trí" else "Chưa có dữ liệu",
                    first = weather?.city, second = air?.label)
                SmallPage.DATE -> SmallCard(today.format(DateTimeFormatter.ofPattern("EEEE", locale))
                    .replaceFirstChar { it.uppercase() }, today.format(DateTimeFormatter.ofPattern("dd/MM")),
                    lunarLabel(context, today))
                SmallPage.WEATHER -> SmallCard(if (weather != null && System.currentTimeMillis() - cache.lastUpdated >= 7200000)
                    "Thời tiết · cũ" else "Thời tiết", weather?.let { "${it.temperatureC}°C" } ?: "—°C",
                    weather?.city ?: "Chọn vị trí")
                SmallPage.GOLD -> SmallCard(if (gold != null && Market.GOLD.isStale(context)) "Mua/Bán · cũ" else "Mua / Bán",
                    pair(sjcGold(gold)), pair(worldGold(gold)), "SJC · triệu đ/lượng", "Thế giới · USD/oz")
                SmallPage.RATES -> SmallCard(if (rates != null && Market.RATES.isStale(context)) "VCB bán · cũ" else "VCB · Giá bán",
                    price(rates?.usd), price(rates?.eur), "USD", "EUR")
                SmallPage.WORK, SmallPage.COUNT -> workCard(page, data, attendanceDay(), missing)
            }
            val view = RemoteViews(context.packageName, R.layout.ggg2_page)
            with(view) {
                val banner = when {
                    card.late -> R.drawable.daily_late
                    style != null -> R.drawable.daily_surface
                    else -> page.tint
                }
                setInt(R.id.daily_page, "setBackgroundResource", style?.background ?: R.drawable.daily_surface)
                setInt(R.id.mini_banner, "setBackgroundResource", banner)
                val icon = if (page != SmallPage.WEATHER) page.icon else when (weather?.weatherCode) {
                    0 -> R.drawable.ic_w_sun
                    1, 2 -> R.drawable.daily_weather
                    null, 3, 45, 48 -> R.drawable.ic_w_cloud
                    else -> R.drawable.ic_w_rain
                }
                setImageViewResource(R.id.mini_icon, icon)
                if (page == SmallPage.WEATHER && icon != page.icon)
                    setInt(R.id.mini_icon, "setColorFilter", context.getColor(if (weather?.weatherCode == 0)
                        R.color.daily_amber_accent else page.accent))
                if (style != null) {
                    applyAirAccent(context, accent, R.id.mini_icon, R.id.mini_title, R.id.mini_value)
                } else {
                    setTextColor(R.id.mini_title, context.getColor(if (card.late) R.color.daily_late_text else accent))
                }
                setTextViewText(R.id.mini_title, card.title)
                setTextViewText(R.id.mini_value, card.value)
                setTextViewText(R.id.mini_detail, card.detail)
                for ((id, label) in listOf(R.id.mini_first to card.first, R.id.mini_second to card.second)) {
                    if (label != null) {
                        setViewVisibility(id, View.VISIBLE)
                        setTextViewText(id, label)
                    }
                }
                if (android.os.Build.VERSION.SDK_INT < 26 && card.value.length > 6) {
                    setTextViewTextSize(R.id.mini_value, TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextViewTextSize(R.id.mini_detail, TypedValue.COMPLEX_UNIT_SP, 11f)
                }
                setImageViewBitmap(R.id.daily_dots, DailyRenderer.dots(context, accent, pages.size, page.ordinal))
            }
            clicks?.attach(view, page.ordinal, pages.size)
            carousel.addView(R.id.daily_flipper, view)
        }
        root.removeAllViews(R.id.daily_pages)
        root.addView(R.id.daily_pages, carousel)
    }
}
