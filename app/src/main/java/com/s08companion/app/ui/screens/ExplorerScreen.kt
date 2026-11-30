package com.s08companion.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.domain.DidDiscovery
import com.s08companion.app.domain.DidValue
import com.s08companion.app.obd.LinkState
import com.s08companion.app.obd.protocol.toHex
import com.s08companion.app.ui.ExplorerViewModel
import com.s08companion.app.ui.components.PrimaryButton
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SecondaryButton
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExplorerScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: ExplorerViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val snapshots by vm.snapshots.collectAsStateWithLifecycle()
    val changes by vm.changes.collectAsStateWithLifecycle()
    var signalFrom by remember { mutableStateOf<DidValue?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = S08.colors
    val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    val time = SimpleDateFormat("d MMM h:mm a", Locale("es", "DO"))

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Explorador de DIDs", onBack)
        if (state !is LinkState.Ready) {
            NotConnected(onConnect)
            return
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                Text(
                    "Recorre DIDs (pedidos 22 de solo lectura) en un módulo. Guarda una foto andando, otra " +
                        "cargando y otra apagado: los bytes que cambian son candidatos a carga, voltaje o corriente.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                )
                SectionLabel("Módulo")
                Chips(DidDiscovery.commonModules.map { (k, v) -> k to "$k · $v" }, ui.module, vm::setModule)
                Spacer(Modifier.height(8.dp))
                SectionLabel("Rango")
                Chips(DidDiscovery.suggestedRanges.map { (r, label) -> "%04X-%04X".format(r.first, r.last) to label }, "%04X-%04X".format(ui.from, ui.to)) { key ->
                    val (a, b) = key.split("-").map { it.toInt(16) }
                    vm.setRange(a, b)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HexField("Módulo", ui.module, 8) { vm.setModule(it) }
                    Spacer(Modifier.width(8.dp))
                    HexField("Desde", "%04X".format(ui.from), 4) { it.toIntOrNull(16)?.let { v -> vm.setRange(v, ui.to) } }
                    Spacer(Modifier.width(8.dp))
                    HexField("Hasta", "%04X".format(ui.to), 4) { it.toIntOrNull(16)?.let { v -> vm.setRange(ui.from, v) } }
                }
                Spacer(Modifier.height(12.dp))
                if (ui.scanning) {
                    SecondaryButton("Detener", vm::stop, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { if (ui.total > 0) ui.done / ui.total.toFloat() else 0f },
                        modifier = Modifier.fillMaxWidth(),
                        color = c.accent,
                        trackColor = c.surfaceHigh,
                    )
                } else {
                    PrimaryButton("Recorrer ${ui.to - ui.from + 1} DIDs en ${ui.module}", vm::scan, Modifier.fillMaxWidth())
                }
                Text(
                    buildString {
                        if (ui.total > 0) append("${ui.done}/${ui.total} · ")
                        ui.current?.let { append("DID %04X · ".format(it)) }
                        append("${ui.found.size} encontrados")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
                ui.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.warning, modifier = Modifier.padding(top = 4.dp)) }
            }

            if (ui.found.isNotEmpty()) {
                item { SectionLabel("Encontrados (${ui.found.size}) · toca uno para crear una señal") }
                item {
                    S08Card(padding = 6.dp) {
                        ui.found.forEachIndexed { i, v ->
                            if (i > 0) HorizontalDivider(color = c.divider, thickness = 0.5.dp)
                            Column(Modifier.fillMaxWidth().clickable { signalFrom = v }.padding(10.dp)) {
                                Text("${v.module} · %04X · ${v.bytes.size} bytes".format(v.did), style = MaterialTheme.typography.titleSmall, color = c.text)
                                Text(v.bytes.toHex().ifEmpty { "(vacío)" }, style = mono, color = c.textMuted)
                                ascii(v.bytes)?.let { Text("“$it”", style = mono, color = c.textMuted) }
                            }
                        }
                    }
                }
            }

            item {
                SectionLabel("Fotos (${snapshots.size})")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Andando", "Cargando", "Apagado").forEach { label ->
                        SecondaryButton(label, { vm.saveSnapshot(label) }, Modifier.weight(1f), enabled = !ui.scanning && ui.found.isNotEmpty())
                    }
                }
                Spacer(Modifier.height(8.dp))
                snapshots.forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${s.label} · ${time.format(Date(s.timeMs))} · ${s.values.size} DIDs", style = MaterialTheme.typography.bodyMedium, color = c.text, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.deleteSnapshot(s.id) }) { Icon(Icons.Outlined.Delete, "Borrar foto", tint = c.textMuted) }
                    }
                }
                if (snapshots.isNotEmpty()) {
                    TextButton(onClick = {
                        scope.launch {
                            vm.exportCsv()?.let { uri ->
                                val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(Intent.createChooser(send, "Exportar fotos de DIDs"))
                            }
                        }
                    }) { Text("Exportar fotos en CSV", color = c.accent) }
                }
            }

            if (changes.isNotEmpty()) {
                item { SectionLabel("Cambian entre fotos (${changes.size})") }
                items(changes, key = { "${it.module}:${it.did}" }) { ch ->
                    S08Card(Modifier.padding(bottom = 8.dp), padding = 12.dp) {
                        Text(
                            "${ch.module} · %04X · bytes ${ch.changingBytes.sorted().joinToString(",") { ('A' + it).toString() }}".format(ch.did),
                            style = MaterialTheme.typography.titleSmall,
                            color = c.text,
                        )
                        snapshots.zip(ch.perSnapshot).forEach { (s, b) ->
                            Text("${s.label.padEnd(9)} ${b?.toHex() ?: "—"}", style = mono, color = c.textMuted)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    signalFrom?.let { v ->
        SignalDialog(
            initialModule = v.module,
            initialDid = v.did,
            initialFormula = if (v.bytes.size >= 2) "(A*256+B)/10" else "A",
            onDismiss = { signalFrom = null },
            onSave = { name, unit, module, did, formula, role ->
                vm.addSignal(name, unit, module, did, formula, role).also { if (it == null) signalFrom = null }
            },
        )
    }
}

private fun ascii(b: ByteArray): String? {
    if (b.size < 3) return null
    val printable = b.count { it in 0x20..0x7E }
    return if (printable >= b.size * 0.8) b.map { if (it in 0x20..0x7E) it.toInt().toChar() else '.' }.joinToString("") else null
}

/** Fila de cápsulas seleccionables con desplazamiento horizontal. */
@Composable
internal fun Chips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val c = S08.colors
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            val sel = key == selected
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (sel) androidx.compose.ui.graphics.Color.White else c.text,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) c.accent else c.surfaceHigh)
                    .clickable { onSelect(key) }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** Campo corto para hexadecimal (módulo o DID). */
@Composable
internal fun HexField(label: String, value: String, maxLen: Int, onChange: (String) -> Unit) {
    val c = S08.colors
    var text by remember(value) { mutableStateOf(value) }
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
        Box(Modifier.width(96.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceHigh).padding(horizontal = 12.dp, vertical = 10.dp)) {
            BasicTextField(
                value = text,
                onValueChange = { new ->
                    text = new.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(maxLen)
                    onChange(text)
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
        }
    }
}
