package com.gggnet.gweather.dailywidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.gggnet.gweather.MainActivity
import com.gggnet.gweather.WidgetDestination
import com.gggnet.gweather.R

private const val NEXT = "com.gggnet.gweather.dailywidget.NEXT"
private const val TARGET_PAGE = "target_page"
internal const val REFRESH = "com.gggnet.gweather.dailywidget.REFRESH"

internal fun nextPage(current: Int, count: Int): Int? =
    if (count > 1 && current in 0 until count) (current + 1) % count else null

// The launcher runs ViewFlipper's timer. Only the tapped card knows which page is visible.
internal class PageClicks(private val context: Context, private val id: Int, compact: Boolean) {
    private val provider = if (compact) CompactDailyWidget::class.java else DailyWidget::class.java

    fun attach(card: RemoteViews, index: Int, count: Int) {
        val target = nextPage(index, count) ?: return
        // Intent extras alone don't distinguish PendingIntents for different pages.
        val intent = Intent(context, provider).setAction(NEXT)
            .setData(Uri.parse("gweather://widget/$id/page/$index"))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(TARGET_PAGE, target)
        card.setOnClickPendingIntent(R.id.daily_page, PendingIntent.getBroadcast(
            context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ))
    }
}

class CompactDailyWidget : DailyWidget()

open class DailyWidget : AppWidgetProvider() {
    private val compact get() = this is CompactDailyWidget
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        render(context, manager, appWidgetIds, compact)
        DailyWorker.schedule(context)
        DailyWorker.refresh(context)
    }

    override fun onDisabled(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val other = if (compact) DailyWidget::class.java else CompactDailyWidget::class.java
        if (manager.getAppWidgetIds(ComponentName(context, other)).isEmpty()) DailyWorker.cancel(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            NEXT -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
                val target = intent.getIntExtra(TARGET_PAGE, -1)
                val manager = AppWidgetManager.getInstance(context)
                if (target < 0) {
                    // Replace the shared click handler left by a previous app version.
                    render(context, manager, intArrayOf(id), compact)
                    return
                }
                val change = RemoteViews(context.packageName, if (compact) R.layout.widget_ggg2 else R.layout.widget_daily)
                change.setDisplayedChild(R.id.daily_flipper, target)
                manager.partiallyUpdateAppWidget(id, change)
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        internal fun weatherChanged(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            if (listOf(DailyWidget::class.java, CompactDailyWidget::class.java).any {
                    manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty()
                }) Feed.AIR.enqueue(context)
        }

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            render(context, manager, manager.getAppWidgetIds(ComponentName(context, DailyWidget::class.java)))
            render(context, manager, manager.getAppWidgetIds(ComponentName(context, CompactDailyWidget::class.java)), true)
        }

        @Synchronized
        fun render(context: Context, manager: AppWidgetManager, ids: IntArray, compact: Boolean = false) {
            for (id in ids) {
                val clicks = PageClicks(context, id, compact)
                if (compact) {
                    manager.updateAppWidget(id, CompactRenderer.build(context, clicks))
                    continue
                }
                val views = DailyRenderer.build(context, SlideSettings.read(context), clicks)
                for (destination in WidgetDestination.entries) {
                    val open = Intent(context, MainActivity::class.java).setAction(destination.action)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    views.setOnClickPendingIntent(destination.viewId, PendingIntent.getActivity(
                        context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    ))
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}
