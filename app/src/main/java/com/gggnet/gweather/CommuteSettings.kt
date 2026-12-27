package com.gggnet.gweather

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gggnet.gweather.dailywidget.CommuteStore
import com.gggnet.gweather.dailywidget.RouteProfile
import com.gggnet.gweather.shared.dashboard.CommuteClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CommuteSettings(palette: AdaptivePalette) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf<RouteProfile?>(null) }
    var home by remember { mutableStateOf("") }
    var office by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("08:00") }
    var end by remember { mutableStateOf("17:30") }
    var bike by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    var open by remember { mutableStateOf(false) }
    val revision by CommuteStore.revision.collectAsState()
    val card = remember(revision) { CommuteStore.card(context) }
    fun change(value: RouteProfile?, write: Boolean) {
        busy = true
        scope.launch {
            try {
                if (write) CommuteStore.save(context, value)
                saved = value
                token = ""
                if (value == null) { home = ""; office = ""; error = "" }
                else error = CommuteStore.refresh(context, true)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Không lưu hoặc đọc được cấu hình di chuyển." }
            finally { busy = false }
        }
    }
    LaunchedEffect(Unit) {
        try {
            saved = CommuteStore.profile(context)
            saved?.let {
                home = it.home; office = it.office; start = it.start; end = it.end; bike = it.bike
                error = CommuteStore.refresh(context, false)
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "Không đọc được cấu hình di chuyển." }
        finally { busy = false }
    }
    TextButton(onClick = { open = !open }) {
        Text(if (open) "Di chuyển · Thu gọn" else "Di chuyển · Cấu hình TomTom")
    }
    if (saved != null) {
        Text(listOfNotNull(card.title, card.value, card.detail, card.first).joinToString(" · "), color = palette.textPrimary)
    }
    if (error.isNotBlank()) Text(error, color = palette.textSecondary)
    if (!open) return
    val valid = CommuteClient.valid(home.trim(), office.trim(), start, end)
    val secret = token.trim().ifEmpty { saved?.key.orEmpty() }
    Text("Nhập địa chỉ tại Việt Nam hoặc vĩ độ, kinh độ. TomTom nhận hai điểm để tính thời gian nếu đi ngay. Chiều đi theo giờ khởi hành gần nhất.",
        style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    OutlinedTextField(home, { home = it }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Nhà") }, singleLine = true)
    OutlinedTextField(office, { office = it }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Công ty") }, singleLine = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(start, { start = it }, Modifier.weight(1f), enabled = !busy, label = { Text("Đi làm HH:mm") }, singleLine = true)
        OutlinedTextField(end, { end = it }, Modifier.weight(1f), enabled = !busy, label = { Text("Về nhà HH:mm") }, singleLine = true)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!bike, { bike = false }, { Text("Ô tô") }, enabled = !busy)
        FilterChip(bike, { bike = true }, { Text("Xe máy") }, enabled = !busy)
    }
    OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), enabled = !busy,
        label = { Text(if (saved == null) "API key TomTom" else "Key mới (để trống nếu giữ nguyên)") },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = PasswordVisualTransformation())
    Text("Bật Routing API và Geocoding nếu nhập địa chỉ. Khóa lưu riêng trên thiết bị.",
        style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    if (!valid && home.isNotBlank() && office.isNotBlank()) Text("Kiểm tra hai điểm và giờ HH:mm khác nhau.", color = palette.textSecondary)
    Row {
        Button(enabled = !busy && valid && secret.isNotBlank(), onClick = {
            val unchanged = saved?.let { it.home == home.trim() && it.office == office.trim() &&
                it.start == start && it.end == end && it.bike == bike && it.key == secret } == true
            change(RouteProfile(home.trim(), office.trim(), start, end, secret, bike), !unchanged)
        }) { Text(if (busy) "Đang tải…" else "Lưu và cập nhật") }
        if (saved != null || CommuteStore.enabled(context)) TextButton(enabled = !busy, onClick = { change(null, true) }) { Text("Xóa tuyến") }
    }
    if (valid) TextButton(onClick = {
        val back = CommuteClient.goingHome(start, end)
        val url = Uri.parse("https://www.google.com/maps/dir/").buildUpon().appendQueryParameter("api", "1")
            .appendQueryParameter("origin", if (back) office else home)
            .appendQueryParameter("destination", if (back) home else office)
            .appendQueryParameter("travelmode", if (bike) "two-wheeler" else "driving").build()
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
            .onFailure { error = "Không mở được bản đồ." }
    }) { Text("Mở Google Maps") }
}
