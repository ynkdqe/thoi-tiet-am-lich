package com.gggnet.gweather.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gggnet.gweather.shared.lunar.lunar
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

@Composable
internal fun MonthCalendar(today: LocalDate, selected: LocalDate, select: (LocalDate) -> Unit) {
    val month = LocalDate(selected.year, selected.monthNumber, 1)
    val firstColumn = month.dayOfWeek.ordinal // Monday first
    val monthLength = month.plus(1, DateTimeUnit.MONTH).toEpochDays() - month.toEpochDays()
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { select(selected.plus(-1, DateTimeUnit.MONTH)) },
                    modifier = Modifier.semantics { contentDescription = "Tháng trước" }
                ) { Text("‹", style = MaterialTheme.typography.headlineMedium) }
                Text(
                    "Tháng ${month.monthNumber} / ${month.year}",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = { select(selected.plus(1, DateTimeUnit.MONTH)) },
                    modifier = Modifier.semantics { contentDescription = "Tháng sau" }
                ) { Text("›", style = MaterialTheme.typography.headlineMedium) }
            }
            Row {
                listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEach { weekday ->
                    Text(
                        weekday, Modifier.weight(1f).padding(vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant, textAlign = TextAlign.Center
                    )
                }
            }
            repeat((firstColumn + monthLength + 6) / 7) { week ->
                Row {
                    repeat(7) { column ->
                        val day = week * 7 + column - firstColumn + 1
                        if (day in 1..monthLength) {
                            val date = LocalDate(month.year, month.monthNumber, day)
                            DayCell(date, date == today, date == selected, Modifier.weight(1f)) { select(date) }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
                Text(
                    "Số nhỏ là ngày âm lịch",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                TextButton(onClick = { select(today) }) { Text("Hôm nay") }
            }
        }
    }
    val moon = remember(selected) { lunar(selected) }
    val leap = if (moon.isLeap) " nhuận" else ""
    Surface(shape = RoundedCornerShape(22.dp), color = colors.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(selected.dateLabel(), style = MaterialTheme.typography.titleMedium)
            Text("Âm lịch ${moon.day} tháng ${moon.month}$leap năm ${moon.year}", color = colors.primary)
            Row(Modifier.padding(top = 14.dp)) {
                listOf("Ngày" to moon.dayCanChi, "Tháng" to moon.monthCanChi, "Năm" to moon.yearCanChi)
                    .forEach { (label, value) ->
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            Text(value, fontWeight = FontWeight.SemiBold)
                        }
                    }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate, today: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit
) {
    val moon = remember(date) { lunar(date) }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    CalendarDayCell(
        solarDay = date.dayOfMonth,
        lunarDay = moon.day,
        lunarMonth = moon.month,
        leap = moon.isLeap,
        selected = selected,
        solarColor = when {
            selected -> colors.onPrimary
            date.dayOfWeek.ordinal == 6 -> colors.tertiary
            else -> colors.onSurface
        },
        lunarColor = when {
            selected -> colors.onPrimary
            moon.day == 1 || moon.day == 15 -> colors.tertiary
            else -> colors.onSurfaceVariant
        },
        modifier = modifier.padding(vertical = 1.dp).heightIn(min = 50.dp).clip(shape)
            .background(if (selected) colors.primary else Color.Transparent)
            .then(if (today && !selected) Modifier.border(1.dp, colors.primary, shape) else Modifier)
            .selectable(selected, onClick = onClick)
            .semantics {
                val leap = if (moon.isLeap) " nhuận" else ""
                contentDescription = "${date.dateLabel()}, âm lịch ${moon.day}/${moon.month}$leap"
            }
    )
}
