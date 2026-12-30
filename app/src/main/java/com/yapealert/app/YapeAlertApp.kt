package com.yapealert.app

import android.app.Application
import com.yapealert.app.audio.AlertPlayer
import com.yapealert.app.data.YapeRepository
import com.yapealert.app.service.KeepAliveForegroundService
import com.yapealert.app.service.YapeNotificationListenerService
import com.yapealert.app.sync.MidnightSyncJobService

class YapeAlertApp : Application() {

    lateinit var repository: YapeRepository
        private set

    lateinit var alertPlayer: AlertPlayer
        private set

    override fun onCreate() {
        super.onCreate()
        repository = YapeRepository(this)
        alertPlayer = AlertPlayer(this, repository)

        YapeNotificationListenerService.requestRebindSafe(this)
        val settings = repository.settings.value
        if (settings.persistentModeEnabled) {
            KeepAliveForegroundService.sync(this, true)
        }
        MidnightSyncJobService.syncSchedule(
            context = this,
            enabled = settings.autoSyncMidnightEnabled,
            url = settings.remoteConfigUrl
        )
    }
}
