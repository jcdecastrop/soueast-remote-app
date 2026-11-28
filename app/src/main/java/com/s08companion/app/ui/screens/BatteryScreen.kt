package com.s08companion.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.obd.LinkState
import com.s08companion.app.ui.BatteryViewModel
import com.s08companion.app.ui.components.MetricTile
import com.s08companion.app.ui.components.PrimaryButton
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SecondaryButton
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.Segmented
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08

/** Papeles de una señal para los cálculos de viajes y cargas. */
internal val signalRoles = listOf("" to "Otro", "soc" to "% carga", "voltage" to "Voltaje", "current" to "Corriente", "temp" to "Temp.")

@Composable
fun BatteryScreen(onBack: () -> Unit, onExplore: () -> Unit, vm: BatteryViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val signals by vm.signals.collectAsStateWithLifecycle()
    val readings by vm.readings.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val c = S08.colors
    val ready = state is LinkState.Ready

    DisposableEffect(Unit) {
        vm.start()
        onDispose { vm.stop() }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Batería de alto voltaje", onBack, action = {
            IconButton(onClick = { adding = true }) { Icon(Icons.Outlined.Add, "Agregar señal", tint = c.text) }
        })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                S08Card {
                    Text("Datos propios del DM", style = MaterialTheme.typography.titleMedium, color = c.text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "La batería híbrida no usa datos OBD-II estándar. Cada señal es un DID de un módulo y una " +
                            "fórmula. Descúbrelas con el explorador en el carro y agrégalas aquí.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Abrir explorador", onExplore, Modifier.weight(1f))
                        SecondaryButton("Agregar", { adding = true })
                    }
                }
                if (!ready) {
                    Text(
                        "Sin conexión: conecta el adaptador (o el modo demo) para leer las señales.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.warning,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
            if (signals.isNotEmpty()) {
                item { SectionLabel("En vivo") }
                items(signals.chunked(2)) { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { s ->
                            val r = readings[s.id]
                            MetricTile(
                                s.name,
                                r?.value?.let { if (kotlin.math.abs(it) >= 100) "%.0f".format(it) else "%.1f".format(it) } ?: "—",
                                s.unit,
                                Modifier.weight(1f),
                                accent = if (s.role == "soc") c.ev else null,
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item { SectionLabel("Señales configuradas") }
                item {
                    S08Card(padding = 6.dp) {
                        signals.forEach { s ->
                            val r = readings[s.id]
                            Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        s.name + (signalRoles.firstOrNull { it.first == s.role && s.role.isNotEmpty() }?.let { " · ${it.second}" } ?: "") + if (s.demo) " · demo" else "",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = c.text,
                                    )
                                    Text("${s.module} · %04X · ${s.formula}".format(s.did), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = c.textMuted)
                                    r?.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.warning) }
                                }
                                IconButton(onClick = { vm.delete(s.id) }) { Icon(Icons.Outlined.Delete, "Borrar señal", tint = c.textMuted) }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (adding) {
        SignalDialog(
            initialModule = "7E4",
            initialDid = null,
            initialFormula = "(A*256+B)/10",
            onDismiss = { adding = false },
            onSave = { name, unit, module, did, formula, role ->
                vm.add(name, unit, module, did, formula, role).also { if (it == null) adding = false }
            },
        )
    }
}

/** Diálogo para crear una señal: nombre, unidad, módulo, DID, fórmula y papel. */
@Composable
internal fun SignalDialog(
    initialModule: String,
    initialDid: Int?,
    initialFormula: String,
    onDismiss: () -> Unit,
    onSave: (name: String, unit: String, module: String, did: Int, formula: String, role: String) -> String?,
) {
    val c = S08.colors
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var module by remember { mutableStateOf(initialModule) }
    var did by remember { mutableStateOf(initialDid?.let { "%04X".format(it) } ?: "") }
    var formula by remember { mutableStateOf(initialFormula) }
    var role by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.text,
        title = { Text("Nueva señal") },
        text = {
            Column {
                TextRow("Nombre", name) { name = it }
                TextRow("Unidad", unit) { unit = it }
                Row {
                    HexField("Módulo", module, 8) { module = it }
                    Spacer(Modifier.width(8.dp))
                    HexField("DID", did, 4) { did = it }
                }
                Spacer(Modifier.height(8.dp))
                TextRow("Fórmula", formula, mono = true) { formula = it }
                Text("A, B, C… son los bytes. Ej.: (A*256+B)/10 · S16(C,D)/10 · A-40", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                Spacer(Modifier.height(10.dp))
                Segmented(signalRoles.map { it.first }, role, { k -> signalRoles.first { it.first == k }.second }) { role = it }
                error?.let { Text(it, color = c.danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val d = did.toIntOrNull(16)
                error = if (d == null) "Pon el DID en hexadecimal, por ejemplo 1001." else onSave(name, unit, module, d, formula, role)
            }) { Text("Guardar", color = c.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = c.text) } },
    )
}

@Composable
private fun TextRow(label: String, value: String, mono: Boolean = false, onChange: (String) -> Unit) {
    val c = S08.colors
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceHigh).padding(horizontal = 12.dp, vertical = 10.dp)) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
