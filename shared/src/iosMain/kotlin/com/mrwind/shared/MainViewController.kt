package com.mrwind.shared

import androidx.compose.ui.window.ComposeUIViewController
import com.mrwind.shared.ui.Home
import com.mrwind.shared.ui.HomeHost
import com.mrwind.shared.ui.HomeStore
import com.mrwind.shared.weather.WeatherClient
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import platform.UIKit.UIViewController

interface IosHost : HomeHost

fun mainViewController(host: IosHost): UIViewController =
    ComposeUIViewController { Home(host) }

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
