package com.s08companion.app.ui.screens

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.s08companion.app.domain.RemoteCommand
import com.s08companion.app.ui.theme.S08

internal fun remoteIcon(command: RemoteCommand): ImageVector = when (command) {
    RemoteCommand.UNLOCK -> Icons.Outlined.LockOpen
    RemoteCommand.LOCK -> Icons.Outlined.Lock
    RemoteCommand.TRUNK -> Icons.Outlined.Inventory2
    RemoteCommand.START -> Icons.Outlined.PowerSettingsNew
    RemoteCommand.STOP -> Icons.Outlined.StopCircle
}

/** Estado del flujo de una acción remota: confirmar, huella o PIN, y enviar. Lo usan Inicio y Controles remotos. */
@Stable
class RemoteActionsState {
    var confirm by mutableStateOf<RemoteCommand?>(null)
        internal set
    var notice by mutableStateOf<String?>(null)
        internal set

    fun request(command: RemoteCommand) {
        confirm = command
    }
}

@Composable
fun rememberRemoteActions(): RemoteActionsState = remember { RemoteActionsState() }

/**
 * Diálogo de confirmación y huella o PIN del teléfono. Solo llama a [send] después de las dos.
 * En demo, si el teléfono no tiene bloqueo de pantalla, envía igual (es simulado).
 */
@Composable
fun RemoteActionsDialog(actions: RemoteActionsState, demo: Boolean, send: (RemoteCommand) -> Unit) {
    val context = LocalContext.current
    val c = S08.colors
    val cmd = actions.confirm ?: return
    AlertDialog(
        onDismissRequest = { actions.confirm = null },
        containerColor = c.surface,
        titleContentColor = c.text,
        textContentColor = c.textMuted,
        title = { Text("¿${cmd.label} el carro?") },
        text = {
            Text(
                if (cmd == RemoteCommand.START) "El carro quedará en READY con el aire encendido. Asegúrate de que esté en un lugar abierto."
                else "Se enviará la orden al módulo del carro.",
            )
        },
        confirmButton = {
            TextButton(onClick = {
                actions.confirm = null
                authenticateThen(context, cmd, demo, actions, send)
            }) { Text(cmd.label, color = c.accent) }
        },
        dismissButton = { TextButton(onClick = { actions.confirm = null }) { Text("Cancelar", color = c.text) } },
    )
}

private fun authenticateThen(
    context: Context,
    command: RemoteCommand,
    demo: Boolean,
    actions: RemoteActionsState,
    send: (RemoteCommand) -> Unit,
) {
    val activity = context as? FragmentActivity ?: return
    val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK
    val can = BiometricManager.from(context).canAuthenticate(authenticators)
    if (can != BiometricManager.BIOMETRIC_SUCCESS) {
        if (demo) {
            actions.notice = "Modo demo: el teléfono no tiene bloqueo de pantalla, así que no se pidió huella ni PIN."
            send(command)
        } else {
            actions.notice = "Configura un bloqueo de pantalla (huella o PIN) para usar los controles remotos."
        }
        return
    }
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(context),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                actions.notice = null
                send(command)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                actions.notice = errString.toString()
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
