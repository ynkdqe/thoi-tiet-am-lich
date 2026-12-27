package com.gggnet.gweather.shared.ui

import com.gggnet.gweather.shared.weather.*
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.*

class HomeControllerTest {
    private class Host : HomeHost {
        var cached: String? = null
        var widget = ""
        var complete: ((Double, Double) -> Unit)? = null
        var denied: (() -> Unit)? = null
        override fun readCache() = cached
        override fun writeCache(json: String) { cached = json }
        override fun updateWidget(json: String) { widget = json }
        override fun locate(callback: (Double, Double) -> Unit, failure: () -> Unit) {
            complete = callback
            denied = failure
        }
    }

    @Test fun resumeDoesNotInterruptChoosingAPlace() = runTest {
        val host = Host()
        val home = HomeController(host, this, WeatherClient {
            """{"results":[{"name":"Huế","latitude":16.46,"longitude":107.59}]}"""
        })
        home.search("Huế")
        home.resume()
        yield()
        home.resume()
        assertEquals("Huế", home.state.results.single().name)
        assertFalse(home.state.canRefresh)
    }

    @Test fun delayedGpsCannotOverwriteManualChoiceAndDeniedGpsPreservesCache() = runTest {
        val host = Host()
        val place = Place("Huế", 16.46, 107.59)
        val home = HomeController(host, this, WeatherClient {
            """{"current":{"temperature_2m":25,"weather_code":0},"timezone":"Asia/Ho_Chi_Minh"}"""
        })
        home.locate()
        home.select(place)
        host.complete!!(1.0, 2.0)
        yield()
        assertEquals(place, home.state.forecast?.place)
        assertTrue(host.widget.contains("Huế"))
        home.locate()
        host.denied!!()
        assertNotNull(home.state.message)
        assertTrue(home.state.canRefresh)
        assertEquals(place, home.state.forecast?.place)
        val restored = HomeController(host, this, WeatherClient { error("offline") })
        restored.refresh()
        yield()
        assertEquals(place, restored.state.forecast?.place)
        assertNotNull(restored.state.message)
        assertTrue(restored.state.canRefresh)
        assertFalse(restored.state.loading)
    }
}
