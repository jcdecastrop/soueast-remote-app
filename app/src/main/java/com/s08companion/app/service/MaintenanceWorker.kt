package com.s08companion.app.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.s08companion.app.data.SettingsRepository
import com.s08companion.app.data.TripDao
import com.s08companion.app.domain.MaintenanceRules
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Revisa una vez al día los recordatorios y avisa de los vencidos (como mucho uno por semana cada uno). */
class MaintenanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun settings(): SettingsRepository
        fun trips(): TripDao
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        val settings = deps.settings()
        val m = settings.maintenance.value
        val tripsKm = m.manualOdometerAtMs?.let { deps.trips().distanceSince(it) } ?: 0.0
        val now = System.currentTimeMillis()
        Notifications.createChannels(applicationContext)
        MaintenanceRules.evaluate(now, m.toState(m.odometer(tripsKm)))
            .filter { it.due }
            .forEachIndexed { i, r ->
                if (now - settings.lastNotified(r.id.name) >= TimeUnit.DAYS.toMillis(7)) {
                    Notifications.reminder(applicationContext, i, r.title, r.detail)
                    settings.markNotified(r.id.name, now)
                }
            }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("mantenimiento", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
