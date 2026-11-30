package com.s08companion.app.service

import com.s08companion.app.data.ChargeDao
import com.s08companion.app.data.ChargeEntity
import com.s08companion.app.data.DiscoveryDao
import com.s08companion.app.ui.SignalReader
import kotlinx.coroutines.flow.first
import com.s08companion.app.data.SettingsRepository
import com.s08companion.app.data.TripDao
import com.s08companion.app.data.TripEntity
import com.s08companion.app.domain.ChargeDetector
import com.s08companion.app.domain.ChargeSummary
import com.s08companion.app.domain.EnergyMath
import com.s08companion.app.domain.Sample
import com.s08companion.app.domain.TripAccumulator
import com.s08companion.app.domain.TripSummary
import com.s08companion.app.obd.LinkState
import com.s08companion.app.obd.ObdClient
import com.s08companion.app.obd.ObdConnectionManager
import com.s08companion.app.obd.ObdResult
import com.s08companion.app.obd.protocol.Pid
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** Lo que se está midiendo ahora, para la notificación y la pantalla de inicio. */
data class LiveDrive(
    val speedKmh: Double? = null,
    val socPct: Double? = null,
    val tripKm: Double = 0.0,
    val tripActive: Boolean = false,
    val charging: Boolean = false,
)

/**
 * Mientras el adaptador está conectado, lee cada 2 segundos velocidad, RPM, consumo y batería,
 * arma viajes y cargas y los guarda en la base de datos. También anota el uso del motor de
 * gasolina, el odómetro y el voltaje de 12 V para los recordatorios.
 */
@Singleton
class DriveRecorder @Inject constructor(
    private val connection: ObdConnectionManager,
    private val trips: TripDao,
    private val charges: ChargeDao,
    private val settings: SettingsRepository,
    private val discovery: DiscoveryDao,
) {
    private val _live = MutableStateFlow(LiveDrive())
    val live: StateFlow<LiveDrive> = _live.asStateFlow()

    suspend fun run() {
        connection.state.collectLatest { link ->
            if (link is LinkState.Ready) record(link.demo) else _live.value = LiveDrive()
        }
    }

    private suspend fun record(demo: Boolean) {
        val client = connection.client ?: return
        val trip = TripAccumulator()
        val charge = ChargeDetector()
        try {
            val supported = client.supportedPids()
            var lastSlowMs = 0L
            while (coroutineContext.isActive) {
                val now = System.currentTimeMillis()
                // Señales propias de la batería (si se configuraron): % de carga, voltaje y corriente.
                val roles = discovery.signals().first().filter { it.role in setOf("soc", "voltage", "current") }
                val byRole = if (roles.isEmpty()) emptyMap() else
                    SignalReader.read(client, roles).filter { it.value != null }.associate { it.signal.role to it.value!! }
                val volts = byRole["voltage"]
                val amps = byRole["current"]
                val sample = Sample(
                    timeMs = now,
                    speedKmh = client.value(Pid.SPEED, supported),
                    rpm = client.value(Pid.RPM, supported),
                    fuelRateLh = client.value(Pid.FUEL_RATE, supported),
                    socPct = byRole["soc"] ?: client.value(Pid.HYBRID_BATTERY_REMAINING, supported),
                    batteryKw = if (volts != null && amps != null) volts * amps / 1000.0 else null,
                )
                trip.add(sample)?.let { save(it, demo) }
                charge.add(sample)?.let { save(it, demo) }
                _live.value = LiveDrive(sample.speedKmh, sample.socPct, trip.currentDistanceKm, trip.isActive, charge.isCharging)

                if (now - lastSlowMs >= 60_000 && !demo) {
                    lastSlowMs = now
                    slowReadings(client, supported, sample)
                }
                delay(2_000)
            }
        } finally {
            withContext(NonCancellable) {
                trip.flush()?.let { save(it, demo) }
                charge.flush()?.let { save(it, demo) }
            }
        }
    }

    /** Lecturas lentas, una vez por minuto: odómetro, 12 V y uso del motor de gasolina. */
    private suspend fun slowReadings(client: ObdClient, supported: Set<Int>, s: Sample) {
        val odo = client.value(Pid.ODOMETER, supported)
        val volts = client.readAdapterVoltage()
        settings.updateMaintenance { m ->
            m.copy(
                lastIceRunMs = if ((s.rpm ?: 0.0) > 0) s.timeMs else m.lastIceRunMs,
                carOdometerKm = odo ?: m.carOdometerKm,
                // Por encima de ~13 V el carro está cargando la batería de 12 V: no es su voltaje en reposo.
                last12vVolts = if (volts != null && volts < 13.0) volts else m.last12vVolts,
                last12vMs = if (volts != null && volts < 13.0) s.timeMs else m.last12vMs,
            )
        }
    }

    private suspend fun save(t: TripSummary, demo: Boolean) {
        trips.insert(
            TripEntity(
                startMs = t.startMs, endMs = t.endMs, distanceKm = t.distanceKm, evDistanceKm = t.evDistanceKm,
                fuelL = t.fuelL, startSoc = t.startSoc, endSoc = t.endSoc, maxSpeedKmh = t.maxSpeedKmh, demo = demo,
                energyKwh = t.energyKwh,
            ),
        )
    }

    private suspend fun save(c: ChargeSummary, demo: Boolean) {
        val v = settings.vehicle.value
        val kwh = EnergyMath.gridKwhForCharge(c.startSoc, c.endSoc, v.costParams)
        charges.insert(
            ChargeEntity(
                startMs = c.startMs, endMs = c.endMs, startSoc = c.startSoc, endSoc = c.endSoc,
                gridKwh = kwh, pricePerKwh = v.electricityPerKwh, costDop = EnergyMath.chargeCost(kwh, v.costParams),
                provider = v.provider.label, source = "auto", demo = demo,
            ),
        )
    }
}

private suspend fun ObdClient.value(pid: Pid, supported: Set<Int>): Double? {
    if (pid.code !in supported) return null
    return (readPid(pid) as? ObdResult.Ok)?.value?.firstOrNull()?.value
}
