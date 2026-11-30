package com.s08companion.app.obd.elm

import kotlinx.coroutines.flow.Flow

/**
 * Canal de bytes con el adaptador. La implementación real es BLE (GATT), pero el intérprete
 * ELM327 no depende de eso: en las pruebas se usa un transporte falso.
 */
interface ObdTransport {
    /** Trozos de texto que manda el adaptador, tal como llegan en cada notificación. */
    val incoming: Flow<ByteArray>

    /** Escribe bytes al adaptador. Debe esperar a que la escritura termine. */
    suspend fun write(data: ByteArray)
}
