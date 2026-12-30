package com.yapealert.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.yapealert.app.R
import com.yapealert.app.data.YapeRepository
import com.yapealert.app.engine.RegexEngine
import com.yapealert.app.model.AlertMode
import com.yapealert.app.model.AlertSettings
import com.yapealert.app.model.AudioChannelMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.math.roundToInt

class AlertPlayer(
    context: Context,
    private val repository: YapeRepository
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private data class AlertTask(
        val spokenText: String,
        val modeOverride: AlertMode? = null
    )

    private val queue = Channel<AlertTask>(Channel.UNLIMITED)
    private val currentJob = AtomicReference<Job?>(null)
    private val activePlayer = AtomicReference<MediaPlayer?>(null)

    private val ttsLock = Any()
    @Volatile
    private var ttsEngine: TextToSpeech? = null
    @Volatile
    private var ttsReady: Boolean = false
    private var idleShutdownJob: Job? = null

    init {
        startConsumerLoop()
    }

    fun enqueuePaymentAlert(
        senderName: String,
        amount: Double,
        appLabel: String,
        modeOverride: AlertMode? = null
    ) {
        val settings = repository.settings.value
        val message = RegexEngine.renderTtsMessage(
            template = settings.ttsTemplate,
            senderName = senderName,
            amount = amount,
            appLabel = appLabel
        )
        Log.i(TAG, "Enqueuing alert mode=${modeOverride ?: settings.alertMode} text=\"$message\"")
        queue.trySend(AlertTask(spokenText = message, modeOverride = modeOverride))
    }

    fun enqueueDirectTest(
        spokenText: String,
        modeOverride: AlertMode? = null
    ) {
        Log.i(TAG, "Enqueuing test alert mode=${modeOverride ?: repository.settings.value.alertMode}")
        queue.trySend(AlertTask(spokenText = spokenText, modeOverride = modeOverride))
    }

    fun stopAll() {
        while (queue.tryReceive().isSuccess) {
            // Drain pending queued alerts
        }
        currentJob.getAndSet(null)?.cancel()
        releaseActiveMediaPlayer()
        synchronized(ttsLock) {
            runCatching { ttsEngine?.stop() }
        }
        repository.setPlayingAlert(false)
        Log.i(TAG, "Stopped active alerts and cleared queue")
    }

    private fun startConsumerLoop() {
        scope.launch {
            for (task in queue) {
                idleShutdownJob?.cancel()
                val playJob = launch {
                    executeTask(task)
                }
                currentJob.set(playJob)
                try {
                    playJob.join()
                } catch (_: CancellationException) {
                    // Cancelled by stopAll
                } finally {
                    currentJob.compareAndSet(playJob, null)
                    repository.setPlayingAlert(false)
                    scheduleIdleTtsShutdown()
                }
            }
        }
    }

    private suspend fun executeTask(task: AlertTask) {
        val settings = repository.settings.value
        val effectiveMode = task.modeOverride ?: settings.alertMode
        val streamType = settings.audioChannelMode.toStreamType()
        val attributes = settings.audioChannelMode.toAudioAttributes(isSpeech = effectiveMode == AlertMode.TTS_ONLY)

        repository.setPlayingAlert(true)

        val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setWillPauseWhenDucked(false)
            .build()

        runCatching { audioManager.requestAudioFocus(focusRequest) }

        var previousVolume: Int? = null
        if (settings.overrideVolumeEnabled) {
            previousVolume = applyTemporaryVolume(streamType, settings.overrideVolumePercent)
        }

        try {
            when (effectiveMode) {
                AlertMode.SOUND_ONLY -> {
                    playSound(settings)
                }
                AlertMode.TTS_ONLY -> {
                    speakTts(task.spokenText, settings)
                }
                AlertMode.SOUND_AND_TTS -> {
                    playSound(settings)
                    delay(180L)
                    speakTts(task.spokenText, settings)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error playing alert", e)
        } finally {
            releaseActiveMediaPlayer()
            if (previousVolume != null) {
                runCatching {
                    audioManager.setStreamVolume(streamType, previousVolume, 0)
                }
            }
            runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
        }
    }

    private fun applyTemporaryVolume(streamType: Int, targetPercent: Int): Int? {
        return runCatching {
            val current = audioManager.getStreamVolume(streamType)
            val max = audioManager.getStreamMaxVolume(streamType)
            if (max <= 0) return null
            val desired = ((targetPercent.coerceIn(5, 100) / 100.0) * max).roundToInt().coerceIn(1, max)
            audioManager.setStreamVolume(streamType, desired, 0)
            current
        }.getOrNull()
    }

    private suspend fun playSound(settings: AlertSettings) {
        val attributes = settings.audioChannelMode.toAudioAttributes(isSpeech = false)
        val maxMs = if (settings.maxSoundDurationSec > 0) settings.maxSoundDurationSec * 1000L else 60_000L

        val customUri = settings.customAudioUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        val playedCustom = if (customUri != null) {
            playMediaSource(attributes, maxMs) { mp ->
                mp.setDataSource(appContext, customUri)
            }
        } else {
            false
        }

        if (!playedCustom) {
            playMediaSource(attributes, maxMs) { mp ->
                val afd = appContext.resources.openRawResourceFd(R.raw.yape_chime)
                afd.use {
                    mp.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            }
        }
    }

    private suspend fun playMediaSource(
        attributes: AudioAttributes,
        maxDurationMs: Long,
        configureSource: (MediaPlayer) -> Unit
    ): Boolean {
        val player = MediaPlayer()
        activePlayer.set(player)
        return try {
            player.setAudioAttributes(attributes)
            configureSource(player)
            player.prepare()

            val completed = withTimeoutOrNull(maxDurationMs) {
                suspendCancellableCoroutine { cont ->
                    player.setOnCompletionListener {
                        if (cont.isActive) cont.resume(Unit)
                    }
                    player.setOnErrorListener { _, what, extra ->
                        Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                        if (cont.isActive) cont.resume(Unit)
                        true
                    }
                    cont.invokeOnCancellation {
                        runCatching {
                            if (player.isPlaying) player.stop()
                        }
                    }
                    Log.i(TAG, "AUDIO_PLAY_START durationMs=${player.duration}")
                    player.start()
                }
            }
            if (completed == null) {
                Log.i(TAG, "AUDIO_PLAY_CAPPED after ${maxDurationMs}ms")
            } else {
                Log.i(TAG, "AUDIO_PLAY_DONE")
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to play media source: ${e.message}")
            false
        } finally {
            releaseMediaPlayer(player)
        }
    }

    private fun releaseActiveMediaPlayer() {
        val p = activePlayer.getAndSet(null)
        if (p != null) {
            releaseMediaPlayer(p)
        }
    }

    private fun releaseMediaPlayer(player: MediaPlayer) {
        activePlayer.compareAndSet(player, null)
        runCatching {
            if (player.isPlaying) player.stop()
        }
        runCatching { player.release() }
    }

    private suspend fun ensureTtsReady(): TextToSpeech? {
        synchronized(ttsLock) {
            if (ttsReady && ttsEngine != null) return ttsEngine
        }

        val deferred = CompletableDeferred<TextToSpeech?>()
        var created: TextToSpeech? = null
        created = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = created
                if (engine != null) {
                    configureSpanishLocale(engine)
                    synchronized(ttsLock) {
                        ttsEngine = engine
                        ttsReady = true
                    }
                    deferred.complete(engine)
                } else {
                    deferred.complete(null)
                }
            } else {
                Log.w(TAG, "TTS init failed with status=$status")
                deferred.complete(null)
            }
        }

        return withTimeoutOrNull(4500L) { deferred.await() }
    }

    private fun configureSpanishLocale(tts: TextToSpeech) {
        val preferred = listOf(
            Locale.Builder().setLanguage("es").setRegion("PE").build(),
            Locale.Builder().setLanguage("es").setRegion("419").build(),
            Locale.Builder().setLanguage("es").setRegion("ES").build(),
            Locale.Builder().setLanguage("es").build()
        )
        for (locale in preferred) {
            val res = tts.isLanguageAvailable(locale)
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                tts.language = locale
                Log.i(TAG, "TTS locale configured: $locale")
                return
            }
        }
        Log.w(TAG, "Spanish TTS locale unavailable; using device default")
    }

    private suspend fun speakTts(text: String, settings: AlertSettings) {
        if (text.isBlank()) return
        val tts = ensureTtsReady()
        if (tts == null) {
            Log.w(TAG, "TTS unavailable, falling back to chime sound")
            playSound(settings)
            return
        }

        val utteranceId = "yape_${UUID.randomUUID()}"
        val attributes = settings.audioChannelMode.toAudioAttributes(isSpeech = true)
        tts.setAudioAttributes(attributes)
        tts.setSpeechRate(settings.ttsSpeechRate.coerceIn(0.5f, 2.0f))
        tts.setPitch(settings.ttsPitch.coerceIn(0.5f, 1.8f))

        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, settings.audioChannelMode.toStreamType())
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }

        withTimeoutOrNull(18_000L) {
            suspendCancellableCoroutine { cont ->
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {
                        if (id == utteranceId) {
                            Log.i(TAG, "TTS_SPEAK_START text=\"$text\"")
                        }
                    }

                    override fun onDone(id: String?) {
                        if (id == utteranceId) {
                            Log.i(TAG, "TTS_SPEAK_DONE")
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) {
                            Log.w(TAG, "TTS_SPEAK_ERROR")
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId) {
                            Log.w(TAG, "TTS_SPEAK_ERROR code=$errorCode")
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }
                })

                cont.invokeOnCancellation {
                    runCatching { tts.stop() }
                }

                val speakResult = tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
                if (speakResult != TextToSpeech.SUCCESS) {
                    Log.w(TAG, "tts.speak returned error=$speakResult")
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }

    private fun scheduleIdleTtsShutdown() {
        idleShutdownJob?.cancel()
        idleShutdownJob = scope.launch {
            delay(IDLE_TTS_SHUTDOWN_MS)
            synchronized(ttsLock) {
                ttsEngine?.let { engine ->
                    runCatching {
                        engine.stop()
                        engine.shutdown()
                    }
                    ttsEngine = null
                    ttsReady = false
                    Log.i(TAG, "Idle TTS released for low memory/battery")
                }
            }
        }
    }

    private fun AudioChannelMode.toStreamType(): Int = when (this) {
        AudioChannelMode.ALARM -> AudioManager.STREAM_ALARM
        AudioChannelMode.MEDIA -> AudioManager.STREAM_MUSIC
    }

    private fun AudioChannelMode.toAudioAttributes(isSpeech: Boolean): AudioAttributes {
        val usage = when (this) {
            AudioChannelMode.ALARM -> AudioAttributes.USAGE_ALARM
            AudioChannelMode.MEDIA -> AudioAttributes.USAGE_MEDIA
        }
        val contentType = if (isSpeech) {
            AudioAttributes.CONTENT_TYPE_SPEECH
        } else {
            AudioAttributes.CONTENT_TYPE_SONIFICATION
        }
        return AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(contentType)
            .build()
    }

    companion object {
        private const val TAG = "YapeAlertPlayer"
        private const val IDLE_TTS_SHUTDOWN_MS = 120_000L
    }
}
