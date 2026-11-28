package com.s08companion.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.obd.LinkState
import com.s08companion.app.ui.HomeViewModel
import com.s08companion.app.ui.Route
import com.s08companion.app.ui.components.CarIllustration
import com.s08companion.app.ui.components.LevelBar
import com.s08companion.app.ui.components.MenuRow
import com.s08companion.app.ui.components.QuickAction
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.StatusDot
import com.s08companion.app.ui.theme.S08

@Composable
fun HomeScreen(go: (Route) -> Unit, vm: HomeViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val c = S08.colors
    val ready = state as? LinkState.Ready

    DisposableEffect(Unit) {
        vm.start()
        onDispose { vm.stop() }
    }

    val (statusText, statusColor) = linkStatus(state)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("S08 DM", style = MaterialTheme.typography.headlineMedium, color = c.text)
                    Spacer(Modifier.height(4.dp))
                    StatusDot(statusText, statusColor)
                }
                IconButton(onClick = { go(Route.SETTINGS) }) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Ajustes", tint = c.text)
                }
            }
        }

        item {
            Spacer(Modifier.height(28.dp))
            CarIllustration(Modifier.padding(horizontal = 4.dp), lightsOn = ready != null)
            Spacer(Modifier.height(20.dp))
        }

        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        ui.hybridBattery?.let { "%.0f".format(it) } ?: "—",
                        style = MaterialTheme.typography.displayMedium,
                        color = c.text,
                    )
                    if (ui.hybridBattery != null) {
                        Text("%", style = MaterialTheme.typography.titleLarge, color = c.textMuted, modifier = Modifier.padding(bottom = 8.dp, start = 2.dp))
                    }
                }
                Text(
                    buildString {
                        append("Batería híbrida")
                        ui.battery12v?.let { append("  ·  12 V: %.1f V".format(it)) }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textMuted,
                )
                Spacer(Modifier.height(12.dp))
                LevelBar(((ui.hybridBattery ?: 0.0) / 100).toFloat(), c.ev, Modifier.width(180.dp))
            }
        }

        item {
            Spacer(Modifier.height(32.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickAction(Icons.Outlined.Bluetooth, if (ready != null) "Conectado" else "Conectar", { go(Route.ADAPTER) }, active = ready != null)
                QuickAction(Icons.Outlined.Speed, "En vivo", { go(Route.LIVE) })
                QuickAction(Icons.Outlined.ErrorOutline, "Códigos", { go(Route.CODES) }, badge = ui.dtcCount)
                QuickAction(Icons.Outlined.Terminal, "Consola", { go(Route.CONSOLE) })
            }
            Spacer(Modifier.height(28.dp))
        }

        item {
            S08Card(padding = 8.dp) {
                MenuRow(
                    Icons.Outlined.Speed, "Diagnóstico en vivo", "Velocidad, RPM, temperaturas, 12 V",
                    onClick = { go(Route.LIVE) },
                )
                Divider()
                MenuRow(
                    Icons.Outlined.ErrorOutline, "Códigos de falla",
                    when {
                        ready == null -> "Leer y borrar códigos"
                        ui.milOn -> "Luz de falla encendida · ${ui.dtcCount} guardados"
                        else -> "Sin luz de falla"
                    },
                    onClick = { go(Route.CODES) },
                )
                Divider()
                MenuRow(Icons.Outlined.BatteryChargingFull, "Batería de alto voltaje", "Carga, voltaje, temperatura y salud", tag = "Pronto")
                Divider()
                MenuRow(Icons.Outlined.LocationOn, "Ubicación y alertas", "Módulo 4G con GPS", tag = "Fase 2")
                Divider()
                MenuRow(Icons.Outlined.Key, "Controles remotos", "Abrir, cerrar y encender", tag = "Fase 3")
            }
            Spacer(Modifier.height(12.dp))
            S08Card(padding = 8.dp) {
                MenuRow(
                    Icons.Outlined.Bluetooth, "Adaptador OBD",
                    ready?.info?.stnDevice ?: ready?.deviceName ?: "OBDLink CX · Bluetooth LE",
                    onClick = { go(Route.ADAPTER) },
                )
                Divider()
                MenuRow(Icons.Outlined.Settings, "Ajustes", "Tema claro u oscuro", onClick = { go(Route.SETTINGS) })
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(Modifier.padding(start = 48.dp), color = S08.colors.divider, thickness = 0.5.dp)
}

@Composable
internal fun linkStatus(state: LinkState) = with(S08.colors) {
    when (state) {
        LinkState.Disconnected -> "Adaptador desconectado" to textMuted
        is LinkState.Connecting -> "Conectando…" to warning
        is LinkState.Initializing -> "Iniciando el adaptador…" to warning
        is LinkState.Ready -> "Conectado · ${state.deviceName}" to ev
        is LinkState.Failed -> "Error de conexión" to danger
    }
}
