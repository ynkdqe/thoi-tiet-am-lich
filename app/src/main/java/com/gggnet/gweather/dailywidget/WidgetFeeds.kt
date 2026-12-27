package com.gggnet.gweather.dailywidget

import android.content.Context
import android.widget.RemoteViews
import com.gggnet.gweather.R
import androidx.work.*
import com.gggnet.gweather.shared.dashboard.*
import com.gggnet.gweather.AppPrefs
import com.gggnet.gweather.WeatherCache
import com.gggnet.gweather.dailywidget.data.dailyJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

internal fun WeatherCache.airKey(): String? {
    if (lastUpdated <= 0 || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return String.format(Locale.US, "%.2f,%.2f", latitude, longitude)
}

internal fun fuelLines(sheet: FuelSheet?, region: Int): List<Pair<String, String>> {
    val money = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))
    return sheet?.rows.orEmpty().map { row ->
        val value = if (region == 2) row.region2 else row.region1
        row.label.replace(" RON ", " ") to (value?.let { money.format(it) } ?: "—")
    }
}

internal fun FuelSheet.shortDate() = LocalDate.parse(date).format(DateTimeFormatter.ofPattern("dd/MM"))

internal fun AirReading.pmLabel(): String {
    val pm = pm25?.let { NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(it) } ?: "—"
    return "PM2.5  $pm µg/m³"
}

internal enum class AirStyle(val background: Int, val accent: Int) {
    GOOD(R.drawable.daily_green, R.color.daily_green_accent),
    MODERATE(R.drawable.air_yellow, R.color.air_yellow_accent),
    SENSITIVE(R.drawable.daily_late, R.color.daily_late_text),
    UNHEALTHY(R.drawable.air_red, R.color.air_red_accent),
    VERY_UNHEALTHY(R.drawable.daily_purple, R.color.daily_purple_accent),
    HAZARDOUS(R.drawable.air_maroon, R.color.air_maroon_accent),
    UNKNOWN(R.drawable.air_neutral, R.color.air_neutral_accent);

    companion object {
        fun forBand(band: Int?) = entries.getOrNull(band ?: -1) ?: UNKNOWN
    }
}

// Android 12+ can resolve resource colors in the launcher again when the theme changes.
internal fun RemoteViews.applyAirAccent(context: Context, accent: Int, icon: Int, vararg labels: Int) {
    if (android.os.Build.VERSION.SDK_INT >= 31) {
        for (id in labels) setColor(id, "setTextColor", accent)
        setColor(icon, "setColorFilter", accent)
        setColor(R.id.daily_dots, "setColorFilter", accent)
    } else {
        val color = context.getColor(accent)
        for (id in labels) setTextColor(id, color)
        setInt(icon, "setColorFilter", color)
    }
}

internal fun RemoteViews.bindFuel(context: Context, region: Int, compact: Boolean) {
    val sheet = Feed.fuel(context)
    val rows = fuelLines(sheet, region)
    val date = sheet?.shortDate() ?: "Chưa có giá"
    val status = if (sheet != null && Feed.FUEL.stale(context)) " · cũ" else ""
    if (compact) {
        setTextViewText(R.id.fuel_title, "Xăng dầu · V$region")
        setTextViewText(R.id.fuel_date, "$date · đ/lít$status")
    } else setTextViewText(R.id.fuel_title, "Xăng dầu · Vùng $region · $date · đ/lít$status")
    val labels = listOf(R.id.fuel_label0, R.id.fuel_label1, R.id.fuel_label2)
    val prices = listOf(R.id.fuel_price0, R.id.fuel_price1, R.id.fuel_price2)
    for (i in labels.indices) {
        setTextViewText(labels[i], rows.getOrNull(i)?.first.orEmpty())
        setTextViewText(prices[i], rows.getOrNull(i)?.second ?: "—")
    }
}

internal enum class Feed(val hours: Int) {
    AIR(1), FUEL(4);

    private fun prefs(context: Context) = context.getSharedPreferences("ggg_feed_$name", Context.MODE_PRIVATE)

    fun stale(context: Context): Boolean {
        val p = prefs(context)
        return p.getBoolean("failed", false) || System.currentTimeMillis() - p.getLong("updated", 0) !in 0 until hours * 3_600_000L
    }

    private fun matches(context: Context): Boolean = this == FUEL ||
        AppPrefs.getWeather(context).airKey()?.let { it == prefs(context).getString("place", null) } == true

    fun enqueue(context: Context, manual: Boolean = false) {
        if (this == AIR && AppPrefs.getWeather(context).airKey() == null) return
        if (!manual && matches(context) && !stale(context)) return
        val request = OneTimeWorkRequestBuilder<FeedWorker>()
            .setInputData(workDataOf("feed" to name, "manual" to manual))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("ggg_feed_$name",
            if (this == AIR && !matches(context)) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    fun refresh(context: Context, manual: Boolean) {
        val p = prefs(context)
        val place = if (this == AIR) AppPrefs.getWeather(context).airKey() ?: return else ""
        val now = System.currentTimeMillis()
        if (matches(context) && !stale(context) && !manual) return
        if (place == p.getString("lastPlace", null) && now - p.getLong("attempt", 0) in 0L until 60_000L) return
        p.edit().putLong("attempt", now).putString("lastPlace", place).apply()
        val url = when (this) {
            AIR -> "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${place.substringBefore(',')}" +
                "&longitude=${place.substringAfter(',')}&current=us_aqi,pm2_5"
            FUEL -> "https://vietfuel-api.tranqui.workers.dev/api/fuel-prices"
        }
        val parsed = runCatching {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                require(response.isSuccessful)
                val body = requireNotNull(response.body).string()
                when (this) {
                    AIR -> dailyJson.encodeToString(parseAir(body))
                    FUEL -> dailyJson.encodeToString(parseFuel(body))
                }
            }
        }.getOrNull()
        if (this == AIR && place != AppPrefs.getWeather(context).airKey()) return
        val edit = p.edit().putBoolean("failed", parsed == null)
        if (parsed != null) edit.putString("body", parsed).putString("place", place).putLong("updated", now)
        edit.apply()
        revision.update { it + 1 }
        DailyWidget.updateAll(context)
    }

    companion object {
        private val client by lazy {
            OkHttpClient.Builder().readTimeout(35, TimeUnit.SECONDS).callTimeout(45, TimeUnit.SECONDS).build()
        }
        val revision = MutableStateFlow(0)
        fun air(context: Context): AirReading? = if (!AIR.matches(context)) null else runCatching {
            dailyJson.decodeFromString<AirReading>(AIR.prefs(context).getString("body", null) ?: return null)
        }.getOrNull()
        fun fuel(context: Context): FuelSheet? = runCatching {
            dailyJson.decodeFromString<FuelSheet>(FUEL.prefs(context).getString("body", null) ?: return null)
        }.getOrNull()
    }
}

class FeedWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val feed = Feed.entries.find { it.name == inputData.getString("feed") } ?: return@withContext Result.failure()
        feed.refresh(applicationContext, inputData.getBoolean("manual", false))
        Result.success()
    }
}
