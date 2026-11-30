package com.s08companion.app.data

import android.content.Context
import android.content.SharedPreferences
import com.s08companion.app.domain.CostParams
import com.s08companion.app.domain.MaintenanceState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class Provider(val label: String) { EDESUR("Edesur"), EDENORTE("Edenorte"), EDEESTE("Edeeste") }

/**
 * Ajustes del vehículo y de costos. Los valores por defecto son aproximados: el usuario debe
 * poner el precio de su factura, el de la gasolina y la capacidad real de la batería.
 */
data class VehicleSettings(
    val provider: Provider = Provider.EDESUR,
    val electricityPerKwh: Double = 11.0,
    val gasolinePerGallon: Double = 290.0,
    val referenceL100: Double = 8.0,
    val batteryKwh: Double = 18.0,
    val chargeEfficiency: Double = 0.90,
    val autoConnect: Boolean = false,
    val savedDeviceAddress: String? = null,
    val savedDeviceName: String? = null,
) {
    val costParams: CostParams
        get() = CostParams(batteryKwh, chargeEfficiency, electricityPerKwh, gasolinePerGallon, referenceL100)
}

/** Datos guardados para los recordatorios de mantenimiento. */
data class MaintenanceData(
    val lastIceRunMs: Long? = null,
    val carOdometerKm: Double? = null,
    val manualOdometerKm: Double? = null,
    val manualOdometerAtMs: Long? = null,
    val lastOilChangeKm: Double? = null,
    val lastOilChangeMs: Long? = null,
    val oilIntervalKm: Double = 10_000.0,
    val oilIntervalMonths: Int = 12,
    val last12vVolts: Double? = null,
    val last12vMs: Long? = null,
) {
    /** Odómetro del carro si lo da (PID A6); si no, el anotado a mano más los viajes desde entonces. */
    fun odometer(tripsKmSinceManual: Double): Double? =
        carOdometerKm ?: manualOdometerKm?.plus(tripsKmSinceManual)

    fun toState(odometerKm: Double?) = MaintenanceState(
        lastIceRunMs, odometerKm, lastOilChangeKm, lastOilChangeMs, oilIntervalKm, oilIntervalMonths, last12vVolts, last12vMs,
    )
}

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("vehiculo", Context.MODE_PRIVATE)

    private val _vehicle = MutableStateFlow(loadVehicle())
    val vehicle: StateFlow<VehicleSettings> = _vehicle.asStateFlow()

    private val _maintenance = MutableStateFlow(loadMaintenance())
    val maintenance: StateFlow<MaintenanceData> = _maintenance.asStateFlow()

    fun updateVehicle(change: (VehicleSettings) -> VehicleSettings) {
        val v = change(_vehicle.value)
        prefs.edit()
            .putString("provider", v.provider.name)
            .putDouble("kwh_price", v.electricityPerKwh)
            .putDouble("gas_price", v.gasolinePerGallon)
            .putDouble("ref_l100", v.referenceL100)
            .putDouble("battery_kwh", v.batteryKwh)
            .putDouble("charge_eff", v.chargeEfficiency)
            .putBoolean("auto_connect", v.autoConnect)
            .putString("device_address", v.savedDeviceAddress)
            .putString("device_name", v.savedDeviceName)
            .apply()
        _vehicle.value = v
    }

    fun updateMaintenance(change: (MaintenanceData) -> MaintenanceData) {
        val m = change(_maintenance.value)
        prefs.edit()
            .putLongOrNull("ice_run", m.lastIceRunMs)
            .putDoubleOrNull("car_odo", m.carOdometerKm)
            .putDoubleOrNull("manual_odo", m.manualOdometerKm)
            .putLongOrNull("manual_odo_at", m.manualOdometerAtMs)
            .putDoubleOrNull("oil_km", m.lastOilChangeKm)
            .putLongOrNull("oil_at", m.lastOilChangeMs)
            .putDouble("oil_interval_km", m.oilIntervalKm)
            .putInt("oil_interval_months", m.oilIntervalMonths)
            .putDoubleOrNull("v12", m.last12vVolts)
            .putLongOrNull("v12_at", m.last12vMs)
            .apply()
        _maintenance.value = m
    }

    /** Última vez que se avisó de un recordatorio, para no repetir la notificación cada día. */
    fun lastNotified(id: String): Long = prefs.getLong("notified_$id", 0L)
    fun markNotified(id: String, at: Long) = prefs.edit().putLong("notified_$id", at).apply()

    private fun loadVehicle() = VehicleSettings(
        provider = runCatching { Provider.valueOf(prefs.getString("provider", null) ?: "") }.getOrDefault(Provider.EDESUR),
        electricityPerKwh = prefs.getDouble("kwh_price", 11.0),
        gasolinePerGallon = prefs.getDouble("gas_price", 290.0),
        referenceL100 = prefs.getDouble("ref_l100", 8.0),
        batteryKwh = prefs.getDouble("battery_kwh", 18.0),
        chargeEfficiency = prefs.getDouble("charge_eff", 0.90),
        autoConnect = prefs.getBoolean("auto_connect", false),
        savedDeviceAddress = prefs.getString("device_address", null),
        savedDeviceName = prefs.getString("device_name", null),
    )

    private fun loadMaintenance() = MaintenanceData(
        lastIceRunMs = prefs.getLongOrNull("ice_run"),
        carOdometerKm = prefs.getDoubleOrNull("car_odo"),
        manualOdometerKm = prefs.getDoubleOrNull("manual_odo"),
        manualOdometerAtMs = prefs.getLongOrNull("manual_odo_at"),
        lastOilChangeKm = prefs.getDoubleOrNull("oil_km"),
        lastOilChangeMs = prefs.getLongOrNull("oil_at"),
        oilIntervalKm = prefs.getDouble("oil_interval_km", 10_000.0),
        oilIntervalMonths = prefs.getInt("oil_interval_months", 12),
        last12vVolts = prefs.getDoubleOrNull("v12"),
        last12vMs = prefs.getLongOrNull("v12_at"),
    )
}

private fun SharedPreferences.getDouble(key: String, default: Double): Double =
    if (contains(key)) java.lang.Double.longBitsToDouble(getLong(key, 0L)) else default

private fun SharedPreferences.getDoubleOrNull(key: String): Double? =
    if (contains(key)) java.lang.Double.longBitsToDouble(getLong(key, 0L)) else null

private fun SharedPreferences.getLongOrNull(key: String): Long? = if (contains(key)) getLong(key, 0L) else null

private fun SharedPreferences.Editor.putDouble(key: String, v: Double) =
    putLong(key, java.lang.Double.doubleToRawLongBits(v))

private fun SharedPreferences.Editor.putDoubleOrNull(key: String, v: Double?) =
    if (v == null) remove(key) else putDouble(key, v)

private fun SharedPreferences.Editor.putLongOrNull(key: String, v: Long?) =
    if (v == null) remove(key) else putLong(key, v)
