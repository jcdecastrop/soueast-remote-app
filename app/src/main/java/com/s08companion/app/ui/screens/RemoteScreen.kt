package com.s08companion.app.ui.screens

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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    val actions = rememberRemoteActions()
    val c = S08.colors
    val demo = state == CloudState.Demo
    val enabled = demo || (config.remoteReady && state is CloudState.Ready)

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
                    BigAction(remoteIcon(cmd), cmd.label, enabled) { actions.request(cmd) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(RemoteCommand.START, RemoteCommand.STOP).forEach { cmd ->
                    BigAction(remoteIcon(cmd), cmd.label, enabled) { actions.request(cmd) }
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
            actions.notice?.let {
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

    RemoteActionsDialog(actions, demo, vm::send)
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

