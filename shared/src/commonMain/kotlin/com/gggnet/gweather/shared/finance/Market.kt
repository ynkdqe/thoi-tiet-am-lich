package com.gggnet.gweather.shared.finance

import kotlinx.serialization.Serializable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

@Serializable
data class Quote(
    val name: String,
    val buy: Double?,
    val sell: Double?,
    val transfer: Double? = null
)

@Serializable
data class MarketBoard(val updated: String, val quotes: List<Quote>) {
    init {
        require(quotes.isNotEmpty())
    }
}

private val goldNames = mapOf(
    "SJL1L10" to "Miếng SJC",
    "SJ9999" to "Nhẫn SJC",
    "DOHNL" to "DOJI Hà Nội",
    "DOHCML" to "DOJI TP.HCM",
    "PQHNVM" to "PNJ Hà Nội",
    "BTSJC" to "Bảo Tín SJC",
    "PQHN24NTT" to "PNJ 24K",
    "BT9999NTT" to "Bảo Tín 9999",
    "XAUUSD" to "XAU/USD"
)

fun parseGold(body: String): MarketBoard {
    val root = Json.parseToJsonElement(body).jsonObject
    require(root["success"] == JsonPrimitive(true))
    val date = LocalDate.parse((root["date"] as JsonPrimitive).content)
    val time = LocalTime.parse((root["time"] as JsonPrimitive).content)
    val prices = root.getValue("prices").jsonObject
    val quotes = goldNames.mapNotNull { (code, name) ->
        val row = prices[code] as? JsonObject ?: return@mapNotNull null
        val currency = if (code == "XAUUSD") "USD" else "VND"
        if (row["currency"] != JsonPrimitive(currency)) return@mapNotNull null
        fun price(key: String) = (row[key] as? JsonPrimitive)?.doubleOrNull
            ?.takeIf { it.isFinite() && it > 0 }
        val buy = price("buy")
        val sell = price("sell")
        if (buy == null && sell == null) null else Quote(name, buy, sell)
    }
    return MarketBoard("$time · ${date.dayOfMonth}/${date.monthNumber}/${date.year}", quotes)
}
