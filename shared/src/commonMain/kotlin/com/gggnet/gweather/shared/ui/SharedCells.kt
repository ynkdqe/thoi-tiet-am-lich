package com.gggnet.gweather.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Android supplies a weather icon, iOS shows the probability of rain. */
@Composable
fun ForecastHourCard(
    time: String,
    condition: String,
    temperature: String,
    first: Boolean,
    timeColor: Color,
    temperatureColor: Color,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(
            time,
            fontSize = if (compact) 9.sp else 13.sp,
            fontWeight = if (first) FontWeight.Bold else FontWeight.Normal,
            color = timeColor,
            maxLines = 1,
            softWrap = false
        )
        Text(condition, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 1)
        Text(
            temperature,
            fontSize = if (compact) 12.sp else 18.sp,
            fontWeight = FontWeight.Bold,
            color = temperatureColor,
            maxLines = 1
        )
    }
}

/** The caller owns selection, background, click handling and optional event markers. */
@Composable
fun CalendarDayCell(
    solarDay: Int,
    lunarDay: Int,
    lunarMonth: Int,
    leap: Boolean,
    selected: Boolean,
    solarColor: Color,
    lunarColor: Color,
    modifier: Modifier = Modifier,
    markers: @Composable () -> Unit = {}
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
    ) {
        Text(
            solarDay.toString(),
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = solarColor,
            maxLines = 1
        )
        val label = if (lunarDay == 1) {
            "$lunarDay/$lunarMonth" + if (leap) "n" else ""
        } else {
            lunarDay.toString()
        }
        Text(
            label,
            fontSize = 10.5.sp,
            fontWeight = if (lunarDay == 1 || lunarDay == 15) FontWeight.Bold else FontWeight.Normal,
            color = lunarColor,
            maxLines = 1,
            softWrap = false
        )
        markers()
    }
}
