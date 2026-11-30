package com.s08companion.app.domain

/** Carga detectada: subida de la batería híbrida con el carro detenido. */
data class ChargeSummary(val startMs: Long, val endMs: Long, val startSoc: Double, val endSoc: Double)

/**
 * Detecta cargas cuando el porcentaje de la batería sube con el carro quieto.
 * - Empieza cuando la batería sube al menos [minRisePct] sobre el mínimo visto estando quieto.
 * - Termina si la batería deja de subir por [stallMs], si el carro se mueve, o con [flush].
 *
 * Ojo: con el carro apagado y cargando, el puerto OBD puede no responder. Por eso la app también
 * permite registrar cargas a mano.
 */
class ChargeDetector(
    private val minRisePct: Double = 1.0,
    private val stallMs: Long = 15 * 60_000L,
) {
    private var minSoc: Double? = null
    private var minSocMs = 0L
    private var charging = false
    private var startSoc = 0.0
    private var startMs = 0L
    private var lastSoc = 0.0
    private var lastRiseMs = 0L

    val isCharging: Boolean get() = charging

    fun add(s: Sample): ChargeSummary? {
        val soc = s.socPct ?: return null
        val moving = (s.speedKmh ?: 0.0) > 0.5
        if (moving) {
            val done = if (charging) finish() else null
            minSoc = null
            return done
        }

        if (!charging) {
            val min = minSoc
            if (min == null || soc < min) {
                minSoc = soc
                minSocMs = s.timeMs
            } else if (soc - min >= minRisePct) {
                charging = true
                startSoc = min
                startMs = minSocMs
                lastSoc = soc
                lastRiseMs = s.timeMs
            }
            return null
        }

        if (soc > lastSoc) {
            lastSoc = soc
            lastRiseMs = s.timeMs
        } else if (s.timeMs - lastRiseMs >= stallMs) {
            return finish()
        }
        return null
    }

    fun flush(): ChargeSummary? = if (charging) finish() else null

    private fun finish(): ChargeSummary {
        charging = false
        minSoc = lastSoc
        minSocMs = lastRiseMs
        return ChargeSummary(startMs, lastRiseMs, startSoc, lastSoc)
    }
}
