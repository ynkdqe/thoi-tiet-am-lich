package com.gggnet.gweather.dailywidget

import android.content.Context
import com.gggnet.gweather.dailywidget.data.dailyJson
import com.gggnet.gweather.shared.dashboard.CommuteClient
import com.gggnet.gweather.shared.dashboard.TripSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
internal class RouteProfile(val home: String, val office: String, val start: String, val end: String,
                            val key: String, val bike: Boolean)

internal fun TripSummary.card(now: Long, failed: Boolean): SmallCard {
    val old = failed || now !in stamp until validUntil
    return SmallCard(title + if (old) " · cũ" else "", duration,
        listOf(distance, delay).filter(String::isNotBlank).joinToString(" · "),
        if (old) "Cần cập nhật" else "Đến $arrival", "TomTom")
}

internal object CommuteStore {
    private val file = PrivateRecord("gweather_route_v1")
    private val mutex = Mutex()
    val revision = MutableStateFlow(0)
    private fun cache(context: Context) = context.getSharedPreferences("route_summary", Context.MODE_PRIVATE)
    fun enabled(context: Context) = cache(context).getBoolean("enabled", false)
    fun summary(context: Context): TripSummary? = runCatching {
        dailyJson.decodeFromString<TripSummary>(cache(context).getString("summary", null) ?: return null)
    }.getOrNull()

    fun card(context: Context): SmallCard {
        val error = cache(context).getString("error", null)
        return summary(context)?.card(System.currentTimeMillis() / 1000, error != null)
            ?: SmallCard("Di chuyển", "—", error ?: "Đang cập nhật", second = "TomTom")
    }

    private fun read(context: Context) = file.read(context)?.let { dailyJson.decodeFromString<RouteProfile>(it) }
    suspend fun profile(context: Context) = withContext(Dispatchers.IO) { mutex.withLock { read(context) } }

    suspend fun save(context: Context, value: RouteProfile?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (value == null) file.delete(context) else file.write(context, dailyJson.encodeToString(value))
            cache(context).edit().clear().putBoolean("enabled", value != null).apply()
            revision.value++
            DailyWidget.updateAll(context)
        }
    }

    suspend fun refresh(context: Context, manual: Boolean): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val profile = read(context) ?: return@withLock ""
            val now = System.currentTimeMillis() / 1000
            val previous = summary(context)
            if (!manual && previous != null && now in previous.stamp until previous.validUntil &&
                now - previous.stamp < 900) return@withLock ""
            val response = with(profile) { CommuteClient.load(home, office, start, end, key, bike) }
            val result = runCatching { dailyJson.decodeFromString<TripSummary>(response) }.getOrNull()
            val edit = cache(context).edit()
            if (result != null) edit.putString("summary", response).remove("error")
            else edit.putString("error", response)
            edit.apply()
            revision.value++
            DailyWidget.updateAll(context)
            if (result == null) response else ""
        }
    }
}
