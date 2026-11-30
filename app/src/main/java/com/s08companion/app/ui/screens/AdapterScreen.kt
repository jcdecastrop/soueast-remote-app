package com.s08companion.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.automirrored.outlined.BluetoothSearching
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.obd.LinkState
import com.s08companion.app.ui.ConnectViewModel
import com.s08companion.app.ui.components.MenuRow
import com.s08companion.app.ui.components.PrimaryButton
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SecondaryButton
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.StatusDot
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08

@Composable
fun AdapterScreen(onBack: () -> Unit, vm: ConnectViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val services by vm.services.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    var showServices by remember { mutableStateOf(false) }
    val c = S08.colors
    val busy = state is LinkState.Connecting || state is LinkState.Initializing
    val (statusText, statusColor) = linkStatus(state)

    Column(Modifier.fillMaxSize()) {
        TopBar("Adaptador OBD", onBack)
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                S08Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(statusText, statusColor)
                        if (busy) {
                            Spacer(Modifier.weight(1f))
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.accent)
                        }
                    }
                    (state as? LinkState.Failed)?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it.message, style = MaterialTheme.typography.bodyMedium, color = c.text)
                    }
                    (state as? LinkState.Ready)?.let { r ->
                        Spacer(Modifier.height(14.dp))
                        InfoLine("Aparato", r.info.stnDevice ?: r.deviceName)
                        InfoLine("Intérprete", r.info.elmVersion ?: "—")
                        InfoLine("Protocolo", r.info.protocol?.label ?: "desconocido")
                        InfoLine("Batería 12 V", r.info.batteryVoltage?.let { "%.1f V".format(it) } ?: "—")
                        InfoLine("VIN", r.vin ?: "no disponible")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        state is LinkState.Ready || state is LinkState.Failed ->
                            SecondaryButton("Desconectar", vm::disconnect, Modifier.weight(1f), color = c.danger)
                        scanning -> SecondaryButton("Detener búsqueda", vm::stopScan, Modifier.weight(1f))
                        else -> {
                            PrimaryButton("Buscar adaptador", vm::startScan, Modifier.weight(1f), enabled = !busy)
                            SecondaryButton("Modo demo", vm::connectDemo, enabled = !busy)
                        }
                    }
                }
                message?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = c.danger)
                }
            }

            if (state !is LinkState.Ready && (scanning || devices.isNotEmpty())) {
                item { SectionLabel(if (scanning) "Buscando aparatos cercanos…" else "Aparatos cercanos") }
                item {
                    S08Card(padding = 8.dp) {
                        if (devices.isEmpty()) {
                            Text("Todavía nada. Enciende el carro para despertar el adaptador.", color = c.textMuted, modifier = Modifier.padding(12.dp))
                        }
                        devices.forEachIndexed { i, d ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 48.dp), color = c.divider, thickness = 0.5.dp)
                            MenuRow(
                                if (d.looksLikeObd) Icons.Outlined.Bluetooth else Icons.AutoMirrored.Outlined.BluetoothSearching,
                                d.name ?: "(sin nombre)",
                                "${d.address} · ${d.rssi} dBm",
                                onClick = if (busy) null else ({ vm.connect(d) }),
                                tag = if (d.looksLikeObd) "OBD" else null,
                            )
                        }
                    }
                }
            }

            if (services.isNotEmpty()) {
                item {
                    SectionLabel("Servicios GATT (${services.size})")
                    S08Card(padding = 8.dp) {
                        MenuRow(
                            Icons.Outlined.Bluetooth,
                            if (showServices) "Ocultar servicios" else "Ver servicios y características",
                            selection?.let { "En uso: ${it.service.toString().substring(4, 8).uppercase()} (${it.source})" }
                                ?: "Ninguno reconocido: anota los UUIDs en UuidCandidates.KNOWN",
                            onClick = { showServices = !showServices },
                        )
                    }
                }
                if (showServices) {
                    items(services, key = { it.uuid.toString() }) { s ->
                        Column(Modifier.padding(vertical = 8.dp, horizontal = 6.dp)) {
                            Text(s.uuid.toString(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = c.text)
                            s.characteristics.forEach { ch ->
                                val mark = when (ch.uuid) {
                                    selection?.write -> "  ← escritura"
                                    selection?.notify -> "  ← notificación"
                                    else -> ""
                                }
                                Text(
                                    "  ${ch.uuid.toString().substring(0, 8)}…  ${ch.describeProperties()}$mark",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (mark.isNotEmpty()) c.accent else c.textMuted,
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = S08.colors.textMuted, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = S08.colors.text)
    }
}
