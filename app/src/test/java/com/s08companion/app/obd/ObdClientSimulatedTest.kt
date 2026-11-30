package com.s08companion.app.obd

import com.s08companion.app.obd.demo.SimulatedElmTransport
import com.s08companion.app.obd.elm.CommandBlockedException
import com.s08companion.app.obd.elm.ElmSession
import com.s08companion.app.obd.protocol.DtcKind
import com.s08companion.app.obd.protocol.ObdProtocol
import com.s08companion.app.obd.protocol.Pid
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Prueba de punta a punta: cliente OBD → intérprete ELM327 → adaptador simulado. */
class ObdClientSimulatedTest {

    @Test
    fun `inicia, lee datos, codigos y VIN`() = runTest {
        val session = ElmSession(SimulatedElmTransport(), backgroundScope)
        val client = ObdClient(session)

        val info = client.initialize()
        assertTrue(info is ObdResult.Ok)
        info as ObdResult.Ok
        assertEquals(ObdProtocol.CAN_11_500, info.value.protocol)
        assertNotNull(info.value.batteryVoltage)

        val supported = client.supportedPids()
        assertTrue(Pid.SPEED.code in supported)
        assertTrue(Pid.HYBRID_BATTERY_REMAINING.code in supported)

        val soc = client.readPid(Pid.HYBRID_BATTERY_REMAINING) as ObdResult.Ok
        assertEquals(78.0, soc.value.first().value, 0.5)

        val dtcs = client.readDtcs(DtcKind.STORED) as ObdResult.Ok
        assertEquals(listOf("P0133", "P0A80"), dtcs.value.map { it.code })
        assertEquals("DEMO0S08DM2027000", client.readVin())

        val status = client.readMonitorStatus()!!
        assertTrue(status.milOn)
        assertEquals(2, status.dtcCount)

        assertTrue(client.clearDtcs(userConfirmed = true) is ObdResult.Ok)
        assertEquals(0, (client.readDtcs(DtcKind.STORED) as ObdResult.Ok).value.size)

        // VIN por modo 22: respuesta de varias tramas ISO-TP
        val vin = client.readDid("7E4", 0xF190) as ObdResult.Ok
        assertEquals("DEMO0S08DM2027000", String(vin.value))
        // DID de batería del demo (2 bytes) y uno que no existe
        val socDid = client.readDid("7E4", 0x1001) as ObdResult.Ok
        assertEquals(2, socDid.value.size)
        assertTrue(client.readDid("7E4", 0x9999) is ObdResult.Negative)
        // Un módulo que no existe no responde
        assertTrue(client.readDid("7E5", 0x1001) is ObdResult.AdapterError)
    }

    @Test
    fun `la consola no puede borrar codigos ni escribir`() = runTest {
        val client = ObdClient(ElmSession(SimulatedElmTransport(), backgroundScope))
        for (cmd in listOf("04", "2EF19001")) {
            try {
                client.raw(cmd)
                fail("debió bloquear $cmd")
            } catch (_: CommandBlockedException) {
            }
        }
    }
}
