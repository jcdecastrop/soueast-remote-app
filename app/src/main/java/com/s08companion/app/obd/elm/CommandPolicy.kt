package com.s08companion.app.obd.elm

class CommandBlockedException(val command: String, reason: String) :
    IllegalArgumentException("Comando bloqueado ($command): $reason")

/**
 * Política de seguridad: la app solo hace pedidos de diagnóstico de lectura. Ningún comando
 * que escriba en un módulo, cambie una sesión de diagnóstico o mande tramas arbitrarias al bus
 * pasa de aquí, aunque lo escriba el usuario en la consola.
 *
 * - Modos OBD de lectura: 01, 02, 03, 06, 07, 09, 0A; UDS 22 (ReadDataByIdentifier) y 19
 *   (ReadDTCInformation).
 * - Borrar códigos (modo 04 o UDS 14) solo con confirmación explícita del usuario.
 * - Comandos AT/ST: solo los de configuración del adaptador y de lectura, en una lista cerrada.
 */
class CommandPolicy {

    fun check(command: String, confirmed: Boolean = false) {
        val cmd = ElmResponseParser.normalize(command)
        if (cmd.isEmpty()) throw CommandBlockedException(command, "vacío")
        when {
            cmd.startsWith("AT") -> checkAt(command, cmd.removePrefix("AT"))
            cmd.startsWith("ST") -> checkSt(command, command.trim().uppercase(), confirmed)
            else -> checkObdRequest(command, cmd, confirmed)
        }
    }

    fun isAllowed(command: String, confirmed: Boolean = false): Boolean =
        runCatching { check(command, confirmed) }.isSuccess

    private fun checkAt(original: String, body: String) {
        if (atAllowed.none { it.matches(body) }) {
            throw CommandBlockedException(original, "comando AT fuera de la lista permitida")
        }
    }

    private fun checkSt(original: String, upper: String, confirmed: Boolean) {
        val body = upper.replace(" ", "")
        if (body.startsWith("STPX")) {
            // STPX manda una trama: se valida su parte de datos como si fuera un pedido OBD.
            val data = Regex("D:([0-9A-F ]+)").find(upper.replace(", ", ","))?.groupValues?.get(1)
                ?: throw CommandBlockedException(original, "STPX sin datos (d:)")
            checkObdRequest(original, data.replace(" ", ""), confirmed)
            return
        }
        if (stAllowed.none { it.matches(body) }) {
            throw CommandBlockedException(original, "comando ST fuera de la lista permitida")
        }
    }

    private fun checkObdRequest(original: String, hex: String, confirmed: Boolean) {
        if (!hex.matches(Regex("([0-9A-F]{2})+"))) {
            throw CommandBlockedException(original, "no es hexadecimal")
        }
        if (hex.length > 14) {
            throw CommandBlockedException(original, "pedido demasiado largo para un pedido de lectura")
        }
        when (val service = hex.substring(0, 2)) {
            in readServices -> Unit
            in clearServices -> if (!confirmed) {
                throw CommandBlockedException(original, "borrar códigos (servicio $service) necesita confirmación")
            }
            else -> throw CommandBlockedException(original, "servicio $service no es de lectura")
        }
    }

    companion object {
        val readServices = setOf("01", "02", "03", "06", "07", "09", "0A", "19", "22")
        val clearServices = setOf("04", "14")

        private val atAllowed = listOf(
            "Z", "I", "@1", "D", "DP", "DPN", "RV", "CS", "PC", "BD",
            "E[01]", "L[01]", "S[01]", "H[01]", "M[01]", "AL", "NL", "AR",
            "SPA?[0-9A-C]", "TPA?[0-9A-C]", "AT[0-2]", "ST[0-9A-F]{2}",
            "SH([0-9A-F]{3}|[0-9A-F]{6}|[0-9A-F]{8})",
            "CRA([0-9A-FX]{3}|[0-9A-FX]{8})?",
            "CAF[01]", "CFC[01]", "CF([0-9A-F]{3}|[0-9A-F]{8})", "CM([0-9A-F]{3}|[0-9A-F]{8})",
            "MA", "MR[0-9A-F]{2}", "MT[0-9A-F]{2}",
        ).map { Regex(it) }

        private val stAllowed = listOf(
            "STI", "STDI", "STSN", "STMFR", "STPRS", "STPR", "STP[0-9]{1,2}", "STPC",
            "STCSEG[TR][01]", "STFCP", "STFCB", "STFCFC",
            "STFAP[0-9A-F,X]+", "STFAB[0-9A-F,X]+", "STFAFC[0-9A-F,X]+",
            "STM", "STMA", "STVR",
        ).map { Regex(it) }
    }
}
