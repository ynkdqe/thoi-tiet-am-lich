package com.gggnet.gweather

/** UI and workers may finish out of order. Never hold this lock during network or widget I/O. */
internal class WeatherSelection {
    private var generation = 0L

    @Synchronized fun current(): Long = generation

    @Synchronized fun change(save: () -> Unit) {
        generation++
        save()
    }

    @Synchronized fun publish(request: Long, save: () -> Unit): Boolean {
        if (request != generation) return false
        save()
        return true
    }
}
