package com.yapealert.app.model

enum class AlertMode(val label: String, val description: String) {
    SOUND_AND_TTS("Sonido + Voz (TTS)", "Suena primero el audio MP3/WAV y luego lee el yapeo"),
    TTS_ONLY("Solo Voz (TTS)", "Lee en voz alta el nombre y el monto del yapeo"),
    SOUND_ONLY("Solo Alarma (MP3/WAV)", "Reproduce únicamente el sonido o audio elegido")
}

enum class AudioChannelMode(val label: String, val description: String) {
    ALARM("Canal de Alarma", "Suena incluso si el celular está en silencio o vibración"),
    MEDIA("Canal Multimedia", "Respeta el volumen multimedia y el modo silencio del equipo")
}

enum class MatchTarget(val label: String) {
    BODY_THEN_COMBINED("Cuerpo y luego Título+Cuerpo"),
    TEXT_ONLY("Solo cuerpo (texto)"),
    TITLE_ONLY("Solo título"),
    COMBINED("Título + Cuerpo juntos")
}

data class RegexRule(
    val id: String,
    val name: String,
    val pattern: String,
    val targetField: MatchTarget = MatchTarget.BODY_THEN_COMBINED,
    val packageFilter: String = "",
    val enabled: Boolean = true,
    val priority: Int = 0,
    val isDefault: Boolean = false
)

data class MonitoredApp(
    val packageName: String,
    val label: String,
    val enabled: Boolean = true
)

data class CapturedPayment(
    val id: Long = 0L,
    val timestamp: Long,
    val packageName: String,
    val appLabel: String,
    val senderName: String,
    val amount: Double,
    val amountRaw: String,
    val matchedRuleName: String,
    val rawTitle: String,
    val rawText: String,
    val isSimulated: Boolean = false
)

data class RawNotificationEntry(
    val id: Long = 0L,
    val timestamp: Long,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val matched: Boolean,
    val matchedSummary: String = ""
)

data class AlertSettings(
    val masterEnabled: Boolean = true,
    val alertMode: AlertMode = AlertMode.SOUND_AND_TTS,
    val audioChannelMode: AudioChannelMode = AudioChannelMode.ALARM,
    val overrideVolumeEnabled: Boolean = false,
    val overrideVolumePercent: Int = 85,
    val customAudioUri: String? = null,
    val customAudioDisplayName: String? = null,
    val maxSoundDurationSec: Int = 6,
    val ttsTemplate: String = "Yape de {nombre} por {monto}",
    val ttsSpeechRate: Float = 1.05f,
    val ttsPitch: Float = 1.0f,
    val persistentModeEnabled: Boolean = false,
    val dedupeWindowSeconds: Int = 4,
    val remoteConfigUrl: String = "",
    val alwaysLatestGist: Boolean = true,
    val autoSyncMidnightEnabled: Boolean = true,
    val syncReplaceExisting: Boolean = true,
    val lastSyncTimestamp: Long = 0L,
    val lastSyncSuccess: Boolean = false,
    val lastSyncMessage: String = ""
)
