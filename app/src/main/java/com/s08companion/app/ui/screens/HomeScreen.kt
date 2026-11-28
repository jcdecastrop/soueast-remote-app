package com.s08companion.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ElectricalServices
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.obd.LinkState
import com.s08companion.app.ui.HomeViewModel
import com.s08companion.app.ui.Route
import com.s08companion.app.ui.SummaryViewModel
import com.s08companion.app.ui.components.CarIllustration
import com.s08companion.app.ui.components.LevelBar
import com.s08companion.app.ui.components.MenuRow
import com.s08companion.app.ui.components.QuickAction
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.StatusDot
import com.s08companion.app.ui.components.pesos
import com.s08companion.app.ui.theme.S08

@Composable
fun HomeScreen(
    go: (Route) -> Unit,
    vm: HomeViewModel = hiltViewModel(),
    summaryVm: SummaryViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val month by summaryVm.month.collectAsStateWithLifecycle()
    val due by summaryVm.dueReminders.collectAsStateWithLifecycle()
    val c = S08.colors
    val ready = state as? LinkState.Ready
    val busy = state is LinkState.Connecting || state is LinkState.Initializing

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

        if (ready?.demo == true) {
            item {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(c.accent.copy(alpha = 0.14f))
                        .padding(start = 18.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Modo demo: datos simulados",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.accent,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = vm::exitDemo) { Text("Salir", color = c.accent) }
                }
            }
        }

        item {
            Spacer(Modifier.height(24.dp))
            CarIllustration(Modifier.padding(horizontal = 36.dp), lightsOn = ready != null)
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

        if (ready == null && !busy) {
            item {
                Spacer(Modifier.height(28.dp))
                DemoCard(onClick = vm::startDemo)
            }
        }

        item {
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickAction(Icons.Outlined.Bluetooth, if (ready != null) "Conectado" else "Conectar", { go(Route.ADAPTER) }, active = ready != null)
                QuickAction(Icons.Outlined.Speed, "En vivo", { go(Route.LIVE) })
                QuickAction(Icons.Outlined.ErrorOutline, "Códigos", { go(Route.CODES) }, badge = ui.dtcCount)
                QuickAction(Icons.Outlined.Route, "Viajes", { go(Route.TRIPS) })
            }
            Spacer(Modifier.height(28.dp))
        }

        item {
            S08Card(padding = 8.dp) {
                MenuRow(
                    Icons.Outlined.Route, "Viajes",
                    if (month.trips == 0) "Se graban solos mientras estás conectado"
                    else "%.0f km este mes · %.0f %% eléctrico · ahorro %s".format(month.distanceKm, month.evSharePct, pesos(month.savingsDop)),
                    onClick = { go(Route.TRIPS) },
                )
                Divider()
                MenuRow(
                    Icons.Outlined.ElectricalServices, "Cargas",
                    if (month.charges == 0) "Costo en pesos según tu distribuidora"
                    else "%.0f kWh este mes · %s".format(month.chargeKwh, pesos(month.chargeCostDop)),
                    onClick = { go(Route.CHARGES) },
                )
                Divider()
                MenuRow(
                    Icons.Outlined.Build, "Mantenimiento",
                    if (due == 0) "Todo al día" else "$due recordatorio${if (due > 1) "s" else ""} pendiente${if (due > 1) "s" else ""}",
                    onClick = { go(Route.MAINTENANCE) },
                    tag = if (due > 0) "$due" else null,
                )
            }
            Spacer(Modifier.height(12.dp))
            S08Card(padding = 8.dp) {
                MenuRow(Icons.Outlined.Speed, "Diagnóstico en vivo", "Velocidad, RPM, temperaturas, 12 V", onClick = { go(Route.LIVE) })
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
                MenuRow(Icons.Outlined.Terminal, "Consola", "Comandos de lectura para explorar", onClick = { go(Route.CONSOLE) })
            }
            Spacer(Modifier.height(12.dp))
            S08Card(padding = 8.dp) {
                MenuRow(Icons.Outlined.BatteryChargingFull, "Batería de alto voltaje", "Señales propias del DM y explorador de DIDs", onClick = { go(Route.BATTERY) })
                Divider()
                MenuRow(Icons.Outlined.LocationOn, "Ubicación y alertas", "Mapa y avisos del módulo 4G", onClick = { go(Route.LOCATION) })
                Divider()
                MenuRow(Icons.Outlined.Key, "Controles remotos", "Abrir, cerrar y encender (sin T-Box)", onClick = { go(Route.REMOTE) })
            }
            Spacer(Modifier.height(12.dp))
            S08Card(padding = 8.dp) {
                MenuRow(
                    Icons.Outlined.Bluetooth, "Adaptador OBD",
                    ready?.info?.stnDevice ?: ready?.deviceName ?: "OBDLink CX · Bluetooth LE",
                    onClick = { go(Route.ADAPTER) },
                )
                Divider()
                MenuRow(Icons.Outlined.Settings, "Ajustes", "Tema, conexión automática, tarifas y precios", onClick = { go(Route.SETTINGS) })
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DemoCard(onClick: () -> Unit) {
    val c = S08.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Probar en modo demo", style = MaterialTheme.typography.titleMedium, color = c.text)
            Text("Sin carro ni adaptador: datos, viajes y cargas simulados", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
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
