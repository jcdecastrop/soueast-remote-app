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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.ui.TripsViewModel
import com.s08companion.app.ui.components.LevelBar
import com.s08companion.app.ui.components.MetricTile
import com.s08companion.app.ui.components.Pill
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.components.pesos
import com.s08companion.app.ui.theme.S08
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dayFormat = SimpleDateFormat("EEE d MMM · h:mm a", Locale("es", "DO"))

@Composable
fun TripsScreen(onBack: () -> Unit, vm: TripsViewModel = hiltViewModel()) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    val c = S08.colors

    Column(Modifier.fillMaxSize()) {
        TopBar("Viajes", onBack)
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ESTE MES", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("%.0f".format(month.distanceKm), style = MaterialTheme.typography.displayMedium, color = c.text)
                        Text(" km", style = MaterialTheme.typography.titleLarge, color = c.textMuted, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Text("${month.trips} viajes · %.0f %% en eléctrico".format(month.evSharePct), style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
                    Spacer(Modifier.height(12.dp))
                    LevelBar((month.evSharePct / 100).toFloat(), c.ev, Modifier.width(200.dp))
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricTile("Ahorro", pesos(month.savingsDop).removePrefix("RD$ "), "RD$", Modifier.weight(1f), accent = c.ev)
                    MetricTile("Gasolina", month.l100?.let { "%.1f".format(it) } ?: "—", "L/100", Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricTile("Batería", month.kwh100?.let { "%.1f".format(it) } ?: "—", "kWh/100", Modifier.weight(1f))
                    MetricTile("Carga", "%.0f".format(month.chargeKwh), "kWh", Modifier.weight(1f))
                }
                Text(
                    "El ahorro compara con un carro de gasolina de referencia (cámbialo en Ajustes). " +
                        "Los kWh de batería salen de la caída del porcentaje y no cuentan la regeneración.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                )
            }

            if (rows.isEmpty()) {
                item {
                    Text(
                        "Todavía no hay viajes. Se guardan solos mientras el adaptador está conectado.",
                        color = c.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            } else {
                item { SectionLabel("Historial") }
            }
            items(rows, key = { it.trip.id }) { row ->
                val t = row.trip
                val s = row.stats
                S08Card(Modifier.padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(dayFormat.format(Date(t.startMs)).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, color = c.text)
                            Text(
                                "${(t.endMs - t.startMs) / 60_000} min · máx. %.0f km/h".format(t.maxSpeedKmh),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textMuted,
                            )
                        }
                        if (t.demo) Pill("Demo", c.surfaceHigh, c.textMuted)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat("%.1f km".format(t.distanceKm), "distancia")
                        Stat("%.0f %%".format(s.evSharePct), "eléctrico")
                        Stat(s.l100?.let { "%.1f".format(it) } ?: "—", "L/100 km")
                        Stat(pesos(s.savingsDop), "ahorro")
                    }
                    Spacer(Modifier.height(10.dp))
                    LevelBar((s.evSharePct / 100).toFloat(), c.ev)
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
internal fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, color = S08.colors.text)
        Text(label, style = MaterialTheme.typography.bodySmall, color = S08.colors.textMuted)
    }
}
