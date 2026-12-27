package com.gggnet.gweather.shared.dashboard

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import kotlin.math.roundToInt

@Serializable
data class AirReading(val aqi: Int, val pm25: Double?, val band: Int, val label: String, val advice: String = "")

fun airAdvice(band: Int): String = when (band) {
    0 -> "Thích hợp vận động ngoài trời"
    1 -> "Nếu nhạy cảm, chú ý khi vận động"
    2 -> "Nhóm nhạy cảm nên giảm gắng sức"
    3 -> "Hạn chế vận động nặng ngoài trời"
    4 -> "Nên tập luyện trong nhà"
    5 -> "Tránh vận động ngoài trời"
    else -> ""
}

@Serializable
data class FuelPrice(val label: String, val region1: Int?, val region2: Int?)

@Serializable
data class FuelSheet(val date: String, val rows: List<FuelPrice>)

fun parseAir(body: String): AirReading {
    val current = Json.parseToJsonElement(body).jsonObject.getValue("current").jsonObject
    val aqi = current.getValue("us_aqi").jsonPrimitive.double.also { require(it.isFinite() && it >= 0) }.roundToInt()
    val pm = current["pm2_5"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it >= 0 }
    val band = when {
        aqi <= 50 -> 0
        aqi <= 100 -> 1
        aqi <= 150 -> 2
        aqi <= 200 -> 3
        aqi <= 300 -> 4
        else -> 5
    }
    val labels = listOf("Tốt", "Trung bình", "Kém cho nhóm nhạy cảm", "Không tốt", "Rất không tốt", "Nguy hại")
    return AirReading(aqi, pm, band, labels[band], airAdvice(band))
}

fun parseFuel(body: String): FuelSheet {
    val root = Json.parseToJsonElement(body).jsonObject
    require(root["success"]?.jsonPrimitive?.booleanOrNull == true)
    val date = LocalDate.parse(root.getValue("meta").jsonObject.getValue("priceDate").jsonPrimitive.content)
    val prices = root.getValue("data").jsonArray.mapNotNull { item ->
        val row = item as? JsonObject ?: return@mapNotNull null
        val name = row["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        if (row["unit"]?.jsonPrimitive?.content != "VND/lít") return@mapNotNull null
        fun price(key: String) = row[key]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
        FuelPrice(name.removePrefix("Xăng ").trim(), price("region1"), price("region2"))
            .takeIf { it.region1 != null || it.region2 != null }
    }
    // Prefer common grades. Never substitute another grade without displaying its name.
    fun pick(preferred: String, family: String) = prices.firstOrNull { it.label == preferred }
        ?: prices.firstOrNull { it.label.contains(family, ignoreCase = true) }
    val selected = listOfNotNull(pick("E10 RON 95-III", "RON 95"), pick("E5 RON 92-II", "RON 92"),
        pick("DO 0,05S-II", "DO "))
    require(selected.isNotEmpty())
    return FuelSheet(date.toString(), selected)
}
