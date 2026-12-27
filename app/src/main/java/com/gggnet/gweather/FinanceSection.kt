package com.gggnet.gweather

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gggnet.gweather.shared.finance.MarketBoard
import com.gggnet.gweather.shared.finance.Quote
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun OfflineFinanceButton(palette: AdaptivePalette, accent: Color) {
    val context = LocalContext.current
    val available = remember { Market.entries.filter { it.hasCache(context) } }
    if (available.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    GlassPopupButton(
        text = "Xem tỷ giá và giá vàng đã lưu",
        onClick = { open = true },
        palette = palette,
        accent = accent,
        filled = false,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(10.dp))
    if (open) {
        LiquidGlassDialog(palette, onDismissRequest = { open = false }, backdropBlur = false, moreOpaque = true) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                TextButton(onClick = { open = false }) {
                    Text("‹  Quay lại", color = palette.textPrimary)
                }
                CompositionLocalProvider(LocalContentColor provides palette.textPrimary) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        FinanceContent(accent, palette, offline = true, initialTab = available.first().ordinal)
                    }
                }
            }
        }
    }
}

@Composable
internal fun FinanceSection(
    expanded: Boolean,
    onToggle: () -> Unit,
    accentColor: Color,
    palette: AdaptivePalette
) {
    CollapsibleSectionCard(
        title = "Tỷ giá & Giá vàng",
        expanded = expanded,
        onToggle = onToggle,
        accentColor = accentColor,
        palette = palette,
        darkAccentText = true
    ) {
        FinanceContent(accentColor, palette)
    }
}

@Composable
private fun FinanceContent(accentColor: Color, palette: AdaptivePalette, offline: Boolean = false, initialTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    val converterState = rememberSaveableStateHolder()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CompactSegmentRow(listOf("Ngoại tệ", "Giá vàng"), tab, { tab = it }, accentColor, palette)
        val market = Market.entries[tab]
        key(market) {
            MarketContent(market, palette, offline) { quotes ->
                converterState.SaveableStateProvider("converter") {
                    Converter(quotes, palette, accentColor)
                }
            }
        }
    }
}

@Composable
private fun MarketContent(market: Market, palette: AdaptivePalette, offline: Boolean, converter: @Composable (List<Quote>) -> Unit) {
    val context = LocalContext.current.applicationContext
    var board by remember { mutableStateOf<MarketBoard?>(null) }
    var request by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(request) {
        loading = true
        message = null
        if (board == null) board = withContext(Dispatchers.IO) { market.read(context) }
        if (offline) {
            message = if (board == null) "Chưa có dữ liệu đã lưu." else "Ngoại tuyến · Dữ liệu đã lưu"
            loading = false
            return@LaunchedEffect
        }
        try {
            board = withContext(Dispatchers.IO) {
                market.refresh(context, request > 0)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RefreshLimited) {
            val status = when {
                board == null -> "Chưa có dữ liệu. "
                e.failed -> "Đang hiển thị dữ liệu đã lưu. "
                else -> ""
            }
            message = "${status}Có thể tải lại sau ${e.seconds} giây."
        } catch (_: Exception) {
            message = if (board == null) "Chưa tải được dữ liệu. Hãy thử lại."
                else "Chưa cập nhật được. Đang hiển thị dữ liệu đã lưu."
        } finally {
            loading = false
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(market.source, fontWeight = FontWeight.SemiBold)
            board?.let { Text(it.updated, color = palette.textSecondary, fontSize = 13.sp) }
        }
        if (!offline) TextButton(onClick = { request++ }, enabled = !loading) {
            Text(if (loading) "Đang tải…" else "Làm mới", color = palette.textPrimary)
        }
    }
    message?.let { Text(it, color = palette.textSecondary, fontSize = 13.sp) }
    val data = board ?: return
    if (market == Market.RATES) {
        converter(data.quotes)
        PriceTable("Tỷ giá · VND", data.quotes, true, palette)
    } else {
        PriceTable("Trong nước · VND/lượng", data.quotes.filter { it.name != "XAU/USD" }, false, palette)
        PriceTable("Thế giới · USD/oz", data.quotes.filter { it.name == "XAU/USD" }, false, palette)
    }
    Text("Giá chỉ mang tính tham khảo.", color = palette.textSecondary, fontSize = 12.sp)
}

private fun vietnameseFormat() = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).apply {
    maximumFractionDigits = 2
}

@Composable
private fun PriceTable(title: String, quotes: List<Quote>, rates: Boolean, palette: AdaptivePalette) {
    val format = remember { vietnameseFormat() }
    Text(title, fontWeight = FontWeight.Bold)
    if (quotes.isEmpty()) {
        Text("Chưa có dữ liệu", color = palette.textSecondary)
        return
    }
    val headers = if (rates) listOf("Mã", "Mua\ntiền mặt", "Mua\nchuyển khoản", "Bán")
        else listOf("Loại vàng", "Mua vào", "Bán ra")
    val widths = if (rates) listOf(42, 84, 98, 84) else listOf(100, 100, 100)
    val minWidth = widths.sum().dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tableWidth = maxOf(maxWidth, minWidth)
        Column(Modifier.horizontalScroll(rememberScrollState()).width(tableWidth)) {
            PriceRow(headers, widths, true, palette)
            for (quote in quotes) {
                HorizontalDivider(color = palette.subtleBg)
                fun price(value: Double?) = value?.let { format.format(it) } ?: "—"
                val cells = buildList {
                    add(quote.name)
                    add(price(quote.buy))
                    if (rates) add(price(quote.transfer))
                    add(price(quote.sell))
                }
                PriceRow(cells, widths, false, palette)
            }
        }
    }
}

@Composable
private fun PriceRow(values: List<String>, widths: List<Int>, header: Boolean, palette: AdaptivePalette) {
    Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        values.forEachIndexed { index, value ->
            Text(
                value, modifier = Modifier.weight(widths[index].toFloat()),
                textAlign = if (index == 0) TextAlign.Start else TextAlign.End,
                fontSize = 13.sp, lineHeight = 17.sp,
                fontWeight = if (header || index == 0) FontWeight.SemiBold else FontWeight.Normal,
                color = if (header) palette.textSecondary else palette.textPrimary
            )
        }
    }
}

@Composable
private fun Converter(quotes: List<Quote>, palette: AdaptivePalette, accent: Color) {
    var code by rememberSaveable { mutableStateOf("USD") }
    var amount by rememberSaveable { mutableStateOf("100") }
    var toVnd by rememberSaveable { mutableStateOf(true) }
    var transfer by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val quote = quotes.firstOrNull { it.name == code } ?: quotes.first()
    val format = remember { vietnameseFormat().apply { maximumFractionDigits = 8 } }
    val from = if (toVnd) quote.name else "VND"
    val to = if (toVnd) "VND" else quote.name
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            TextButton(onClick = { menu = true }) {
                Text("${quote.name} ▾", color = palette.textPrimary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                quotes.forEach {
                    DropdownMenuItem(text = { Text(it.name) }, onClick = {
                        code = it.name
                        menu = false
                    })
                }
            }
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { toVnd = !toVnd }) {
            Text("Đảo chiều ⇄", color = palette.textPrimary)
        }
    }
    OutlinedTextField(
        value = amount,
        onValueChange = { if (it.matches(Regex("[0-9]{0,12}([.,][0-9]{0,2})?"))) amount = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Số tiền ($from)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary,
            focusedLabelColor = palette.textPrimary, unfocusedLabelColor = palette.textSecondary,
            focusedBorderColor = palette.textPrimary, unfocusedBorderColor = palette.textSecondary,
            cursorColor = palette.textPrimary
        )
    )
    if (toVnd) {
        CompactSegmentRow(listOf("Tiền mặt", "Chuyển khoản"), if (transfer) 1 else 0, { transfer = it == 1 }, accent, palette)
    } else {
        Text("Theo tỷ giá bán của ngân hàng", color = palette.textSecondary, fontSize = 13.sp)
    }
    val converted = convertAmount(amount, quote, toVnd, transfer)
    val result = when {
        converted != null -> "≈ ${format.format(converted)} $to"
        amount.none { it.isDigit() } -> "Nhập số tiền cần đổi"
        else -> "Chưa có tỷ giá cho lựa chọn này"
    }
    Text(result, fontSize = 19.sp, fontWeight = FontWeight.Bold)
}
