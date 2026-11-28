package com.s08companion.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.BuildConfig
import com.s08companion.app.data.Provider
import com.s08companion.app.ui.ThemeViewModel
import com.s08companion.app.ui.VehicleSettingsViewModel
import com.s08companion.app.ui.components.NumberField
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.Segmented
import com.s08companion.app.ui.components.SwitchRow
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08
import com.s08companion.app.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    vm: ThemeViewModel = hiltViewModel(),
    vehicleVm: VehicleSettingsViewModel = hiltViewModel(),
) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val v by vehicleVm.vehicle.collectAsStateWithLifecycle()
    val c = S08.colors

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Ajustes", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionLabel("Apariencia")
            S08Card {
                Text("Tema", style = MaterialTheme.typography.titleMedium, color = c.text)
                Spacer(Modifier.height(12.dp))
                Segmented(ThemeMode.entries, mode, { it.label }, vm::set)
                Spacer(Modifier.height(10.dp))
                Text("«Sistema» usa el modo claro u oscuro del teléfono.", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
            }

            SectionLabel("Conexión")
            S08Card(padding = 6.dp) {
                SwitchRow(
                    "Conexión automática",
                    if (v.savedDeviceAddress == null) {
                        "Conéctate una vez al adaptador para activarla."
                    } else {
                        "Se conecta sola a ${v.savedDeviceName ?: v.savedDeviceAddress} al encender el carro y graba los viajes."
                    },
                    v.autoConnect,
                    vehicleVm::setAutoConnect,
                    enabled = v.savedDeviceAddress != null,
                )
                if (v.savedDeviceAddress != null) {
                    Line()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                        Text(
                            "Adaptador guardado: ${v.savedDeviceName ?: ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textMuted,
                            modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                        )
                        TextButton(onClick = vehicleVm::forgetDevice) { Text("Olvidar", color = c.danger) }
                    }
                }
            }

            SectionLabel("Electricidad")
            S08Card(padding = 6.dp) {
                Column(Modifier.padding(8.dp)) {
                    Text("Distribuidora", style = MaterialTheme.typography.bodyLarge, color = c.text)
                    Spacer(Modifier.height(10.dp))
                    Segmented(Provider.entries, v.provider, { it.label }, vehicleVm::setProvider)
                }
                Line()
                NumberField("Precio", v.electricityPerKwh, "RD$/kWh", vehicleVm::setElectricity, hint = "El de tu factura (tramo de consumo que te aplica)")
            }

            SectionLabel("Gasolina")
            S08Card(padding = 6.dp) {
                NumberField("Precio", v.gasolinePerGallon, "RD$/gal", vehicleVm::setGasoline, hint = "Precio semanal del combustible que usas")
                Line()
                NumberField("Carro de referencia", v.referenceL100, "L/100", vehicleVm::setReference, decimals = 1, hint = "Consumo de un carro de gasolina para calcular el ahorro")
            }

            SectionLabel("Vehículo")
            S08Card(padding = 6.dp) {
                NumberField("Batería útil", v.batteryKwh, "kWh", vehicleVm::setBattery, decimals = 1, hint = "Por confirmar en la ficha del S08 DM")
                Line()
                NumberField("Eficiencia de carga", v.chargeEfficiency * 100, "%", vehicleVm::setEfficiency, decimals = 0, hint = "Pérdidas del cargador; 90 % es típico")
            }
            Text(
                "Los valores por defecto son aproximados. Pon los tuyos para que los costos y el ahorro sean exactos.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textMuted,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            )

            SectionLabel("Acerca de")
            S08Card(padding = 6.dp) {
                About("Versión", BuildConfig.VERSION_NAME)
                Line()
                About("Vehículo", "Soueast S08 DM 2027")
                Line()
                About("Adaptador", "OBDLink CX · Bluetooth LE")
                Line()
                About("Seguridad", "Solo lectura")
            }
            Text(
                "La app solo hace pedidos de diagnóstico de lectura. Borrar códigos pide confirmación.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textMuted,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun About(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(14.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = S08.colors.text, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge, color = S08.colors.textMuted)
    }
}

@Composable
private fun Line() {
    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = S08.colors.divider, thickness = 0.5.dp)
}
