package com.s08companion.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class DomainTest {

    private fun s(t: Long, speed: Double?, rpm: Double? = 0.0, fuel: Double? = null, soc: Double? = null) =
        Sample(t * 1000, speed, rpm, fuel, soc)

    @Test
    fun `viaje de 10 minutos a 60 km por hora en electrico`() {
        val acc = TripAccumulator(idleTimeoutMs = 60_000)
        var result: TripSummary? = null
        // 10 minutos a 60 km/h, una lectura cada 2 s
        for (t in 0L..600L step 2) result = acc.add(s(t, 60.0, rpm = 0.0, soc = 80.0 - t / 60.0)) ?: result
        assertNull(result)
        // detenido 2 minutos: el viaje termina
        for (t in 602L..722L step 2) result = acc.add(s(t, 0.0)) ?: result
        val trip = result!!
        assertEquals(10.0, trip.distanceKm, 0.05)
        assertEquals(trip.distanceKm, trip.evDistanceKm, 0.001)
        assertNull(trip.fuelL)
        assertEquals(600_000L, trip.endMs - trip.startMs)
        assertEquals(80.0, trip.startSoc!!, 0.01)
    }

    @Test
    fun `viaje mixto suma gasolina y parte electrica`() {
        val acc = TripAccumulator()
        for (t in 0L..300L step 2) acc.add(s(t, 50.0, rpm = 0.0, fuel = 0.0))
        for (t in 302L..600L step 2) acc.add(s(t, 50.0, rpm = 1800.0, fuel = 6.0))
        val trip = acc.flush()!!
        assertEquals(trip.distanceKm / 2, trip.evDistanceKm, 0.1)
        // 6 L/h durante ~5 minutos = ~0.5 L
        assertEquals(0.5, trip.fuelL!!, 0.02)
    }

    @Test
    fun `huecos largos entre lecturas no inflan la distancia`() {
        val acc = TripAccumulator(maxGapMs = 10_000)
        acc.add(s(0, 100.0))
        acc.add(s(3600, 100.0)) // una hora sin lecturas
        val trip = acc.flush()!!
        assertTrue(trip.distanceKm < 0.3)
    }

    @Test
    fun `movimientos cortos no son viajes`() {
        val acc = TripAccumulator()
        acc.add(s(0, 5.0))
        acc.add(s(2, 5.0))
        assertNull(acc.flush())
    }

    @Test
    fun `detecta una carga y su fin`() {
        val det = ChargeDetector(stallMs = 10 * 60_000L)
        var done: ChargeSummary? = null
        var soc = 30.0
        for (t in 0L..3600L step 60) {
            done = det.add(s(t, 0.0, soc = soc)) ?: done
            soc += 1.0
        }
        assertTrue(det.isCharging)
        // deja de subir 15 minutos
        for (t in 3660L..4560L step 60) done = det.add(s(t, 0.0, soc = soc)) ?: done
        assertNotNull(done)
        assertEquals(30.0, done!!.startSoc, 0.01)
        assertEquals(soc - 1.0, done.endSoc, 1.01)
    }

    @Test
    fun `manejar no cuenta como carga`() {
        val det = ChargeDetector()
        for (t in 0L..600L step 10) det.add(s(t, 40.0, soc = 50.0 + t / 100.0))
        assertFalse(det.isCharging)
    }

    private val params = CostParams(
        batteryKwh = 20.0, chargeEfficiency = 0.9, electricityPerKwh = 10.0,
        gasolinePerGallon = 3.785411784 * 70, // 70 RD$/L
        referenceL100 = 8.0,
    )

    @Test
    fun `costo de carga con perdidas`() {
        val kwh = EnergyMath.gridKwhForCharge(20.0, 65.0, params)
        assertEquals(10.0, kwh, 0.001) // 45 % de 20 kWh = 9 kWh / 0.9
        assertEquals(100.0, EnergyMath.chargeCost(kwh, params), 0.01)
    }

    @Test
    fun `ahorro frente a un carro de gasolina`() {
        // 50 km: 40 % de batería (8 kWh) y 1 L de gasolina
        val st = EnergyMath.tripStats(50.0, 45.0, 1.0, 90.0, 50.0, params)
        assertEquals(90.0, st.evSharePct, 0.01)
        assertEquals(2.0, st.l100!!, 0.001)
        assertEquals(16.0, st.kwh100!!, 0.001)
        val expectedCost = 1.0 * 70 + 8.0 / 0.9 * 10
        assertEquals(expectedCost, st.costDop, 0.01)
        assertEquals(50 * 8 / 100.0 * 70, st.referenceCostDop, 0.01) // 4 L a 70
        assertEquals(st.referenceCostDop - expectedCost, st.savingsDop, 0.01)
    }

    @Test
    fun `recordatorios de mantenimiento`() {
        val now = TimeUnit.DAYS.toMillis(400)
        val day = TimeUnit.DAYS.toMillis(1)
        val list = MaintenanceRules.evaluate(
            now,
            MaintenanceState(
                lastIceRunMs = now - 45 * day,
                odometerKm = 21_000.0,
                lastOilChangeKm = 10_500.0,
                lastOilChangeMs = now - 100 * day,
                last12vVolts = 11.9,
                last12vMs = now,
            ),
        )
        val due = list.filter { it.due }.map { it.id }.toSet()
        assertEquals(setOf(ReminderId.ICE_IDLE, ReminderId.OIL_CHANGE, ReminderId.BATTERY_12V), due)

        val ok = MaintenanceRules.evaluate(
            now,
            MaintenanceState(now - 2 * day, 12_000.0, 10_500.0, now - 30 * day, last12vVolts = 12.6, last12vMs = now),
        )
        assertTrue(ok.none { it.due })
    }
}
