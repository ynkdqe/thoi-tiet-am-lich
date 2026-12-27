package com.gggnet.gweather.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gggnet.gweather.shared.weather.Forecast
import com.gggnet.gweather.shared.weather.Place
import kotlin.math.roundToInt

private val panelShape = RoundedCornerShape(22.dp)
private fun Int?.percent() = this?.let { "$it%" } ?: "—"
private fun Double?.degrees() = this?.let { "${it.roundToInt()}°" } ?: "—"

@Composable
internal fun WeatherScreen(
    state: HomeState,
    query: String,
    changeQuery: (String) -> Unit,
    onSearch: (String) -> Unit,
    onSelect: (Place) -> Unit,
    onLocate: () -> Unit,
    onRefresh: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val searching = remember { mutableStateOf(false) }
    val search = {
        focus.clearFocus()
        if (query.isNotBlank()) {
            onSearch(query.trim())
        }
    }
    Column {
        OutlinedTextField(
            query, changeQuery, modifier = Modifier.fillMaxWidth().onFocusChanged { searching.value = it.isFocused },
            label = { Text("Tìm thành phố") },
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            leadingIcon = if (searching.value) {
                { TextButton(onClick = { focus.clearFocus() }) { Text("Xong") } }
            } else null,
            trailingIcon = {
                TextButton(onClick = search, enabled = query.isNotBlank()) { Text("Tìm") }
            }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = {
                focus.clearFocus()
                changeQuery("")
                onLocate()
            }) { Text("Vị trí hiện tại") }
            if (state.canRefresh) {
                TextButton(onClick = onRefresh, enabled = !state.loading) {
                    Text(if (state.forecast != null) "Tải lại dự báo" else "Thử lại")
                }
            }
        }
        if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        state.message?.let { Text(it, color = colors.tertiary) }
    }
    if (state.results.isNotEmpty()) {
        Surface(shape = panelShape) {
            Column {
                state.results.forEach { place ->
                    Text(
                        place.name,
                        Modifier.fillMaxWidth().clickable {
                            focus.clearFocus()
                            changeQuery("")
                            onSelect(place)
                        }.padding(16.dp)
                    )
                }
            }
        }
    }
    val forecast = state.forecast
    if (forecast != null) {
        CurrentWeather(forecast, state.updated, state.stale)
        key(forecast.place, forecast.hourly.firstOrNull()?.time) {
            HourlyWeather(forecast)
        }
        DailyWeather(forecast)
    } else if (!state.loading && state.results.isEmpty()) {
        Surface(shape = panelShape, color = colors.surfaceVariant) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("Chưa có dữ liệu thời tiết", style = MaterialTheme.typography.titleMedium)
                Text("Tìm thành phố hoặc chọn vị trí hiện tại để xem dự báo.")
            }
        }
    }
    Text(
        "Nguồn dự báo và địa điểm · Open-Meteo",
        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun CurrentWeather(forecast: Forecast, updated: String?, stale: Boolean) {
    Surface(shape = panelShape, color = Color(0xFF145861), contentColor = Color.White) {
        Column(
            Modifier.fillMaxWidth().drawBehind {
                drawRect(Brush.linearGradient(listOf(Color(0xFF163651), Color(0xFF087369))))
                val center = Offset(size.width * 0.93f, size.height * 0.10f)
                for (radius in listOf(108.dp, 82.dp, 58.dp)) {
                    drawCircle(Color.White.copy(alpha = 0.055f), radius.toPx(), center)
                }
            }.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(forecast.place.name, style = MaterialTheme.typography.titleMedium)
            Text("${forecast.temp.roundToInt()}°C", style = MaterialTheme.typography.displayLarge)
            Text(forecast.description, style = MaterialTheme.typography.titleMedium)
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Color.White.copy(alpha = 0.25f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val wind = forecast.wind?.let { "${it.roundToInt()} km/h" } ?: "—"
                listOf(
                    "Độ ẩm" to forecast.humidity.percent(),
                    "Gió" to wind,
                    "Khả năng mưa" to forecast.hourly.firstOrNull()?.rain.percent()
                ).forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                        Text(value, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (stale) {
                Text("Dự báo đã cũ", color = Color(0xFFFFDA95), fontWeight = FontWeight.Bold)
            }
            updated?.let { Text("Cập nhật $it", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun HourlyWeather(forecast: Forecast) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = panelShape) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Dự báo theo giờ", modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "Giờ địa phương · ${forecast.timezone}",
                Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            if (forecast.hourly.isEmpty()) Text("—", Modifier.padding(horizontal = 16.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
                forecast.hourly.take(24).forEachIndexed { i, hour ->
                    ForecastHourCard(
                        time = hour.time.substringAfter('T').take(5),
                        condition = hour.rain.percent(),
                        temperature = hour.temp.degrees(),
                        first = i == 0,
                        timeColor = if (i == 0) colors.primary else colors.onSurfaceVariant,
                        temperatureColor = colors.onSurface,
                        modifier = Modifier.widthIn(min = 64.dp)
                            .background(if (i == 0) colors.surfaceVariant else Color.Transparent, RoundedCornerShape(14.dp))
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyWeather(forecast: Forecast) {
    Surface(shape = panelShape) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Dự báo theo ngày", style = MaterialTheme.typography.titleMedium)
            if (forecast.daily.isEmpty()) {
                Text("—")
            } else {
                Row(Modifier.fillMaxWidth()) {
                    listOf("Ngày", "Mưa", "Thấp", "Cao").forEachIndexed { i, label ->
                        Text(
                            label, Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = if (i == 0) TextAlign.Start else TextAlign.End
                        )
                    }
                }
                forecast.daily.take(7).forEach { day ->
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth()) {
                        Text(day.date.split('-').takeLast(2).reversed().joinToString("/"), Modifier.weight(1f))
                        Text(day.rain.percent(), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.End)
                        Text(day.min.degrees(), Modifier.weight(1f), textAlign = TextAlign.End)
                        Text(day.max.degrees(), Modifier.weight(1f), textAlign = TextAlign.End,
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
