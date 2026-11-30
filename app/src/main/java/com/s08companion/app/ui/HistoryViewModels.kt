package com.s08companion.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.s08companion.app.data.ChargeDao
import com.s08companion.app.data.ChargeEntity
import com.s08companion.app.data.Provider
import com.s08companion.app.data.SettingsRepository
import com.s08companion.app.data.TripDao
import com.s08companion.app.data.TripEntity
import com.s08companion.app.data.VehicleSettings
import com.s08companion.app.domain.CostParams
import com.s08companion.app.domain.EnergyMath
import com.s08companion.app.domain.MaintenanceRules
import com.s08companion.app.domain.Reminder
import com.s08companion.app.domain.TripStats
import com.s08companion.app.service.LinkController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class TripRow(val trip: TripEntity, val stats: TripStats)

data class MonthSummary(
    val distanceKm: Double = 0.0,
    val evSharePct: Double = 0.0,
    val l100: Double? = null,
    val kwh100: Double? = null,
    val savingsDop: Double = 0.0,
    val trips: Int = 0,
    val chargeKwh: Double = 0.0,
    val chargeCostDop: Double = 0.0,
    val charges: Int = 0,
)

private fun monthStartMs(): Long =
    LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun stats(t: TripEntity, p: CostParams) =
    EnergyMath.tripStats(t.distanceKm, t.evDistanceKm, t.fuelL, t.startSoc, t.endSoc, p, t.energyKwh)

internal fun summarize(trips: List<TripEntity>, charges: List<ChargeEntity>, p: CostParams): MonthSummary {
    val since = monthStartMs()
    val month = trips.filter { it.startMs >= since }
    val km = month.sumOf { it.distanceKm }
    val ev = month.sumOf { it.evDistanceKm }
    val withFuel = month.filter { it.fuelL != null }
    val fuelKm = withFuel.sumOf { it.distanceKm }
    val all = month.map { stats(it, p) }
    val withKwh = month.zip(all).filter { it.second.batteryKwhUsed != null }
    val kwhKm = withKwh.sumOf { it.first.distanceKm }
    val monthCharges = charges.filter { it.startMs >= since }
    return MonthSummary(
        distanceKm = km,
        evSharePct = if (km > 0) ev / km * 100 else 0.0,
        l100 = if (fuelKm > 0) withFuel.sumOf { it.fuelL ?: 0.0 } / fuelKm * 100 else null,
        kwh100 = if (kwhKm > 0) withKwh.sumOf { it.second.batteryKwhUsed ?: 0.0 } / kwhKm * 100 else null,
        savingsDop = all.sumOf { it.savingsDop },
        trips = month.size,
        chargeKwh = monthCharges.sumOf { it.gridKwh },
        chargeCostDop = monthCharges.sumOf { it.costDop },
        charges = monthCharges.size,
    )
}

/** Resumen del mes y recordatorios para la pantalla de inicio. */
@HiltViewModel
class SummaryViewModel @Inject constructor(
    trips: TripDao,
    charges: ChargeDao,
    settings: SettingsRepository,
) : ViewModel() {
    val month: StateFlow<MonthSummary> = combine(trips.all(), charges.all(), settings.vehicle) { t, c, v ->
        summarize(t, c, v.costParams)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MonthSummary())

    val dueReminders: StateFlow<Int> = combine(settings.maintenance, trips.all()) { m, t ->
        val km = m.manualOdometerAtMs?.let { at -> t.filter { !it.demo && it.startMs >= at }.sumOf { it.distanceKm } } ?: 0.0
        MaintenanceRules.evaluate(System.currentTimeMillis(), m.toState(m.odometer(km))).count { it.due }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}

@HiltViewModel
class TripsViewModel @Inject constructor(
    private val trips: TripDao,
    charges: ChargeDao,
    settings: SettingsRepository,
) : ViewModel() {
    val rows: StateFlow<List<TripRow>> = combine(trips.all(), settings.vehicle) { list, v ->
        list.map { TripRow(it, stats(it, v.costParams)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val month: StateFlow<MonthSummary> = combine(trips.all(), charges.all(), settings.vehicle) { t, c, v ->
        summarize(t, c, v.costParams)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MonthSummary())

    fun delete(id: Long) {
        viewModelScope.launch { trips.delete(id) }
    }
}

@HiltViewModel
class ChargesViewModel @Inject constructor(
    private val charges: ChargeDao,
    trips: TripDao,
    private val settings: SettingsRepository,
) : ViewModel() {
    val list: StateFlow<List<ChargeEntity>> =
        charges.all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val month: StateFlow<MonthSummary> = combine(trips.all(), charges.all(), settings.vehicle) { t, c, v ->
        summarize(t, c, v.costParams)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MonthSummary())

    val vehicle: StateFlow<VehicleSettings> = settings.vehicle

    /**
     * Carga anotada a mano. Si el usuario da los kWh (del cargador o el medidor) se usan esos;
     * si no, se estiman con los porcentajes y la capacidad de la batería.
     */
    fun addManual(startSoc: Double?, endSoc: Double?, kwh: Double?, hours: Double?): String? {
        val v = settings.vehicle.value
        val grid = kwh ?: if (startSoc != null && endSoc != null && endSoc > startSoc) {
            EnergyMath.gridKwhForCharge(startSoc, endSoc, v.costParams)
        } else {
            return "Pon los kWh, o el porcentaje inicial y final."
        }
        val end = System.currentTimeMillis()
        val start = end - ((hours ?: (grid / 3.3)) * 3_600_000).toLong()
        viewModelScope.launch {
            charges.insert(
                ChargeEntity(
                    startMs = start, endMs = end, startSoc = startSoc, endSoc = endSoc, gridKwh = grid,
                    pricePerKwh = v.electricityPerKwh, costDop = EnergyMath.chargeCost(grid, v.costParams),
                    provider = v.provider.label, source = "manual",
                ),
            )
        }
        return null
    }

    fun delete(id: Long) {
        viewModelScope.launch { charges.delete(id) }
    }
}

data class MaintenanceUi(
    val reminders: List<Reminder> = emptyList(),
    val odometerKm: Double? = null,
    val odometerFromCar: Boolean = false,
    val lastOilChangeKm: Double? = null,
    val lastOilChangeMs: Long? = null,
    val oilIntervalKm: Double = 10_000.0,
    val oilIntervalMonths: Int = 12,
)

@HiltViewModel
class MaintenanceViewModel @Inject constructor(
    private val settings: SettingsRepository,
    trips: TripDao,
) : ViewModel() {
    val ui: StateFlow<MaintenanceUi> = combine(settings.maintenance, trips.all()) { m, t ->
        val km = m.manualOdometerAtMs?.let { at -> t.filter { !it.demo && it.startMs >= at }.sumOf { it.distanceKm } } ?: 0.0
        val odo = m.odometer(km)
        MaintenanceUi(
            reminders = MaintenanceRules.evaluate(System.currentTimeMillis(), m.toState(odo)),
            odometerKm = odo,
            odometerFromCar = m.carOdometerKm != null,
            lastOilChangeKm = m.lastOilChangeKm,
            lastOilChangeMs = m.lastOilChangeMs,
            oilIntervalKm = m.oilIntervalKm,
            oilIntervalMonths = m.oilIntervalMonths,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MaintenanceUi())

    fun setOdometer(km: Double) =
        settings.updateMaintenance { it.copy(manualOdometerKm = km, manualOdometerAtMs = System.currentTimeMillis()) }

    fun oilChangedNow() {
        val odo = ui.value.odometerKm
        settings.updateMaintenance { it.copy(lastOilChangeKm = odo, lastOilChangeMs = System.currentTimeMillis()) }
    }

    fun setOilInterval(km: Double?, months: Int?) = settings.updateMaintenance {
        it.copy(oilIntervalKm = km ?: it.oilIntervalKm, oilIntervalMonths = months ?: it.oilIntervalMonths)
    }

    fun iceUsedNow() = settings.updateMaintenance { it.copy(lastIceRunMs = System.currentTimeMillis()) }
}

@HiltViewModel
class VehicleSettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val link: LinkController,
) : ViewModel() {
    val vehicle: StateFlow<VehicleSettings> = settings.vehicle

    fun setProvider(p: Provider) = settings.updateVehicle { it.copy(provider = p) }
    fun setElectricity(v: Double) = settings.updateVehicle { it.copy(electricityPerKwh = v) }
    fun setGasoline(v: Double) = settings.updateVehicle { it.copy(gasolinePerGallon = v) }
    fun setReference(v: Double) = settings.updateVehicle { it.copy(referenceL100 = v) }
    fun setBattery(v: Double) = settings.updateVehicle { it.copy(batteryKwh = v) }
    fun setEfficiency(pct: Double) = settings.updateVehicle { it.copy(chargeEfficiency = (pct / 100).coerceIn(0.5, 1.0)) }
    fun setAutoConnect(on: Boolean) = link.setAutoConnect(on)
    fun forgetDevice() = link.forgetDevice()
}
