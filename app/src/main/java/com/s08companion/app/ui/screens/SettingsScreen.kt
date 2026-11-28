package com.s08companion.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.BuildConfig
import com.s08companion.app.ui.ThemeViewModel
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.Segmented
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08
import com.s08companion.app.ui.theme.ThemeMode

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: ThemeViewModel = hiltViewModel()) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val c = S08.colors

    Column(Modifier.fillMaxSize()) {
        TopBar("Ajustes", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionLabel("Apariencia")
            S08Card {
                Text("Tema", style = MaterialTheme.typography.titleMedium, color = c.text)
                Spacer(Modifier.height(12.dp))
                Segmented(ThemeMode.entries, mode, { it.label }, vm::set)
                Spacer(Modifier.height(10.dp))
                Text(
                    "«Sistema» usa el modo claro u oscuro del teléfono.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                )
            }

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
