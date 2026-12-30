package com.yapealert.app.sync

import android.util.Log
import com.yapealert.app.data.YapeRepository
import com.yapealert.app.engine.RemoteConfigJson
import com.yapealert.app.engine.RemoteConfigParseResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class SyncOutcome(
    val success: Boolean,
    val message: String,
    val appsCount: Int = 0,
    val rulesCount: Int = 0
)

object RemoteConfigSyncManager {

    private const val TAG = "YapeRemoteSync"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_BYTES = 1_048_576 // 1 MB safety limit

    suspend fun syncFromConfiguredUrl(
        repository: YapeRepository,
        urlOverride: String? = null
    ): SyncOutcome = withContext(Dispatchers.IO) {
        val settings = repository.settings.value
        val rawUrl = (urlOverride ?: settings.remoteConfigUrl).trim()
        if (rawUrl.isEmpty()) {
            return@withContext recordOutcome(
                repository,
                SyncOutcome(false, "Ingresa una URL JSON (por ejemplo, de GitHub Gist).")
            )
        }
        if (!rawUrl.startsWith("https://", ignoreCase = true) &&
            !rawUrl.startsWith("http://", ignoreCase = true)
        ) {
            return@withContext recordOutcome(
                repository,
                SyncOutcome(false, "La URL debe comenzar con https:// o http://")
            )
        }

        val normalizedUrl = RemoteConfigJson.normalizeUrl(rawUrl, settings.alwaysLatestGist)
        val requestUrl = RemoteConfigJson.withCacheBuster(normalizedUrl)
        Log.i(TAG, "REMOTE_SYNC_START url=$normalizedUrl")

        val bodyText = try {
            downloadText(requestUrl)
        } catch (e: Exception) {
            val err = "Error de descarga: ${e.message ?: e.javaClass.simpleName}"
            Log.w(TAG, "REMOTE_SYNC_ERROR $err")
            return@withContext recordOutcome(repository, SyncOutcome(false, err))
        }

        val outcome = applyJsonText(repository, bodyText, settings.syncReplaceExisting)
        if (outcome.success) {
            Log.i(TAG, "REMOTE_SYNC_SUCCESS apps=${outcome.appsCount} rules=${outcome.rulesCount}")
        } else {
            Log.w(TAG, "REMOTE_SYNC_PARSE_ERROR ${outcome.message}")
        }
        recordOutcome(repository, outcome)
    }

    fun applyJsonText(
        repository: YapeRepository,
        jsonText: String,
        replaceExisting: Boolean
    ): SyncOutcome {
        return when (val parsed = RemoteConfigJson.parse(jsonText)) {
            is RemoteConfigParseResult.Error -> {
                SyncOutcome(false, parsed.message)
            }
            is RemoteConfigParseResult.Success -> {
                val cfg = parsed.config
                repository.applyRemoteConfig(
                    apps = cfg.apps,
                    rules = cfg.rules,
                    replaceExisting = replaceExisting
                )
                val suffix = if (cfg.updatedAt.isNotBlank()) " (v${cfg.version} • ${cfg.updatedAt})" else ""
                SyncOutcome(
                    success = true,
                    message = "Actualizado: ${cfg.apps.size} apps y ${cfg.rules.size} reglas$suffix",
                    appsCount = cfg.apps.size,
                    rulesCount = cfg.rules.size
                )
            }
        }
    }

    private fun recordOutcome(repository: YapeRepository, outcome: SyncOutcome): SyncOutcome {
        repository.updateSettings {
            it.copy(
                lastSyncTimestamp = System.currentTimeMillis(),
                lastSyncSuccess = outcome.success,
                lastSyncMessage = outcome.message
            )
        }
        return outcome
    }

    private fun downloadText(initialUrl: String): String {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache, no-store")
                setRequestProperty("Pragma", "no-cache")
                setRequestProperty("Accept", "application/json, text/plain, */*")
                setRequestProperty("User-Agent", "YapeAlert-Android/1.0")
            }

            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirección HTTP $code sin cabecera Location")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code ${conn.responseMessage ?: ""}".trim())
                }
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                BufferedInputStream(conn.inputStream).use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        total += read
                        if (total > MAX_BYTES) {
                            throw IllegalStateException("El archivo JSON excede el límite de 1 MB")
                        }
                        out.write(buf, 0, read)
                    }
                }
                return out.toString(Charsets.UTF_8.name())
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Demasiadas redirecciones HTTP")
    }
}
