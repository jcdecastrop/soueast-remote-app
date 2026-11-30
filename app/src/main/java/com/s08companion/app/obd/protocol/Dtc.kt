package com.s08companion.app.obd.protocol

/** Tipo de lista de códigos de falla. */
enum class DtcKind(val service: String, val label: String) {
    STORED("03", "Guardados"),
    PENDING("07", "Pendientes"),
    PERMANENT("0A", "Permanentes"),
}

/** Código de falla, por ejemplo P0A80 (batería híbrida). */
data class Dtc(val code: String, val ecu: String) {
    val system: String
        get() = when (code.firstOrNull()) {
            'P' -> "Motor y transmisión"
            'C' -> "Chasis"
            'B' -> "Carrocería"
            'U' -> "Red y comunicación"
            else -> "Desconocido"
        }
}

object DtcDecoder {

    /** Convierte dos bytes en el código: los 2 bits altos dan la letra (P, C, B, U). */
    fun decodePair(hi: Int, lo: Int): String? {
        if (hi == 0 && lo == 0) return null
        val letter = "PCBU"[(hi shr 6) and 0x03]
        val digit1 = (hi shr 4) and 0x03
        return "%c%d%X%02X".format(letter, digit1, hi and 0x0F, lo)
    }

    /**
     * Decodifica la respuesta de los modos 03, 07 o 0A en CAN: `43 NN [hi lo]...`, donde NN es la
     * cantidad de códigos. [payload] incluye el byte de respuesta (0x43, 0x47 o 0x4A).
     */
    fun decodeCan(payload: ByteArray, ecu: String): List<Dtc> {
        if (payload.size < 2) return emptyList()
        val count = payload[1].toInt() and 0xFF
        val codes = mutableListOf<Dtc>()
        var i = 2
        while (i + 1 < payload.size && codes.size < count) {
            decodePair(payload[i].toInt() and 0xFF, payload[i + 1].toInt() and 0xFF)
                ?.let { codes += Dtc(it, ecu) }
            i += 2
        }
        return codes
    }
}
