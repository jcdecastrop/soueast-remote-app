package com.s08companion.app.obd.elm

/** Errores que el ELM327/STN escribe en vez de datos. */
enum class ElmError(val token: String, val description: String) {
    NO_DATA("NO DATA", "Ningún módulo respondió"),
    UNKNOWN_COMMAND("?", "El adaptador no entendió el comando"),
    CAN_ERROR("CAN ERROR", "Error en el bus CAN"),
    UNABLE_TO_CONNECT("UNABLE TO CONNECT", "No se encontró un protocolo OBD (¿carro apagado?)"),
    BUS_INIT("BUS INIT", "Falló el inicio del bus"),
    BUS_ERROR("BUS ERROR", "Error en el bus"),
    BUS_BUSY("BUS BUSY", "Bus ocupado"),
    STOPPED("STOPPED", "El adaptador detuvo la operación"),
    BUFFER_FULL("BUFFER FULL", "Se llenó el búfer del adaptador"),
    DATA_ERROR("DATA ERROR", "Datos con error"),
    FB_ERROR("FB ERROR", "Error de retroalimentación"),
    RX_ERROR("<RX ERROR", "Error de recepción"),
    LOW_VOLTAGE("LV RESET", "Voltaje bajo: el adaptador se reinició"),
    TIMEOUT("TIMEOUT", "El adaptador no respondió a tiempo"),
}

/** Respuesta completa a un comando (todo lo recibido antes del prompt `>`). */
data class ElmResponse(
    val command: String,
    val lines: List<String>,
    val error: ElmError? = null,
    val raw: String = lines.joinToString("\n"),
) {
    val isOk: Boolean get() = error == null
}

object ElmResponseParser {

    private val noise = setOf("SEARCHING...", "OK?")

    /**
     * Convierte el texto crudo en líneas útiles: quita el eco del comando, "SEARCHING...",
     * "BUS INIT: ...OK" y líneas vacías, y detecta los mensajes de error.
     */
    fun parse(command: String, raw: String): ElmResponse {
        val echo = normalize(command)
        val lines = raw.split('\r', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { normalize(it) == echo }
            .filterNot { it.uppercase() in noise }

        var error: ElmError? = null
        val useful = mutableListOf<String>()
        for (line in lines) {
            val upper = line.uppercase()
            if (upper.startsWith("BUS INIT")) {
                if (upper.contains("ERROR")) error = error ?: ElmError.BUS_INIT
                continue
            }
            val match = ElmError.entries.firstOrNull { it != ElmError.TIMEOUT && upper == it.token }
                ?: ElmError.entries.firstOrNull {
                    it != ElmError.TIMEOUT && it != ElmError.UNKNOWN_COMMAND && upper.startsWith(it.token)
                }
            if (match != null) {
                error = error ?: match
            } else {
                useful += line
            }
        }
        // Si hubo datos y además un error (por ejemplo un módulo respondió y otro no), los datos valen.
        val finalError = if (useful.isNotEmpty() && error == ElmError.NO_DATA) null else error
        return ElmResponse(command, useful, finalError, raw)
    }

    fun normalize(text: String): String = text.replace(" ", "").uppercase()
}
