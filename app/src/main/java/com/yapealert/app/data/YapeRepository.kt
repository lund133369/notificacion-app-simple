package com.yapealert.app.data

import android.content.Context
import android.content.SharedPreferences
import com.yapealert.app.engine.DefaultConfig
import com.yapealert.app.engine.RegexEngine
import com.yapealert.app.model.AlertMode
import com.yapealert.app.model.AlertSettings
import com.yapealert.app.model.AudioChannelMode
import com.yapealert.app.model.CapturedPayment
import com.yapealert.app.model.MonitoredApp
import com.yapealert.app.model.RawNotificationEntry
import com.yapealert.app.model.RegexRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class YapeRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db = YapeDatabaseHelper(appContext)
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _payments = MutableStateFlow<List<CapturedPayment>>(emptyList())
    val payments: StateFlow<List<CapturedPayment>> = _payments.asStateFlow()

    private val _regexRules = MutableStateFlow<List<RegexRule>>(emptyList())
    val regexRules: StateFlow<List<RegexRule>> = _regexRules.asStateFlow()

    private val _monitoredApps = MutableStateFlow<List<MonitoredApp>>(emptyList())
    val monitoredApps: StateFlow<List<MonitoredApp>> = _monitoredApps.asStateFlow()

    private val _rawNotifications = MutableStateFlow<List<RawNotificationEntry>>(emptyList())
    val rawNotifications: StateFlow<List<RawNotificationEntry>> = _rawNotifications.asStateFlow()

    private val _settings = MutableStateFlow(loadSettingsFromPrefs())
    val settings: StateFlow<AlertSettings> = _settings.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private val _isPlayingAlert = MutableStateFlow(false)
    val isPlayingAlert: StateFlow<Boolean> = _isPlayingAlert.asStateFlow()

    init {
        reloadAll()
    }

    fun reloadAll() {
        synchronized(lock) {
            _payments.value = db.getAllPayments()
            _regexRules.value = db.getAllRegexRules()
            _monitoredApps.value = db.getAllMonitoredApps()
            _rawNotifications.value = db.getRecentRawNotifications()
            _settings.value = loadSettingsFromPrefs()
        }
    }

    fun setListenerConnected(connected: Boolean) {
        _listenerConnected.value = connected
    }

    fun setPlayingAlert(playing: Boolean) {
        _isPlayingAlert.value = playing
    }

    fun addCapturedPayment(payment: CapturedPayment): CapturedPayment {
        synchronized(lock) {
            val id = db.insertPayment(payment)
            val saved = payment.copy(id = id)
            _payments.value = db.getAllPayments()
            return saved
        }
    }

    fun deletePayment(id: Long) {
        synchronized(lock) {
            db.deletePayment(id)
            _payments.value = db.getAllPayments()
        }
    }

    fun clearPayments() {
        synchronized(lock) {
            db.clearPayments()
            _payments.value = emptyList()
        }
    }

    fun addRawNotification(entry: RawNotificationEntry) {
        synchronized(lock) {
            db.insertRawNotification(entry)
            _rawNotifications.value = db.getRecentRawNotifications()
        }
    }

    fun clearRawNotifications() {
        synchronized(lock) {
            db.clearRawNotifications()
            _rawNotifications.value = emptyList()
        }
    }

    fun saveRegexRule(rule: RegexRule) {
        synchronized(lock) {
            val current = _regexRules.value
            val normalizedRule = if (rule.priority <= 0) {
                rule.copy(priority = (current.maxOfOrNull { it.priority } ?: 0) + 1)
            } else {
                rule
            }
            db.upsertRegexRule(normalizedRule)
            _regexRules.value = db.getAllRegexRules()
        }
    }

    fun toggleRegexRule(id: String, enabled: Boolean) {
        synchronized(lock) {
            val target = _regexRules.value.firstOrNull { it.id == id } ?: return
            db.upsertRegexRule(target.copy(enabled = enabled))
            _regexRules.value = db.getAllRegexRules()
        }
    }

    fun deleteRegexRule(id: String) {
        synchronized(lock) {
            db.deleteRegexRule(id)
            _regexRules.value = db.getAllRegexRules()
        }
    }

    fun moveRegexRule(id: String, moveUp: Boolean) {
        synchronized(lock) {
            val list = _regexRules.value.toMutableList()
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) return
            val targetIndex = if (moveUp) index - 1 else index + 1
            if (targetIndex !in list.indices) return
            val item = list.removeAt(index)
            list.add(targetIndex, item)
            db.replaceAllRegexRules(list)
            _regexRules.value = db.getAllRegexRules()
        }
    }

    fun resetDefaultRegexRules() {
        synchronized(lock) {
            db.replaceAllRegexRules(DefaultConfig.defaultRegexRules())
            _regexRules.value = db.getAllRegexRules()
        }
    }

    fun saveMonitoredApp(app: MonitoredApp) {
        synchronized(lock) {
            db.upsertMonitoredApp(app)
            _monitoredApps.value = db.getAllMonitoredApps()
        }
    }

    fun toggleMonitoredApp(packageName: String, enabled: Boolean) {
        synchronized(lock) {
            val existing = _monitoredApps.value.firstOrNull { it.packageName == packageName } ?: return
            db.upsertMonitoredApp(existing.copy(enabled = enabled))
            _monitoredApps.value = db.getAllMonitoredApps()
        }
    }

    fun deleteMonitoredApp(packageName: String) {
        synchronized(lock) {
            db.deleteMonitoredApp(packageName)
            _monitoredApps.value = db.getAllMonitoredApps()
        }
    }

    fun isPackageMonitored(packageName: String): Boolean {
        return _monitoredApps.value.any { it.enabled && it.packageName.equals(packageName, ignoreCase = true) }
    }

    fun getAppLabel(packageName: String): String {
        val fromList = _monitoredApps.value.firstOrNull {
            it.packageName.equals(packageName, ignoreCase = true)
        }?.label
        if (!fromList.isNullOrBlank()) return fromList
        return runCatching {
            val pm = appContext.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    fun applyRemoteConfig(
        apps: List<MonitoredApp>,
        rules: List<RegexRule>,
        replaceExisting: Boolean
    ) {
        synchronized(lock) {
            val rulesToApply = if (replaceExisting) {
                rules
            } else {
                val basePriority = (_regexRules.value.maxOfOrNull { it.priority } ?: 0)
                val existingById = _regexRules.value.associateBy { it.id }
                rules.mapIndexed { idx, r ->
                    val existing = existingById[r.id]
                    r.copy(priority = existing?.priority ?: (basePriority + idx + 1))
                }
            }
            db.applyRemoteConfigAtomic(apps, rulesToApply, replaceExisting)
            _monitoredApps.value = db.getAllMonitoredApps()
            _regexRules.value = db.getAllRegexRules()
        }
    }

    fun updateSettings(transform: (AlertSettings) -> AlertSettings) {
        synchronized(lock) {
            val updated = transform(_settings.value)
            saveSettingsToPrefs(updated)
            _settings.value = updated
        }
    }

    fun exportPaymentsCsv(): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("fecha_hora,app,remitente,monto_pen,regla,simulado")
        _payments.value.forEach { p ->
            val date = df.format(Date(p.timestamp))
            val safeName = "\"${p.senderName.replace("\"", "\"\"")}\""
            val safeApp = "\"${p.appLabel.replace("\"", "\"\"")}\""
            val safeRule = "\"${p.matchedRuleName.replace("\"", "\"\"")}\""
            sb.appendLine("$date,$safeApp,$safeName,${RegexEngine.formatAmountNumber(p.amount)},$safeRule,${p.isSimulated}")
        }
        return sb.toString()
    }

    private fun loadSettingsFromPrefs(): AlertSettings {
        val alertMode = runCatching {
            AlertMode.valueOf(prefs.getString(KEY_ALERT_MODE, AlertMode.SOUND_AND_TTS.name)!!)
        }.getOrDefault(AlertMode.SOUND_AND_TTS)

        val channelMode = runCatching {
            AudioChannelMode.valueOf(prefs.getString(KEY_AUDIO_CHANNEL, AudioChannelMode.ALARM.name)!!)
        }.getOrDefault(AudioChannelMode.ALARM)

        return AlertSettings(
            masterEnabled = prefs.getBoolean(KEY_MASTER_ENABLED, true),
            alertMode = alertMode,
            audioChannelMode = channelMode,
            overrideVolumeEnabled = prefs.getBoolean(KEY_OVERRIDE_VOL_ENABLED, false),
            overrideVolumePercent = prefs.getInt(KEY_OVERRIDE_VOL_PERCENT, 85),
            customAudioUri = prefs.getString(KEY_CUSTOM_AUDIO_URI, null),
            customAudioDisplayName = prefs.getString(KEY_CUSTOM_AUDIO_NAME, null),
            maxSoundDurationSec = prefs.getInt(KEY_MAX_SOUND_SEC, 6),
            ttsTemplate = prefs.getString(KEY_TTS_TEMPLATE, "Yape de {nombre} por {monto}")
                ?: "Yape de {nombre} por {monto}",
            ttsSpeechRate = prefs.getFloat(KEY_TTS_RATE, 1.05f),
            ttsPitch = prefs.getFloat(KEY_TTS_PITCH, 1.0f),
            persistentModeEnabled = prefs.getBoolean(KEY_PERSISTENT_MODE, false),
            dedupeWindowSeconds = prefs.getInt(KEY_DEDUPE_SECONDS, 4),
            remoteConfigUrl = prefs.getString(KEY_REMOTE_URL, "") ?: "",
            alwaysLatestGist = prefs.getBoolean(KEY_ALWAYS_LATEST_GIST, true),
            autoSyncMidnightEnabled = prefs.getBoolean(KEY_AUTO_SYNC_MIDNIGHT, true),
            syncReplaceExisting = prefs.getBoolean(KEY_SYNC_REPLACE_EXISTING, true),
            lastSyncTimestamp = prefs.getLong(KEY_LAST_SYNC_TS, 0L),
            lastSyncSuccess = prefs.getBoolean(KEY_LAST_SYNC_SUCCESS, false),
            lastSyncMessage = prefs.getString(KEY_LAST_SYNC_MSG, "") ?: ""
        )
    }

    private fun saveSettingsToPrefs(s: AlertSettings) {
        prefs.edit()
            .putBoolean(KEY_MASTER_ENABLED, s.masterEnabled)
            .putString(KEY_ALERT_MODE, s.alertMode.name)
            .putString(KEY_AUDIO_CHANNEL, s.audioChannelMode.name)
            .putBoolean(KEY_OVERRIDE_VOL_ENABLED, s.overrideVolumeEnabled)
            .putInt(KEY_OVERRIDE_VOL_PERCENT, s.overrideVolumePercent)
            .putString(KEY_CUSTOM_AUDIO_URI, s.customAudioUri)
            .putString(KEY_CUSTOM_AUDIO_NAME, s.customAudioDisplayName)
            .putInt(KEY_MAX_SOUND_SEC, s.maxSoundDurationSec)
            .putString(KEY_TTS_TEMPLATE, s.ttsTemplate)
            .putFloat(KEY_TTS_RATE, s.ttsSpeechRate)
            .putFloat(KEY_TTS_PITCH, s.ttsPitch)
            .putBoolean(KEY_PERSISTENT_MODE, s.persistentModeEnabled)
            .putInt(KEY_DEDUPE_SECONDS, s.dedupeWindowSeconds)
            .putString(KEY_REMOTE_URL, s.remoteConfigUrl)
            .putBoolean(KEY_ALWAYS_LATEST_GIST, s.alwaysLatestGist)
            .putBoolean(KEY_AUTO_SYNC_MIDNIGHT, s.autoSyncMidnightEnabled)
            .putBoolean(KEY_SYNC_REPLACE_EXISTING, s.syncReplaceExisting)
            .putLong(KEY_LAST_SYNC_TS, s.lastSyncTimestamp)
            .putBoolean(KEY_LAST_SYNC_SUCCESS, s.lastSyncSuccess)
            .putString(KEY_LAST_SYNC_MSG, s.lastSyncMessage)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "yape_alert_settings"
        private const val KEY_MASTER_ENABLED = "master_enabled"
        private const val KEY_ALERT_MODE = "alert_mode"
        private const val KEY_AUDIO_CHANNEL = "audio_channel"
        private const val KEY_OVERRIDE_VOL_ENABLED = "override_vol_enabled"
        private const val KEY_OVERRIDE_VOL_PERCENT = "override_vol_percent"
        private const val KEY_CUSTOM_AUDIO_URI = "custom_audio_uri"
        private const val KEY_CUSTOM_AUDIO_NAME = "custom_audio_name"
        private const val KEY_MAX_SOUND_SEC = "max_sound_sec"
        private const val KEY_TTS_TEMPLATE = "tts_template"
        private const val KEY_TTS_RATE = "tts_rate"
        private const val KEY_TTS_PITCH = "tts_pitch"
        private const val KEY_PERSISTENT_MODE = "persistent_mode"
        private const val KEY_DEDUPE_SECONDS = "dedupe_seconds"
        private const val KEY_REMOTE_URL = "remote_config_url"
        private const val KEY_ALWAYS_LATEST_GIST = "always_latest_gist"
        private const val KEY_AUTO_SYNC_MIDNIGHT = "auto_sync_midnight"
        private const val KEY_SYNC_REPLACE_EXISTING = "sync_replace_existing"
        private const val KEY_LAST_SYNC_TS = "last_sync_ts"
        private const val KEY_LAST_SYNC_SUCCESS = "last_sync_success"
        private const val KEY_LAST_SYNC_MSG = "last_sync_msg"
    }
}
