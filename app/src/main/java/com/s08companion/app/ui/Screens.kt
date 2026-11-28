package com.s08companion.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.obd.LinkState
import com.s08companion.app.obd.protocol.DtcKind

@Composable
private fun StatusBanner(state: LinkState) {
    val text = when (state) {
        LinkState.Disconnected -> "Sin conexión"
        is LinkState.Connecting -> "Conectando con ${state.deviceName}…"
        is LinkState.Initializing -> "Iniciando el adaptador y buscando el protocolo del carro…"
        is LinkState.Ready -> "Conectado a ${state.deviceName}"
        is LinkState.Failed -> state.message
    }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state is LinkState.Connecting || state is LinkState.Initializing) {
                CircularProgressIndicator(Modifier.width(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
            }
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun NeedsConnection(modifier: Modifier) {
    Column(modifier.padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Conecta el OBDLink CX en la pestaña Conexión.")
    }
}

// ---------------------------------------------------------------- Conexión

@Composable
fun ConnectScreen(modifier: Modifier, vm: ConnectViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val services by vm.services.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()

    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Spacer(Modifier.padding(top = 8.dp)); StatusBanner(state) }

        val ready = state as? LinkState.Ready
        if (ready != null) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Adaptador", fontWeight = FontWeight.Bold)
                        Text("Versión: ${ready.info.elmVersion ?: "?"}  ${ready.info.stnDevice ?: ""}")
                        Text("Protocolo: ${ready.info.protocol?.label ?: "desconocido"}")
                        Text("Batería 12 V: ${ready.info.batteryVoltage?.let { "%.1f V".format(it) } ?: "?"}")
                        Text("VIN: ${ready.vin ?: "no disponible"}")
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state) {
                    is LinkState.Ready, is LinkState.Failed -> OutlinedButton(onClick = vm::disconnect) { Text("Desconectar") }
                    else -> Unit
                }
                if (scanning) {
                    OutlinedButton(onClick = vm::stopScan) { Text("Detener búsqueda") }
                } else if (state !is LinkState.Ready) {
                    Button(onClick = vm::startScan) { Text("Buscar adaptador") }
                    OutlinedButton(onClick = vm::connectDemo) { Text("Modo demo") }
                }
            }
        }
        message?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }

        if (state !is LinkState.Ready) {
            items(devices, key = { it.address }) { d ->
                Card(
                    Modifier.fillMaxWidth().clickable(enabled = state !is LinkState.Connecting && state !is LinkState.Initializing) {
                        vm.connect(d)
                    },
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(d.name ?: "(sin nombre)", fontWeight = if (d.looksLikeObd) FontWeight.Bold else FontWeight.Normal)
                        Text("${d.address}  ·  ${d.rssi} dBm", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (services.isNotEmpty()) {
            item {
                HorizontalDivider()
                Text("Servicios GATT del adaptador", fontWeight = FontWeight.Bold)
                Text(
                    "Anota estos UUIDs en UuidCandidates.KNOWN. " +
                        (selection?.let { "En uso: servicio ${it.service.short()} (${it.source})." } ?: "Ninguno elegido."),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            items(services, key = { it.uuid.toString() }) { s ->
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("Servicio ${s.uuid}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    s.characteristics.forEach { c ->
                        val mark = when (c.uuid) {
                            selection?.write -> "  [escritura]"
                            selection?.notify -> "  [notificación]"
                            else -> ""
                        }
                        Text(
                            "  • ${c.uuid}: ${c.describeProperties()}$mark",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.padding(bottom = 16.dp)) }
    }
}

private fun java.util.UUID.short(): String = toString().substring(4, 8).uppercase()

// ---------------------------------------------------------------- Datos

@Composable
fun DashboardScreen(modifier: Modifier, vm: DashboardViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val values by vm.values.collectAsStateWithLifecycle()
    val supported by vm.supported.collectAsStateWithLifecycle()
    val battery by vm.battery.collectAsStateWithLifecycle()

    if (state !is LinkState.Ready) {
        NeedsConnection(modifier)
        return
    }
    DisposableEffect(Unit) {
        vm.start()
        onDispose { vm.stop() }
    }

    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Spacer(Modifier.padding(top = 8.dp))
            Text("Datos estándar OBD-II", style = MaterialTheme.typography.titleMedium)
            Text(
                "La batería de alto voltaje del DM no usa PID estándar: falta descubrir sus DID (modo 22).",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        item { ValueRow("Batería 12 V (adaptador)", battery?.let { "%.1f V".format(it) } ?: "…") }
        if (supported.isEmpty()) {
            item { Text("Leyendo qué datos soporta el carro…") }
        }
        items(supported, key = { it.code }) { pid ->
            ValueRow(pid.label, values[pid]?.formatted() ?: "…")
        }
    }
}

@Composable
private fun ValueRow(label: String, value: String) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(value, fontWeight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------- Códigos

@Composable
fun CodesScreen(modifier: Modifier, vm: CodesViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    if (state !is LinkState.Ready) {
        NeedsConnection(modifier)
        return
    }
    LaunchedEffect(Unit) { if (ui.codes.isEmpty()) vm.read() }

    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Spacer(Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = vm::read, enabled = !ui.loading) { Text("Leer códigos") }
                OutlinedButton(onClick = { confirmClear = true }, enabled = !ui.loading) { Text("Borrar…") }
                if (ui.loading) CircularProgressIndicator(Modifier.width(24.dp), strokeWidth = 2.dp)
            }
        }
        ui.status?.let { s ->
            item {
                ValueRow("Luz de falla (MIL)", if (s.milOn) "ENCENDIDA" else "apagada")
            }
        }
        ui.message?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        DtcKind.entries.forEach { kind ->
            val list = ui.codes[kind] ?: return@forEach
            item { Text("${kind.label} (${list.size})", style = MaterialTheme.typography.titleSmall) }
            if (list.isEmpty()) item { Text("Ninguno", style = MaterialTheme.typography.bodySmall) }
            items(list, key = { "${kind.name}-${it.ecu}-${it.code}" }) { dtc ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(dtc.code, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text("${dtc.system} · módulo ${dtc.ecu}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("¿Borrar códigos de falla?") },
            text = {
                Text(
                    "Se apaga la luz de falla y se borran los datos guardados de la falla y los monitores " +
                        "de emisiones. Si la causa sigue, el código vuelve. Hazlo con el carro en contacto " +
                        "y el motor apagado.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; vm.clearConfirmed() }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } },
        )
    }
}

// ---------------------------------------------------------------- Consola

@Composable
fun ConsoleScreen(modifier: Modifier, vm: ConsoleViewModel = hiltViewModel()) {
    val traffic by vm.traffic.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(traffic.size) { if (traffic.isNotEmpty()) listState.animateScrollToItem(traffic.lastIndex) }

    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Solo comandos de lectura (AT/ST de configuración, modos 01, 03, 07, 09, 0A, 19, 22). " +
                "Ejemplo para explorar un módulo: ATSH7E4 y luego 22F190.",
            style = MaterialTheme.typography.bodySmall,
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
            items(traffic) { line ->
                Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }
        notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Comando") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { vm.send(input); input = "" }),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { vm.send(input); input = "" }) { Text("Enviar") }
        }
    }
}
