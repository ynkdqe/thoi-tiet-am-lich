package com.gggnet.gweather.dailywidget.data

import com.gggnet.gweather.shared.finance.MarketBoard
import com.gggnet.gweather.GoldRow
import com.gggnet.gweather.WeatherCache
import com.gggnet.gweather.goldRows
import java.text.NumberFormat
import java.util.Locale

internal fun WeatherCache.forDailyWidget(): WeatherData? {
    if (lastUpdated <= 0L && currentTemp.startsWith("--")) return null
    val temperature = currentTemp.removeSuffix("°C").toIntOrNull() ?: return null
    val city = locationName.substringBefore(',').trim()
    val label = if (city.isEmpty() || city.toDoubleOrNull() != null) "Vị trí hiện tại" else city
    return WeatherData(temperature, label, weatherCode)
}

internal fun sellingRates(board: MarketBoard?): ExchangeRateData? {
    fun sell(code: String) = board?.quotes?.firstOrNull { it.name == code }?.sell
    return ExchangeRateData(sell("USD"), sell("EUR")).takeIf { it.usd != null || it.eur != null }
}

internal fun sjcGold(board: MarketBoard?): GoldRow? =
    goldRows(board).firstOrNull { it.name == "Miếng SJC" }

internal fun worldGold(board: MarketBoard?): GoldRow? {
    val quote = board?.quotes?.firstOrNull { it.name == "XAU/USD" } ?: return null
    val usd = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    fun price(value: Double?) = value?.let { usd.format(it) } ?: "—"
    return GoldRow(quote.name, price(quote.buy), price(quote.sell))
}
