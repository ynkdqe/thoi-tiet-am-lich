package com.gggnet.gweather.dailywidget

import android.content.Context
import com.gggnet.gweather.dailywidget.data.DailyData
import com.gggnet.gweather.dailywidget.data.NdaConfig
import com.gggnet.gweather.dailywidget.data.dailyJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
internal class NdaSnapshot(val config: NdaConfig? = null, val data: DailyData = DailyData(),
                           val provisionedKey: String? = null)

// Keep credentials and their matching display cache in one atomic, non-backed-up record.
internal object NdaStore {
    private val storage = PrivateRecord("ggg_nda_v1")
    val state = MutableStateFlow<NdaSnapshot?>(null)

    @Synchronized
    fun read(context: Context): NdaSnapshot {
        state.value?.let { return it }
        val json = storage.read(context) ?: return NdaSnapshot().also { state.value = it }
        return dailyJson.decodeFromString<NdaSnapshot>(json).also { state.value = it }
    }

    // Only local debuggable installs can receive a one-time bootstrap via adb run-as.
    @Synchronized
    fun settings(context: Context): NdaSnapshot {
        val saved = read(context)
        val input = context.noBackupFilesDir.resolve("ggg-bootstrap")
        if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0 ||
            !input.exists()) return saved
        try {
            if (saved.config != null || input.length() !in 32L..516L) return saved
            val key = input.readText().trim()
            if (!NdaConfig.validKey(key)) return saved
            val snapshot = NdaSnapshot(provisionedKey = key)
            write(context, snapshot)
            state.value = snapshot
            return snapshot
        } finally {
            input.delete()
        }
    }

    @Synchronized
    fun configure(context: Context, config: NdaConfig?) {
        val snapshot = NdaSnapshot(config)
        if (config == null) {
            storage.delete(context)
        } else write(context, snapshot)
        state.value = snapshot
    }

    @Synchronized
    fun publish(context: Context, source: NdaSnapshot, data: DailyData): Boolean {
        if (state.value !== source) return false
        val updated = NdaSnapshot(source.config, data)
        write(context, updated)
        state.value = updated
        return true
    }

    private fun write(context: Context, snapshot: NdaSnapshot) {
        storage.write(context, dailyJson.encodeToString(snapshot))
    }
}
