package com.s08companion.app.cloud

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.s08companion.app.MainActivity
import com.s08companion.app.R
import com.s08companion.app.service.Notifications
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Recibe las alertas del módulo (FCM) y las muestra como notificación. */
@AndroidEntryPoint
class AlertMessagingService : FirebaseMessagingService() {

    @Inject lateinit var cloud: CloudRepository

    override fun onNewToken(token: String) {
        cloud.onNewToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (!Notifications.canPost(this)) return
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(CHANNEL, "Alertas del carro", NotificationManager.IMPORTANCE_HIGH))
        val title = message.notification?.title ?: "Alerta del S08 DM"
        val body = message.notification?.body ?: message.data["msg"] ?: ""
        val open = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(System.currentTimeMillis().toInt(), n) }
    }

    companion object {
        const val CHANNEL = "alertas"
    }
}
