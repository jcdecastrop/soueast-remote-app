package com.s08companion.app.domain

/** Parámetros de costo y del vehículo que el usuario puede cambiar en Ajustes. */
data class CostParams(
    /** Capacidad útil de la batería híbrida en kWh (por confirmar para el S08 DM). */
    val batteryKwh: Double,
    /** Eficiencia de carga: kWh que entran a la batería por cada kWh de la red. */
    val chargeEfficiency: Double,
    /** Precio de la electricidad en RD$ por kWh. */
    val electricityPerKwh: Double,
    /** Precio de la gasolina en RD$ por galón. */
    val gasolinePerGallon: Double,
    /** Consumo de un carro de gasolina comparable, en L/100 km, para calcular el ahorro. */
    val referenceL100: Double,
) {
    val gasolinePerLiter: Double get() = gasolinePerGallon / LITERS_PER_GALLON

    companion object {
        const val LITERS_PER_GALLON = 3.785411784
    }
}

data class TripStats(
    val distanceKm: Double,
    val evSharePct: Double,
    val l100: Double?,
    val kwh100: Double?,
    val batteryKwhUsed: Double?,
    val costDop: Double,
    val referenceCostDop: Double,
    val savingsDop: Double,
)

object EnergyMath {

    /** kWh que salieron de la batería según la caída del porcentaje (ignora la regeneración). */
    fun batteryKwhUsed(startSoc: Double?, endSoc: Double?, p: CostParams): Double? {
        if (startSoc == null || endSoc == null) return null
        val drop = startSoc - endSoc
        return if (drop > 0) drop / 100.0 * p.batteryKwh else 0.0
    }

    /** kWh tomados de la red para subir la batería de [startSoc] a [endSoc]. */
    fun gridKwhForCharge(startSoc: Double, endSoc: Double, p: CostParams): Double =
        ((endSoc - startSoc).coerceAtLeast(0.0) / 100.0 * p.batteryKwh) / p.chargeEfficiency

    fun chargeCost(gridKwh: Double, p: CostParams): Double = gridKwh * p.electricityPerKwh

    fun tripStats(
        distanceKm: Double,
        evDistanceKm: Double,
        fuelL: Double?,
        startSoc: Double?,
        endSoc: Double?,
        p: CostParams,
        measuredKwh: Double? = null,
    ): TripStats {
        // Si se midió con voltaje × corriente se usa eso (incluye la regeneración); si no, se estima.
        val battery = measuredKwh?.coerceAtLeast(0.0) ?: batteryKwhUsed(startSoc, endSoc, p)
        val fuelCost = (fuelL ?: 0.0) * p.gasolinePerLiter
        val elecCost = (battery ?: 0.0) / p.chargeEfficiency * p.electricityPerKwh
        val reference = distanceKm * p.referenceL100 / 100.0 * p.gasolinePerLiter
        val cost = fuelCost + elecCost
        return TripStats(
            distanceKm = distanceKm,
            evSharePct = if (distanceKm > 0) evDistanceKm / distanceKm * 100 else 0.0,
            l100 = fuelL?.let { if (distanceKm > 0) it / distanceKm * 100 else null },
            kwh100 = battery?.let { if (distanceKm > 0) it / distanceKm * 100 else null },
            batteryKwhUsed = battery,
            costDop = cost,
            referenceCostDop = reference,
            savingsDop = reference - cost,
        )
    }
}
