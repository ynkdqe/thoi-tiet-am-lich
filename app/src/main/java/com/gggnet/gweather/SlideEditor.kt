package com.gggnet.gweather

import android.widget.FrameLayout
import android.widget.ViewFlipper
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.gggnet.gweather.dailywidget.DailyRenderer
import com.gggnet.gweather.dailywidget.Slide
import com.gggnet.gweather.dailywidget.Feed
import com.gggnet.gweather.dailywidget.SlideSettings
import com.gggnet.gweather.dailywidget.data.DailyData

@Composable
internal fun SlideEditor(palette: AdaptivePalette, data: DailyData?) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(SlideSettings.read(context)) }
    fun change(next: SlideSettings) {
        if (next == settings) return
        settings = next
        next.save(context)
    }
    Text("Thẻ trên widget", color = palette.textPrimary, style = MaterialTheme.typography.titleMedium)
    val revision by Feed.revision.collectAsState()
    LaunchedEffect(Unit) { Feed.entries.forEach { it.enqueue(context) } }
    val routeRevision by com.gggnet.gweather.dailywidget.CommuteStore.revision.collectAsState()
    key(settings, data, revision, routeRevision) {
        AndroidView(modifier = Modifier.fillMaxWidth().height(152.dp), factory = { ctx ->
            FrameLayout(ctx).apply {
                val view = DailyRenderer.build(ctx, settings).apply(ctx, this)
                addView(view)
                view.findViewById<ViewFlipper>(R.id.daily_flipper).apply {
                    setOnClickListener { showNext() }
                }
            }
        })
    }
    Text("Chạm để xem thẻ kế tiếp. Kéo biểu tượng bên trái để sắp xếp. Thay đổi được lưu ngay.",
        style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    Column {
        settings.order.forEachIndexed { index, slide ->
            key(slide) {
                val enabled = slide !in settings.hidden
                Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DragHandle, "Di chuyển ${slide.title}", tint = palette.textSecondary,
                        modifier = Modifier.size(48.dp).semantics {
                            customActions = buildList {
                                if (index > 0) add(CustomAccessibilityAction("Lên trên") {
                                    change(settings.move(index, index - 1)); true
                                })
                                if (index < settings.order.lastIndex) add(CustomAccessibilityAction("Xuống dưới") {
                                    change(settings.move(index, index + 1)); true
                                })
                            }
                        }.pointerInput(slide) {
                            var delta = 0f
                            val height = 48.dp.toPx()
                            detectDragGestures(onDragStart = { delta = 0f }) { pointer, movement ->
                                pointer.consume()
                                delta += movement.y
                                val from = settings.order.indexOf(slide)
                                val steps = kotlin.math.round(delta / height).toInt()
                                val to = (from + steps).coerceIn(settings.order.indices)
                                if (from != to) {
                                    delta -= (to - from) * height
                                    change(settings.move(from, to))
                                }
                            }
                        }.padding(12.dp))
                    Text(slide.title, Modifier.weight(1f), color = palette.textPrimary)
                    Switch(checked = enabled, enabled = !enabled || settings.visible.size > 1,
                        onCheckedChange = { change(settings.toggle(slide)) })
                }
            }
        }
    }
    Text("Giá xăng dầu · đồng/lít", color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (region in 1..2) FilterChip(selected = settings.region == region,
            onClick = { change(settings.copy(region = region)) }, label = { Text("Vùng $region") })
        TextButton(onClick = { Feed.entries.forEach { it.enqueue(context, manual = true) } }) { Text("Cập nhật") }
    }
    Text("Giá tham khảo từ VietFuelAPI. US AQI và PM2.5 ước tính theo vị trí thời tiết từ Open-Meteo · CAMS ENSEMBLE.",
        style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    Text("Tự chuyển thẻ", color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SlideSettings.intervals.forEach { seconds ->
            FilterChip(selected = settings.seconds == seconds,
                onClick = { change(settings.copy(seconds = seconds)) },
                label = { Text(if (seconds == 0) "Tắt" else "$seconds s") })
        }
    }
    if (Slide.TICKETS !in settings.hidden) {
        Text("Hiện lần lượt tối đa 3 ticket theo hạn xử lý. Xem danh sách bên dưới sau khi đồng bộ.",
            style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    }
}
