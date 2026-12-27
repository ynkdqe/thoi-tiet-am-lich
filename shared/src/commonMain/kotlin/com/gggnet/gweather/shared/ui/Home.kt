package com.gggnet.gweather.shared.ui

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.gggnet.gweather.shared.weather.Place
import com.gggnet.gweather.shared.weather.WeatherClient
import kotlinx.coroutines.*
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone

interface HomeHost {
    fun readCache(): String?
    fun writeCache(json: String)
    fun updateWidget(json: String)
    fun locate(callback: (Double, Double) -> Unit, failure: () -> Unit)
}

@Composable
internal fun Home(host: HomeHost) {
    val scope = rememberCoroutineScope()
    val home = remember(host, scope) { HomeController(host, scope, WeatherClient()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { home.resume() }
    LaunchedEffect(home) {
        while (isActive) {
            delay(30_000)
            home.tick()
        }
    }
    App(home.state, home::search, home::select, home::locate, home::refresh)
}

internal class HomeController(
    private val host: HomeHost,
    private val scope: CoroutineScope,
    private val client: WeatherClient
) {
    private val store = HomeStore(host.readCache())
    private fun snapshot() = store.state(Clock.System.now(), TimeZone.currentSystemDefault())
    var state by mutableStateOf(snapshot())
        private set
    private var active: Job? = null
    private var action = 0L

    private fun syncWidget() {
        host.updateWidget(store.widget(Clock.System.now(), TimeZone.currentSystemDefault()))
    }

    fun resume() {
        tick()
        if (!state.loading && state.results.isEmpty() && store.place != null) refresh()
    }

    fun tick() {
        val current = snapshot()
        if (current.today != state.today) syncWidget()
        state = current.copy(loading = state.loading, results = state.results, message = state.message, canRefresh = state.canRefresh)
    }

    private fun start(): Long {
        active?.cancel()
        state = snapshot().copy(loading = true)
        return ++action
    }

    fun select(place: Place) {
        val token = start()
        val request = store.begin(place)
        state = snapshot().copy(loading = true)
        host.writeCache(store.encode())
        syncWidget()
        active = scope.launch {
            try {
                val next = client.forecast(place)
                if (token == action && store.accept(request, next, Clock.System.now())) {
                    host.writeCache(store.encode())
                    syncWidget()
                    state = snapshot()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (token == action) state = snapshot().copy(
                    canRefresh = true, message = "Không thể tải thời tiết tại ${place.name}. Hãy kiểm tra kết nối và thử lại."
                )
            }
        }
    }

    fun refresh() {
        store.place?.let(::select) ?: run {
            state = snapshot().copy(message = "Tìm một địa điểm hoặc dùng vị trí hiện tại.")
        }
    }

    fun search(query: String) {
        val token = start()
        active = scope.launch {
            try {
                val results = client.search(query)
                if (token == action) state = snapshot().copy(
                    results = results,
                    message = if (results.isEmpty()) "Không tìm thấy địa điểm. Hãy thử tên khác." else null
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (token == action) state = snapshot().copy(message = "Không thể tìm kiếm. Hãy thử lại.")
            }
        }
    }

    fun locate() {
        val token = start()
        host.locate({ lat, lon ->
            if (scope.isActive && token == action) select(Place("Vị trí đã chọn", lat, lon))
        }, {
            if (scope.isActive && token == action) state = snapshot().copy(
                message = "Không lấy được vị trí. Bạn có thể tìm theo tên thành phố."
            )
        })
    }
}
