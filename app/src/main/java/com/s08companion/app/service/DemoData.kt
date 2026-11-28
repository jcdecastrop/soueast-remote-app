package com.s08companion.app.service

import com.s08companion.app.data.ChargeDao
import com.s08companion.app.data.ChargeEntity
import com.s08companion.app.data.DiscoveryDao
import com.s08companion.app.data.SignalEntity
import com.s08companion.app.data.SettingsRepository
import com.s08companion.app.data.TripDao
import com.s08companion.app.data.TripEntity
import com.s08companion.app.domain.EnergyMath
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Historial inventado para el modo demo, marcado con `demo = true` para que nunca se mezcle con
 * los datos reales. Se borra al salir del modo demo.
 */
@Singleton
class DemoData @Inject constructor(
    private val trips: TripDao,
    private val charges: ChargeDao,
    private val settings: SettingsRepository,
    private val discovery: DiscoveryDao,
) {
    suspend fun seed(now: Long = System.currentTimeMillis()) {
        clear()
        seedSignals()
        val hour = 3_600_000L
        // (días atrás, hora de salida, minutos, km, % eléctrico, litros, batería inicial, final)
        val sample = listOf(
            listOf(0.0, 7.5, 28.0, 18.4, 1.00, 0.0, 92.0, 75.0),
            listOf(1.0, 18.0, 35.0, 22.1, 0.86, 0.3, 74.0, 56.0),
            listOf(2.0, 8.0, 25.0, 16.9, 1.00, 0.0, 95.0, 80.0),
            listOf(4.0, 10.0, 140.0, 148.0, 0.22, 7.6, 96.0, 64.0),
            listOf(6.0, 7.75, 30.0, 19.2, 1.00, 0.0, 88.0, 71.0),
        )
        sample.forEach { (daysAgo, startHour, minutes, km, ev, fuel, soc0, soc1) ->
            val start = midnight(daysAgo.toLong()) + (startHour * hour).toLong()
            trips.insert(
                TripEntity(
                    startMs = start, endMs = start + (minutes * 60_000).toLong(), distanceKm = km,
                    evDistanceKm = km * ev, fuelL = fuel, startSoc = soc0, endSoc = soc1,
                    maxSpeedKmh = if (km > 100) 112.0 else 74.0, demo = true,
                ),
            )
        }
        val p = settings.vehicle.value.costParams
        listOf(Triple(1.0, 56.0, 95.0), Triple(3.0, 64.0, 96.0), Triple(5.0, 71.0, 96.0)).forEach { (daysAgo, s0, s1) ->
            val start = midnight(daysAgo.toLong()) + 21 * hour
            val kwh = EnergyMath.gridKwhForCharge(s0, s1, p)
            charges.insert(
                ChargeEntity(
                    startMs = start, endMs = start + (kwh / 3.3 * hour).toLong(), startSoc = s0, endSoc = s1,
                    gridKwh = kwh, pricePerKwh = p.electricityPerKwh, costDop = EnergyMath.chargeCost(kwh, p),
                    provider = settings.vehicle.value.provider.label, source = "auto", demo = true,
                ),
            )
        }
    }

    /** Medianoche local de hace [daysAgo] días. */
    private fun midnight(daysAgo: Long): Long =
        java.time.LocalDate.now().minusDays(daysAgo).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    suspend fun clear() {
        trips.deleteDemo()
        charges.deleteDemo()
        discovery.deleteDemoSignals()
    }

    /** Señales de batería del demo: el simulador responde estos DID en el módulo 7E4. */
    private suspend fun seedSignals() {
        listOf(
            SignalEntity(name = "Carga", unit = "%", module = "7E4", did = 0x1001, formula = "(A*256+B)/10", role = "soc", demo = true),
            SignalEntity(name = "Voltaje", unit = "V", module = "7E4", did = 0x1002, formula = "(A*256+B)/10", role = "voltage", demo = true),
            SignalEntity(name = "Corriente", unit = "A", module = "7E4", did = 0x1003, formula = "S16(A,B)/10", role = "current", demo = true),
            SignalEntity(name = "Temperatura", unit = "°C", module = "7E4", did = 0x1004, formula = "A-40", role = "temp", demo = true),
            SignalEntity(name = "Salud", unit = "%", module = "7E4", did = 0x1005, formula = "A", demo = true),
        ).forEach { discovery.insertSignal(it) }
    }
}

private operator fun <T> List<T>.component6(): T = this[5]
private operator fun <T> List<T>.component7(): T = this[6]
private operator fun <T> List<T>.component8(): T = this[7]
