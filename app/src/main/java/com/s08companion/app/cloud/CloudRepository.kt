package com.s08companion.app.cloud

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.messaging.FirebaseMessaging
import com.s08companion.app.domain.CommandSigner
import com.s08companion.app.domain.RemoteCommand
import com.s08companion.app.obd.ObdConnectionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.sin

data class ModuleStatus(
    val tsMs: Long = 0,
    val lat: Double? = null,
    val lon: Double? = null,
    val speedKmh: Double? = null,
    val sats: Int? = null,
    val v12: Double? = null,
    val running: Boolean = false,
    val charging: Boolean = false,
    val sleeping: Boolean = false,
    val rssi: Int? = null,
    val firmware: String? = null,
    val actionsEnabled: Boolean = false,
)

data class ModuleAlert(val id: String, val tsMs: Long, val type: String, val message: String, val lat: Double?, val lon: Double?)

data class TrackPoint(val tsMs: Long, val lat: Double, val lon: Double)

data class CommandState(val command: RemoteCommand, val id: String?, val sentAtMs: Long, val ok: Boolean? = null, val message: String? = null)

/** Estado de la conexión con la nube. */
sealed interface CloudState {
    data object NotConfigured : CloudState
    data object Connecting : CloudState
    data class Ready(val uid: String) : CloudState
    data class Error(val message: String) : CloudState
    data object Demo : CloudState
}

/**
 * Módulo 4G en Firebase (fases 2 y 3). Firebase se inicia en tiempo de ejecución con los datos
 * que el usuario pega en Ajustes del módulo; la autenticación es anónima y el dueño se fija en la
 * base de datos (/owners/<id del módulo> = uid que muestra la app).
 *
 * En modo demo devuelve datos simulados (ubicación en Santo Domingo, alertas y respuestas a
 * comandos) para probar las pantallas sin hardware.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class CloudRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: ModuleSettings,
    private val connection: ObdConnectionManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<CloudState>(CloudState.NotConfigured)
    private val _command = MutableStateFlow<CommandState?>(null)
    val lastCommand: StateFlow<CommandState?> = _command.asStateFlow()

    private val demoFlag = connection.state.map { connection.isDemo }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val state: StateFlow<CloudState> = combine(_state, demoFlag) { s, demo -> if (demo) CloudState.Demo else s }
        .stateIn(scope, SharingStarted.Eagerly, CloudState.NotConfigured)

    private val db: FirebaseDatabase?
        get() = if (FirebaseApp.getApps(context).isEmpty()) null else runCatching {
            FirebaseDatabase.getInstance(settings.config.value.databaseUrl)
        }.getOrNull()

    /** Llamar al abrir la app: inicia Firebase si está configurado e inicia sesión anónima. */
    fun start() {
        val c = settings.config.value
        if (!c.firebaseReady) {
            _state.value = CloudState.NotConfigured
            return
        }
        scope.launch {
            _state.value = CloudState.Connecting
            runCatching {
                if (FirebaseApp.getApps(context).isEmpty()) {
                    val options = FirebaseOptions.Builder()
                        .setProjectId(c.projectId)
                        .setApplicationId(c.appId)
                        .setApiKey(c.apiKey)
                        .setDatabaseUrl(c.databaseUrl)
                        .apply { if (c.senderId.isNotBlank()) setGcmSenderId(c.senderId) }
                        .build()
                    FirebaseApp.initializeApp(context, options)
                }
                val auth = FirebaseAuth.getInstance()
                val user = auth.currentUser ?: auth.signInAnonymously().await().user
                val uid = user?.uid ?: error("Sin usuario")
                _state.value = CloudState.Ready(uid)
                registerToken(uid)
            }.onFailure {
                Log.w(TAG, "Firebase", it)
                _state.value = CloudState.Error(it.message ?: it::class.java.simpleName)
            }
        }
    }

    private suspend fun registerToken(uid: String) {
        if (settings.config.value.senderId.isBlank()) return
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            saveToken(uid, token)
        }.onFailure { Log.w(TAG, "FCM", it) }
    }

    fun saveToken(uid: String, token: String) {
        db?.getReference("tokens/$uid/$token")?.setValue(true)
    }

    fun onNewToken(token: String) {
        val s = _state.value as? CloudState.Ready ?: return
        saveToken(s.uid, token)
    }

    // ---------------------------------------------------------------- Lecturas

    val status: Flow<ModuleStatus?> = state.flatMapLatest { s ->
        when (s) {
            CloudState.Demo -> demoStatus()
            is CloudState.Ready -> node("status").map { it?.let(::parseStatus) }
            else -> flowOf(null)
        }
    }

    val alerts: Flow<List<ModuleAlert>> = state.flatMapLatest { s ->
        when (s) {
            CloudState.Demo -> flowOf(demoAlerts())
            is CloudState.Ready -> node("alerts", limitLast = 50).map { snap ->
                snap?.children?.mapNotNull { a ->
                    ModuleAlert(
                        id = a.key ?: return@mapNotNull null,
                        tsMs = a.child("ts").getValue(Long::class.java) ?: 0,
                        type = a.child("type").getValue(String::class.java) ?: "",
                        message = a.child("msg").getValue(String::class.java) ?: "",
                        lat = a.child("lat").getValue(Double::class.java),
                        lon = a.child("lon").getValue(Double::class.java),
                    )
                }?.sortedByDescending { it.tsMs } ?: emptyList()
            }
            else -> flowOf(emptyList())
        }
    }

    val track: Flow<List<TrackPoint>> = state.flatMapLatest { s ->
        when (s) {
            CloudState.Demo -> flowOf(demoTrack())
            is CloudState.Ready -> node("history", limitLast = 120).map { snap ->
                snap?.children?.mapNotNull { p ->
                    val lat = p.child("lat").getValue(Double::class.java) ?: return@mapNotNull null
                    val lon = p.child("lon").getValue(Double::class.java) ?: return@mapNotNull null
                    TrackPoint(p.child("ts").getValue(Long::class.java) ?: 0, lat, lon)
                }?.sortedBy { it.tsMs } ?: emptyList()
            }
            else -> flowOf(emptyList())
        }
    }

    private fun node(child: String, limitLast: Int? = null): Flow<DataSnapshot?> = callbackFlow {
        val deviceId = settings.config.value.deviceId
        val database = db
        if (deviceId.isBlank() || database == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val ref = database.getReference("devices/$deviceId/$child")
        val query = if (limitLast != null) ref.orderByChild("ts").limitToLast(limitLast) else ref
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                _state.value = CloudState.Error(
                    if (error.code == DatabaseError.PERMISSION_DENIED) {
                        "Sin permiso: pon tu uid en /owners/$deviceId en la base de datos"
                    } else {
                        error.message
                    },
                )
                trySend(null)
            }
        }
        query.addValueEventListener(listener)
        awaitClose { query.removeEventListener(listener) }
    }

    private fun parseStatus(s: DataSnapshot) = ModuleStatus(
        tsMs = s.child("ts").getValue(Long::class.java) ?: 0,
        lat = s.child("lat").getValue(Double::class.java),
        lon = s.child("lon").getValue(Double::class.java),
        speedKmh = s.child("spd").getValue(Double::class.java),
        sats = s.child("sats").getValue(Int::class.java),
        v12 = s.child("v12").getValue(Double::class.java),
        running = s.child("running").getValue(Boolean::class.java) ?: false,
        charging = s.child("charging").getValue(Boolean::class.java) ?: false,
        sleeping = s.child("sleeping").getValue(Boolean::class.java) ?: false,
        rssi = s.child("rssi").getValue(Int::class.java),
        firmware = s.child("fw").getValue(String::class.java),
        actionsEnabled = s.child("actions").getValue(Boolean::class.java) ?: false,
    )

    // ---------------------------------------------------------------- Fase 3: comandos

    /**
     * Firma y envía un comando. La respuesta del módulo llega en /acks/<id>. Si el módulo está
     * dormido, puede tardar hasta un ciclo de reporte (15 minutos) en verlo; los comandos vencen a
     * los 2 minutos, así que en ese caso hay que repetirlo cuando el módulo despierte.
     */
    fun send(command: RemoteCommand) {
        val c = settings.config.value
        val now = System.currentTimeMillis()
        if (state.value == CloudState.Demo) {
            _command.value = CommandState(command, "demo", now)
            scope.launch {
                delay(2_500)
                when (command) {
                    RemoteCommand.START -> demoRunning.value = true
                    RemoteCommand.STOP -> demoRunning.value = false
                    else -> Unit
                }
                _command.update { it?.copy(ok = true, message = "Hecho (simulado)") }
            }
            return
        }
        if (!c.remoteReady) {
            _command.value = CommandState(command, null, now, ok = false, message = "Configura el módulo y la clave de comandos en Ajustes del módulo")
            return
        }
        val database = db ?: return
        val signed = CommandSigner.sign(command, c.hmacKeyHex, c.deviceId, now / 1000)
        val ref = database.getReference("devices/${c.deviceId}/commands").push()
        val id = ref.key
        _command.value = CommandState(command, id, now)
        scope.launch {
            runCatching { ref.setValue(signed.toMap()).await() }.onFailure {
                _command.update { s -> s?.copy(ok = false, message = "No se pudo enviar: ${it.message}") }
                return@launch
            }
            // Espera la respuesta del módulo hasta 3 minutos.
            val ack = withTimeoutOrNull(180_000) {
                ackFlow(c.deviceId, id!!).first { it != null }
            }
            _command.update { s ->
                s?.copy(
                    ok = ack?.first ?: false,
                    message = ack?.second ?: "El módulo no respondió (puede estar dormido o sin señal)",
                )
            }
        }
    }

    private fun ackFlow(deviceId: String, id: String): Flow<Pair<Boolean, String>?> = callbackFlow {
        val ref = db!!.getReference("devices/$deviceId/acks/$id")
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                if (s.exists()) {
                    trySend((s.child("ok").getValue(Boolean::class.java) ?: false) to (s.child("msg").getValue(String::class.java) ?: ""))
                } else {
                    trySend(null)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(false to error.message)
            }
        }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    // ---------------------------------------------------------------- Demo

    private val demoCenter = 18.4861 to -69.9312 // Santo Domingo

    /** En demo el carro está estacionado donde terminó el último recorrido; Encender y Apagar lo cambian. */
    private val demoRunning = MutableStateFlow(false)

    private fun demoStatus(): Flow<ModuleStatus> = demoRunning.flatMapLatest { running ->
        flow {
            val t = 39 * 3.0
            while (true) {
                emit(
                    ModuleStatus(
                        tsMs = System.currentTimeMillis(),
                        lat = demoCenter.first + 0.004 * sin(t / 20),
                        lon = demoCenter.second + 0.006 * cos(t / 20),
                        speedKmh = 0.0,
                        sats = 11,
                        v12 = if (running) 13.9 else 12.6,
                        running = running,
                        rssi = 22,
                        firmware = "demo",
                        actionsEnabled = true,
                    ),
                )
                delay(3_000)
            }
        }
    }

    private fun demoTrack(): List<TrackPoint> {
        val now = System.currentTimeMillis()
        return (0 until 40).map { i ->
            val t = i * 3.0
            TrackPoint(now - (40 - i) * 60_000L, demoCenter.first + 0.004 * sin(t / 20), demoCenter.second + 0.006 * cos(t / 20))
        }
    }

    private fun demoAlerts(): List<ModuleAlert> {
        val now = System.currentTimeMillis()
        return listOf(
            ModuleAlert("d1", now - 3_600_000L * 5, "carga", "La carga parece haber terminado", null, null),
            ModuleAlert("d2", now - 3_600_000L * 30, "bateria12v", "Batería de 12 V baja: 11.8 V", null, null),
            ModuleAlert("d3", now - 3_600_000L * 72, "movimiento", "El carro se movió estando apagado (¿grúa o robo?)", demoCenter.first, demoCenter.second),
        )
    }

    private companion object {
        const val TAG = "S08Cloud"
    }
}
