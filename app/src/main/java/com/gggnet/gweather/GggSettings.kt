package com.gggnet.gweather

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gggnet.gweather.dailywidget.DailyWidget
import com.gggnet.gweather.dailywidget.NdaStore
import com.gggnet.gweather.dailywidget.NdaWorker
import com.gggnet.gweather.dailywidget.data.NdaConfig
import com.gggnet.gweather.dailywidget.data.NdaEnvironment
import com.gggnet.gweather.dailywidget.data.ndaError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun GggSettings(palette: AdaptivePalette) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val snapshot by NdaStore.state.collectAsState()
    var environment by remember { mutableStateOf(NdaEnvironment.Production) }
    var endpoint by remember { mutableStateOf(environment.url) }
    var tenant by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val saved = withContext(Dispatchers.IO) { runCatching { NdaStore.settings(context) } }
        key = saved.getOrNull()?.provisionedKey.orEmpty()
        saved.getOrNull()?.config?.let {
            environment = it.environment
            endpoint = it.baseUrl
            tenant = it.tenant
            username = it.username
        }
        if (saved.isFailure) message = "Không đọc được cấu hình. Hãy nhập lại hoặc xóa."
        busy = false
    }

    fun save(config: NdaConfig?) {
        busy = true
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    NdaStore.configure(context, config)
                    DailyWidget.updateAll(context)
                    NdaWorker.enqueue(context, replace = true)
                }
            }
            if (saved.isSuccess) {
                key = ""
                if (config == null) {
                    endpoint = environment.url
                    tenant = ""
                    username = ""
                } else endpoint = config.baseUrl
                message = if (config == null) "Đã xóa cấu hình và dữ liệu GWeather." else ""
            } else message = "Không thể cập nhật cấu hình GWeather."
            busy = false
        }
    }

    val saved = snapshot?.config
    val baseUrl = NdaConfig.normalizeEndpoint(endpoint)
    val same = saved != null && saved.environment == environment && saved.baseUrl == baseUrl &&
        saved.tenant == tenant.trim() && saved.username == username.trim()
    val provided = snapshot?.provisionedKey.orEmpty()
    fun selectServer(option: NdaEnvironment, url: String) {
        environment = option
        endpoint = url
        key = if (option == NdaEnvironment.Production && url == option.url) provided else ""
        message = ""
    }
    val valid = NdaConfig.validKey(key)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        CommuteSettings(palette)
        SlideEditor(palette, snapshot?.data)
        HorizontalDivider()
        Text("Chấm công và ticket NDA", color = palette.textPrimary, style = MaterialTheme.typography.titleMedium)
        Text("Giờ công và tên ticket sẽ hiện trên màn hình chính. Chỉ dùng khóa được cấp cho đúng môi trường.",
            color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NdaEnvironment.entries.forEach { option ->
                FilterChip(environment == option, { if (environment != option) {
                    selectServer(option, saved?.takeIf { it.environment == option }?.baseUrl ?: option.url)
                } },
                    label = { Text(option.name) }, enabled = !busy)
            }
        }
        OutlinedTextField(endpoint, {
            if (NdaConfig.normalizeEndpoint(it) != baseUrl) key = ""
            endpoint = it
            message = ""
        }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
            label = { Text("Địa chỉ API NDA") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            isError = baseUrl == null,
            supportingText = { Text(if (baseUrl == null) "Nhập tên miền hoặc địa chỉ HTTPS hợp lệ."
                else "Dùng chung cho chấm công và ticket. Ứng dụng tự thêm /api/widgets/…") })
        if (endpoint != environment.url) {
            TextButton(enabled = !busy, onClick = { selectServer(environment, environment.url) }) {
                Text("Khôi phục địa chỉ mặc định")
            }
        }
        OutlinedTextField(tenant, { tenant = it }, Modifier.fillMaxWidth(), enabled = !busy,
            label = { Text("Tenant (tên hoặc UUID)") }, singleLine = true)
        OutlinedTextField(username, { username = it }, Modifier.fillMaxWidth(), enabled = !busy,
            label = { Text("Username NDA") }, singleLine = true)
        OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), enabled = !busy,
            label = { Text(if (same) "API key mới (tùy chọn)" else "API key") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation(), singleLine = true,
            isError = key.isNotEmpty() && !valid,
            supportingText = { Text("32–512 ký tự. Đổi máy chủ hoặc tài khoản cần nhập lại khóa.") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy && baseUrl != null && tenant.isNotBlank() && username.isNotBlank() &&
                (valid || (same && key.isEmpty())), onClick = {
                if (same && key.isEmpty()) {
                    NdaWorker.enqueue(context, replace = true)
                    message = "Đã yêu cầu đồng bộ."
                } else if (baseUrl != null) save(NdaConfig(environment, tenant.trim(), username.trim(), key, baseUrl))
            }) { Text(if (same && key.isEmpty()) "Đồng bộ lại" else "Lưu và đồng bộ") }
            if (saved != null || provided.isNotEmpty() || snapshot == null) {
                TextButton(enabled = !busy, onClick = { save(null) }) { Text("Xóa cấu hình") }
            }
        }
        if (message.isNotEmpty()) Text(message, color = palette.textSecondary)
        if (same) snapshot?.data?.let { data ->
            if (data.errors.isEmpty()) {
                Text(if (data.tickets == null) "Đang chờ đồng bộ…" else "Đã cập nhật chấm công và ticket.",
                    color = palette.textSecondary)
            }
            data.tickets?.let { tickets ->
                if (tickets.rows.isNotEmpty()) {
                    var expanded by remember { mutableStateOf(false) }
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Thu gọn" else "Xem ticket (${tickets.rows.size}/${tickets.openCount})")
                    }
                    if (expanded) tickets.rows.forEach {
                        Text(it.ticketId, style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                        Text(it.title ?: "Chưa có tiêu đề", color = palette.textPrimary)
                        HorizontalDivider()
                    }
                }
            }
            data.errors.forEach { (source, code) ->
                val name = if (source == "attendance") "Chấm công" else "Ticket"
                val status = if (code > 0) " ($code)" else ""
                Text("$name$status · ${ndaError(code)}", color = palette.textPrimary)
            }
        }
    }
}
