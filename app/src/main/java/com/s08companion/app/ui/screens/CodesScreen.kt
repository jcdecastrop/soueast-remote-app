package com.s08companion.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.obd.LinkState
import com.s08companion.app.obd.protocol.DtcKind
import com.s08companion.app.ui.CodesViewModel
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SecondaryButton
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08

@Composable
fun CodesScreen(onBack: () -> Unit, onConnect: () -> Unit, vm: CodesViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    val c = S08.colors

    Column(Modifier.fillMaxSize()) {
        TopBar("Códigos de falla", onBack, action = {
            if (state is LinkState.Ready) {
                if (ui.loading) {
                    CircularProgressIndicator(Modifier.padding(12.dp).size(22.dp), strokeWidth = 2.dp, color = c.accent)
                } else {
                    IconButton(onClick = vm::read) { Icon(Icons.Outlined.Refresh, "Leer de nuevo", tint = c.text) }
                }
            }
        })
        if (state !is LinkState.Ready) {
            NotConnected(onConnect)
            return
        }
        LaunchedEffect(Unit) { if (ui.codes.isEmpty()) vm.read() }

        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                val mil = ui.status?.milOn == true
                S08Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape)
                                .background((if (mil) c.danger else c.ev).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (mil) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = if (mil) c.danger else c.ev,
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                if (mil) "Luz de falla encendida" else "Sin luz de falla",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.text,
                            )
                            Text(
                                ui.status?.let { "${it.dtcCount} códigos guardados según el carro" } ?: "Leyendo…",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textMuted,
                            )
                        }
                    }
                }
                ui.message?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = c.warning)
                }
            }

            DtcKind.entries.forEach { kind ->
                val list = ui.codes[kind] ?: return@forEach
                val tone = when (kind) {
                    DtcKind.STORED -> c.danger
                    DtcKind.PENDING -> c.warning
                    DtcKind.PERMANENT -> c.textMuted
                }
                item {
                    SectionLabel("${kind.label} · ${list.size}")
                    S08Card(padding = 6.dp) {
                        if (list.isEmpty()) {
                            Text("Ninguno", color = c.textMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                        }
                        list.forEachIndexed { i, dtc ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 22.dp), color = c.divider, thickness = 0.5.dp)
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(tone))
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(dtc.code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, color = c.text, style = MaterialTheme.typography.titleMedium)
                                    Text(dtc.system, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                                }
                                Text("Módulo ${dtc.ecu}", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
                SecondaryButton("Borrar códigos", { confirmClear = true }, Modifier.fillMaxWidth(), enabled = !ui.loading, color = c.danger)
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = c.surface,
            titleContentColor = c.text,
            textContentColor = c.textMuted,
            title = { Text("¿Borrar códigos de falla?") },
            text = {
                Text(
                    "Se apaga la luz de falla y se borran los datos guardados de la falla y los monitores " +
                        "de emisiones. Si la causa sigue, el código vuelve. Hazlo con el carro en contacto " +
                        "y el motor apagado.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; vm.clearConfirmed() }) { Text("Borrar", color = c.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar", color = c.text) } },
        )
    }
}
