package com.s08companion.app.cloud

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Configuración del módulo 4G y de Firebase. Los datos de Firebase se pegan desde la consola del
 * proyecto (Configuración del proyecto → Tus apps → app Android), así la APK sirve para cualquier
 * proyecto sin recompilar.
 */
data class ModuleConfig(
    val projectId: String = "",
    val appId: String = "",
    val apiKey: String = "",
    val databaseUrl: String = "",
    val senderId: String = "",
    val deviceId: String = "",
    val hmacKeyHex: String = "",
    /** El carro tiene T-Box/SOUEAST Connect activo: entonces no se usan relés (fase 3 apagada). */
    val hasTBox: Boolean = false,
) {
    val firebaseReady: Boolean
        get() = projectId.isNotBlank() && appId.isNotBlank() && apiKey.isNotBlank() && databaseUrl.startsWith("https://")
    val moduleReady: Boolean get() = firebaseReady && deviceId.isNotBlank()
    val remoteReady: Boolean get() = moduleReady && !hasTBox && hmacKeyHex.length == 64
}

@Singleton
class ModuleSettings @Inject constructor(@ApplicationContext context: Context) {

    // Cifrado con una clave del Android Keystore (la clave HMAC permite abrir el carro).
    private val prefs: SharedPreferences = runCatching {
        EncryptedSharedPreferences.create(
            context,
            "modulo_seguro",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse { context.getSharedPreferences("modulo", Context.MODE_PRIVATE) }

    private val _config = MutableStateFlow(load())
    val config: StateFlow<ModuleConfig> = _config.asStateFlow()

    fun update(change: (ModuleConfig) -> ModuleConfig) {
        val c = change(_config.value)
        prefs.edit()
            .putString("projectId", c.projectId.trim())
            .putString("appId", c.appId.trim())
            .putString("apiKey", c.apiKey.trim())
            .putString("databaseUrl", c.databaseUrl.trim().trimEnd('/'))
            .putString("senderId", c.senderId.trim())
            .putString("deviceId", c.deviceId.trim())
            .putString("hmacKey", c.hmacKeyHex.trim().lowercase())
            .putBoolean("hasTBox", c.hasTBox)
            .apply()
        _config.value = load()
    }

    private fun load() = ModuleConfig(
        projectId = prefs.getString("projectId", "") ?: "",
        appId = prefs.getString("appId", "") ?: "",
        apiKey = prefs.getString("apiKey", "") ?: "",
        databaseUrl = prefs.getString("databaseUrl", "") ?: "",
        senderId = prefs.getString("senderId", "") ?: "",
        deviceId = prefs.getString("deviceId", "") ?: "",
        hmacKeyHex = prefs.getString("hmacKey", "") ?: "",
        hasTBox = prefs.getBoolean("hasTBox", false),
    )
}
