package com.s08companion.app.domain

import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Acciones remotas de la fase 3. [wire] es el nombre que entiende el firmware. */
enum class RemoteCommand(val wire: String, val label: String) {
    LOCK("lock", "Cerrar"),
    UNLOCK("unlock", "Abrir"),
    TRUNK("trunk", "Baúl"),
    START("start", "Encender"),
    STOP("stop", "Apagar"),
}

/** Comando firmado tal como se guarda en Firebase: /devices/<id>/commands/<push id>. */
data class SignedCommand(val cmd: String, val ts: Long, val nonce: String, val sig: String) {
    fun toMap(): Map<String, Any> = mapOf("cmd" to cmd, "ts" to ts, "nonce" to nonce, "sig" to sig)
}

/**
 * Firma los comandos con HMAC-SHA256 sobre "<comando>|<ts>|<nonce>|<id del módulo>", el mismo texto
 * que verifica el firmware (`s08::commandMessage`). El módulo rechaza firmas inválidas, comandos
 * con más de 2 minutos y repetidos. La clave solo vive en la app (cifrada) y en el firmware.
 */
object CommandSigner {

    fun message(cmd: String, ts: Long, nonce: String, deviceId: String) = "$cmd|$ts|$nonce|$deviceId"

    fun hmacHex(keyHex: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hexToBytes(keyHex), "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    fun sign(command: RemoteCommand, keyHex: String, deviceId: String, nowSeconds: Long, nonce: String = newNonce()): SignedCommand {
        val sig = hmacHex(keyHex, message(command.wire, nowSeconds, nonce, deviceId))
        return SignedCommand(command.wire, nowSeconds, nonce, sig)
    }

    fun newNonce(): String {
        val b = ByteArray(8)
        SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    /** Clave nueva de 32 bytes en hex, para generar desde la app y copiar al firmware. */
    fun newKeyHex(): String {
        val b = ByteArray(32)
        SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    fun isValidKey(hex: String) = hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    private fun hexToBytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i -> hex.substring(2 * i, 2 * i + 2).toInt(16).toByte() }
}
