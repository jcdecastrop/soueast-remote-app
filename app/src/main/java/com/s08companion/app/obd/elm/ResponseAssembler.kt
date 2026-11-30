package com.s08companion.app.obd.elm

/**
 * Por BLE la respuesta llega en trozos (una notificación cada ~20–240 bytes). Este ensamblador
 * junta el texto hasta el prompt `>` del ELM327, que marca el fin de cada respuesta.
 */
class ResponseAssembler {
    private val buffer = StringBuilder()

    /** Agrega un trozo y devuelve las respuestas que quedaron completas (sin el `>`). */
    fun feed(chunk: String): List<String> {
        val complete = mutableListOf<String>()
        for (c in chunk) {
            when (c) {
                '>' -> {
                    complete += buffer.toString()
                    buffer.clear()
                }
                '\u0000' -> Unit // algunos adaptadores mandan NUL de relleno
                else -> buffer.append(c)
            }
        }
        return complete
    }

    fun reset() {
        buffer.clear()
    }
}
