package com.yapealert.app

import com.yapealert.app.engine.DefaultConfig
import com.yapealert.app.engine.RegexEngine
import com.yapealert.app.engine.RemoteConfigJson
import com.yapealert.app.engine.RemoteConfigParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteConfigJsonTest {

    @Test
    fun normalizesPinnedGitHubGistRawUrlToAlwaysLatest() {
        val pinned = "https://gist.githubusercontent.com/daniel/1234567890abcdef1234567890abcdef/raw/0123456789abcdef0123456789abcdef01234567/yape_rules.json"
        val normalized = RemoteConfigJson.normalizeUrl(pinned, alwaysLatestGist = true)
        assertEquals(
            "https://gist.githubusercontent.com/daniel/1234567890abcdef1234567890abcdef/raw/yape_rules.json",
            normalized
        )

        // When disabled, keeps original pinned URL untouched
        assertEquals(pinned, RemoteConfigJson.normalizeUrl(pinned, alwaysLatestGist = false))
    }

    @Test
    fun convertsGitHubGistPageUrlToRawUrl() {
        val page = "https://gist.github.com/daniel/abcdef1234567890"
        assertEquals(
            "https://gist.githubusercontent.com/daniel/abcdef1234567890/raw",
            RemoteConfigJson.normalizeUrl(page, alwaysLatestGist = true)
        )
    }

    @Test
    fun parsesMultiAppJsonAndScopesRulesPerPackage() {
        val json = """
            {
              "version": 2,
              "updated_at": "2026-12-30",
              "apps": [
                {
                  "package_name": "com.bcp.innovacxion.yapeapp",
                  "label": "Yape",
                  "enabled": true,
                  "rules": [
                    {
                      "id": "yape_custom",
                      "name": "Yape Pago",
                      "pattern": "(?i)(?<nombre>[^\\n]+?)\\s+te\\s+envi[oó]\\s+un\\s+pago\\s+por\\s+s/\\s*(?<monto>\\d+(?:\\.\\d{1,2})?)",
                      "target": "TEXT_ONLY",
                      "enabled": true
                    }
                  ]
                },
                {
                  "package_name": "pe.com.interbank.mobilebanking",
                  "label": "Plin Interbank",
                  "enabled": true,
                  "rules": [
                    {
                      "id": "plin_custom",
                      "name": "Plin Pago",
                      "pattern": "(?i)(?<nombre>[^\\n]+?)\\s+te\\s+pline[oó]\\s+s/\\s*(?<monto>\\d+(?:\\.\\d{1,2})?)",
                      "enabled": true
                    }
                  ]
                }
              ],
              "global_rules": []
            }
        """.trimIndent()

        val result = RemoteConfigJson.parse(json)
        assertTrue(result is RemoteConfigParseResult.Success)
        val cfg = (result as RemoteConfigParseResult.Success).config
        assertEquals(2, cfg.version)
        assertEquals(2, cfg.apps.size)
        assertEquals(2, cfg.rules.size)

        // Yape rule matches Yape package, NOT Interbank
        val yapeMatch = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "Confirmación",
            text = "Juan Perez te envió un pago por S/ 40.00",
            rules = cfg.rules
        )
        assertNotNull(yapeMatch)
        assertEquals("Juan Perez", yapeMatch!!.senderName)
        assertEquals(40.0, yapeMatch.amount, 0.001)

        val wrongPkgMatch = RegexEngine.evaluate(
            packageName = DefaultConfig.INTERBANK_PACKAGE,
            title = "Confirmación",
            text = "Juan Perez te envió un pago por S/ 40.00",
            rules = cfg.rules
        )
        assertNull(wrongPkgMatch)

        // Plin rule matches Interbank
        val plinMatch = RegexEngine.evaluate(
            packageName = DefaultConfig.INTERBANK_PACKAGE,
            title = "Plin",
            text = "Maria Lopez te plineó S/ 19.90",
            rules = cfg.rules
        )
        assertNotNull(plinMatch)
        assertEquals("Maria Lopez", plinMatch!!.senderName)
        assertEquals(19.90, plinMatch.amount, 0.001)
    }

    @Test
    fun rejectsMalformedRegexInJsonWithoutCrashing() {
        val badJson = """
            {
              "apps": [
                {
                  "package_name": "com.bcp.innovacxion.yapeapp",
                  "label": "Yape",
                  "rules": [
                    { "name": "Bad", "pattern": "(?<nombre>[unclosed" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = RemoteConfigJson.parse(badJson)
        assertTrue(result is RemoteConfigParseResult.Error)
    }

    @Test
    fun serializesAndReParsesRoundTripCleanly() {
        val apps = DefaultConfig.defaultMonitoredApps()
        val rules = DefaultConfig.defaultRegexRules()
        val serialized = RemoteConfigJson.serialize(apps, rules)
        val parsed = RemoteConfigJson.parse(serialized)
        assertTrue(parsed is RemoteConfigParseResult.Success)
        val cfg = (parsed as RemoteConfigParseResult.Success).config
        assertEquals(apps.size, cfg.apps.size)
        assertEquals(rules.size, cfg.rules.size)
    }
}
