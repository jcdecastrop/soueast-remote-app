package com.s08companion.app.ui.screens

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.cloud.CloudState
import com.s08companion.app.domain.RemoteCommand
import com.s08companion.app.ui.RemoteViewModel
import com.s08companion.app.ui.components.PrimaryButton
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.StatusDot
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08

private val icons: Map<RemoteCommand, ImageVector> = mapOf(
    RemoteCommand.UNLOCK to Icons.Outlined.LockOpen,
    RemoteCommand.LOCK to Icons.Outlined.Lock,
    RemoteCommand.TRUNK to Icons.Outlined.Inventory2,
    RemoteCommand.START to Icons.Outlined.PowerSettingsNew,
    RemoteCommand.STOP to Icons.Outlined.StopCircle,
)

/**
 * Fase 3: acciones remotas por el módulo 4G con relés sobre la llave de repuesto. Solo si el carro
 * no tiene T-Box activo. Cada acción pide confirmación y huella o PIN del teléfono.
 */
@Composable
fun RemoteScreen(onBack: () -> Unit, onSetup: () -> Unit, vm: RemoteViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val last by vm.lastCommand.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf<RemoteCommand?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val c = S08.colors
    val context = LocalContext.current
    val demo = state == CloudState.Demo
    val enabled = demo || (config.remoteReady && state is CloudState.Ready)

    fun authenticateThen(command: RemoteCommand) {
        val activity = context as? FragmentActivity ?: return
        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK
        val can = BiometricManager.from(context).canAuthenticate(authenticators)
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            if (demo) {
                notice = "Modo demo: el teléfono no tiene bloqueo de pantalla, así que no se pidió huella ni PIN."
                vm.send(command)
            } else {
                notice = "Configura un bloqueo de pantalla (huella o PIN) para usar los controles remotos."
            }
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    notice = null
                    vm.send(command)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    notice = errString.toString()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("${command.label} el S08 DM")
            .setSubtitle("Confirma que eres tú")
            .setAllowedAuthenticators(authenticators)
            .apply { if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) setNegativeButtonText("Cancelar") }
            .build()
        prompt.authenticate(info)
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Controles remotos", onBack, action = {
            IconButton(onClick = onSetup) { Icon(Icons.Outlined.Settings, "Ajustes del módulo", tint = c.text) }
        })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            when {
                config.hasTBox && !demo -> S08Card {
                    Text("Tu carro usa el T-Box oficial", style = MaterialTheme.typography.titleMedium, color = c.text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Marcaste en los ajustes que el carro tiene T-Box o SOUEAST Connect activo. Las acciones remotas se hacen con la app oficial; los relés del módulo quedan apagados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted,
                    )
                }
                !enabled -> S08Card {
                    Text("Controles sin configurar", style = MaterialTheme.typography.titleMedium, color = c.text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Necesitan el módulo 4G con relés sobre una llave de repuesto (instalado por un profesional), " +
                            "Firebase configurado y la clave de comandos, la misma que en el firmware. Solo hacen falta si el T-Box no se puede activar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted,
                    )
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("Ajustes del módulo", onSetup, Modifier.fillMaxWidth())
                }
                else -> {
                    val s = status
                    val ageMin = s?.let { (System.currentTimeMillis() - it.tsMs) / 60_000 }
                    StatusDot(
                        when {
                            demo -> "Modo demo: las acciones se simulan"
                            s == null -> "Sin noticias del módulo"
                            s.sleeping -> "Módulo en ahorro de energía: puede tardar hasta 15 min en ver el comando"
                            ageMin != null && ageMin > 5 -> "Último reporte hace $ageMin min"
                            else -> "Módulo en línea"
                        },
                        when {
                            demo -> c.accent
                            s == null || s.sleeping -> c.warning
                            else -> c.ev
                        },
                    )
                    if (s != null && !s.actionsEnabled && !demo) {
                        Text("El firmware tiene las acciones remotas desactivadas (REMOTE_ACTIONS_ENABLED).", style = MaterialTheme.typography.bodySmall, color = c.warning)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(RemoteCommand.UNLOCK, RemoteCommand.LOCK, RemoteCommand.TRUNK).forEach { cmd ->
                    BigAction(icons.getValue(cmd), cmd.label, enabled) { confirm = cmd }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(RemoteCommand.START, RemoteCommand.STOP).forEach { cmd ->
                    BigAction(icons.getValue(cmd), cmd.label, enabled) { confirm = cmd }
                }
            }

            last?.let { l ->
                Spacer(Modifier.height(24.dp))
                S08Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (l.ok == null) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = c.accent)
                            Spacer(Modifier.width(12.dp))
                        }
                        Column {
                            Text(l.command.label, style = MaterialTheme.typography.titleMedium, color = c.text)
                            Text(
                                when (l.ok) {
                                    null -> "Enviado, esperando respuesta del módulo…"
                                    true -> l.message ?: "Hecho"
                                    false -> l.message ?: "No se pudo"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = when (l.ok) { true -> c.ev; false -> c.danger; null -> c.textMuted },
                            )
                        }
                    }
                }
            }
            notice?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = c.warning, modifier = Modifier.padding(top = 12.dp))
            }

            SectionLabel("Seguridad")
            Text(
                "• Cada acción pide huella o PIN y va firmada (HMAC-SHA256); el módulo rechaza firmas falsas, comandos de más de 2 minutos y repetidos.\n" +
                    "• El módulo no ejecuta nada si el carro se está moviendo.\n" +
                    "• La llave de repuesto solo recibe energía durante el comando, para que nadie pueda arrancar el carro con ella adentro.\n" +
                    "• Encender deja el carro en READY con el aire, solo si se comprobó la secuencia del control y se activó en el firmware.\n" +
                    "• Avísale a tu seguro que instalaste el módulo.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textMuted,
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    confirm?.let { cmd ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = c.surface,
            titleContentColor = c.text,
            textContentColor = c.textMuted,
            title = { Text("¿${cmd.label} el carro?") },
            text = { Text(if (cmd == RemoteCommand.START) "El carro quedará en READY con el aire encendido. Asegúrate de que esté en un lugar abierto." else "Se enviará la orden al módulo del carro.") },
            confirmButton = {
                TextButton(onClick = { confirm = null; authenticateThen(cmd) }) { Text(cmd.label, color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar", color = c.text) } },
        )
    }
}

@Composable
private fun BigAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = S08.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        Box(
            Modifier.size(78.dp).clip(CircleShape).background(if (enabled) c.surfaceHigh else c.surface)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = if (enabled) c.text else c.textMuted.copy(alpha = 0.5f), modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) c.text else c.textMuted, textAlign = TextAlign.Center)
    }
}

