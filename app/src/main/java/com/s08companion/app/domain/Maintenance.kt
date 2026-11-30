package com.s08companion.app.domain

import java.util.concurrent.TimeUnit

/** Datos que guarda la app para los recordatorios. */
data class MaintenanceState(
    /** Última vez que se vio el motor de gasolina encendido (RPM > 0). */
    val lastIceRunMs: Long?,
    /** Odómetro actual en km (del carro o calculado con los viajes). */
    val odometerKm: Double?,
    val lastOilChangeKm: Double?,
    val lastOilChangeMs: Long?,
    val oilIntervalKm: Double = 10_000.0,
    val oilIntervalMonths: Int = 12,
    /** Último voltaje de la batería de 12 V con el motor apagado, y cuándo se midió. */
    val last12vVolts: Double?,
    val last12vMs: Long?,
)

enum class ReminderId { ICE_IDLE, OIL_CHANGE, BATTERY_12V, OIL_UNKNOWN }

data class Reminder(val id: ReminderId, val title: String, val detail: String, val due: Boolean)

/**
 * Reglas de mantenimiento para un híbrido enchufable que anda casi siempre en eléctrico:
 * - El motor de gasolina debe funcionar de vez en cuando (la gasolina se degrada, el aceite
 *   necesita circular y la batería de 12 V se carga).
 * - Cambio de aceite por kilómetros o por tiempo, lo que llegue primero.
 * - Batería de 12 V baja.
 */
object MaintenanceRules {

    const val ICE_IDLE_DAYS = 30
    const val LOW_12V = 12.2

    fun evaluate(now: Long, s: MaintenanceState): List<Reminder> = buildList {
        val iceDays = s.lastIceRunMs?.let { TimeUnit.MILLISECONDS.toDays(now - it) }
        add(
            Reminder(
                ReminderId.ICE_IDLE,
                "Usar el motor de gasolina",
                when (iceDays) {
                    null -> "Todavía no se ha visto el motor de gasolina encendido. Úsalo unos 20 minutos al mes para que la gasolina no se degrade y el aceite circule."
                    else -> "Último uso hace $iceDays días. Se recomienda usarlo unos 20 minutos cada $ICE_IDLE_DAYS días."
                },
                due = iceDays == null || iceDays >= ICE_IDLE_DAYS,
            ),
        )

        if (s.lastOilChangeKm == null && s.lastOilChangeMs == null) {
            add(Reminder(ReminderId.OIL_UNKNOWN, "Cambio de aceite", "Anota el último cambio de aceite para recibir el recordatorio.", due = false))
        } else {
            val kmSince = if (s.odometerKm != null && s.lastOilChangeKm != null) s.odometerKm - s.lastOilChangeKm else null
            val monthsSince = s.lastOilChangeMs?.let { TimeUnit.MILLISECONDS.toDays(now - it) / 30.0 }
            val dueKm = kmSince != null && kmSince >= s.oilIntervalKm
            val dueTime = monthsSince != null && monthsSince >= s.oilIntervalMonths
            val parts = buildList {
                kmSince?.let { add("%.0f de %.0f km".format(it, s.oilIntervalKm)) }
                monthsSince?.let { add("%.0f de %d meses".format(it, s.oilIntervalMonths)) }
            }
            add(Reminder(ReminderId.OIL_CHANGE, "Cambio de aceite", parts.joinToString(" · ").ifEmpty { "Sin datos" }, due = dueKm || dueTime))
        }

        if (s.last12vVolts != null) {
            val low = s.last12vVolts < LOW_12V
            add(
                Reminder(
                    ReminderId.BATTERY_12V,
                    "Batería de 12 V",
                    if (low) {
                        "Última medida: %.1f V. Está baja; revísala o déjala cargar con el carro en READY.".format(s.last12vVolts)
                    } else {
                        "Última medida: %.1f V.".format(s.last12vVolts)
                    },
                    due = low,
                ),
            )
        }
    }
}
