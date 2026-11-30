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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.ui.ChargesViewModel
import com.s08companion.app.ui.components.MetricTile
import com.s08companion.app.ui.components.NumberField
import com.s08companion.app.ui.components.Pill
import com.s08companion.app.ui.components.PrimaryButton
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.components.pesos
import com.s08companion.app.ui.theme.S08
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val chargeFormat = SimpleDateFormat("EEE d MMM · h:mm a", Locale("es", "DO"))

@Composable
fun ChargesScreen(onBack: () -> Unit, vm: ChargesViewModel = hiltViewModel()) {
    val list by vm.list.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    val vehicle by vm.vehicle.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val c = S08.colors

    Column(Modifier.fillMaxSize()) {
        TopBar("Cargas", onBack, action = {
            IconButton(onClick = { adding = true }) { Icon(Icons.Outlined.Add, "Registrar carga", tint = c.text) }
        })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ESTE MES", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    Text(pesos(month.chargeCostDop), style = MaterialTheme.typography.displayMedium, color = c.text)
                    Text(
                        "${month.charges} cargas · %.1f kWh · ${vehicle.provider.label} a RD$ %.2f/kWh".format(month.chargeKwh, vehicle.electricityPerKwh),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricTile("Energía", "%.1f".format(month.chargeKwh), "kWh", Modifier.weight(1f))
                    MetricTile(
                        "Costo por 100 km",
                        if (month.distanceKm > 0) "%.0f".format(month.chargeCostDop / month.distanceKm * 100) else "—",
                        "RD$",
                        Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Registrar una carga", { adding = true }, Modifier.fillMaxWidth())
                Text(
                    "Con el carro apagado y cargando, el puerto OBD puede no responder: anota la carga a mano " +
                        "con los kWh del cargador o con el porcentaje inicial y final.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                )
            }
            if (list.isNotEmpty()) item { SectionLabel("Historial") }
            items(list, key = { it.id }) { ch ->
                S08Card(Modifier.padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(chargeFormat.format(Date(ch.startMs)).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, color = c.text)
                            Text(
                                "${ch.provider} · ${if (ch.source == "manual") "anotada a mano" else "detectada"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textMuted,
                            )
                        }
                        if (ch.demo) Pill("Demo", c.surfaceHigh, c.textMuted)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat("%.1f kWh".format(ch.gridKwh), "energía")
                        Stat(
                            if (ch.startSoc != null && ch.endSoc != null) "%.0f→%.0f %%".format(ch.startSoc, ch.endSoc) else "—",
                            "batería",
                        )
                        val hours = (ch.endMs - ch.startMs) / 3_600_000.0
                        Stat("%.1f h".format(hours), "duración")
                        Stat(pesos(ch.costDop), "costo")
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (adding) {
        var start by remember { mutableStateOf<Double?>(null) }
        var end by remember { mutableStateOf<Double?>(null) }
        var kwh by remember { mutableStateOf<Double?>(null) }
        var hours by remember { mutableStateOf<Double?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { adding = false },
            containerColor = c.surface,
            titleContentColor = c.text,
            title = { Text("Registrar una carga") },
            text = {
                Column {
                    NumberField("Batería al empezar", start, "%", { start = it }, decimals = 0)
                    NumberField("Batería al terminar", end, "%", { end = it }, decimals = 0)
                    NumberField("Energía (opcional)", kwh, "kWh", { kwh = it }, hint = "Del cargador o el medidor")
                    NumberField("Duración (opcional)", hours, "h", { hours = it })
                    error?.let { Text(it, color = c.danger, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    error = vm.addManual(start, end, kwh, hours)
                    if (error == null) adding = false
                }) { Text("Guardar", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancelar", color = c.text) } },
        )
    }
}
