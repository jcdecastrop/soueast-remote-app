package com.s08companion.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.obd.LinkState
import com.s08companion.app.obd.protocol.Pid
import com.s08companion.app.ui.DashboardViewModel
import com.s08companion.app.ui.components.MetricTile
import com.s08companion.app.ui.components.Pill
import com.s08companion.app.ui.components.PrimaryButton
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08

@Composable
fun LiveDataScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: DashboardViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val values by vm.values.collectAsStateWithLifecycle()
    val supported by vm.supported.collectAsStateWithLifecycle()
    val battery by vm.battery.collectAsStateWithLifecycle()
    val c = S08.colors

    Column(Modifier.fillMaxSize()) {
        TopBar("En vivo", onBack)
        if (state !is LinkState.Ready) {
            NotConnected(onConnect)
            return
        }
        DisposableEffect(Unit) {
            vm.start()
            onDispose { vm.stop() }
        }

        val speed = values[Pid.SPEED]?.value
        val rpm = values[Pid.RPM]?.value
        val tiles = buildList {
            add(Triple("Batería 12 V", battery?.let { "%.1f".format(it) } ?: "—", "V"))
            supported.filter { it != Pid.SPEED }.forEach { pid ->
                add(Triple(shortLabel(pid), values[pid]?.value?.let { format(pid, it) } ?: "—", pid.unit))
            }
        }

        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(speed?.let { "%.0f".format(it) } ?: "—", style = MaterialTheme.typography.displayLarge, color = c.text)
                    Text("km/h", style = MaterialTheme.typography.titleMedium, color = c.textMuted)
                    Spacer(Modifier.height(14.dp))
                    when {
                        rpm == null -> Unit
                        rpm < 1.0 -> Pill("Modo eléctrico", c.ev.copy(alpha = 0.15f), c.ev)
                        else -> Pill("Motor de gasolina · %.0f rpm".format(rpm), c.warning.copy(alpha = 0.15f), c.warning)
                    }
                }
            }
            if (supported.isEmpty()) {
                item { Text("Leyendo qué datos soporta el carro…", color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
            items(tiles.chunked(2)) { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (label, value, unit) -> MetricTile(label, value, unit, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            item {
                Text(
                    "La batería de alto voltaje del DM no usa datos estándar: falta descubrir sus códigos (modo 22).",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }
    }
}

private fun format(pid: Pid, v: Double): String = when (pid.unit) {
    "rpm", "km/h", "km", "°C", "s", "kPa" -> "%.0f".format(v)
    else -> "%.1f".format(v)
}

private fun shortLabel(pid: Pid): String = when (pid) {
    Pid.COOLANT_TEMP -> "Refrigerante"
    Pid.MODULE_VOLTAGE -> "Módulo de control"
    Pid.FUEL_LEVEL -> "Combustible"
    Pid.HYBRID_BATTERY_REMAINING -> "Batería híbrida"
    Pid.ENGINE_LOAD -> "Carga del motor"
    Pid.INTAKE_TEMP -> "Admisión"
    Pid.AMBIENT_TEMP -> "Ambiente"
    Pid.FUEL_RATE -> "Consumo"
    else -> pid.label
}

@Composable
internal fun NotConnected(onConnect: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Sin conexión", style = MaterialTheme.typography.titleLarge, color = S08.colors.text)
        Text(
            "Conecta el OBDLink CX (o usa el modo demo) para ver los datos del carro.",
            style = MaterialTheme.typography.bodyMedium,
            color = S08.colors.textMuted,
            textAlign = TextAlign.Center,
        )
        PrimaryButton("Conectar adaptador", onConnect)
    }
}
