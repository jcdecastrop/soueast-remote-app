package com.s08companion.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandSignerTest {

    @Test
    fun `HMAC-SHA256 coincide con el vector del RFC 4231`() {
        // Caso 2 del RFC 4231: clave "Jefe", mensaje "what do ya want for nothing?"
        val keyHex = "Jefe".toByteArray().joinToString("") { "%02x".format(it) }
        assertEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            CommandSigner.hmacHex(keyHex, "what do ya want for nothing?"),
        )
    }

    @Test
    fun `el mensaje firmado es el mismo que verifica el firmware`() {
        assertEquals("unlock|1798416000|abc123|dev1", CommandSigner.message("unlock", 1798416000L, "abc123", "dev1"))
        val key = "00".repeat(32)
        val a = CommandSigner.sign(RemoteCommand.UNLOCK, key, "dev1", 1798416000L, "abc123")
        val b = CommandSigner.sign(RemoteCommand.UNLOCK, key, "dev1", 1798416000L, "abc124")
        assertEquals(64, a.sig.length)
        assertNotEquals(a.sig, b.sig)
        assertEquals(a.sig, CommandSigner.hmacHex(key, "unlock|1798416000|abc123|dev1"))
    }

    @Test
    fun `claves y nonces`() {
        assertTrue(CommandSigner.isValidKey(CommandSigner.newKeyHex()))
        assertFalse(CommandSigner.isValidKey("abc"))
        assertNotEquals(CommandSigner.newNonce(), CommandSigner.newNonce())
    }
}
