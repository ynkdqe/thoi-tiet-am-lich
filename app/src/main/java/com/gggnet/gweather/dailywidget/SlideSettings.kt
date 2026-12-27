package com.gggnet.gweather.dailywidget

import android.content.Context
import com.gggnet.gweather.R

internal enum class Slide(val title: String, val layout: Int, val color: Int) {
    GOLD("Giá vàng", R.layout.daily_page_gold, R.color.daily_amber_accent),
    RATES("Tỉ giá", R.layout.daily_page_rates, R.color.daily_blue_accent),
    AIR("Chất lượng không khí", R.layout.daily_page_air, R.color.daily_green_accent),
    FUEL("Giá xăng dầu", R.layout.daily_page_fuel, R.color.daily_amber_accent),
    COMMUTE("Thời gian di chuyển", R.layout.daily_page_commute, R.color.daily_blue_accent),
    ATTENDANCE("Chấm công", R.layout.daily_page_attendance, R.color.daily_green_accent),
    TICKETS("Ticket công việc", R.layout.daily_page_tickets, R.color.daily_purple_accent)
}

internal data class Page(val slide: Slide, val ticket: Int = 0)

internal data class SlideSettings(
    val order: List<Slide> = Slide.entries,
    val hidden: Set<Slide> = emptySet(),
    val seconds: Int = 5,
    val region: Int = 1
) {
    val visible get() = order.filterNot(hidden::contains)

    fun toggle(slide: Slide): SlideSettings = when {
        slide in hidden -> copy(hidden = hidden - slide)
        visible.size == 1 -> this
        else -> copy(hidden = hidden + slide)
    }

    fun move(from: Int, to: Int): SlideSettings {
        if (from !in order.indices || to !in order.indices) return this
        return copy(order = order.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun pages(ticketCount: Int): List<Page> = visible.flatMap { slide ->
        if (slide == Slide.TICKETS) List(ticketCount.coerceIn(1, 3)) { Page(slide, it) }
        else listOf(Page(slide))
    }

    fun save(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("order", order.joinToString(",") { it.name })
            .putStringSet("hidden", hidden.map { it.name }.toSet())
            .putInt("region", region).putInt("seconds", seconds).apply()
        DailyWidget.updateAll(context)
    }

    companion object {
        private const val FILE = "ggg_slides"
        val intervals = listOf(0, 5, 10, 15, 30)

        fun restore(names: String, hidden: Set<String>, seconds: Int): SlideSettings {
            val byName = Slide.entries.associateBy { it.name }
            val order = (names.split(',').mapNotNull(byName::get) + Slide.entries).distinct()
            val off = hidden.mapNotNull(byName::get).toSet()
            return SlideSettings(order, if (off.size == order.size) emptySet() else off,
                seconds.takeIf { it in intervals } ?: 5)
        }

        fun read(context: Context): SlideSettings {
            val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            return restore(prefs.getString("order", "").orEmpty(), prefs.getStringSet("hidden", null).orEmpty(),
                prefs.getInt("seconds", 5)).copy(region = if (prefs.getInt("region", 1) == 2) 2 else 1)
        }
    }
}
