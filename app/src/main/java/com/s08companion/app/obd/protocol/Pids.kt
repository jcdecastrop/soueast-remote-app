package com.s08companion.app.obd.protocol

/**
 * PID estándar del modo 01 (SAE J1979). [decode] recibe solo los bytes de datos (A, B, C, D...),
 * sin el 0x41 ni el número de PID.
 */
enum class Pid(
    val code: Int,
    val label: String,
    val unit: String,
    val bytes: Int,
    val decode: (ByteArray) -> Double,
) {
    ENGINE_LOAD(0x04, "Carga del motor", "%", 1, { pct(it.a) }),
    COOLANT_TEMP(0x05, "Temperatura del refrigerante", "°C", 1, { it.a - 40.0 }),
    INTAKE_PRESSURE(0x0B, "Presión de admisión", "kPa", 1, { it.a.toDouble() }),
    RPM(0x0C, "RPM", "rpm", 2, { (256.0 * it.a + it.b) / 4.0 }),
    SPEED(0x0D, "Velocidad", "km/h", 1, { it.a.toDouble() }),
    INTAKE_TEMP(0x0F, "Temperatura de admisión", "°C", 1, { it.a - 40.0 }),
    MAF(0x10, "Flujo de aire (MAF)", "g/s", 2, { (256.0 * it.a + it.b) / 100.0 }),
    THROTTLE(0x11, "Acelerador", "%", 1, { pct(it.a) }),
    RUN_TIME(0x1F, "Tiempo desde el arranque", "s", 2, { 256.0 * it.a + it.b }),
    DISTANCE_WITH_MIL(0x21, "Distancia con la luz de falla", "km", 2, { 256.0 * it.a + it.b }),
    FUEL_LEVEL(0x2F, "Nivel de combustible", "%", 1, { pct(it.a) }),
    DISTANCE_SINCE_CLEAR(0x31, "Distancia desde que se borraron códigos", "km", 2, { 256.0 * it.a + it.b }),
    MODULE_VOLTAGE(0x42, "Voltaje del módulo de control", "V", 2, { (256.0 * it.a + it.b) / 1000.0 }),
    AMBIENT_TEMP(0x46, "Temperatura ambiente", "°C", 1, { it.a - 40.0 }),
    HYBRID_BATTERY_REMAINING(0x5B, "Batería híbrida restante", "%", 1, { pct(it.a) }),
    OIL_TEMP(0x5C, "Temperatura del aceite", "°C", 1, { it.a - 40.0 }),
    FUEL_RATE(0x5E, "Consumo de combustible", "L/h", 2, { (256.0 * it.a + it.b) / 20.0 }),
    ODOMETER(0xA6, "Odómetro", "km", 4, {
        ((it.a.toLong() shl 24) or (it.b.toLong() shl 16) or (it.c.toLong() shl 8) or it.d.toLong()) / 10.0
    });

    companion object {
        fun byCode(code: Int): Pid? = entries.firstOrNull { it.code == code }

        /** Los que se muestran en el tablero si el carro los soporta. */
        val dashboard = listOf(
            SPEED, RPM, COOLANT_TEMP, MODULE_VOLTAGE, FUEL_LEVEL, HYBRID_BATTERY_REMAINING,
            ENGINE_LOAD, THROTTLE, INTAKE_TEMP, AMBIENT_TEMP, FUEL_RATE, ODOMETER,
        )
    }
}

data class PidValue(val pid: Pid, val ecu: String, val value: Double) {
    fun formatted(): String {
        val number = if (value % 1.0 == 0.0) value.toLong().toString() else "%.1f".format(value)
        return "$number ${pid.unit}"
    }
}

/** Estado del PID 01: luz de falla (MIL) y cantidad de códigos guardados. */
data class MonitorStatus(val milOn: Boolean, val dtcCount: Int) {
    companion object {
        fun decode(data: ByteArray): MonitorStatus? {
            if (data.isEmpty()) return null
            val a = data.a
            return MonitorStatus(milOn = a and 0x80 != 0, dtcCount = a and 0x7F)
        }
    }
}

object SupportedPids {
    /**
     * Decodifica la máscara de los PID 00, 20, 40...: 4 bytes, bit más alto = PID base + 1.
     * Devuelve los PID soportados en ese bloque.
     */
    fun decode(base: Int, data: ByteArray): Set<Int> {
        val result = mutableSetOf<Int>()
        for (i in 0 until minOf(4, data.size) * 8) {
            val byte = data[i / 8].toInt() and 0xFF
            if (byte and (0x80 shr (i % 8)) != 0) result += base + i + 1
        }
        return result
    }
}

internal val ByteArray.a: Int get() = this[0].toInt() and 0xFF
internal val ByteArray.b: Int get() = this[1].toInt() and 0xFF
internal val ByteArray.c: Int get() = this[2].toInt() and 0xFF
internal val ByteArray.d: Int get() = this[3].toInt() and 0xFF

private fun pct(x: Int): Double = x * 100.0 / 255.0
