package com.s08companion.app.domain

/** Lectura de un DID en una "foto" (andando, cargando, apagado...). */
data class DidValue(val module: String, val did: Int, val bytes: ByteArray) {
    val key: String get() = "$module:%04X".format(did)
    override fun equals(other: Any?) = other is DidValue && other.key == key && other.bytes.contentEquals(bytes)
    override fun hashCode() = 31 * key.hashCode() + bytes.contentHashCode()
}

data class Snapshot(val id: Long, val label: String, val timeMs: Long, val values: List<DidValue>)

/** Un DID cuyos bytes cambian entre fotos: candidato a ser un dato vivo (carga, voltaje...). */
data class DidChange(
    val module: String,
    val did: Int,
    /** Bytes de cada foto, en el orden de las fotos (null si en esa foto no respondió). */
    val perSnapshot: List<ByteArray?>,
    /** Posiciones de byte (0 = A) que cambian. */
    val changingBytes: Set<Int>,
)

object DidDiscovery {

    /**
     * Compara fotos y devuelve los DID que cambian, primero los que cambian en más bytes. Así se
     * encuentran rápido los datos de la batería: por ejemplo, el porcentaje sube entre "Cargando"
     * y "Apagado", y la corriente cambia de signo entre "Andando" y "Cargando".
     */
    fun changes(snapshots: List<Snapshot>): List<DidChange> {
        if (snapshots.size < 2) return emptyList()
        val keys = snapshots.flatMap { s -> s.values.map { it.module to it.did } }.distinct()
        return keys.mapNotNull { (module, did) ->
            val per = snapshots.map { s -> s.values.firstOrNull { it.module == module && it.did == did }?.bytes }
            val present = per.filterNotNull()
            if (present.size < 2) return@mapNotNull null
            val len = present.maxOf { it.size }
            val changing = (0 until len).filter { i ->
                present.map { if (i < it.size) it[i] else null }.distinct().size > 1
            }.toSet()
            if (changing.isEmpty()) null else DidChange(module, did, per, changing)
        }.sortedWith(compareByDescending<DidChange> { it.changingBytes.size }.thenBy { it.module }.thenBy { it.did })
    }

    /** CSV con una fila por DID y una columna por foto, para analizar en una hoja de cálculo. */
    fun toCsv(snapshots: List<Snapshot>): String {
        val keys = snapshots.flatMap { s -> s.values.map { it.module to it.did } }.distinct()
            .sortedWith(compareBy({ it.first }, { it.second }))
        val header = listOf("modulo", "did") + snapshots.map { "${it.label} (${it.id})" }
        val rows = keys.map { (module, did) ->
            listOf(module, "%04X".format(did)) + snapshots.map { s ->
                s.values.firstOrNull { it.module == module && it.did == did }?.bytes?.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) } ?: ""
            }
        }
        return (listOf(header) + rows).joinToString("\n") { row -> row.joinToString(",") { "\"$it\"" } }
    }

    /** Rangos de DID que vale la pena recorrer primero (identificación y datos del fabricante). */
    val suggestedRanges = listOf(
        0xF180..0xF1A0 to "Identificación (VIN, versiones)",
        0x0100..0x01FF to "Datos del fabricante 0100–01FF",
        0x1000..0x10FF to "Datos del fabricante 1000–10FF",
        0x2000..0x20FF to "Datos del fabricante 2000–20FF",
        0xD000..0xD0FF to "Datos del fabricante D000–D0FF",
    )

    /**
     * Módulos habituales en CAN 11 bit: dirección de pedido → nombre. La respuesta llega en +8.
     * Solo 7E0 (motor) y 7E1 (transmisión) son convención; los demás hay que confirmarlos en el carro.
     */
    val commonModules = linkedMapOf(
        "7E0" to "Motor (ECM)",
        "7E1" to "Transmisión (TCM)",
        "7E2" to "Módulo 7E2 (¿híbrido?)",
        "7E3" to "Módulo 7E3",
        "7E4" to "Módulo 7E4 (¿batería AV?)",
        "7E5" to "Módulo 7E5",
        "7E6" to "Módulo 7E6",
        "7E7" to "Módulo 7E7",
    )
}
