package com.s08companion.app

import android.app.Application
import com.s08companion.app.service.MaintenanceWorker
import com.s08companion.app.service.Notifications
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class S08App : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        MaintenanceWorker.schedule(this)
    }
}
