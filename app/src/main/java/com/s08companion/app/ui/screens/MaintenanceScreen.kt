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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.domain.ReminderId
import com.s08companion.app.ui.MaintenanceViewModel
import com.s08companion.app.ui.components.NumberField
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SecondaryButton
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MaintenanceScreen(onBack: () -> Unit, vm: MaintenanceViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val c = S08.colors
    val dateFormat = SimpleDateFormat("d MMM yyyy", Locale("es", "DO"))

    Column(Modifier.fillMaxSize()) {
        TopBar("Mantenimiento", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionLabel("Recordatorios")
            S08Card(padding = 6.dp) {
                ui.reminders.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 64.dp), color = c.divider, thickness = 0.5.dp)
                    val tone = when {
                        r.due -> c.warning
                        r.id == ReminderId.OIL_UNKNOWN -> c.textMuted
                        else -> c.ev
                    }
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(tone.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                            Icon(
                                when {
                                    r.due -> Icons.Outlined.ErrorOutline
                                    r.id == ReminderId.OIL_UNKNOWN -> Icons.Outlined.Info
                                    else -> Icons.Outlined.CheckCircle
                                },
                                contentDescription = null,
                                tint = tone,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.title, style = MaterialTheme.typography.titleMedium, color = c.text)
                            Text(r.detail, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton("Ya usé el motor de gasolina", vm::iceUsedNow, Modifier.fillMaxWidth())

            SectionLabel("Odómetro")
            S08Card(padding = 6.dp) {
                if (ui.odometerFromCar) {
                    Text(
                        "%.0f km, leído del carro.".format(ui.odometerKm ?: 0.0),
                        style = MaterialTheme.typography.bodyLarge,
                        color = c.text,
                        modifier = Modifier.padding(12.dp),
                    )
                } else {
                    NumberField(
                        "Kilometraje actual",
                        ui.odometerKm,
                        "km",
                        vm::setOdometer,
                        decimals = 0,
                        hint = "El carro no da el odómetro por OBD: anótalo y la app suma los viajes.",
                    )
                }
            }

            SectionLabel("Cambio de aceite")
            S08Card(padding = 6.dp) {
                Text(
                    buildString {
                        append("Último: ")
                        if (ui.lastOilChangeMs == null && ui.lastOilChangeKm == null) {
                            append("sin anotar")
                        } else {
                            ui.lastOilChangeMs?.let { append(dateFormat.format(Date(it))) }
                            ui.lastOilChangeKm?.let { append(" · %.0f km".format(it)) }
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.text,
                    modifier = Modifier.padding(12.dp),
                )
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = c.divider, thickness = 0.5.dp)
                NumberField("Cada", ui.oilIntervalKm, "km", { vm.setOilInterval(it, null) }, decimals = 0)
                NumberField("O cada", ui.oilIntervalMonths.toDouble(), "meses", { vm.setOilInterval(null, it.toInt()) }, decimals = 0)
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton("Hice el cambio de aceite hoy", vm::oilChangedNow, Modifier.fillMaxWidth())
            Text(
                "Revisa los intervalos en el manual del S08 DM. La app avisa con una notificación cuando un recordatorio vence.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textMuted,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
