package com.s08companion.app.ui

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.s08companion.app.data.DiscoveryDao
import com.s08companion.app.data.SignalEntity
import com.s08companion.app.data.SnapshotEntity
import com.s08companion.app.data.SnapshotValueEntity
import com.s08companion.app.domain.DidChange
import com.s08companion.app.domain.DidDiscovery
import com.s08companion.app.domain.DidValue
import com.s08companion.app.domain.Formula
import com.s08companion.app.domain.Snapshot
import com.s08companion.app.obd.LinkState
import com.s08companion.app.obd.ObdConnectionManager
import com.s08companion.app.obd.ObdResult
import com.s08companion.app.obd.protocol.hexToBytes
import com.s08companion.app.obd.protocol.toHex
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class ExplorerUi(
    val module: String = "7E4",
    val from: Int = 0x1000,
    val to: Int = 0x10FF,
    val scanning: Boolean = false,
    val current: Int? = null,
    val done: Int = 0,
    val total: Int = 0,
    val noAnswer: Int = 0,
    val found: List<DidValue> = emptyList(),
    val message: String? = null,
)

/**
 * Explorador de DIDs (solo modo 22, lectura): recorre un rango en un módulo, guarda "fotos" de lo
 * que respondió con una etiqueta (andando, cargando, apagado) y muestra qué bytes cambian entre
 * fotos. Con eso se descubren los datos de la batería DM.
 */
@HiltViewModel
class ExplorerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val connection: ObdConnectionManager,
    private val dao: DiscoveryDao,
) : ViewModel() {

    val state = connection.state

    private val _ui = MutableStateFlow(ExplorerUi())
    val ui: StateFlow<ExplorerUi> = _ui.asStateFlow()

    val snapshots: StateFlow<List<Snapshot>> = combine(dao.snapshots(), dao.values()) { snaps, values ->
        snaps.map { s ->
            Snapshot(
                s.id, s.label, s.timeMs,
                values.filter { it.snapshotId == s.id }.map { DidValue(it.module, it.did, if (it.hex.isEmpty()) ByteArray(0) else it.hex.hexToBytes()) },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val changes: StateFlow<List<DidChange>> = snapshots.map { DidDiscovery.changes(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var job: Job? = null
    @Volatile private var cancel = false

    fun setModule(m: String) = _ui.update { it.copy(module = m.uppercase().filter { c -> c.isLetterOrDigit() }.take(8)) }
    fun setRange(from: Int, to: Int) = _ui.update { it.copy(from = minOf(from, to), to = maxOf(from, to)) }

    fun scan() {
        val client = connection.client ?: return
        val u = _ui.value
        if (u.scanning) return
        if (!u.module.matches(Regex("[0-9A-F]{3}|[0-9A-F]{8}"))) {
            _ui.update { it.copy(message = "El módulo debe ser 3 u 8 dígitos hexadecimales, por ejemplo 7E4.") }
            return
        }
        cancel = false
        val dids = (u.from..u.to).toList()
        _ui.update { it.copy(scanning = true, done = 0, total = dids.size, noAnswer = 0, found = it.found.filter { f -> f.module != u.module }, message = null) }
        job = viewModelScope.launch {
            var noAnswerStreak = 0
            client.readDids(u.module, dids, timeoutMs = 800) { did, result ->
                _ui.update { s ->
                    when (result) {
                        is ObdResult.Ok -> s.copy(current = did, done = s.done + 1, found = s.found + DidValue(u.module, did, result.value))
                        else -> s.copy(current = did, done = s.done + 1, noAnswer = s.noAnswer + if (result is ObdResult.AdapterError) 1 else 0)
                    }
                }
                noAnswerStreak = if (result is ObdResult.AdapterError) noAnswerStreak + 1 else 0
                if (noAnswerStreak >= 12) {
                    _ui.update { it.copy(message = "El módulo ${u.module} no responde: puede que no exista o que esté detrás del gateway.") }
                    false
                } else {
                    !cancel && isActive
                }
            }
            _ui.update { it.copy(scanning = false, current = null) }
        }
    }

    fun stop() {
        cancel = true
    }

    /** Vuelve a leer todos los DID encontrados y los guarda como una foto con [label]. */
    fun saveSnapshot(label: String) {
        val client = connection.client ?: return
        val found = _ui.value.found
        if (found.isEmpty()) {
            _ui.update { it.copy(message = "Primero recorre un rango para encontrar DIDs.") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(scanning = true, message = "Guardando foto «$label»…") }
            val values = mutableListOf<SnapshotValueEntity>()
            found.groupBy { it.module }.forEach { (module, list) ->
                client.readDids(module, list.map { it.did }, timeoutMs = 800).forEach { (did, r) ->
                    if (r is ObdResult.Ok) values += SnapshotValueEntity(0, module, did, r.value.toHex(""))
                }
            }
            val id = dao.insertSnapshot(SnapshotEntity(label = label, timeMs = System.currentTimeMillis()))
            dao.insertValues(values.map { it.copy(snapshotId = id) })
            _ui.update { it.copy(scanning = false, message = "Foto «$label» guardada con ${values.size} DIDs.") }
        }
    }

    fun deleteSnapshot(id: Long) {
        viewModelScope.launch {
            dao.deleteSnapshotValues(id)
            dao.deleteSnapshotRow(id)
        }
    }

    fun addSignal(name: String, unit: String, module: String, did: Int, formula: String, role: String): String? {
        val f = Formula.tryParse(formula).getOrElse { return it.message }
        viewModelScope.launch { dao.insertSignal(SignalEntity(name = name, unit = unit, module = module, did = did, formula = f.source, role = role)) }
        return null
    }

    /** Escribe el CSV de las fotos y devuelve su Uri para compartirlo. */
    suspend fun exportCsv(): Uri? = withContext(Dispatchers.IO) {
        val snaps = snapshots.first()
        if (snaps.isEmpty()) return@withContext null
        val dir = File(context.cacheDir, "exportes").apply { mkdirs() }
        val file = File(dir, "dids-s08dm.csv")
        file.writeText(DidDiscovery.toCsv(snaps))
        FileProvider.getUriForFile(context, "${context.packageName}.archivos", file)
    }

    fun clearMessage() = _ui.update { it.copy(message = null) }
}

data class SignalReading(val signal: SignalEntity, val value: Double?, val error: String?)

/** Pantalla de batería AV: lee las señales propias (DID + fórmula) cada 2 segundos. */
@HiltViewModel
class BatteryViewModel @Inject constructor(
    private val connection: ObdConnectionManager,
    private val dao: DiscoveryDao,
) : ViewModel() {

    val state = connection.state

    val signals: StateFlow<List<SignalEntity>> =
        dao.signals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _readings = MutableStateFlow<Map<Long, SignalReading>>(emptyMap())
    val readings: StateFlow<Map<Long, SignalReading>> = _readings.asStateFlow()

    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            while (isActive) {
                val client = connection.client
                val list = signals.value
                if (client != null && connection.state.value is LinkState.Ready && list.isNotEmpty()) {
                    _readings.value = SignalReader.read(client, list).associateBy { it.signal.id }
                }
                delay(2_000)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    fun add(name: String, unit: String, module: String, did: Int, formula: String, role: String): String? {
        val f = Formula.tryParse(formula).getOrElse { return it.message }
        if (!module.uppercase().matches(Regex("[0-9A-F]{3}|[0-9A-F]{8}"))) return "El módulo debe ser 3 u 8 dígitos hexadecimales."
        viewModelScope.launch {
            dao.insertSignal(SignalEntity(name = name.ifBlank { "Señal" }, unit = unit, module = module.uppercase(), did = did, formula = f.source, role = role))
        }
        return null
    }

    fun delete(id: Long) {
        viewModelScope.launch { dao.deleteSignal(id) }
    }

    override fun onCleared() = stop()
}

/** Lee un grupo de señales agrupando por módulo, para cambiar la cabecera lo menos posible. */
object SignalReader {
    suspend fun read(client: com.s08companion.app.obd.ObdClient, signals: List<SignalEntity>): List<SignalReading> {
        val out = mutableListOf<SignalReading>()
        signals.groupBy { it.module }.forEach { (module, list) ->
            val results = client.readDids(module, list.map { it.did }.distinct(), timeoutMs = 800)
            list.forEach { s ->
                out += when (val r = results[s.did]) {
                    is ObdResult.Ok -> runCatching { Formula.parse(s.formula).eval(r.value) }
                        .fold({ SignalReading(s, it, null) }, { SignalReading(s, null, it.message) })
                    is ObdResult.Negative -> SignalReading(s, null, "El módulo rechazó el DID (0x%02X)".format(r.nrc))
                    is ObdResult.AdapterError -> SignalReading(s, null, r.error.description)
                    is ObdResult.Unsupported -> SignalReading(s, null, r.reason)
                    null -> SignalReading(s, null, "Sin respuesta")
                }
            }
        }
        return out
    }
}
