package com.mrwind.vn.dailywidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mrwind.vn.LocationRefreshActivity
import com.mrwind.vn.R

private const val NEXT = "com.mrwind.vn.dailywidget.NEXT"
internal const val REFRESH = "com.mrwind.vn.dailywidget.REFRESH"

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
                // Advance from the launcher's actual page, including automatic flips.
                val change = RemoteViews(context.packageName, if (compact) R.layout.widget_ggg2 else R.layout.widget_daily)
                change.showNext(R.id.daily_flipper)
                AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(id, change)
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            render(context, manager, manager.getAppWidgetIds(ComponentName(context, DailyWidget::class.java)))
            render(context, manager, manager.getAppWidgetIds(ComponentName(context, CompactDailyWidget::class.java)), true)
        }

        @Synchronized
        fun render(context: Context, manager: AppWidgetManager, ids: IntArray, compact: Boolean = false) {
            for (id in ids) {
                fun action(name: String): PendingIntent {
                    val intent = Intent(context, if (compact) CompactDailyWidget::class.java else DailyWidget::class.java).setAction(name)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    return PendingIntent.getBroadcast(context, id, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                }
                if (compact) {
                    val square = CompactRenderer.build(context)
                    square.setOnClickPendingIntent(R.id.daily_pages, action(NEXT))
                    manager.updateAppWidget(id, square)
                    continue
                }
                val views = DailyRenderer.build(context)
                val refresh = Intent(context, LocationRefreshActivity::class.java).setAction(REFRESH)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                views.setOnClickPendingIntent(R.id.daily_header, PendingIntent.getActivity(
                    context, id, refresh, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                ))
                views.setOnClickPendingIntent(R.id.daily_pages, action(NEXT))
                manager.updateAppWidget(id, views)
            }
        }
    }
}
