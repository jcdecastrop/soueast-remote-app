package com.s08companion.app.auto

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.lifecycleScope
import com.s08companion.app.obd.LinkState
import com.s08companion.app.obd.ObdConnectionManager
import com.s08companion.app.obd.ObdResult
import com.s08companion.app.obd.protocol.Dtc
import com.s08companion.app.obd.protocol.DtcKind
import com.s08companion.app.service.DriveRecorder
import com.s08companion.app.service.LinkController
import com.s08companion.app.service.LiveDrive
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android Auto: pantalla sencilla para la pantalla del S08 con el estado del carro y los códigos
 * de falla. Al abrirse la sesión, si la conexión automática está activa, arranca la conexión con el
 * adaptador guardado.
 *
 * No se pudo probar en un carro ni en el emulador de Android Auto. Una app instalada fuera de Play
 * Store solo aparece si se activa el modo desarrollador de Android Auto y "Fuentes desconocidas".
 */
@AndroidEntryPoint
class S08CarAppService : CarAppService() {

    @Inject lateinit var connection: ObdConnectionManager
    @Inject lateinit var recorder: DriveRecorder
    @Inject lateinit var link: LinkController

    override fun createHostValidator(): HostValidator {
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        return if (debuggable) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }
    }

    override fun onCreateSession(): Session {
        runCatching { link.onAppStart() }
        return object : Session() {
            override fun onCreateScreen(intent: Intent): Screen = DashboardCarScreen(carContext, connection, recorder)
        }
    }
}

private class DashboardCarScreen(
    carContext: CarContext,
    private val connection: ObdConnectionManager,
    private val recorder: DriveRecorder,
) : Screen(carContext) {

    private var link: LinkState = LinkState.Disconnected
    private var live = LiveDrive()
    private var volts: Double? = null
    private var dtcCount: Int? = null
    private var milOn = false

    init {
        lifecycleScope.launch {
            combine(connection.state, recorder.live) { l, d -> l to d }.collect { (l, d) ->
                link = l
                live = d
                invalidate()
            }
        }
        // Datos lentos: 12 V y luz de falla, cada 15 segundos.
        lifecycleScope.launch {
            while (isActive) {
                val client = connection.client
                if (client != null && connection.state.value is LinkState.Ready) {
                    volts = runCatching { client.readAdapterVoltage() }.getOrNull()
                    runCatching { client.readMonitorStatus() }.getOrNull()?.let {
                        milOn = it.milOn
                        dtcCount = it.dtcCount
                    }
                    invalidate()
                }
                delay(15_000)
            }
        }
    }

    override fun onGetTemplate(): Template {
        val ready = link as? LinkState.Ready
        val pane = Pane.Builder()
        pane.addRow(
            Row.Builder()
                .setTitle("Batería híbrida")
                .addText(live.socPct?.let { "%.0f %%".format(it) } ?: "—")
                .build(),
        )
        pane.addRow(
            Row.Builder()
                .setTitle("Velocidad")
                .addText(
                    buildString {
                        append(live.speedKmh?.let { "%.0f km/h".format(it) } ?: "—")
                        if (live.tripActive) append("  ·  viaje %.1f km".format(live.tripKm))
                        if (live.charging) append("  ·  cargando")
                    },
                )
                .build(),
        )
        pane.addRow(
            Row.Builder()
                .setTitle("Batería 12 V")
                .addText(volts?.let { "%.1f V".format(it) } ?: "—")
                .build(),
        )
        pane.addRow(
            Row.Builder()
                .setTitle("Códigos de falla")
                .addText(
                    when {
                        ready == null -> "Sin conexión"
                        dtcCount == null -> "Leyendo…"
                        milOn -> "Luz de falla encendida · $dtcCount guardados"
                        else -> "Sin luz de falla"
                    },
                )
                .build(),
        )
        pane.addAction(
            Action.Builder()
                .setTitle("Ver códigos")
                .setBackgroundColor(CarColor.BLUE)
                .setOnClickListener { screenManager.push(CodesCarScreen(carContext, connection)) }
                .build(),
        )
        if (ready == null) pane.setLoading(link is LinkState.Connecting || link is LinkState.Initializing)

        val title = when (val l = link) {
            is LinkState.Ready -> "S08 DM · ${if (l.demo) "demo" else "conectado"}"
            is LinkState.Connecting, is LinkState.Initializing -> "S08 DM · conectando…"
            else -> "S08 DM · sin adaptador"
        }
        return PaneTemplate.Builder(pane.build())
            .setTitle(title)
            .setHeaderAction(Action.APP_ICON)
            .build()
    }

}

private class CodesCarScreen(carContext: CarContext, private val connection: ObdConnectionManager) : Screen(carContext) {

    private var loading = true
    private var codes: List<Pair<DtcKind, Dtc>> = emptyList()
    private var error: String? = null

    init {
        lifecycleScope.launch {
            val client = connection.client
            if (client == null) {
                error = "Sin conexión con el adaptador"
            } else {
                val all = mutableListOf<Pair<DtcKind, Dtc>>()
                for (kind in DtcKind.entries) {
                    (client.readDtcs(kind) as? ObdResult.Ok)?.value?.forEach { all += kind to it }
                }
                codes = all
            }
            loading = false
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val builder = ListTemplate.Builder().setTitle("Códigos de falla").setHeaderAction(Action.BACK)
        if (loading) return builder.setLoading(true).build()
        val list = ItemList.Builder()
        when {
            error != null -> list.addItem(Row.Builder().setTitle(error!!).build())
            codes.isEmpty() -> list.addItem(Row.Builder().setTitle("Sin códigos de falla").build())
            else -> codes.take(6).forEach { (kind, dtc) ->
                list.addItem(Row.Builder().setTitle(dtc.code).addText("${kind.label} · ${dtc.system} · módulo ${dtc.ecu}").build())
            }
        }
        return builder.setSingleList(list.build()).build()
    }
}
