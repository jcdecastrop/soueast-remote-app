package com.s08companion.app.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import com.s08companion.app.ble.GattSelection
import com.s08companion.app.ble.ObdBleManager
import com.s08companion.app.ble.ServiceInfo
import com.s08companion.app.data.SettingsRepository
import com.s08companion.app.obd.demo.SimulatedElmTransport
import com.s08companion.app.obd.elm.ElmSession
import com.s08companion.app.obd.elm.ObdTransport
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import no.nordicsemi.android.ble.observer.ConnectionObserver
import javax.inject.Inject
import javax.inject.Singleton

sealed interface LinkState {
    data object Disconnected : LinkState
    data class Connecting(val deviceName: String) : LinkState
    data class Initializing(val deviceName: String) : LinkState
    data class Ready(val deviceName: String, val info: AdapterInfo, val vin: String?, val demo: Boolean = false) : LinkState
    data class Failed(val message: String) : LinkState
}

/**
 * Mantiene una sola conexión con el adaptador para toda la app: BLE → intérprete ELM327 →
 * cliente OBD. Las pantallas leen [state] y usan [client] cuando el estado es [LinkState.Ready].
 */
@Singleton
class ObdConnectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow<LinkState>(LinkState.Disconnected)
    val state: StateFlow<LinkState> = _state.asStateFlow()

    private val _traffic = MutableStateFlow<List<String>>(emptyList())
    /** Últimos comandos y respuestas, para la consola y para depurar. */
    val traffic: StateFlow<List<String>> = _traffic.asStateFlow()

    private val _services = MutableStateFlow<List<ServiceInfo>>(emptyList())
    val discoveredServices: StateFlow<List<ServiceInfo>> = _services.asStateFlow()

    private val _selection = MutableStateFlow<GattSelection?>(null)
    val selection: StateFlow<GattSelection?> = _selection.asStateFlow()

    private var manager: ObdBleManager? = null
    private var session: ElmSession? = null

    @Volatile
    var client: ObdClient? = null
        private set

    val isDemo: Boolean get() = (state.value as? LinkState.Ready)?.demo == true

    suspend fun connect(device: BluetoothDevice, displayName: String) = connectBle(device, displayName, background = false)

    /**
     * Reconexión al adaptador guardado. Usa la conexión automática de Android, que espera con poco
     * consumo hasta que el adaptador aparezca (por ejemplo, al encender el carro).
     */
    @SuppressLint("MissingPermission")
    suspend fun reconnectSaved(): Boolean {
        val v = settings.vehicle.value
        val address = v.savedDeviceAddress ?: return false
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        if (!adapter.isEnabled) return false
        val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull() ?: return false
        connectBle(device, v.savedDeviceName ?: address, background = true)
        return state.value is LinkState.Ready
    }

    private suspend fun connectBle(device: BluetoothDevice, displayName: String, background: Boolean) {
        disconnect()
        _state.value = LinkState.Connecting(displayName)
        val ble = ObdBleManager(context)
        ble.connectionObserver = observer
        manager = ble
        try {
            ble.connectTo(device, autoConnect = background)
        } catch (e: Exception) {
            _services.value = ble.discoveredServices
            _state.value = LinkState.Failed(
                if (ble.discoveredServices.isNotEmpty() && ble.selection == null) {
                    "Conectado, pero no se reconoció el servicio de datos. Revisa la lista de servicios y agrega sus UUIDs."
                } else {
                    "No se pudo conectar: ${e.message ?: e::class.simpleName}"
                },
            )
            runCatching { ble.close() }
            manager = null
            return
        }
        _services.value = ble.discoveredServices
        _selection.value = ble.selection
        settings.updateVehicle { it.copy(savedDeviceAddress = device.address, savedDeviceName = displayName) }
        startSession(ble, displayName, demo = false)
    }

    /** Modo demo: adaptador simulado, sin Bluetooth (sirve en el emulador y fuera del carro). */
    suspend fun connectDemo() {
        disconnect()
        _services.value = emptyList()
        _selection.value = null
        startSession(SimulatedElmTransport(), "Modo demo", demo = true)
    }

    private suspend fun startSession(transport: ObdTransport, displayName: String, demo: Boolean) {
        _state.value = LinkState.Initializing(displayName)
        val elm = ElmSession(transport, scope, onTraffic = ::logTraffic)
        session = elm
        val obd = ObdClient(elm)
        when (val init = obd.initialize()) {
            is ObdResult.Ok -> {
                client = obd
                val vin = runCatching { obd.readVin() }.getOrNull()
                _state.value = LinkState.Ready(displayName, init.value, vin, demo)
            }
            is ObdResult.AdapterError -> {
                // El adaptador quedó conectado: se deja el cliente para usar la consola.
                client = obd
                _state.value = LinkState.Failed("Adaptador conectado, pero el carro no respondió: ${init.error.description}")
            }
            else -> _state.value = LinkState.Failed("Error al iniciar el adaptador")
        }
    }

    suspend fun disconnect() {
        client = null
        session?.close()
        session = null
        manager?.let { runCatching { it.disconnectNow() }; runCatching { it.close() } }
        manager = null
        _state.value = LinkState.Disconnected
    }

    private fun logTraffic(line: String) {
        _traffic.update { (it + line).takeLast(300) }
    }

    private val observer = object : ConnectionObserver {
        override fun onDeviceConnecting(device: BluetoothDevice) = Unit
        override fun onDeviceConnected(device: BluetoothDevice) = Unit
        override fun onDeviceFailedToConnect(device: BluetoothDevice, reason: Int) = Unit
        override fun onDeviceReady(device: BluetoothDevice) = Unit
        override fun onDeviceDisconnecting(device: BluetoothDevice) = Unit
        override fun onDeviceDisconnected(device: BluetoothDevice, reason: Int) {
            if (_state.value is LinkState.Ready || _state.value is LinkState.Initializing) {
                client = null
                session?.close()
                session = null
                _state.value = LinkState.Failed("Se perdió la conexión con el adaptador (motivo $reason)")
            }
        }
    }
}
