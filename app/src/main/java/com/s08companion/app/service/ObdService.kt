package com.s08companion.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.s08companion.app.data.SettingsRepository
import com.s08companion.app.obd.LinkState
import com.s08companion.app.obd.ObdConnectionManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Servicio en primer plano: mantiene la conexión con el adaptador con la pantalla apagada, graba
 * viajes y cargas, y si la conexión automática está activa, se reconecta solo al adaptador
 * guardado cuando aparece (por ejemplo, al encender el carro).
 */
@AndroidEntryPoint
class ObdService : Service() {

    @Inject lateinit var connection: ObdConnectionManager
    @Inject lateinit var recorder: DriveRecorder
    @Inject lateinit var settings: SettingsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }
        Notifications.createChannels(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        ServiceCompat.startForeground(this, Notifications.ID_SERVICE, Notifications.service(this, "S08 DM", "Iniciando…"), type)

        if (!started) {
            started = true
            scope.launch { recorder.run() }
            scope.launch { updateNotification() }
            scope.launch { autoReconnect() }
        }
        return START_STICKY
    }

    private suspend fun updateNotification() {
        combine(connection.state, recorder.live) { link, live -> link to live }.collect { (link, live) ->
            val (title, text) = when (link) {
                is LinkState.Ready -> {
                    val parts = buildList {
                        if (link.demo) add("Modo demo")
                        live.speedKmh?.let { add("%.0f km/h".format(it)) }
                        live.socPct?.let { add("Batería %.0f %%".format(it)) }
                        if (live.tripActive) add("Viaje %.1f km".format(live.tripKm))
                        if (live.charging) add("Cargando")
                    }
                    "Conectado · ${link.deviceName}" to parts.joinToString(" · ").ifEmpty { "Leyendo datos…" }
                }
                is LinkState.Connecting, is LinkState.Initializing -> "S08 DM" to "Conectando con el adaptador…"
                LinkState.Disconnected, is LinkState.Failed ->
                    "S08 DM" to if (settings.vehicle.value.autoConnect) "Esperando el adaptador (enciende el carro)" else "Sin conexión"
            }
            if (Notifications.canPost(this)) {
                runCatching {
                    NotificationManagerCompat.from(this).notify(Notifications.ID_SERVICE, Notifications.service(this, title, text))
                }
            }
        }
    }

    /** Si la conexión se pierde y la conexión automática está activa, espera al adaptador guardado. */
    private suspend fun autoReconnect() {
        while (scope.isActive) {
            val v = settings.vehicle.value
            val state = connection.state.value
            val idle = state is LinkState.Disconnected || state is LinkState.Failed
            if (idle && v.autoConnect && v.savedDeviceAddress != null) {
                runCatching { connection.reconnectSaved() }
            }
            delay(15_000)
        }
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "com.s08companion.app.STOP"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ObdService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ObdService::class.java).setAction(ACTION_STOP))
        }
    }
}
