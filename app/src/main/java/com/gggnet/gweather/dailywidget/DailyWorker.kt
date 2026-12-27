package com.gggnet.gweather.dailywidget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gggnet.gweather.Market
import com.gggnet.gweather.WeatherService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import com.gggnet.gweather.dailywidget.data.InternalApis
import com.gggnet.gweather.dailywidget.data.attendanceDay
import com.gggnet.gweather.dailywidget.data.temporary
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

class NdaWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        try {
            val source = NdaStore.read(context)
            val config = source.config ?: return Result.success()
            val day = attendanceDay()
            val data = InternalApis.repositories(config, day).refresh(source.data, day,
                retryOnly = runAttemptCount > 0 && source.data.attendanceDay == day)
            if (!NdaStore.publish(context, source, data)) return Result.success()
            DailyWidget.updateAll(context)
            if (runAttemptCount < 3 && data.errors.values.any(::temporary) &&
                data.errors.values.none { it == 401 || it == 403 }) {
                return Result.retry()
            }
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Result.failure()
        }
    }

    companion object {
        const val NAME = "ggg_nda_sync"
        fun enqueue(context: Context, replace: Boolean = false) {
            WorkManager.getInstance(context).enqueueUniqueWork(NAME,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<NdaWorker>().build())
        }
    }
}

class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = lock.withLock {
        val manual = inputData.getBoolean("manual", false)
        NdaWorker.enqueue(applicationContext, replace = manual)
        Feed.entries.forEach { it.enqueue(applicationContext, manual) }
        // A header tap already refreshes weather in LocationRefreshActivity (foreground GPS).
        coroutineScope {
            launch { refreshSource { CommuteStore.refresh(applicationContext, manual) } }
            if (!manual) launch(Dispatchers.IO) {
                refreshSource { WeatherService.syncWeather(applicationContext, reuseMillis = 15 * 60_000L) }
            }
            for (market in Market.entries) launch(Dispatchers.IO) {
                refreshSource { market.refresh(applicationContext, manual) }
            }
        }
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
                cancelUniqueWork(NdaWorker.NAME)
            }
        }
    }
}
