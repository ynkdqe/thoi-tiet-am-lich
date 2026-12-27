package com.gggnet.gweather.shared

import androidx.compose.ui.window.ComposeUIViewController
import com.gggnet.gweather.shared.ui.Home
import com.gggnet.gweather.shared.ui.HomeHost
import com.gggnet.gweather.shared.ui.HomeStore
import com.gggnet.gweather.shared.weather.WeatherClient
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import platform.UIKit.UIViewController

interface IosHost {
    fun readCache(): String?
    fun writeCache(json: String)
    fun updateWidget(json: String)
    fun locate(request: IosLocationRequest)
}

class IosLocationRequest internal constructor(
    private val callback: (Double, Double) -> Unit,
    private val failure: () -> Unit
) {
    fun success(latitude: Double, longitude: Double) = callback(latitude, longitude)
    fun unavailable() = failure()
}

private class NativeHost(private val host: IosHost) : HomeHost {
    override fun readCache() = host.readCache()
    override fun writeCache(json: String) = host.writeCache(json)
    override fun updateWidget(json: String) = host.updateWidget(json)
    override fun locate(callback: (Double, Double) -> Unit, failure: () -> Unit) =
        host.locate(IosLocationRequest(callback, failure))
}

fun mainViewController(host: IosHost): UIViewController =
    ComposeUIViewController { Home(androidx.compose.runtime.remember(host) { NativeHost(host) }) }

// Refresh the saved place only. Background tasks never request location permission.
suspend fun refreshSavedWeather(host: IosHost) {
    val original = host.readCache() ?: return
    val store = HomeStore(original)
    val place = store.place ?: return
    val request = store.begin(place)
    val forecast = try {
        WeatherClient().forecast(place)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        return
    }
    val now = Clock.System.now()
    if (host.readCache() == original && store.accept(request, forecast, now)) {
        host.writeCache(store.encode())
        host.updateWidget(store.widget(now, TimeZone.currentSystemDefault()))
    }
}
