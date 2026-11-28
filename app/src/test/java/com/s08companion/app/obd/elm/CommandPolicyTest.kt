package com.s08companion.app.obd.elm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandPolicyTest {
    private val policy = CommandPolicy()

    @Test
    fun `permite el inicio y comandos de lectura`() {
        listOf(
            "ATZ", "ATE0", "ATL0", "ATS0", "ATH1", "ATSP0", "ATSP6", "ATDPN", "ATRV", "ATAT1",
            "AT SH 7E4", "ATSH18DA10F1", "ATCRA7EC", "ATMA", "STDI", "STI", "STMA",
            "0100", "010C", "03", "07", "0A", "0902", "22F190", "221001", "1902FF",
            "STPX H:7E4, D:22F190",
        ).forEach { assertTrue("debería permitir $it", policy.isAllowed(it)) }
    }

    @Test
    fun `bloquea escrituras, sesiones y control`() {
        listOf(
            "2EF19001", // WriteDataByIdentifier
            "2F100103", // InputOutputControl
            "3101FF00", // RoutineControl
            "1003", // DiagnosticSessionControl
            "1101", // ECUReset
            "2701", // SecurityAccess
            "0801", // modo 08: control de sistemas
            "ATPP0CSV01", // parámetros programables (escribe EEPROM del adaptador)
            "ATWM8210F101", // mensaje de despertar periódico al bus
            "STPX H:7E0, D:2EF19001",
            "STSBR 2000000",
            "hola",
        ).forEach { assertFalse("debería bloquear $it", policy.isAllowed(it)) }
    }

    @Test
    fun `borrar codigos solo con confirmacion`() {
        assertFalse(policy.isAllowed("04"))
        assertFalse(policy.isAllowed("14FFFFFF"))
        assertTrue(policy.isAllowed("04", confirmed = true))
        assertTrue(policy.isAllowed("14FFFFFF", confirmed = true))
    }
}
