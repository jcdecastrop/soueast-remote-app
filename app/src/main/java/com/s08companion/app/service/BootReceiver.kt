package com.s08companion.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.s08companion.app.data.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Al encender el teléfono: si la conexión automática está activa y hay un adaptador guardado,
 * arranca el servicio que espera al carro. Así no hace falta abrir la app.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var settings: SettingsRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val v = settings.vehicle.value
        if (v.autoConnect && v.savedDeviceAddress != null) {
            runCatching { ObdService.start(context) }
        }
    }
}
