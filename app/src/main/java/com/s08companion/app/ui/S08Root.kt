package com.s08companion.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.s08companion.app.ui.components.CarIllustration
import com.s08companion.app.ui.components.PrimaryButton
import com.s08companion.app.ui.screens.AdapterScreen
import com.s08companion.app.ui.screens.CodesScreen
import com.s08companion.app.ui.screens.ConsoleScreen
import com.s08companion.app.ui.screens.HomeScreen
import com.s08companion.app.ui.screens.LiveDataScreen
import com.s08companion.app.ui.screens.SettingsScreen
import com.s08companion.app.ui.screens.TripsScreen
import com.s08companion.app.ui.screens.ChargesScreen
import com.s08companion.app.ui.screens.MaintenanceScreen
import com.s08companion.app.ui.screens.BatteryScreen
import com.s08companion.app.ui.screens.ExplorerScreen
import com.s08companion.app.ui.screens.LocationScreen
import com.s08companion.app.ui.screens.ModuleSettingsScreen
import com.s08companion.app.ui.screens.RemoteScreen
import com.s08companion.app.ui.theme.S08

enum class Route { HOME, ADAPTER, LIVE, CODES, CONSOLE, SETTINGS, TRIPS, CHARGES, MAINTENANCE, BATTERY, EXPLORER, LOCATION, REMOTE, MODULE }

private val blePermissions: Array<String>
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

/** Se piden junto con Bluetooth; las notificaciones son opcionales (recordatorios y estado del viaje). */
private val requestedPermissions: Array<String>
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        blePermissions + Manifest.permission.POST_NOTIFICATIONS
    } else {
        blePermissions
    }

@Composable
fun S08Root() {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(blePermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED })
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = blePermissions.all { result[it] == true || ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }

    Box(Modifier.fillMaxSize().background(S08.colors.background).systemBarsPadding()) {
        if (!granted) {
            PermissionGate { launcher.launch(requestedPermissions) }
            return@Box
        }

        // Pila de pantallas guardada por nombre para sobrevivir a la rotación.
        var stack by rememberSaveable { mutableStateOf(listOf(Route.HOME.name)) }
        val go: (Route) -> Unit = { stack = stack + it.name }
        val back: () -> Unit = { if (stack.size > 1) stack = stack.dropLast(1) }
        BackHandler(enabled = stack.size > 1, onBack = back)
        val saveable = rememberSaveableStateHolder()

        AnimatedContent(
            targetState = stack,
            transitionSpec = {
                val forward = targetState.size >= initialState.size
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(260)) { it / 6 * dir } + fadeIn(tween(260)))
                    .togetherWith(slideOutHorizontally(tween(200)) { -it / 6 * dir } + fadeOut(tween(200)))
            },
            label = "navegacion",
        ) { current ->
            // Guarda el estado (por ejemplo, el desplazamiento) de cada pantalla al volver atrás.
            saveable.SaveableStateProvider(current.joinToString("/")) {
            when (Route.valueOf(current.last())) {
                Route.HOME -> HomeScreen(go)
                Route.ADAPTER -> AdapterScreen(back)
                Route.LIVE -> LiveDataScreen(back, onConnect = { go(Route.ADAPTER) })
                Route.CODES -> CodesScreen(back, onConnect = { go(Route.ADAPTER) })
                Route.CONSOLE -> ConsoleScreen(back, onExplore = { go(Route.EXPLORER) })
                Route.SETTINGS -> SettingsScreen(back)
                Route.TRIPS -> TripsScreen(back)
                Route.CHARGES -> ChargesScreen(back)
                Route.MAINTENANCE -> MaintenanceScreen(back)
                Route.BATTERY -> BatteryScreen(back, onExplore = { go(Route.EXPLORER) })
                Route.EXPLORER -> ExplorerScreen(back, onConnect = { go(Route.ADAPTER) })
                Route.LOCATION -> LocationScreen(back, onSetup = { go(Route.MODULE) })
                Route.REMOTE -> RemoteScreen(back, onSetup = { go(Route.MODULE) })
                Route.MODULE -> ModuleSettingsScreen(back)
            }
            }
        }
    }
}

@Composable
private fun PermissionGate(onRequest: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CarIllustration(Modifier.padding(horizontal = 24.dp))
        Text("S08 DM", style = MaterialTheme.typography.headlineMedium, color = S08.colors.text)
        Text(
            "Para buscar y conectarse al OBDLink CX, la app necesita permiso de Bluetooth.",
            style = MaterialTheme.typography.bodyLarge,
            color = S08.colors.textMuted,
            textAlign = TextAlign.Center,
        )
        PrimaryButton("Dar permiso", onRequest, Modifier.fillMaxWidth())
    }
}
