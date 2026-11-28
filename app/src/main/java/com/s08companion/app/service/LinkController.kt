package com.s08companion.app.service

import android.bluetooth.BluetoothDevice
import android.content.Context
import com.s08companion.app.data.SettingsRepository
import com.s08companion.app.obd.ObdConnectionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Acciones de conexión que usan las pantallas: arrancan o paran el servicio en primer plano y
 * cargan o borran los datos del modo demo.
 */
@Singleton
class LinkController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val connection: ObdConnectionManager,
    private val demo: DemoData,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Al abrir la app: si la conexión automática está activa, arranca el servicio que espera al adaptador. */
    fun onAppStart() {
        // Si la app se cerró a la fuerza en modo demo, sus datos de ejemplo quedaron guardados.
        if (!connection.isDemo) scope.launch { demo.clear() }
        val v = settings.vehicle.value
        if (v.autoConnect && v.savedDeviceAddress != null) ObdService.start(context)
    }

    suspend fun connect(device: BluetoothDevice, name: String) {
        if (connection.isDemo) exitDemoData()
        ObdService.start(context)
        connection.connect(device, name)
    }

    suspend fun startDemo() {
        demo.seed()
        ObdService.start(context)
        connection.connectDemo()
    }

    suspend fun disconnect() {
        val wasDemo = connection.isDemo
        connection.disconnect()
        if (wasDemo) exitDemoData()
        ObdService.stop(context)
    }

    fun setAutoConnect(enabled: Boolean) {
        settings.updateVehicle { it.copy(autoConnect = enabled) }
        if (enabled && settings.vehicle.value.savedDeviceAddress != null) ObdService.start(context)
    }

    fun forgetDevice() {
        settings.updateVehicle { it.copy(savedDeviceAddress = null, savedDeviceName = null, autoConnect = false) }
    }

    private suspend fun exitDemoData() {
        // Deja que el grabador guarde el viaje en curso antes de borrar los datos del demo.
        delay(800)
        demo.clear()
    }
}
