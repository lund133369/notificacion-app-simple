package com.yapealert.app.engine

import com.yapealert.app.model.MatchTarget
import com.yapealert.app.model.MonitoredApp
import com.yapealert.app.model.RegexRule

object DefaultConfig {
    const val YAPE_PACKAGE = "com.bcp.innovacxion.yapeapp"
    const val INTERBANK_PACKAGE = "pe.com.interbank.mobilebanking"
    const val BCP_PACKAGE = "com.bcp.bank.bcp"
    const val BBVA_PACKAGE = "com.bbva.nxt_peru"
    const val SCOTIABANK_PACKAGE = "pe.com.scotiabank.blpm.android.client"

    data class SampleNotification(
        val label: String,
        val packageName: String,
        val title: String,
        val text: String
    )

    fun defaultMonitoredApps(): List<MonitoredApp> = listOf(
        MonitoredApp(YAPE_PACKAGE, "Yape", enabled = true),
        MonitoredApp(INTERBANK_PACKAGE, "Interbank / Plin", enabled = false),
        MonitoredApp(BCP_PACKAGE, "Banca Móvil BCP", enabled = false),
        MonitoredApp(BBVA_PACKAGE, "BBVA Perú", enabled = false),
        MonitoredApp(SCOTIABANK_PACKAGE, "Scotiabank Perú", enabled = false)
    )

    fun defaultRegexRules(): List<RegexRule> = listOf(
        RegexRule(
            id = "yape_te_envio_pago",
            name = "Yape: [Nombre] te envió un pago por S/ [Monto]",
            pattern = """(?i)(?:^|\n)(?:[¡!]?(?:yape!?|te\s+yapearon!?|confirmaci[oó]n\s+de\s+pago)\s*[:!\-–]?\s*)?(?<nombre>[^\n:]{2,80}?)\s+te\s+envi[oó]\s+(?:un\s+(?:pago|yapeo)\s+(?:por|de)\s+)?s/\.?\s*(?<monto>\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,2})?)""",
            targetField = MatchTarget.BODY_THEN_COMBINED,
            packageFilter = "",
            enabled = true,
            priority = 1,
            isDefault = true
        ),
        RegexRule(
            id = "yape_te_yapeo",
            name = "Yape: [Nombre] te yapeó S/ [Monto]",
            pattern = """(?i)(?:^|\n)(?:[¡!]?(?:yape!?|te\s+yapearon!?)\s*[:!\-–]?\s*)?(?<nombre>[^\n:]{2,80}?)\s+te\s+yape[oó]\s+(?:un\s+pago\s+por\s+|por\s+)?s/\.?\s*(?<monto>\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,2})?)""",
            targetField = MatchTarget.BODY_THEN_COMBINED,
            packageFilter = "",
            enabled = true,
            priority = 2,
            isDefault = true
        ),
        RegexRule(
            id = "yape_recibiste_de",
            name = "Yape: Recibiste pago/yapeo de [Nombre] por S/ [Monto]",
            pattern = """(?i)recibiste\s+(?:un\s+)?(?:yapeo|pago|abono|transferencia)\s+de\s+(?<nombre>[^\n]{2,80}?)\s+por\s+s/\.?\s*(?<monto>\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,2})?)""",
            targetField = MatchTarget.BODY_THEN_COMBINED,
            packageFilter = "",
            enabled = true,
            priority = 3,
            isDefault = true
        ),
        RegexRule(
            id = "yape_recibiste_monto_de",
            name = "Monto primero: Recibiste S/ [Monto] de [Nombre]",
            pattern = """(?i)(?:has\s+recibido|recibiste)\s+(?:un\s+(?:pago|yapeo|abono)\s+(?:de|por)\s+)?s/\.?\s*(?<monto>\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,2})?)\s+de\s+(?<nombre>[^\n.!]{2,80}?)(?:\s*\.\s*el\s+c[oó]d|\.|!|$)""",
            targetField = MatchTarget.BODY_THEN_COMBINED,
            packageFilter = "",
            enabled = true,
            priority = 4,
            isDefault = true
        ),
        RegexRule(
            id = "plin_bancos_te_pago",
            name = "Plin / Bancos: [Nombre] te plineó / transfirió S/ [Monto]",
            pattern = """(?i)(?:^|\n)(?:[¡!]?(?:plin!?|bcp|interbank|bbva|scotiabank)\s*[:!\-–]?\s*)?(?<nombre>[^\n:]{2,80}?)\s+te\s+(?:pline[oó]|transfiri[oó]|pag[oó])\s+(?:un\s+pago\s+por\s+|por\s+)?s/\.?\s*(?<monto>\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:[.,]\d{1,2})?)""",
            targetField = MatchTarget.BODY_THEN_COMBINED,
            packageFilter = "",
            enabled = true,
            priority = 5,
            isDefault = true
        )
    )

    fun sampleNotifications(): List<SampleNotification> = listOf(
        SampleNotification(
            label = "Yape estándar (con código)",
            packageName = YAPE_PACKAGE,
            title = "Confirmación de Pago",
            text = "Yape! Juan Carlos Perez te envió un pago por S/ 25.50. El cód. de seguridad es: 482"
        ),
        SampleNotification(
            label = "Yape monto entero",
            packageName = YAPE_PACKAGE,
            title = "Confirmación de Pago",
            text = "MARIA ELENA LOPEZ GARCIA te envió un pago por S/ 120"
        ),
        SampleNotification(
            label = "Yape monto con miles",
            packageName = YAPE_PACKAGE,
            title = "¡Te yapearon!",
            text = "Carlos Mendoza te envió S/ 1,250.80"
        ),
        SampleNotification(
            label = "Yape formato 'te yapeó'",
            packageName = YAPE_PACKAGE,
            title = "Yape",
            text = "Ana Lucía Torres te yapeó S/ 15.00"
        ),
        SampleNotification(
            label = "Plin / Recibiste pago",
            packageName = INTERBANK_PACKAGE,
            title = "Plin",
            text = "Luis Quispe te plineó S/ 42.50"
        )
    )
}
