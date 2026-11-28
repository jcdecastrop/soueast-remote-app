package com.s08companion.app.obd

import com.s08companion.app.obd.elm.ElmError
import com.s08companion.app.obd.elm.ElmResponse
import com.s08companion.app.obd.elm.ElmSession
import com.s08companion.app.obd.protocol.CanResponseParser
import com.s08companion.app.obd.protocol.Dtc
import com.s08companion.app.obd.protocol.DtcDecoder
import com.s08companion.app.obd.protocol.DtcKind
import com.s08companion.app.obd.protocol.EcuMessage
import com.s08companion.app.obd.protocol.MonitorStatus
import com.s08companion.app.obd.protocol.ObdProtocol
import com.s08companion.app.obd.protocol.Pid
import com.s08companion.app.obd.protocol.PidValue
import com.s08companion.app.obd.protocol.SupportedPids

/** Resultado de un pedido OBD. */
sealed interface ObdResult<out T> {
    data class Ok<T>(val value: T) : ObdResult<T>
    data class AdapterError(val error: ElmError) : ObdResult<Nothing>
    /** Respuesta negativa del módulo (0x7F servicio código). */
    data class Negative(val ecu: String, val service: Int, val nrc: Int) : ObdResult<Nothing>
    data class Unsupported(val reason: String) : ObdResult<Nothing>
}

fun <T> ObdResult<T>.getOrNull(): T? = (this as? ObdResult.Ok)?.value

data class AdapterInfo(
    val elmVersion: String?,
    val stnDevice: String?,
    val protocol: ObdProtocol?,
    val batteryVoltage: Double?,
)

/**
 * Cliente OBD-II de alto nivel sobre el intérprete ELM327/STN. Solo lectura, salvo borrar
 * códigos con confirmación.
 */
class ObdClient(private val session: ElmSession) {

    var protocol: ObdProtocol? = null
        private set

    private val headerChars: Int get() = protocol?.headerChars ?: 3
    private var currentHeader: String? = null

    /**
     * Secuencia de inicio: reinicio, sin eco, sin saltos de línea, sin espacios, con cabeceras,
     * protocolo automático. Después manda 0100 para que el adaptador busque el protocolo.
     */
    suspend fun initialize(): ObdResult<AdapterInfo> {
        val reset = session.send("ATZ", ElmSession.RESET_TIMEOUT_MS)
        if (reset.error == ElmError.TIMEOUT) return ObdResult.AdapterError(ElmError.TIMEOUT)
        val version = reset.lines.lastOrNull { it.contains("ELM", ignoreCase = true) }

        for (cmd in listOf("ATE0", "ATL0", "ATS0", "ATH1", "ATAT1", "ATSP0")) {
            val r = session.send(cmd)
            if (!r.isOk) return ObdResult.AdapterError(r.error!!)
        }
        val stn = session.send("STDI").takeIf { it.isOk }?.lines?.firstOrNull()

        val search = session.send("0100", ElmSession.SEARCH_TIMEOUT_MS)
        if (!search.isOk) return ObdResult.AdapterError(search.error!!)

        protocol = session.send("ATDPN").lines.firstOrNull()?.let { ObdProtocol.fromDpn(it) }
        val voltage = readAdapterVoltage()
        return ObdResult.Ok(AdapterInfo(version, stn, protocol, voltage))
    }

    /** Voltaje en el pin 16 del OBD (batería de 12 V), medido por el adaptador. */
    suspend fun readAdapterVoltage(): Double? =
        session.send("ATRV").lines.firstOrNull()?.removeSuffix("V")?.trim()?.toDoubleOrNull()

    /**
     * Manda un pedido y devuelve las respuestas positivas de cada módulo. [request] es hex sin
     * espacios, por ejemplo "010C" o "22F190".
     */
    suspend fun request(
        request: String,
        timeoutMs: Long = ElmSession.DEFAULT_TIMEOUT_MS,
        confirmed: Boolean = false,
    ): ObdResult<List<EcuMessage>> {
        val p = protocol
        if (p != null && !p.isCan) return ObdResult.Unsupported("Protocolo ${p.label} aún no soportado")
        val response: ElmResponse = session.send(request, timeoutMs, confirmed)
        if (!response.isOk) return ObdResult.AdapterError(response.error!!)

        val service = request.substring(0, 2).toInt(16)
        val messages = CanResponseParser.parse(response.lines, headerChars)
        val positive = messages.filter { (it.payload.firstOrNull()?.toInt()?.and(0xFF)) == service + 0x40 }
        if (positive.isNotEmpty()) return ObdResult.Ok(positive)

        val negative = messages.firstOrNull {
            it.payload.size >= 3 && (it.payload[0].toInt() and 0xFF) == 0x7F &&
                (it.payload[1].toInt() and 0xFF) == service
        }
        if (negative != null) {
            // 0x78 = "respuesta pendiente": el ELM normalmente la espera solo, pero por si acaso.
            return ObdResult.Negative(negative.header, service, negative.payload[2].toInt() and 0xFF)
        }
        return ObdResult.AdapterError(ElmError.NO_DATA)
    }

    suspend fun supportedPids(): Set<Int> {
        val result = mutableSetOf<Int>()
        var base = 0x00
        while (base <= 0xC0) {
            val messages = request("01%02X".format(base)).getOrNull() ?: break
            val block = messages.flatMap { msg ->
                if (msg.payload.size >= 6) SupportedPids.decode(base, msg.payload.copyOfRange(2, 6)) else emptySet()
            }.toSet()
            result += block
            if ((base + 0x20) !in block) break
            base += 0x20
        }
        return result
    }

    suspend fun readPid(pid: Pid): ObdResult<List<PidValue>> =
        when (val r = request("01%02X".format(pid.code))) {
            is ObdResult.Ok -> ObdResult.Ok(
                r.value.filter { it.payload.size >= 2 + pid.bytes && (it.payload[1].toInt() and 0xFF) == pid.code }
                    .map { PidValue(pid, it.header, pid.decode(it.payload.copyOfRange(2, 2 + pid.bytes))) },
            )
            is ObdResult.AdapterError -> r
            is ObdResult.Negative -> r
            is ObdResult.Unsupported -> r
        }

    suspend fun readMonitorStatus(): MonitorStatus? =
        request("0101").getOrNull()
            ?.mapNotNull { if (it.payload.size >= 3) MonitorStatus.decode(it.payload.copyOfRange(2, it.payload.size)) else null }
            ?.let { list -> MonitorStatus(list.any { it.milOn }, list.sumOf { it.dtcCount }) }

    suspend fun readDtcs(kind: DtcKind): ObdResult<List<Dtc>> =
        when (val r = request(kind.service, timeoutMs = 5_000)) {
            is ObdResult.Ok -> ObdResult.Ok(r.value.flatMap { DtcDecoder.decodeCan(it.payload, it.header) })
            is ObdResult.AdapterError ->
                if (r.error == ElmError.NO_DATA) ObdResult.Ok(emptyList()) else r
            is ObdResult.Negative -> r
            is ObdResult.Unsupported -> r
        }

    /**
     * Borra códigos de falla y apaga la luz de falla (modo 04). También borra los datos de
     * congelamiento y reinicia los monitores de emisiones. [userConfirmed] debe venir de un
     * diálogo de confirmación en pantalla.
     */
    suspend fun clearDtcs(userConfirmed: Boolean): ObdResult<Unit> {
        if (!userConfirmed) return ObdResult.Unsupported("Borrar códigos necesita confirmación")
        return when (val r = request("04", timeoutMs = 5_000, confirmed = true)) {
            is ObdResult.Ok -> ObdResult.Ok(Unit)
            is ObdResult.AdapterError -> r
            is ObdResult.Negative -> r
            is ObdResult.Unsupported -> r
        }
    }

    suspend fun readVin(): String? {
        val msg = request("0902", timeoutMs = 3_000).getOrNull()?.firstOrNull() ?: return null
        // 49 02 01 + 17 caracteres ASCII
        if (msg.payload.size < 3) return null
        return msg.payload.copyOfRange(3, msg.payload.size)
            .map { it.toInt().toChar() }
            .filter { it.isLetterOrDigit() }
            .joinToString("")
            .takeLast(17)
            .ifEmpty { null }
    }

    /**
     * UDS ReadDataByIdentifier (servicio 22) a un módulo concreto: cambia la cabecera con ATSH,
     * pide el DID y vuelve a la cabecera funcional estándar. Devuelve los bytes después del DID.
     */
    suspend fun readDid(txHeader: String, did: Int): ObdResult<ByteArray> = readDids(txHeader, listOf(did)).values.first()

    /**
     * Lee varios DID de un mismo módulo cambiando la cabecera una sola vez. Sirve para el
     * explorador y para las señales de la batería. [onEach] se llama tras cada DID (para mostrar
     * el avance) y puede cancelar el recorrido devolviendo false.
     */
    suspend fun readDids(
        txHeader: String,
        dids: List<Int>,
        timeoutMs: Long = 1_500,
        onEach: suspend (did: Int, result: ObdResult<ByteArray>) -> Boolean = { _, _ -> true },
    ): Map<Int, ObdResult<ByteArray>> {
        val out = LinkedHashMap<Int, ObdResult<ByteArray>>()
        setHeader(txHeader)
        try {
            for (did in dids) {
                val result = when (val r = request("22%04X".format(did), timeoutMs = timeoutMs)) {
                    is ObdResult.Ok -> {
                        // Respuesta positiva: 62 + DID (2 bytes) + datos
                        val msg = r.value.firstOrNull { it.payload.size >= 3 && ((it.payload[1].toInt() and 0xFF) shl 8 or (it.payload[2].toInt() and 0xFF)) == did }
                            ?: r.value.first()
                        ObdResult.Ok(if (msg.payload.size > 3) msg.payload.copyOfRange(3, msg.payload.size) else ByteArray(0))
                    }
                    is ObdResult.AdapterError -> r
                    is ObdResult.Negative -> r
                    is ObdResult.Unsupported -> r
                }
                out[did] = result
                if (!onEach(did, result)) break
            }
        } finally {
            setHeader(if (headerChars == 8) "18DB33F1" else "7DF")
        }
        return out
    }

    /**
     * Comando escrito a mano en la consola. Pasa por la misma política de solo lectura y nunca
     * cuenta como confirmado, así que no puede borrar códigos.
     */
    suspend fun raw(command: String): ElmResponse {
        val response = session.send(command, timeoutMs = 5_000)
        val upper = command.replace(" ", "").uppercase()
        if (upper.startsWith("ATSH") || upper == "ATZ" || upper == "ATD") currentHeader = null
        return response
    }

    private suspend fun setHeader(header: String) {
        if (currentHeader == header) return
        if (session.send("ATSH$header").isOk) currentHeader = header
    }
}
