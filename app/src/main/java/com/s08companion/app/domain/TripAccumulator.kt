package com.s08companion.app.domain

/** Una lectura del carro. Los valores son nulos si el carro no soporta ese dato. */
data class Sample(
    val timeMs: Long,
    val speedKmh: Double?,
    val rpm: Double?,
    val fuelRateLh: Double?,
    val socPct: Double?,
    /** Potencia de la batería AV en kW (positiva = descarga), si hay señales de voltaje y corriente. */
    val batteryKw: Double? = null,
)

/** Viaje terminado. [fuelL] es nulo si el carro no da el consumo instantáneo (PID 5E). */
data class TripSummary(
    val startMs: Long,
    val endMs: Long,
    val distanceKm: Double,
    val evDistanceKm: Double,
    val fuelL: Double?,
    val startSoc: Double?,
    val endSoc: Double?,
    val maxSpeedKmh: Double,
    /** kWh netos que salieron de la batería, medidos con voltaje × corriente (null si no hay señales). */
    val energyKwh: Double? = null,
)

/**
 * Arma viajes a partir de lecturas periódicas:
 * - Empieza cuando el carro se mueve.
 * - Suma distancia integrando la velocidad; cuenta como eléctrica la distancia con RPM en 0.
 * - Suma combustible integrando el consumo instantáneo (L/h).
 * - Termina tras [idleTimeoutMs] detenido, o al llamar a [flush] (por ejemplo, al desconectar).
 */
class TripAccumulator(
    private val idleTimeoutMs: Long = 3 * 60_000L,
    private val maxGapMs: Long = 10_000L,
    private val minDistanceKm: Double = 0.1,
) {
    private var active = false
    private var startMs = 0L
    private var lastMs = 0L
    private var lastMovingMs = 0L
    private var distance = 0.0
    private var evDistance = 0.0
    private var fuel = 0.0
    private var hasFuelRate = false
    private var startSoc: Double? = null
    private var lastSoc: Double? = null
    private var maxSpeed = 0.0
    private var energy = 0.0
    private var hasPower = false

    val isActive: Boolean get() = active
    val currentDistanceKm: Double get() = distance

    /** Agrega una lectura. Devuelve el viaje si con esta lectura terminó uno. */
    fun add(s: Sample): TripSummary? {
        val speed = s.speedKmh ?: return null
        val moving = speed > 0.5

        if (!active) {
            if (!moving) return null
            active = true
            startMs = s.timeMs
            lastMs = s.timeMs
            lastMovingMs = s.timeMs
            distance = 0.0
            evDistance = 0.0
            fuel = 0.0
            hasFuelRate = false
            energy = 0.0
            hasPower = false
            startSoc = s.socPct
            lastSoc = s.socPct
            maxSpeed = speed
            return null
        }

        val dt = (s.timeMs - lastMs).coerceIn(0L, maxGapMs)
        lastMs = s.timeMs
        val km = speed * dt / 3_600_000.0
        distance += km
        if (moving && s.rpm != null && s.rpm < 1.0) evDistance += km
        s.fuelRateLh?.let {
            hasFuelRate = true
            fuel += it * dt / 3_600_000.0
        }
        s.batteryKw?.let {
            hasPower = true
            energy += it * dt / 3_600_000.0
        }
        s.socPct?.let { lastSoc = it; if (startSoc == null) startSoc = it }
        if (speed > maxSpeed) maxSpeed = speed

        if (moving) {
            lastMovingMs = s.timeMs
        } else if (s.timeMs - lastMovingMs >= idleTimeoutMs) {
            return finish(lastMovingMs)
        }
        return null
    }

    /** Cierra el viaje en curso (por ejemplo, al desconectar el adaptador). */
    fun flush(): TripSummary? = if (active) finish(lastMovingMs) else null

    private fun finish(endMs: Long): TripSummary? {
        active = false
        if (distance < minDistanceKm) return null
        return TripSummary(
            startMs = startMs,
            endMs = endMs,
            distanceKm = distance,
            evDistanceKm = evDistance.coerceAtMost(distance),
            fuelL = if (hasFuelRate) fuel else null,
            startSoc = startSoc,
            endSoc = lastSoc,
            maxSpeedKmh = maxSpeed,
            energyKwh = if (hasPower) energy else null,
        )
    }
}
