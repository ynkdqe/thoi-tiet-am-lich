package com.mrwind.vn.dailywidget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mrwind.vn.Market
import com.mrwind.vn.WeatherService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import com.mrwind.vn.dailywidget.data.DailyData
import com.mrwind.vn.dailywidget.data.dailyJson
import com.mrwind.vn.dailywidget.data.dailyRepositories
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import java.util.concurrent.TimeUnit

internal class DailyCache(context: Context) {
    private val prefs = context.getSharedPreferences("daily_widget_v1", Context.MODE_PRIVATE)

    fun read(): DailyData {
        val raw = prefs.getString("board", null) ?: return DailyData()
        return runCatching { dailyJson.decodeFromString<DailyData>(raw) }.getOrDefault(DailyData())
    }

    fun save(data: DailyData) {
        prefs.edit().putString("board", dailyJson.encodeToString(data)).apply()
    }
}

class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = lock.withLock {
        val manual = inputData.getBoolean("manual", false)
        // A header tap already refreshes weather in LocationRefreshActivity (foreground GPS).
        coroutineScope {
            if (!manual) launch(Dispatchers.IO) {
                refreshSource { WeatherService.syncWeather(applicationContext, reuseMillis = 15 * 60_000L) }
            }
            for (market in Market.entries) launch(Dispatchers.IO) {
                refreshSource { market.refresh(applicationContext, manual) }
            }
        }
        val cache = DailyCache(applicationContext)
        val data = dailyRepositories.refresh(cache.read(), dailyDate().toString())
        cache.save(data)
        DailyWidget.updateAll(applicationContext)
        Result.success()
    }

    private suspend fun refreshSource(fetch: suspend () -> Unit) {
        try {
            fetch()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A failed or rate-limited source retains its last successful shared cache.
        }
    }

    companion object {
        private val lock = Mutex()
        private const val PERIODIC = "daily_widget_periodic"
        private const val MANUAL = "daily_widget_refresh"

        fun schedule(context: Context) {
            val work = PeriodicWorkRequestBuilder<DailyWorker>(30, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, work)
        }

        fun refresh(context: Context, manual: Boolean = false) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                MANUAL, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<DailyWorker>()
                    .setInputData(workDataOf("manual" to manual)).build()
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).apply {
                cancelUniqueWork(PERIODIC)
                cancelUniqueWork(MANUAL)
            }
        }
    }
}
