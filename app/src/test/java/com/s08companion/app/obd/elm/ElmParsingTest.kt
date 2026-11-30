package com.s08companion.app.obd.elm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElmParsingTest {

    @Test
    fun `junta trozos hasta el prompt`() {
        val a = ResponseAssembler()
        assertTrue(a.feed("7E8064100").isEmpty())
        assertTrue(a.feed("BE3FA813\r").isEmpty())
        val done = a.feed("\r>")
        assertEquals(listOf("7E8064100BE3FA813\r\r"), done)
    }

    @Test
    fun `varias respuestas en un solo trozo`() {
        val done = ResponseAssembler().feed("OK\r\r>ELM327 v1.4b\r\r>")
        assertEquals(2, done.size)
        assertEquals("ELM327 v1.4b\r\r", done[1])
    }

    @Test
    fun `quita eco y SEARCHING`() {
        val r = ElmResponseParser.parse("0100", "0100\rSEARCHING...\r7E8064100BE3FA813\r\r")
        assertTrue(r.isOk)
        assertEquals(listOf("7E8064100BE3FA813"), r.lines)
    }

    @Test
    fun `detecta errores`() {
        assertEquals(ElmError.NO_DATA, ElmResponseParser.parse("0902", "NO DATA\r").error)
        assertEquals(ElmError.UNKNOWN_COMMAND, ElmResponseParser.parse("ATXYZ", "?\r").error)
        assertEquals(ElmError.UNABLE_TO_CONNECT, ElmResponseParser.parse("0100", "SEARCHING...\rUNABLE TO CONNECT\r").error)
        assertEquals(ElmError.BUS_INIT, ElmResponseParser.parse("0100", "BUS INIT: ...ERROR\r").error)
    }

    @Test
    fun `BUS INIT OK no es error`() {
        val r = ElmResponseParser.parse("0100", "BUS INIT: ...OK\r4100BE3FA813\r")
        assertNull(r.error)
        assertEquals(listOf("4100BE3FA813"), r.lines)
    }

    @Test
    fun `datos de un modulo y NO DATA de otro cuenta como ok`() {
        val r = ElmResponseParser.parse("0105", "7E803410578\rNO DATA\r")
        assertTrue(r.isOk)
    }
}
