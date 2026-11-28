package com.s08companion.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.cloud.CloudState
import com.s08companion.app.domain.CommandSigner
import com.s08companion.app.ui.ModuleSettingsViewModel
import com.s08companion.app.ui.components.LabeledField
import com.s08companion.app.ui.components.PrimaryButton
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.StatusDot
import com.s08companion.app.ui.components.SwitchRow
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08

@Composable
fun ModuleSettingsScreen(onBack: () -> Unit, vm: ModuleSettingsViewModel = hiltViewModel()) {
    val saved by vm.config.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    var c by remember(saved) { mutableStateOf(saved) }
    var message by remember { mutableStateOf<String?>(null) }
    val colors = S08.colors
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Módulo 4G", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            S08Card {
                when (val s = state) {
                    is CloudState.Ready -> {
                        StatusDot("Conectado a Firebase", colors.ev)
                        Spacer(Modifier.height(8.dp))
                        Text("Tu uid (ponlo en /owners/${c.deviceId.ifBlank { "<id del módulo>" }}):", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                        Row {
                            Text(s.uid, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = colors.text, modifier = Modifier.weight(1f).padding(top = 12.dp))
                            TextButton(onClick = { copy(context, "uid", s.uid, sensitive = false); message = "uid copiado" }) { Text("Copiar", color = colors.accent) }
                        }
                    }
                    is CloudState.Error -> StatusDot("Error: ${s.message}", colors.danger)
                    CloudState.Connecting -> StatusDot("Conectando…", colors.warning)
                    CloudState.Demo -> StatusDot("Modo demo activo: sal del demo para usar el módulo real", colors.accent)
                    CloudState.NotConfigured -> StatusDot("Sin configurar", colors.textMuted)
                }
            }

            SectionLabel("Firebase (Configuración del proyecto → Tus apps)")
            S08Card(padding = 8.dp) {
                LabeledField("ID del proyecto", c.projectId, { c = c.copy(projectId = it) }, hint = "mi-s08")
                LabeledField("ID de la app (mobilesdk_app_id)", c.appId, { c = c.copy(appId = it) }, hint = "1:1234567890:android:abc…", mono = true)
                LabeledField("Clave de API", c.apiKey, { c = c.copy(apiKey = it) }, hint = "AIza…", mono = true)
                LabeledField("URL de Realtime Database", c.databaseUrl, { c = c.copy(databaseUrl = it) }, hint = "https://mi-s08-default-rtdb.firebaseio.com")
                LabeledField("Número del proyecto (para notificaciones)", c.senderId, { c = c.copy(senderId = it) }, hint = "1234567890")
            }

            SectionLabel("Módulo")
            S08Card(padding = 8.dp) {
                LabeledField("ID del módulo (DEVICE_ID del firmware)", c.deviceId, { c = c.copy(deviceId = it) }, mono = true)
            }

            SectionLabel("Fase 3: acciones remotas")
            S08Card(padding = 8.dp) {
                SwitchRow(
                    "El carro tiene T-Box activo",
                    "Si SOUEAST Connect funciona, no hacen falta relés: los controles quedan apagados.",
                    c.hasTBox,
                    { c = c.copy(hasTBox = it) },
                )
                LabeledField("Clave de comandos (COMMAND_HMAC_KEY_HEX)", c.hmacKeyHex, { c = c.copy(hmacKeyHex = it.trim()) }, hint = "64 caracteres hex", secret = true, mono = true)
                Row {
                    TextButton(onClick = { c = c.copy(hmacKeyHex = vm.newKey()); message = "Clave nueva generada: cópiala al firmware y guarda" }) { Text("Generar clave", color = colors.accent) }
                    TextButton(
                        onClick = { copy(context, "Clave de comandos", c.hmacKeyHex, sensitive = true); message = "Clave copiada. Pégala en config.h y borra el portapapeles." },
                        enabled = CommandSigner.isValidKey(c.hmacKeyHex),
                    ) { Text("Copiar", color = colors.accent) }
                }
            }

            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.warning, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Guardar y conectar", {
                message = when {
                    c.hmacKeyHex.isNotEmpty() && !CommandSigner.isValidKey(c.hmacKeyHex) -> "La clave de comandos debe tener 64 caracteres hex."
                    else -> { vm.save(c); "Guardado. Si cambiaste los datos de Firebase, cierra y abre la app." }
                }
            }, Modifier.fillMaxWidth())
            Text(
                "Los datos se guardan cifrados en el teléfono. La guía paso a paso está en firebase/README.md del repositorio.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}

private fun copy(context: Context, label: String, text: String, sensitive: Boolean) {
    val clip = ClipData.newPlainText(label, text)
    if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}
