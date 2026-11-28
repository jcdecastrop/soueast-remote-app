package com.s08companion.app.obd.protocol

/** Protocolos OBD-II según `ATDPN`. Solo los CAN (6–9) están soportados por ahora. */
enum class ObdProtocol(val code: Char, val label: String, val headerChars: Int?) {
    AUTO('0', "Automático", null),
    J1850_PWM('1', "SAE J1850 PWM", null),
    J1850_VPW('2', "SAE J1850 VPW", null),
    ISO_9141('3', "ISO 9141-2", null),
    KWP_5BAUD('4', "ISO 14230-4 KWP (5 baudios)", null),
    KWP_FAST('5', "ISO 14230-4 KWP (rápido)", null),
    CAN_11_500('6', "ISO 15765-4 CAN 11 bit 500 k", 3),
    CAN_29_500('7', "ISO 15765-4 CAN 29 bit 500 k", 8),
    CAN_11_250('8', "ISO 15765-4 CAN 11 bit 250 k", 3),
    CAN_29_250('9', "ISO 15765-4 CAN 29 bit 250 k", 8),
    J1939('A', "SAE J1939 CAN 29 bit 250 k", 8);

    val isCan: Boolean get() = headerChars != null

    companion object {
        /** Interpreta la respuesta de `ATDPN`, por ejemplo "A6" (automático, protocolo 6) o "6". */
        fun fromDpn(text: String): ObdProtocol? {
            val t = text.trim().uppercase()
            if (t.isEmpty()) return null
            val code = if (t.length >= 2 && t[0] == 'A') t[1] else t[0]
            return entries.firstOrNull { it.code == code }
        }
    }
}

/** Mensaje completo de un módulo (ECU), ya sin cabecera ni bytes PCI de ISO-TP. */
class EcuMessage(val header: String, val payload: ByteArray) {
    override fun toString(): String = "$header: ${payload.toHex()}"
    override fun equals(other: Any?): Boolean =
        other is EcuMessage && other.header == header && other.payload.contentEquals(payload)
    override fun hashCode(): Int = 31 * header.hashCode() + payload.contentHashCode()
}

/**
 * Interpreta respuestas CAN con cabeceras activas (`ATH1`) y el formateo automático del ELM
 * (`ATCAF1`): cada línea es cabecera + byte PCI + datos, por ejemplo `7E8064100BE3FA813`.
 * Junta las respuestas de varias tramas (ISO-TP: primera trama 0x1N, consecutivas 0x2N).
 */
object CanResponseParser {

    fun parse(lines: List<String>, headerChars: Int): List<EcuMessage> {
        data class Pending(var expected: Int, val data: MutableList<Byte>)

        val order = mutableListOf<String>()
        val pending = mutableMapOf<String, Pending>()
        val done = mutableListOf<EcuMessage>()

        for (line in lines) {
            val hex = line.replace(" ", "").uppercase()
            if (hex.length < headerChars + 2 || !hex.all { it.isHexDigit() }) continue
            if ((hex.length - headerChars) % 2 != 0) continue
            val header = hex.substring(0, headerChars)
            val bytes = hex.substring(headerChars).hexToBytes()
            val pci = bytes[0].toInt() and 0xFF
            when (pci shr 4) {
                0x0 -> {
                    val len = pci and 0x0F
                    if (len == 0 || bytes.size < len + 1) continue
                    done += EcuMessage(header, bytes.copyOfRange(1, 1 + len))
                }
                0x1 -> {
                    if (bytes.size < 2) continue
                    val len = ((pci and 0x0F) shl 8) or (bytes[1].toInt() and 0xFF)
                    pending[header] = Pending(len, bytes.drop(2).toMutableList())
                    if (header !in order) order += header
                }
                0x2 -> {
                    val p = pending[header] ?: continue
                    p.data += bytes.drop(1)
                    if (p.data.size >= p.expected) {
                        done += EcuMessage(header, p.data.take(p.expected).toByteArray())
                        pending.remove(header)
                    }
                }
                else -> Unit // tramas de control de flujo (0x3N) u otras: se ignoran
            }
        }
        // Mensajes de varias tramas incompletos: se devuelve lo que llegó.
        for (header in order) {
            pending[header]?.let { done += EcuMessage(header, it.data.toByteArray()) }
        }
        return done
    }

    private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'A'..'F'
}

fun String.hexToBytes(): ByteArray {
    val clean = replace(" ", "")
    require(clean.length % 2 == 0) { "Longitud impar: $this" }
    return ByteArray(clean.length / 2) { i -> clean.substring(2 * i, 2 * i + 2).toInt(16).toByte() }
}

fun ByteArray.toHex(separator: String = " "): String =
    joinToString(separator) { "%02X".format(it.toInt() and 0xFF) }
