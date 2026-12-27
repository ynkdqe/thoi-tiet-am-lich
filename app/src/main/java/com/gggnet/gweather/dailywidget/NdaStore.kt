package com.gggnet.gweather.dailywidget

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.gggnet.gweather.dailywidget.data.DailyData
import com.gggnet.gweather.dailywidget.data.NdaConfig
import com.gggnet.gweather.dailywidget.data.dailyJson
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
internal class NdaSnapshot(val config: NdaConfig? = null, val data: DailyData = DailyData(),
                           val provisionedKey: String? = null)

// Keep credentials and their matching display cache in one atomic, non-backed-up record.
internal object NdaStore {
    private const val alias = "ggg_nda_v1"
    val state = MutableStateFlow<NdaSnapshot?>(null)

    private fun file(context: Context) = AtomicFile(context.noBackupFilesDir.resolve(alias))

    private fun secret(): SecretKey {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keys.getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
    }

    @Synchronized
    fun read(context: Context): NdaSnapshot {
        state.value?.let { return it }
        val storage = file(context)
        if (!storage.baseFile.exists()) return NdaSnapshot().also { state.value = it }
        val bytes = storage.readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, 12))
        val json = cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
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
            file(context).delete()
            check(!file(context).baseFile.exists())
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
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        check(cipher.iv.size == 12)
        val bytes = cipher.doFinal(dailyJson.encodeToString(snapshot).encodeToByteArray())
        val storage = file(context)
        val stream = storage.startWrite()
        try {
            stream.write(cipher.iv)
            stream.write(bytes)
            storage.finishWrite(stream)
        } catch (e: Exception) {
            storage.failWrite(stream)
            throw e
        }
    }
}
