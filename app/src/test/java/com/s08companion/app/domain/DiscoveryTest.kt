package com.s08companion.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DiscoveryTest {

    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test
    fun `formulas comunes`() {
        assertEquals(78.0, Formula.parse("(A*256+B)/10").eval(b(0x03, 0x0C)), 1e-9)
        assertEquals(-45.0, Formula.parse("S16(A,B)/10").eval(b(0xFE, 0x3E)), 1e-9)
        assertEquals(31.0, Formula.parse("A-40").eval(b(71)), 1e-9)
        assertEquals(-1.0, Formula.parse("S8(A)").eval(b(0xFF)), 1e-9)
        assertEquals(1.0, Formula.parse("BIT(A, 3)").eval(b(0x08)), 1e-9)
        assertEquals(65535.0, Formula.parse("U16(A,B)").eval(b(0xFF, 0xFF)), 1e-9)
        assertEquals(10.0, Formula.parse("0x0A").eval(b()), 1e-9)
        assertEquals(-5.0, Formula.parse("-(A+B)").eval(b(2, 3)), 1e-9)
        assertEquals(2, Formula.parse("(A*256+B)/10").bytesNeeded)
    }

    @Test
    fun `formulas invalidas dan error claro`() {
        for (bad in listOf("", "A+", "(A", "Z", "FOO(A)", "S16(A)", "A$")) {
            assertTrue("debería fallar: $bad", Formula.tryParse(bad).isFailure)
        }
        try {
            Formula.parse("(A*256+B)").eval(b(1))
            fail()
        } catch (e: FormulaException) {
            assertTrue(e.message!!.contains("Faltan bytes"))
        }
    }

    @Test
    fun `comparar fotos encuentra los bytes que cambian`() {
        val andando = Snapshot(1, "Andando", 0, listOf(
            DidValue("7E4", 0x1001, b(0x03, 0x0C)), // 78.0 %
            DidValue("7E4", 0x1003, b(0x01, 0x90)), // +40 A
            DidValue("7E4", 0xF190, b(0x41, 0x42)), // fijo
        ))
        val cargando = Snapshot(2, "Cargando", 1, listOf(
            DidValue("7E4", 0x1001, b(0x03, 0x16)), // 79.0 %
            DidValue("7E4", 0x1003, b(0xFE, 0x70)), // -40 A
            DidValue("7E4", 0xF190, b(0x41, 0x42)),
        ))
        val ch = DidDiscovery.changes(listOf(andando, cargando))
        assertEquals(listOf(0x1003, 0x1001), ch.map { it.did })
        assertEquals(setOf(0, 1), ch[0].changingBytes)
        assertEquals(setOf(1), ch[1].changingBytes)

        val csv = DidDiscovery.toCsv(listOf(andando, cargando))
        assertTrue(csv.lines().first().contains("Andando"))
        assertTrue(csv.contains("\"1003\",\"01 90\",\"FE 70\""))
    }

    @Test
    fun `viaje mide energia con voltaje por corriente`() {
        val acc = TripAccumulator()
        // 10 minutos a 60 km/h, 350 V y 40 A = 14 kW → 2.33 kWh
        for (t in 0L..600L step 2) acc.add(Sample(t * 1000, 60.0, 0.0, null, 80.0, batteryKw = 350 * 40 / 1000.0))
        val trip = acc.flush()!!
        assertEquals(14.0 * 600 / 3600, trip.energyKwh!!, 0.02)
        val p = CostParams(18.0, 0.9, 10.0, 290.0, 8.0)
        val st = EnergyMath.tripStats(trip.distanceKm, trip.evDistanceKm, null, 80.0, 70.0, p, trip.energyKwh)
        assertEquals(trip.energyKwh!!, st.batteryKwhUsed!!, 1e-9)
    }
}
