package com.s08companion.app.obd.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {

    @Test
    fun `trama simple CAN 11 bit`() {
        val msgs = CanResponseParser.parse(listOf("7E8064100BE3FA813"), 3)
        assertEquals(1, msgs.size)
        assertEquals("7E8", msgs[0].header)
        assertEquals("41 00 BE 3F A8 13", msgs[0].payload.toHex())
    }

    @Test
    fun `dos modulos responden`() {
        val msgs = CanResponseParser.parse(listOf("7E806410000000000", "7E9064100FFFF0000"), 3)
        assertEquals(listOf("7E8", "7E9"), msgs.map { it.header })
    }

    @Test
    fun `VIN en varias tramas ISO-TP`() {
        val lines = listOf(
            "7E81014490201314434",
            "7E82147503030523535",
            "7E8224231353632383836",
        ).map { it.take(3 + 16) } // tramas de 8 bytes
        val msgs = CanResponseParser.parse(lines, 3)
        assertEquals(1, msgs.size)
        assertEquals(0x14, msgs[0].payload.size)
        assertEquals(0x49, msgs[0].payload[0].toInt())
    }

    @Test
    fun `trama CAN 29 bit`() {
        val msgs = CanResponseParser.parse(listOf("18DAF110034105 7B".replace(" ", "")), 8)
        assertEquals("18DAF110", msgs[0].header)
        assertEquals("41 05 7B", msgs[0].payload.toHex())
    }

    @Test
    fun `protocolo desde ATDPN`() {
        assertEquals(ObdProtocol.CAN_11_500, ObdProtocol.fromDpn("A6"))
        assertEquals(ObdProtocol.CAN_29_500, ObdProtocol.fromDpn("7"))
        assertFalse(ObdProtocol.ISO_9141.isCan)
    }

    @Test
    fun `decodifica PID`() {
        assertEquals(1726.0, Pid.RPM.decode(byteArrayOf(0x1A, 0xF8.toByte())), 0.01)
        assertEquals(83.0, Pid.COOLANT_TEMP.decode(byteArrayOf(0x7B)), 0.01)
        assertEquals(13.6, Pid.MODULE_VOLTAGE.decode(byteArrayOf(0x35, 0x20)), 0.01)
        assertEquals(100.0, Pid.HYBRID_BATTERY_REMAINING.decode(byteArrayOf(0xFF.toByte())), 0.01)
        assertEquals(12345.6, Pid.ODOMETER.decode(byteArrayOf(0x00, 0x01, 0xE2.toByte(), 0x40)), 0.01)
    }

    @Test
    fun `mascara de PID soportados`() {
        val set = SupportedPids.decode(0x00, "BE3FA813".hexToBytes())
        assertTrue(0x01 in set)
        assertTrue(0x0C in set)
        assertTrue(0x0D in set)
        assertTrue(0x20 in set)
        assertFalse(0x02 in set)
    }

    @Test
    fun `estado de monitores`() {
        val s = MonitorStatus.decode(byteArrayOf(0x83.toByte(), 0x07, 0x65, 0x04))!!
        assertTrue(s.milOn)
        assertEquals(3, s.dtcCount)
    }

    @Test
    fun `decodifica codigos de falla`() {
        assertEquals("P0133", DtcDecoder.decodePair(0x01, 0x33))
        assertEquals("C1234", DtcDecoder.decodePair(0x52, 0x34))
        assertEquals("U0100", DtcDecoder.decodePair(0xC1, 0x00))
        assertEquals("P0A80", DtcDecoder.decodePair(0x0A, 0x80))

        val dtcs = DtcDecoder.decodeCan("4302013300000A80".hexToBytes(), "7E8")
        assertEquals(listOf("P0133", "P0A80"), dtcs.map { it.code })
    }
}
