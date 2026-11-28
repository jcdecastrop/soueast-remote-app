package com.s08companion.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s08companion.app.cloud.CloudState
import com.s08companion.app.cloud.ModuleStatus
import com.s08companion.app.ui.LocationViewModel
import com.s08companion.app.ui.components.Pill
import com.s08companion.app.ui.components.PrimaryButton
import com.s08companion.app.ui.components.S08Card
import com.s08companion.app.ui.components.SecondaryButton
import com.s08companion.app.ui.components.SectionLabel
import com.s08companion.app.ui.components.StatusDot
import com.s08companion.app.ui.components.TopBar
import com.s08companion.app.ui.theme.S08
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LocationScreen(onBack: () -> Unit, onSetup: () -> Unit, vm: LocationViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val track by vm.track.collectAsStateWithLifecycle()
    val c = S08.colors
    val context = LocalContext.current
    val time = remember { SimpleDateFormat("EEE d MMM · h:mm a", Locale("es", "DO")) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Ubicación y alertas", onBack, action = {
            IconButton(onClick = onSetup) { Icon(Icons.Outlined.Settings, "Ajustes del módulo", tint = c.text) }
        })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                when (val s = state) {
                    CloudState.NotConfigured -> SetupCard(onSetup)
                    is CloudState.Error -> S08Card {
                        StatusDot("Error con Firebase", c.danger)
                        Spacer(Modifier.height(6.dp))
                        Text(s.message, style = MaterialTheme.typography.bodyMedium, color = c.text)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SecondaryButton("Reintentar", vm::retry)
                            SecondaryButton("Ajustes del módulo", onSetup)
                        }
                    }
                    CloudState.Connecting -> StatusDot("Conectando con Firebase…", c.warning)
                    else -> Unit
                }
            }

            val lat = status?.lat
            val lon = status?.lon
            if (lat != null && lon != null) {
                item {
                    Spacer(Modifier.height(8.dp))
                    CarMap(lat, lon, track.map { it.lat to it.lon }, c.isDark)
                    Spacer(Modifier.height(12.dp))
                    StatusCard(status!!, state == CloudState.Demo, time)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Abrir en mapas", {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(S08 DM)")))
                        }, Modifier.weight(1f))
                        SecondaryButton("Cómo llegar", {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$lat,$lon&mode=w")))
                        })
                    }
                }
            } else if (state is CloudState.Ready || state == CloudState.Demo) {
                item {
                    Text(
                        "Todavía no hay ubicación del módulo. Revisa que esté encendido y con señal.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textMuted,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }

            if (alerts.isNotEmpty()) {
                item { SectionLabel("Alertas") }
                item {
                    S08Card(padding = 6.dp) {
                        alerts.forEachIndexed { i, a ->
                            if (i > 0) HorizontalDivider(color = c.divider, thickness = 0.5.dp)
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(alertTitle(a.type), style = MaterialTheme.typography.titleSmall, color = if (a.type == "movimiento" || a.type == "vibracion") c.danger else c.text)
                                Text(a.message, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                                Text(time.format(Date(a.tsMs)).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun alertTitle(type: String) = when (type) {
    "movimiento" -> "El carro se movió"
    "vibracion" -> "Movimiento detectado"
    "bateria12v" -> "Batería de 12 V baja"
    "carga" -> "Carga terminada"
    else -> "Alerta"
}

@Composable
private fun SetupCard(onSetup: () -> Unit) {
    val c = S08.colors
    S08Card {
        Text("Módulo 4G sin configurar", style = MaterialTheme.typography.titleMedium, color = c.text)
        Spacer(Modifier.height(6.dp))
        Text(
            "La ubicación y las alertas vienen del módulo ESP32 4G instalado en el carro, a través de " +
                "Firebase. Pega los datos de tu proyecto de Firebase y el id del módulo en los ajustes. " +
                "Para ver cómo se ve sin hardware, usa el modo demo desde Inicio.",
            style = MaterialTheme.typography.bodySmall,
            color = c.textMuted,
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Configurar módulo", onSetup, Modifier.fillMaxWidth())
    }
}

@Composable
private fun StatusCard(s: ModuleStatus, demo: Boolean, time: SimpleDateFormat) {
    val c = S08.colors
    val ageMin = (System.currentTimeMillis() - s.tsMs) / 60_000
    S08Card {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (demo) Pill("Demo", c.accent.copy(alpha = 0.15f), c.accent)
            if (s.running) Pill("Encendido", c.ev.copy(alpha = 0.15f), c.ev)
            if (s.charging) Pill("Cargando", c.ev.copy(alpha = 0.15f), c.ev)
            if (s.sleeping) Pill("Ahorro de energía", c.surfaceHigh, c.textMuted)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (ageMin < 1) "Actualizado hace menos de un minuto" else "Actualizado hace $ageMin min · ${time.format(Date(s.tsMs))}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (ageMin > 30) c.warning else c.text,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            listOfNotNull(
                s.speedKmh?.let { "%.0f km/h".format(it) },
                s.v12?.let { "12 V: %.1f V".format(it) },
                s.sats?.let { "$it satélites" },
                s.rssi?.let { "señal $it/31" },
            ).joinToString("  ·  "),
            style = MaterialTheme.typography.bodySmall,
            color = c.textMuted,
        )
        if (s.sleeping) {
            Text(
                "El módulo duerme para cuidar la batería de 12 V y reporta cada 15 minutos.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** Mapa de OpenStreetMap con el carro y su recorrido reciente. En tema oscuro invierte los colores. */
@Composable
private fun CarMap(lat: Double, lon: Double, track: List<Pair<Double, Double>>, dark: Boolean) {
    val context = LocalContext.current
    val accent = S08.colors.accent
    val map = remember {
        Configuration.getInstance().userAgentValue = context.packageName
        Configuration.getInstance().osmdroidBasePath = context.cacheDir
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(16.0)
        }
    }
    DisposableEffect(Unit) {
        map.onResume()
        onDispose { map.onPause() }
    }
    AndroidView(
        factory = { map },
        modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(20.dp)),
        update = { m ->
            m.overlayManager.tilesOverlay.setColorFilter(if (dark) TilesOverlay.INVERT_COLORS else null)
            m.overlays.clear()
            if (track.size > 1) {
                m.overlays.add(Polyline(m).apply {
                    setPoints(track.map { GeoPoint(it.first, it.second) })
                    outlinePaint.color = android.graphics.Color.argb(200, (accent.red * 255).toInt(), (accent.green * 255).toInt(), (accent.blue * 255).toInt())
                    outlinePaint.strokeWidth = 8f
                })
            }
            val here = GeoPoint(lat, lon)
            m.overlays.add(Marker(m).apply {
                position = here
                title = "S08 DM"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            })
            m.controller.animateTo(here)
            m.invalidate()
        },
    )
}
