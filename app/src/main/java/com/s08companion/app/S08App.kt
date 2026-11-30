package com.s08companion.app

import android.app.Application
import com.s08companion.app.cloud.CloudRepository
import com.s08companion.app.service.MaintenanceWorker
import com.s08companion.app.service.Notifications
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class S08App : Application() {

    @Inject lateinit var cloud: CloudRepository

    override fun onCreate() {
        super.onCreate()
        cloud.start()
        Notifications.createChannels(this)
        MaintenanceWorker.schedule(this)
    }
}
