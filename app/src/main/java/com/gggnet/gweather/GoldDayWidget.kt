package com.gggnet.gweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gggnet.gweather.shared.finance.MarketBoard
import java.text.NumberFormat
import java.util.Locale

internal data class GoldRow(val name: String, val buy: String, val sell: String)

internal fun goldRows(board: MarketBoard?): List<GoldRow> {
    val format = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 3
    }
    fun millions(price: Double?) = price?.let { format.format(it / 1_000_000) } ?: "—"
    return board?.quotes.orEmpty().filter { it.name != "XAU/USD" }.map {
        GoldRow(it.name, millions(it.buy), millions(it.sell))
    }
}

private fun GoldRow.views(context: Context, layout: Int) = RemoteViews(context.packageName, layout).apply {
    setTextViewText(R.id.gold_name, name)
    setTextViewText(R.id.gold_buy, buy)
    setTextViewText(R.id.gold_sell, sell)
}

private const val REFRESH = "com.gggnet.gweather.GOLD_DAY_REFRESH"

object GoldDayRenderer : GoldBoardRenderer(WidgetStyle.GOLD_DAY, R.layout.widget_gold_day, R.layout.gold_day_row)
object GoldDayCompactRenderer : GoldBoardRenderer(
    WidgetStyle.GOLD_DAY_4X2, R.layout.widget_gold_day_compact, R.layout.gold_day_compact_row
)

sealed class GoldBoardRenderer(
    val style: WidgetStyle,
    override val layoutRes: Int,
    val rowLayout: Int
) : StyleRenderer {

    override fun bind(context: Context, views: RemoteViews, d: WidgetSnapshot) {
        applyWidgetBackground(context, views, style, R.drawable.bg_w_glass_soft)
        val board = Market.GOLD.read(context)
        val rows = goldRows(board)
        val transparent = WidgetBgPrefs.isTransparent(context, style)
        val dark = transparent && WidgetBgPrefs.isDarkText(context, style)
        views.apply {
            setInt(R.id.gold_sky, "setBackgroundResource", if (transparent) 0 else R.drawable.bg_gold_sky)
            setTextViewText(R.id.w_temp, if (d.temp.contains("--")) "—°" else "${d.emoji} ${d.temp}")
            setTextColor(R.id.w_temp, if (dark) 0xFF172336.toInt() else 0xFFFFFFFF.toInt())
            setTextColor(R.id.w_loc, if (dark) 0xFF172336.toInt() else 0xFFE6F3FF.toInt())
            setTextViewText(R.id.w_loc, if (d.location == "Chưa có vị trí") d.desc else d.location)
            setContentDescription(R.id.w_weather_block, "${d.location}, ${d.temp}, ${d.desc}. Chạm để cập nhật")
            setTextViewText(R.id.w_solar, "${d.weekdayFull}, ${d.dayOfMonth}/${d.monthNum}")
            setTextViewText(R.id.w_lunar_line, "${d.lunarDay}/${d.lunarMonth} ÂL · ${d.lunarYear}")
            setTextColor(R.id.w_lunar_line, if (dark) 0xFF794710.toInt() else 0xFFFFDA8F.toInt())
            val stamp = board?.updated?.substringBeforeLast('/')
            setTextViewText(R.id.gold_stamp, if (rows.isEmpty()) "Vang.today" else "Vang.today · $stamp")
            setTextViewText(R.id.gold_empty, "Chạm ↻ để tải giá vàng")
            setViewVisibility(R.id.gold_empty, if (rows.isEmpty()) View.VISIBLE else View.GONE)
            setContentDescription(R.id.gold_refresh, "Cập nhật giá vàng từ Vang.today, ${board?.updated.orEmpty()}")
            val intent = Intent(context, style.providerClass).setAction(REFRESH)
            setOnClickPendingIntent(R.id.gold_refresh, PendingIntent.getBroadcast(
                context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            ))
            // The in-app preview isn't hosted by AppWidgetHostView, so use ordinary rows there.
            removeAllViews(R.id.gold_preview)
            rows.take(3).forEach { addView(R.id.gold_preview, it.views(context, rowLayout)) }
        }
    }

    fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, live(context))
        if (Build.VERSION.SDK_INT < 31) manager.notifyAppWidgetViewDataChanged(ids, R.id.gold_list)
    }

    private fun live(context: Context): RemoteViews = build(context).apply {
        setViewVisibility(R.id.gold_preview, View.GONE)
        setViewVisibility(R.id.gold_list, View.VISIBLE)
        if (Build.VERSION.SDK_INT >= 31) {
            val items = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(1)
            goldRows(Market.GOLD.read(context)).forEachIndexed { index, row ->
                items.addItem(index.toLong(), row.views(context, rowLayout))
            }
            setRemoteAdapter(R.id.gold_list, items.build())
        } else {
            // Legacy launchers share factories by Intent identity, ignoring extras.
            setRemoteAdapter(R.id.gold_list, Intent(context, GoldRowsService::class.java).setAction(style.name))
        }
    }
}

class GoldRowsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : RemoteViewsFactory {
        private val layout = if (intent.action == WidgetStyle.GOLD_DAY_4X2.name)
            GoldDayCompactRenderer.rowLayout else GoldDayRenderer.rowLayout
        private var rows = emptyList<GoldRow>()
        override fun onCreate() = onDataSetChanged()
        override fun onDataSetChanged() {
            rows = goldRows(Market.GOLD.read(applicationContext))
        }
        override fun onDestroy() { rows = emptyList() }
        override fun getCount() = rows.size
        override fun getViewAt(position: Int) = rows.getOrNull(position)?.views(applicationContext, layout)
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false
    }
}

class GoldDayWidget : GoldBoardProvider(GoldDayRenderer)
class GoldDayCompactWidget : GoldBoardProvider(GoldDayCompactRenderer)

abstract class GoldBoardProvider(private val renderer: GoldBoardRenderer) : StyleWidgetProvider(renderer.style) {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        renderer.render(context, manager, appWidgetIds)
        schedule(context, false)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == REFRESH) schedule(context, true) else super.onReceive(context, intent)
    }

    private fun schedule(context: Context, manual: Boolean) {
        val work = OneTimeWorkRequestBuilder<GoldDayWorker>()
            .setInputData(workDataOf("manual" to manual)).build()
        WorkManager.getInstance(context).enqueueUniqueWork(REFRESH, ExistingWorkPolicy.KEEP, work)
    }

    companion object {
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            for (renderer in listOf(GoldDayRenderer, GoldDayCompactRenderer)) {
                val ids = manager.getAppWidgetIds(ComponentName(context, renderer.style.providerClass))
                if (ids.isNotEmpty()) renderer.render(context, manager, ids)
            }
        }
    }
}

class GoldDayWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        try {
            Market.GOLD.refresh(applicationContext, inputData.getBoolean("manual", false))
        } catch (_: Exception) {
            // Keep the last verified board and its original timestamp until the next update.
        }
        return Result.success()
    }
}
