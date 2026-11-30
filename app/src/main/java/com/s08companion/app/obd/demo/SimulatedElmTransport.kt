package com.s08companion.app.obd.demo

import com.s08companion.app.obd.elm.ObdTransport
import com.s08companion.app.obd.protocol.toHex
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Adaptador ELM327 simulado para el modo demo: responde como un OBDLink en un carro CAN 11 bit
 * (protocolo 6), con cabeceras y sin espacios, en trozos de 20 bytes como por BLE. Sirve para
 * probar la app sin el carro y en el emulador, que no tiene Bluetooth real.
 */
class SimulatedElmTransport : ObdTransport {

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 256)
    override val incoming: Flow<ByteArray> = _incoming

    private val start = System.currentTimeMillis()
    private var storedCodes = listOf(0x0133, 0x0A80) // P0133 y P0A80
    private var header = "7DF"

    private val supported = setOf(
        0x01, 0x04, 0x05, 0x0C, 0x0D, 0x0F, 0x11, 0x1F, 0x20,
        0x21, 0x2F, 0x31, 0x40,
        0x42, 0x46, 0x5B, 0x5E,
    )

    override suspend fun write(data: ByteArray) {
        val cmd = String(data, Charsets.US_ASCII).trim().replace(" ", "").uppercase()
        val body = respond(cmd)
        delay(if (cmd == "ATZ") 300 else 30)
        "$body\r\r>".chunked(20).forEach { _incoming.emit(it.toByteArray(Charsets.US_ASCII)) }
    }

    private fun respond(cmd: String): String = when {
        cmd == "ATZ" -> "\rELM327 v1.4b"
        cmd == "ATDPN" -> "A6"
        cmd == "ATRV" -> String.format(java.util.Locale.US, "%.1fV", 12.4 + 0.2 * wave(20.0))
        cmd == "STDI" -> "OBDLink CX (simulado)"
        cmd.startsWith("ATSH") -> { header = cmd.removePrefix("ATSH"); "OK" }
        cmd.startsWith("AT") -> "OK"
        cmd.startsWith("ST") -> "?"
        cmd == "03" -> frame("43" + "%02X".format(storedCodes.size) + storedCodes.joinToString("") { "%04X".format(it) })
        cmd == "07" -> frame("4700")
        cmd == "0A" -> frame("4A00")
        cmd == "04" -> { storedCodes = emptyList(); frame("44") }
        cmd == "0902" -> vin()
        cmd.startsWith("22") && cmd.length == 6 -> did(cmd.substring(2).toInt(16))
        cmd.startsWith("01") && cmd.length == 4 -> mode01(cmd.substring(2).toInt(16))
        else -> "?"
    }

    /**
     * DIDs inventados para probar el explorador y la pantalla de batería en modo demo. Solo el
     * módulo 7E4 "responde" datos de batería; en el carro real hay que descubrirlos.
     */
    private fun did(did: Int): String {
        val ecu = when (header) {
            "7DF", "7E0" -> "7E8"
            "7E4" -> "7EC"
            else -> return "NO DATA"
        }
        val data: String? = when {
            did == 0xF190 -> "DEMO0S08DM2027000".toByteArray().toHex("")
            header == "7E4" && did == 0x1001 -> "%04X".format(((72 + 6 * wave(90.0)) * 10).roundToInt())
            header == "7E4" && did == 0x1002 -> "%04X".format(((352 + 4 * wave(17.0)) * 10).roundToInt())
            header == "7E4" && did == 0x1003 -> "%04X".format(((38 + 30 * wave(13.0)) * 10).roundToInt() and 0xFFFF)
            header == "7E4" && did == 0x1004 -> "%02X".format((31 + 2 * wave(60.0) + 40).roundToInt())
            header == "7E4" && did == 0x1005 -> "62"
            else -> null
        }
        return if (data == null) frame("7F22" + "31", ecu) else isoTp(ecu, "62%04X".format(did) + data)
    }

    /** Arma una respuesta ISO-TP: una trama si cabe, o primera trama y consecutivas. */
    private fun isoTp(ecu: String, payloadHex: String): String {
        val bytes = payloadHex.chunked(2)
        if (bytes.size <= 7) return frame(payloadHex, ecu)
        val lines = mutableListOf(ecu + "1%03X".format(bytes.size) + bytes.take(6).joinToString(""))
        var rest = bytes.drop(6)
        var seq = 1
        while (rest.isNotEmpty()) {
            lines += ecu + "2%X".format(seq % 16) + rest.take(7).joinToString("").padEnd(14, '0')
            rest = rest.drop(7)
            seq++
        }
        return lines.joinToString("\r")
    }

    private fun mode01(pid: Int): String {
        if (pid % 0x20 == 0) {
            if (pid != 0 && pid !in supported) return "NO DATA"
            return frame("41%02X".format(pid) + mask(pid))
        }
        if (pid !in supported) return "NO DATA"
        val speed = max(0.0, 45 + 35 * wave(30.0))
        val electric = speed < 60
        val data = when (pid) {
            0x01 -> "%02X076504".format(0x80 or storedCodes.size)
            0x04 -> byte(if (electric) 0.0 else 35 * 2.55)
            0x05 -> byte(86.0 + 40)
            0x0C -> word(if (electric) 0.0 else (1400 + speed * 20) * 4)
            0x0D -> byte(speed)
            0x0F -> byte(31.0 + 40)
            0x11 -> byte((15 + 10 * wave(7.0)) * 2.55)
            0x1F -> word((System.currentTimeMillis() - start) / 1000.0 + 600)
            0x21 -> word(12.0)
            0x2F -> byte(64 * 2.55)
            0x31 -> word(1830.0)
            0x42 -> word(13.9 * 1000)
            0x46 -> byte(29.0 + 40)
            0x5B -> byte(78 * 2.55)
            0x5E -> word(if (electric) 0.0 else 3.2 * 20)
            else -> return "NO DATA"
        }
        return frame("41%02X".format(pid) + data)
    }

    private fun mask(base: Int): String {
        val bytes = ByteArray(4)
        for (i in 0 until 32) {
            if ((base + i + 1) in supported) bytes[i / 8] = (bytes[i / 8].toInt() or (0x80 shr (i % 8))).toByte()
        }
        return bytes.toHex("")
    }

    /** VIN de mentira en tres tramas ISO-TP. */
    private fun vin(): String {
        val payload = "490201" + "DEMO0S08DM2027000".toByteArray().toHex("")
        val bytes = payload.chunked(2)
        val first = "7E81014" + bytes.take(6).joinToString("")
        val second = "7E821" + bytes.drop(6).take(7).joinToString("")
        val third = "7E822" + bytes.drop(13).take(7).joinToString("")
        return listOf(first, second, third).joinToString("\r")
    }

    private fun frame(payloadHex: String, ecu: String = "7E8"): String =
        ecu + "%02X".format(payloadHex.length / 2) + payloadHex

    private fun wave(periodSeconds: Double): Double {
        val t = (System.currentTimeMillis() - start) / 1000.0
        return sin(2 * PI * t / periodSeconds)
    }

    private fun byte(v: Double) = "%02X".format(v.roundToInt().coerceIn(0, 255))
    private fun word(v: Double) = "%04X".format(v.roundToInt().coerceIn(0, 65535))
}
