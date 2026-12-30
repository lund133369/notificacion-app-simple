package com.yapealert.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import androidx.core.app.NotificationCompat
import com.yapealert.app.R
import com.yapealert.app.engine.DefaultConfig
import java.util.concurrent.atomic.AtomicInteger

object NotificationSimulator {

    const val CHANNEL_ID = "yape_simulator_channel"
    const val EXTRA_SIMULATED_YAPE = "com.yapealert.EXTRA_SIMULATED_YAPE"
    const val EXTRA_SIMULATED_PACKAGE = "com.yapealert.EXTRA_SIMULATED_PACKAGE"
    const val EXTRA_SIMULATION_NONCE = "com.yapealert.EXTRA_SIMULATION_NONCE"

    private val idCounter = AtomicInteger(9000)

    fun postSimulatedNotification(
        context: Context,
        title: String,
        body: String,
        simulatedPackage: String = DefaultConfig.YAPE_PACKAGE
    ): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(nm)

        val customExtras = Bundle().apply {
            putBoolean(EXTRA_SIMULATED_YAPE, true)
            putString(EXTRA_SIMULATED_PACKAGE, simulatedPackage)
            putLong(EXTRA_SIMULATION_NONCE, System.nanoTime())
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_yape)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addExtras(customExtras)
            .build()

        return runCatching {
            nm.notify(idCounter.incrementAndGet(), notification)
            true
        }.getOrDefault(false)
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Notificaciones simuladas de prueba",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Envía notificaciones reales del sistema para probar captura, regex y audio."
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }
    }
}
