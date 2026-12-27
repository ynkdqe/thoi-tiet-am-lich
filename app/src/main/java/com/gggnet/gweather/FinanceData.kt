package com.gggnet.gweather

import android.content.Context
import com.gggnet.gweather.shared.finance.MarketBoard
import com.gggnet.gweather.shared.finance.Quote
import com.gggnet.gweather.shared.finance.parseGold
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

internal fun parseRates(body: String): MarketBoard {
    require(!body.contains("<!DOCTYPE", ignoreCase = true))
    val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(body.byteInputStream()).documentElement
    require(root.tagName == "ExrateList")
    val date = LocalDateTime.parse(
        root.getElementsByTagName("DateTime").item(0).textContent.trim(),
        DateTimeFormatter.ofPattern("M/d/yyyy h:mm:ss a", Locale.US)
    )
    val rows = root.getElementsByTagName("Exrate")
    val quotes = buildList {
        for (index in 0 until rows.length) {
            val row = rows.item(index) as Element
            val code = row.getAttribute("CurrencyCode")
            if (!code.matches(Regex("[A-Z]{3}"))) continue
            fun rate(key: String) = row.getAttribute(key).replace(",", "").toDoubleOrNull()
                ?.takeIf { it.isFinite() && it > 0 }
            val quote = Quote(code, rate("Buy"), rate("Sell"), rate("Transfer"))
            if (quote.buy != null || quote.sell != null || quote.transfer != null) add(quote)
        }
    }.sortedBy { it.name != "USD" }
    return MarketBoard(date.format(DateTimeFormatter.ofPattern("HH:mm · dd/MM/yyyy", Locale.US)), quotes)
}

internal fun convertAmount(input: String, quote: Quote, toVnd: Boolean, transfer: Boolean): BigDecimal? {
    val amount = input.replace(',', '.').toBigDecimalOrNull() ?: return null
    if (amount.signum() < 0) return null
    if (!toVnd) return quote.sell?.let {
        val divisor = BigDecimal.valueOf(it)
        val precision = if (amount < divisor.movePointLeft(2)) 8 else 2
        amount.divide(divisor, precision, RoundingMode.HALF_UP)
    }
    val rate = if (transfer) quote.transfer else quote.buy
    return rate?.let { amount.multiply(BigDecimal.valueOf(it)).setScale(0, RoundingMode.HALF_UP) }
}

internal enum class Market(
    val source: String,
    val endpoint: String,
    val parse: (String) -> MarketBoard
) {
    RATES("Vietcombank", "https://portal.vietcombank.com.vn/Usercontrols/TVPortal.TyGia/pXML.aspx?b=68", ::parseRates),
    GOLD("Vang.today", "https://www.vang.today/api/prices", ::parseGold);

    private fun cache(context: Context) = context.getSharedPreferences("finance_$name", Context.MODE_PRIVATE)

    fun hasCache(context: Context) = cache(context).contains("body")

    fun isStale(context: Context) =
        System.currentTimeMillis() - cache(context).getLong("saved", 0) !in 0L until 60 * 60_000L

    fun read(context: Context): MarketBoard? {
        val body = cache(context).getString("body", null) ?: return null
        return runCatching { parse(body) }.getOrNull()
    }

    // Serialize each source independently, including rapid closes and reopens of the card.
    @Synchronized
    fun refresh(context: Context, manual: Boolean): MarketBoard {
        val prefs = cache(context)
        val now = System.currentTimeMillis()
        val saved = read(context)
        val savedAt = prefs.getLong("saved", 0)
        val lastAttempt = prefs.getLong("attempt", 0)
        if (saved != null && canReuse(manual, now - savedAt)) return saved
        val wait = retryAfterSeconds(now - lastAttempt)
        if (wait > 0) throw RefreshLimited(wait, lastAttempt != savedAt)
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        val body = try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", "WeatherLunar/Android")
            val stream = connection.inputStream
            prefs.edit().putLong("attempt", now).apply()
            stream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val board = parse(body)
        prefs.edit().putString("body", body).putLong("saved", now).apply()
        com.gggnet.gweather.dailywidget.DailyWidget.updateAll(context)
        if (this == GOLD) GoldBoardProvider.update(context)
        return board
    }

    fun canReuse(manual: Boolean, ageMillis: Long) =
        !manual && ageMillis in 0L until 15 * 60_000L

    fun retryAfterSeconds(elapsedMillis: Long): Long {
        val interval = if (this == RATES) 5 * 60_000L else 30_000L
        if (elapsedMillis !in 0L until interval) return 0
        return (interval - elapsedMillis + 999) / 1000
    }
}

internal class RefreshLimited(val seconds: Long, val failed: Boolean) : Exception()
