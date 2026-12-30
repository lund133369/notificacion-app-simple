package com.yapealert.app.engine

import com.yapealert.app.model.MatchTarget
import com.yapealert.app.model.MonitoredApp
import com.yapealert.app.model.RegexRule
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedRemoteConfig(
    val version: Int,
    val updatedAt: String,
    val apps: List<MonitoredApp>,
    val rules: List<RegexRule>
)

sealed class RemoteConfigParseResult {
    data class Success(val config: ParsedRemoteConfig) : RemoteConfigParseResult()
    data class Error(val message: String) : RemoteConfigParseResult()
}

object RemoteConfigJson {

    private val gistPinnedRawRegex = Regex(
        """^(https?://gist\.githubusercontent\.com/[^/]+/[^/]+/raw)/[0-9a-fA-F]{40}(/.*)?$"""
    )
    private val gistPageRegex = Regex(
        """^https?://gist\.github\.com/([^/]+)/([0-9a-fA-F]+)/?$"""
    )

    /**
     * Normalizes GitHub Gist URLs so editing the Gist always serves the latest revision:
     * - Strips 40-char pinned commit SHA from gist.githubusercontent.com/.../raw/<sha>/file.json
     * - Converts gist.github.com/<user>/<id> into gist.githubusercontent.com/<user>/<id>/raw
     */
    fun normalizeUrl(rawUrl: String, alwaysLatestGist: Boolean = true): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (!alwaysLatestGist) return trimmed

        gistPageRegex.matchEntire(trimmed)?.let { m ->
            val user = m.groupValues[1]
            val gistId = m.groupValues[2]
            return "https://gist.githubusercontent.com/$user/$gistId/raw"
        }

        gistPinnedRawRegex.matchEntire(trimmed)?.let { m ->
            val prefix = m.groupValues[1]
            val suffix = m.groupValues[2]
            return prefix + suffix
        }

        return trimmed
    }

    fun withCacheBuster(url: String, timestampMs: Long = System.currentTimeMillis()): String {
        if (url.isBlank()) return url
        val sep = if ('?' in url) '&' else '?'
        return "$url${sep}_ts=$timestampMs"
    }

    fun parse(jsonText: String): RemoteConfigParseResult {
        val root = try {
            JSONObject(jsonText.trim())
        } catch (e: Exception) {
            return RemoteConfigParseResult.Error("JSON inválido: ${e.message ?: "error de sintaxis"}")
        }

        val version = root.optInt("version", 1)
        val updatedAt = root.optString("updated_at", "")
        val parsedApps = LinkedHashMap<String, MonitoredApp>()
        val parsedRules = mutableListOf<RegexRule>()
        var priorityCounter = 1

        // 1. Parse apps[] and each app's rules[]
        val appsArray = root.optJSONArray("apps")
        if (appsArray != null) {
            for (i in 0 until appsArray.length()) {
                val appObj = appsArray.optJSONObject(i)
                    ?: return RemoteConfigParseResult.Error("Elemento #$i en 'apps' no es un objeto JSON válido.")
                val pkg = appObj.optString("package_name", "").trim()
                if (pkg.isEmpty() || !pkg.contains('.')) {
                    return RemoteConfigParseResult.Error("App #$i tiene 'package_name' inválido: '$pkg'")
                }
                val label = appObj.optString("label", pkg).trim().ifEmpty { pkg }
                val enabled = appObj.optBoolean("enabled", true)
                parsedApps[pkg.lowercase(Locale.ROOT)] = MonitoredApp(
                    packageName = pkg,
                    label = label,
                    enabled = enabled
                )

                val rulesArray = appObj.optJSONArray("rules")
                if (rulesArray != null) {
                    for (rIdx in 0 until rulesArray.length()) {
                        val ruleObj = rulesArray.optJSONObject(rIdx)
                            ?: return RemoteConfigParseResult.Error("Regla #$rIdx en app '$label' no es un objeto JSON.")
                        val ruleResult = parseRuleObject(
                            obj = ruleObj,
                            forcedPackage = pkg,
                            fallbackId = "remote_${pkg.replace('.', '_')}_${rIdx + 1}",
                            priority = priorityCounter++
                        )
                        if (ruleResult.second != null) {
                            return RemoteConfigParseResult.Error("App '$label', regla #${rIdx + 1}: ${ruleResult.second}")
                        }
                        parsedRules.add(ruleResult.first!!)
                    }
                }
            }
        }

        // 2. Parse optional global_rules[] (rules applying to all enabled apps, or with own package_filter)
        val globalRulesArray = root.optJSONArray("global_rules") ?: root.optJSONArray("rules")
        if (globalRulesArray != null) {
            for (rIdx in 0 until globalRulesArray.length()) {
                val ruleObj = globalRulesArray.optJSONObject(rIdx)
                    ?: return RemoteConfigParseResult.Error("Regla global #$rIdx no es un objeto JSON.")
                val pkgFilter = ruleObj.optString("package_filter", "").trim()
                val ruleResult = parseRuleObject(
                    obj = ruleObj,
                    forcedPackage = pkgFilter,
                    fallbackId = "remote_global_${rIdx + 1}",
                    priority = priorityCounter++
                )
                if (ruleResult.second != null) {
                    return RemoteConfigParseResult.Error("Regla global #${rIdx + 1}: ${ruleResult.second}")
                }
                parsedRules.add(ruleResult.first!!)
            }
        }

        if (parsedApps.isEmpty() && parsedRules.isEmpty()) {
            return RemoteConfigParseResult.Error(
                "El JSON no contiene 'apps' ni 'global_rules'. Revisa el formato esperado."
            )
        }

        // Deduplicate rule IDs cleanly in case user duplicated an ID in their Gist
        val seenIds = HashSet<String>()
        val uniqueRules = parsedRules.mapIndexed { idx, r ->
            val uniqueId = if (seenIds.add(r.id)) r.id else "${r.id}_${idx + 1}"
            r.copy(id = uniqueId, priority = idx + 1)
        }

        return RemoteConfigParseResult.Success(
            ParsedRemoteConfig(
                version = version,
                updatedAt = updatedAt,
                apps = parsedApps.values.toList(),
                rules = uniqueRules
            )
        )
    }

    private fun parseRuleObject(
        obj: JSONObject,
        forcedPackage: String,
        fallbackId: String,
        priority: Int
    ): Pair<RegexRule?, String?> {
        val pattern = obj.optString("pattern", "").trim()
        val validation = RegexEngine.validatePattern(pattern)
        if (!validation.isValid) {
            return null to (validation.errorMessage ?: "patrón regex inválido")
        }

        val id = obj.optString("id", "").trim().ifEmpty { fallbackId }
        val name = obj.optString("name", "").trim().ifEmpty { "Regla #$priority" }
        val enabled = obj.optBoolean("enabled", true)
        val targetRaw = obj.optString("target", MatchTarget.BODY_THEN_COMBINED.name).trim()
        val target = runCatching { MatchTarget.valueOf(targetRaw.uppercase(Locale.ROOT)) }
            .getOrDefault(MatchTarget.BODY_THEN_COMBINED)

        return RegexRule(
            id = id,
            name = name,
            pattern = pattern,
            targetField = target,
            packageFilter = forcedPackage,
            enabled = enabled,
            priority = priority,
            isDefault = false
        ) to null
    }

    fun serialize(apps: List<MonitoredApp>, rules: List<RegexRule>): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("updated_at", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))

        val groupedByPkg = rules
            .sortedBy { it.priority }
            .groupBy { it.packageFilter.trim().lowercase(Locale.ROOT) }

        val appsArray = JSONArray()
        val knownPkgs = HashSet<String>()
        for (app in apps) {
            val key = app.packageName.trim().lowercase(Locale.ROOT)
            knownPkgs.add(key)
            val appObj = JSONObject()
            appObj.put("package_name", app.packageName)
            appObj.put("label", app.label)
            appObj.put("enabled", app.enabled)

            val appRulesArray = JSONArray()
            groupedByPkg[key].orEmpty().forEach { rule ->
                appRulesArray.put(ruleToJson(rule, includePackageFilter = false))
            }
            appObj.put("rules", appRulesArray)
            appsArray.put(appObj)
        }
        root.put("apps", appsArray)

        val globalArray = JSONArray()
        rules.sortedBy { it.priority }.forEach { rule ->
            val key = rule.packageFilter.trim().lowercase(Locale.ROOT)
            if (key.isEmpty() || key !in knownPkgs) {
                globalArray.put(ruleToJson(rule, includePackageFilter = key.isNotEmpty()))
            }
        }
        root.put("global_rules", globalArray)

        return root.toString(2)
    }

    private fun ruleToJson(rule: RegexRule, includePackageFilter: Boolean): JSONObject {
        return JSONObject().apply {
            put("id", rule.id)
            put("name", rule.name)
            put("pattern", rule.pattern)
            put("target", rule.targetField.name)
            put("enabled", rule.enabled)
            if (includePackageFilter && rule.packageFilter.isNotBlank()) {
                put("package_filter", rule.packageFilter)
            }
        }
    }
}
