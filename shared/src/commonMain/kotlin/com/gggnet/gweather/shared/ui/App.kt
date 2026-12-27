package com.gggnet.gweather.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gggnet.gweather.shared.lunar.lunar
import com.gggnet.gweather.shared.weather.Place
import kotlinx.datetime.LocalDate

private val light = lightColorScheme(
    primary = Color(0xFF006860),
    background = Color(0xFFF0F5F5),
    surface = Color.White,
    onSurface = Color(0xFF142F37),
    onSurfaceVariant = Color(0xFF496169),
    surfaceVariant = Color(0xFFDCEAE9),
    tertiary = Color(0xFFA44823)
)
private val dark = darkColorScheme(
    primary = Color(0xFF85E1D5),
    onPrimary = Color(0xFF003732),
    background = Color(0xFF0B181F),
    surface = Color(0xFF152831),
    onSurface = Color(0xFFE3F0F3),
    onSurfaceVariant = Color(0xFFAFC8CE),
    surfaceVariant = Color(0xFF253E47),
    tertiary = Color(0xFFFFB595)
)

private val weekdays = listOf("Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ nhật")

internal fun LocalDate.dateLabel() = "${weekdays[dayOfWeek.ordinal]}, $dayOfMonth/$monthNumber/$year"

@Composable
fun App(
    state: HomeState,
    onSearch: (String) -> Unit,
    onSelect: (Place) -> Unit,
    onLocate: () -> Unit,
    onRefresh: () -> Unit
) {
    val colors = if (isSystemInDarkTheme()) dark else light
    val focus = LocalFocusManager.current
    var calendar by remember { mutableStateOf(false) }
    var selected by remember(state.today) { mutableStateOf(state.today) }
    var query by remember { mutableStateOf("") }
    val weatherScroll = rememberScrollState()
    val calendarScroll = rememberScrollState()
    val today = remember(state.today) { lunar(state.today) }
    MaterialTheme(colorScheme = colors) {
        Surface(Modifier.fillMaxSize(), color = colors.background, contentColor = colors.onSurface) {
            Column(
                Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    Modifier.widthIn(max = 550.dp).fillMaxWidth().padding(vertical = 10.dp)
                        .clip(CircleShape).background(colors.surfaceVariant).padding(4.dp).selectableGroup()
                ) {
                    listOf("Thời tiết", "Âm lịch").forEachIndexed { index, title ->
                        val active = calendar == (index == 1)
                        Box(
                            Modifier.weight(1f).clip(CircleShape)
                                .background(if (active) colors.surface else Color.Transparent)
                                .selectable(active, role = Role.Tab) {
                                    focus.clearFocus()
                                    calendar = index == 1
                                }.heightIn(min = 44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                title,
                                color = if (active) colors.primary else colors.onSurfaceVariant,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
                Column(
                    Modifier.widthIn(max = 550.dp).fillMaxWidth()
                        .verticalScroll(if (calendar) calendarScroll else weatherScroll)
                        .padding(top = 4.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (calendar) {
                        MonthCalendar(state.today, selected) { selected = it }
                    } else {
                        Column {
                            Text(state.today.dateLabel(), style = MaterialTheme.typography.titleLarge)
                            val leap = if (today.isLeap) " nhuận" else ""
                            Text(
                                "Âm lịch ${today.day}/${today.month}$leap · Năm ${today.yearCanChi}",
                                color = colors.primary
                            )
                        }
                        WeatherScreen(state, query, { query = it }, onSearch, onSelect, onLocate, onRefresh)
                    }
                }
            }
        }
    }
}
