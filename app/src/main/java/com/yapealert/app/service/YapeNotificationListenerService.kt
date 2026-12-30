package com.yapealert.app.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.yapealert.app.YapeAlertApp
import com.yapealert.app.engine.DefaultConfig
import com.yapealert.app.engine.RegexEngine
import com.yapealert.app.model.CapturedPayment
import com.yapealert.app.model.RawNotificationEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class YapeNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentLock = Any()
    private val recentFingerprints = LinkedHashMap<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "NotificationListenerService CONNECTED")
        (application as? YapeAlertApp)?.repository?.setListenerConnected(true)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "NotificationListenerService DISCONNECTED - requesting rebind")
        (application as? YapeAlertApp)?.repository?.setListenerConnected(false)
        runCatching {
            requestRebind(ComponentName(this, YapeNotificationListenerService::class.java))
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        (application as? YapeAlertApp)?.repository?.setListenerConnected(false)
        serviceScope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val app = application as? YapeAlertApp ?: return
        val repo = app.repository
        val settings = repo.settings.value
        if (!settings.masterEnabled) return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        val isSimulated = extras.getBoolean(NotificationSimulator.EXTRA_SIMULATED_YAPE, false)
        val rawPackage = sbn.packageName ?: return

        // Never capture our own foreground/other notifications unless explicitly marked simulated
        if (rawPackage == packageName && !isSimulated) {
            return
        }

        // Ignore group summary containers and ongoing notifications to avoid false positives / duplicates
        if (!isSimulated) {
            val flags = notification.flags
            if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
            if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        }

        val effectivePackage = if (isSimulated) {
            extras.getString(NotificationSimulator.EXTRA_SIMULATED_PACKAGE)
                ?: DefaultConfig.YAPE_PACKAGE
        } else {
            rawPackage
        }

        if (!isSimulated && !repo.isPackageMonitored(effectivePackage)) {
            return
        }

        val title = extractTitle(extras)
        val body = extractBody(extras)
        if (title.isBlank() && body.isBlank()) return

        val simNonce = if (isSimulated) {
            extras.getLong(NotificationSimulator.EXTRA_SIMULATION_NONCE, 0L)
        } else {
            0L
        }

        val dedupeMs = settings.dedupeWindowSeconds.coerceAtLeast(0) * 1000L
        val fingerprint = "$effectivePackage|$title|$body|$simNonce"
        val now = System.currentTimeMillis()
        if (isDuplicate(fingerprint, now, dedupeMs)) {
            Log.d(TAG, "Skipped duplicate notification from $effectivePackage")
            return
        }

        serviceScope.launch {
            processNotification(
                app = app,
                effectivePackage = effectivePackage,
                title = title,
                body = body,
                timestamp = now,
                isSimulated = isSimulated
            )
        }
    }

    private fun processNotification(
        app: YapeAlertApp,
        effectivePackage: String,
        title: String,
        body: String,
        timestamp: Long,
        isSimulated: Boolean
    ) {
        val repo = app.repository
        val appLabel = repo.getAppLabel(effectivePackage)
        val rules = repo.regexRules.value
        val match = RegexEngine.evaluate(
            packageName = effectivePackage,
            title = title,
            text = body,
            rules = rules
        )

        if (match == null) {
            Log.i(TAG, "Monitored notification did NOT match any regex: pkg=$effectivePackage title=\"$title\" body=\"$body\"")
            repo.addRawNotification(
                RawNotificationEntry(
                    timestamp = timestamp,
                    packageName = effectivePackage,
                    appLabel = appLabel,
                    title = title,
                    text = body,
                    matched = false,
                    matchedSummary = "Sin coincidencia Regex"
                )
            )
            return
        }

        val displayAmount = RegexEngine.formatAmountDisplay(match.amount)
        Log.i(
            TAG,
            "YAPEO_CAPTURED pkg=$effectivePackage simulated=$isSimulated sender=\"${match.senderName}\" amount=$displayAmount rule=\"${match.rule.name}\""
        )

        repo.addRawNotification(
            RawNotificationEntry(
                timestamp = timestamp,
                packageName = effectivePackage,
                appLabel = appLabel,
                title = title,
                text = body,
                matched = true,
                matchedSummary = "${match.senderName} • $displayAmount"
            )
        )

        repo.addCapturedPayment(
            CapturedPayment(
                timestamp = timestamp,
                packageName = effectivePackage,
                appLabel = appLabel,
                senderName = match.senderName,
                amount = match.amount,
                amountRaw = match.amountRaw,
                matchedRuleName = match.rule.name,
                rawTitle = title,
                rawText = body,
                isSimulated = isSimulated
            )
        )

        app.alertPlayer.enqueuePaymentAlert(
            senderName = match.senderName,
            amount = match.amount,
            appLabel = appLabel
        )
    }

    private fun extractTitle(extras: android.os.Bundle): String {
        val bigTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val normalTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        return if (bigTitle.length >= normalTitle.length && bigTitle.isNotEmpty()) bigTitle else normalTitle
    }

    private fun extractBody(extras: android.os.Bundle): String {
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?.joinToString("\n")
            .orEmpty()

        return listOf(bigText, textLines, text).maxByOrNull { it.length }.orEmpty()
    }

    private fun isDuplicate(fingerprint: String, now: Long, windowMs: Long): Boolean {
        if (windowMs <= 0L) return false
        synchronized(recentLock) {
            val prev = recentFingerprints[fingerprint]
            if (prev != null && (now - prev) < windowMs) {
                return true
            }
            recentFingerprints[fingerprint] = now
            // Prune stale entries to keep memory minimal
            if (recentFingerprints.size > 40) {
                val iter = recentFingerprints.entries.iterator()
                while (iter.hasNext() && recentFingerprints.size > 25) {
                    iter.next()
                    iter.remove()
                }
            }
            return false
        }
    }

    companion object {
        private const val TAG = "YapeNotifListener"

        fun isNotificationAccessEnabled(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val componentName = ComponentName(context, YapeNotificationListenerService::class.java)
            val flat = componentName.flattenToString()
            val shortFlat = componentName.flattenToShortString()
            return enabledListeners.split(':').any {
                it.equals(flat, ignoreCase = true) || it.equals(shortFlat, ignoreCase = true)
            }
        }

        fun requestRebindSafe(context: Context) {
            if (!isNotificationAccessEnabled(context)) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    requestRebind(ComponentName(context, YapeNotificationListenerService::class.java))
                }
            }
        }
    }
}
