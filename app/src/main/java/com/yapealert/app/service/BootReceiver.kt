package com.yapealert.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.yapealert.app.YapeAlertApp
import com.yapealert.app.sync.MidnightSyncJobService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Log.i("YapeBootReceiver", "Received $action - requesting listener rebind")
            YapeNotificationListenerService.requestRebindSafe(context)
            val app = context.applicationContext as? YapeAlertApp
            val settings = app?.repository?.settings?.value
            if (settings?.persistentModeEnabled == true) {
                KeepAliveForegroundService.sync(context, true)
            }
            if (settings != null) {
                MidnightSyncJobService.syncSchedule(
                    context = context,
                    enabled = settings.autoSyncMidnightEnabled,
                    url = settings.remoteConfigUrl
                )
            }
        }
    }
}
