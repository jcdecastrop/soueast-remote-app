package com.s08companion.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.s08companion.app.ble.BleScanner
import com.s08companion.app.ble.FoundDevice
import com.s08companion.app.obd.LinkState
import com.s08companion.app.obd.ObdConnectionManager
import com.s08companion.app.obd.ObdResult
import com.s08companion.app.obd.elm.CommandBlockedException
import com.s08companion.app.obd.protocol.Dtc
import com.s08companion.app.obd.protocol.DtcKind
import com.s08companion.app.obd.protocol.MonitorStatus
import com.s08companion.app.obd.protocol.Pid
import com.s08companion.app.obd.protocol.PidValue
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import com.s08companion.app.service.LinkController
import com.s08companion.app.ui.theme.ThemeMode
import com.s08companion.app.ui.theme.ThemeRepository
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel @Inject constructor(private val repo: ThemeRepository) : ViewModel() {
    val mode: StateFlow<ThemeMode> = repo.mode
    fun set(mode: ThemeMode) = repo.set(mode)
}

data class HomeUiState(
    val hybridBattery: Double? = null,
    val battery12v: Double? = null,
    val milOn: Boolean = false,
    val dtcCount: Int = 0,
)

/** Resumen para la pantalla de inicio: batería híbrida, 12 V y luz de falla, cada 3 segundos. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val connection: ObdConnectionManager,
    private val link: LinkController,
) : ViewModel() {

    val state = connection.state

    init {
        link.onAppStart()
    }

    fun startDemo() {
        viewModelScope.launch { link.startDemo() }
    }

    fun exitDemo() {
        viewModelScope.launch { link.disconnect() }
    }

    private val _ui = MutableStateFlow(HomeUiState())
    val ui: StateFlow<HomeUiState> = _ui.asStateFlow()

    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            connection.state.collectLatest { link ->
                if (link !is LinkState.Ready) {
                    _ui.value = HomeUiState()
                    return@collectLatest
                }
                val client = connection.client ?: return@collectLatest
                while (isActive) {
                    val soc = (client.readPid(Pid.HYBRID_BATTERY_REMAINING) as? ObdResult.Ok)?.value?.firstOrNull()?.value
                    val status = client.readMonitorStatus()
                    _ui.value = HomeUiState(soc, client.readAdapterVoltage(), status?.milOn == true, status?.dtcCount ?: 0)
                    delay(3_000)
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

@HiltViewModel
class ConnectViewModel @Inject constructor(
    private val scanner: BleScanner,
    private val connection: ObdConnectionManager,
    private val link: LinkController,
) : ViewModel() {

    val state = connection.state
    val services = connection.discoveredServices
    val selection = connection.selection

    private val _devices = MutableStateFlow<List<FoundDevice>>(emptyList())
    val devices: StateFlow<List<FoundDevice>> = _devices.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var scanJob: Job? = null

    fun startScan() {
        if (!scanner.isBluetoothOn) {
            _message.value = "Enciende el Bluetooth del teléfono."
            return
        }
        scanJob?.cancel()
        _devices.value = emptyList()
        _message.value = null
        _scanning.value = true
        scanJob = viewModelScope.launch {
            launch { delay(15_000); stopScan() }
            scanner.scan()
                .catch { _message.value = it.message }
                .collect { found ->
                    _devices.update { list ->
                        (list.filterNot { it.address == found.address } + found)
                            .sortedWith(compareByDescending<FoundDevice> { it.looksLikeObd }.thenByDescending { it.rssi })
                    }
                }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _scanning.value = false
    }

    fun connect(device: FoundDevice) {
        stopScan()
        viewModelScope.launch { link.connect(device.device, device.name ?: device.address) }
    }

    fun connectDemo() {
        stopScan()
        viewModelScope.launch { link.startDemo() }
    }

    fun disconnect() {
        viewModelScope.launch { link.disconnect() }
    }
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val connection: ObdConnectionManager,
) : ViewModel() {

    val state = connection.state

    private val _values = MutableStateFlow<Map<Pid, PidValue>>(emptyMap())
    val values: StateFlow<Map<Pid, PidValue>> = _values.asStateFlow()

    private val _supported = MutableStateFlow<List<Pid>>(emptyList())
    val supported: StateFlow<List<Pid>> = _supported.asStateFlow()

    private val _battery = MutableStateFlow<Double?>(null)
    val battery: StateFlow<Double?> = _battery.asStateFlow()

    private val _polling = MutableStateFlow(false)
    val polling: StateFlow<Boolean> = _polling.asStateFlow()

    private var job: Job? = null

    fun start() {
        val client = connection.client ?: return
        if (job?.isActive == true) return
        _polling.value = true
        job = viewModelScope.launch {
            if (_supported.value.isEmpty()) {
                val codes = client.supportedPids()
                _supported.value = Pid.dashboard.filter { it.code in codes }
            }
            while (isActive && connection.state.value is LinkState.Ready) {
                for (pid in _supported.value) {
                    val result = client.readPid(pid)
                    if (result is ObdResult.Ok) {
                        result.value.firstOrNull()?.let { v -> _values.update { it + (pid to v) } }
                    }
                }
                _battery.value = client.readAdapterVoltage()
                delay(300)
            }
            _polling.value = false
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _polling.value = false
    }

    override fun onCleared() {
        stop()
    }
}

data class CodesUiState(
    val loading: Boolean = false,
    val status: MonitorStatus? = null,
    val codes: Map<DtcKind, List<Dtc>> = emptyMap(),
    val message: String? = null,
)

@HiltViewModel
class CodesViewModel @Inject constructor(
    private val connection: ObdConnectionManager,
) : ViewModel() {

    val state = connection.state

    private val _ui = MutableStateFlow(CodesUiState())
    val ui: StateFlow<CodesUiState> = _ui.asStateFlow()

    fun read() {
        val client = connection.client ?: return
        viewModelScope.launch {
            _ui.value = _ui.value.copy(loading = true, message = null)
            val status = client.readMonitorStatus()
            val codes = mutableMapOf<DtcKind, List<Dtc>>()
            val errors = mutableListOf<String>()
            for (kind in DtcKind.entries) {
                when (val r = client.readDtcs(kind)) {
                    is ObdResult.Ok -> codes[kind] = r.value
                    is ObdResult.Negative -> codes[kind] = emptyList() // el módulo no soporta esa lista
                    is ObdResult.AdapterError -> errors += "${kind.label}: ${r.error.description}"
                    is ObdResult.Unsupported -> errors += "${kind.label}: ${r.reason}"
                }
            }
            _ui.value = CodesUiState(false, status, codes, errors.joinToString("\n").ifEmpty { null })
        }
    }

    /** Solo se llama desde el diálogo de confirmación. */
    fun clearConfirmed() {
        val client = connection.client ?: return
        viewModelScope.launch {
            _ui.value = _ui.value.copy(loading = true, message = null)
            val msg = when (val r = client.clearDtcs(userConfirmed = true)) {
                is ObdResult.Ok -> "Códigos borrados."
                is ObdResult.Negative -> "El módulo rechazó el borrado (código 0x%02X). Puede requerir el carro en contacto y el motor apagado.".format(r.nrc)
                is ObdResult.AdapterError -> "No se pudo borrar: ${r.error.description}"
                is ObdResult.Unsupported -> r.reason
            }
            _ui.value = _ui.value.copy(loading = false, message = msg)
            read()
        }
    }
}

@HiltViewModel
class ConsoleViewModel @Inject constructor(
    private val connection: ObdConnectionManager,
) : ViewModel() {

    val state = connection.state
    val traffic = connection.traffic

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun send(command: String) {
        val client = connection.client
        if (client == null) {
            _notice.value = "Conecta el adaptador primero."
            return
        }
        val clean = command.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _notice.value = try {
                client.raw(clean)
                null
            } catch (e: CommandBlockedException) {
                e.message
            }
        }
    }
}
