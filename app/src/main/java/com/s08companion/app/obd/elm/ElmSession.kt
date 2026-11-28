package com.s08companion.app.obd.elm

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Manda comandos al ELM327/STN de uno en uno y espera cada respuesta hasta el `>`.
 * Todo comando pasa antes por [CommandPolicy].
 */
class ElmSession(
    private val transport: ObdTransport,
    scope: CoroutineScope,
    private val policy: CommandPolicy = CommandPolicy(),
    private val onTraffic: (String) -> Unit = {},
) {
    private val mutex = Mutex()
    private val responses = Channel<String>(Channel.UNLIMITED)
    private val assembler = ResponseAssembler()

    private val collector: Job = scope.launch {
        transport.incoming.collect { bytes ->
            assembler.feed(String(bytes, Charsets.US_ASCII)).forEach { responses.send(it) }
        }
    }

    /**
     * Manda [command] y devuelve la respuesta. Lanza [CommandBlockedException] si la política no
     * lo permite. [confirmed] solo sirve para borrar códigos y debe venir de una confirmación del
     * usuario en pantalla.
     */
    suspend fun send(
        command: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        confirmed: Boolean = false,
    ): ElmResponse = mutex.withLock {
        policy.check(command, confirmed)
        // Descarta respuestas atrasadas de un comando anterior que se pasó de tiempo.
        while (responses.tryReceive().isSuccess) Unit

        onTraffic("→ $command")
        transport.write("$command\r".toByteArray(Charsets.US_ASCII))
        val raw = withTimeoutOrNull(timeoutMs) { responses.receive() }
        if (raw == null) {
            assembler.reset()
            onTraffic("← (sin respuesta)")
            return@withLock ElmResponse(command, emptyList(), ElmError.TIMEOUT, "")
        }
        onTraffic("← ${raw.trim().replace('\r', ' ')}")
        ElmResponseParser.parse(command, raw)
    }

    fun close() {
        collector.cancel()
        responses.close()
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 2_000L
        const val RESET_TIMEOUT_MS = 5_000L
        const val SEARCH_TIMEOUT_MS = 12_000L
    }
}
