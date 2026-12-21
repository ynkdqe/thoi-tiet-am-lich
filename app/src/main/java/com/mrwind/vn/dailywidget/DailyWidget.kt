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

class DailyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        render(context, manager, appWidgetIds)
        DailyWorker.schedule(context)
        DailyWorker.refresh(context)
    }

    override fun onDisabled(context: Context) = DailyWorker.cancel(context)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            NEXT -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
                // Advance from the launcher's actual page, including automatic flips.
                val change = RemoteViews(context.packageName, R.layout.widget_daily)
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
        }

        @Synchronized
        fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            for (id in ids) {
                fun action(name: String): PendingIntent {
                    val intent = Intent(context, DailyWidget::class.java).setAction(name)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    return PendingIntent.getBroadcast(context, id, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                }
                val views = DailyRenderer.build(context)
                val refresh = Intent(context, LocationRefreshActivity::class.java).setAction(REFRESH)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                views.setOnClickPendingIntent(R.id.daily_header, PendingIntent.getActivity(
                    context, id, refresh, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                ))
                views.setOnClickPendingIntent(R.id.daily_flipper, action(NEXT))
                manager.updateAppWidget(id, views)
            }
        }
    }
}
