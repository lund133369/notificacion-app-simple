package com.yapealert.app.engine

import com.yapealert.app.model.MatchTarget
import com.yapealert.app.model.RegexRule
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.regex.Matcher
import java.util.regex.Pattern
import kotlin.math.roundToInt

data class RegexMatchResult(
    val rule: RegexRule,
    val senderName: String,
    val amount: Double,
    val amountRaw: String,
    val matchedInput: String
)

data class RegexValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val warningMessage: String? = null
)

object RegexEngine {

    private val leadingPrefixes = Regex(
        """^(?:[¡!]?(?:yape!?|te\s+yapearon!?|confirmaci[oó]n\s+de\s+pago|plin!?)\s*[:!\-–.]*\s*)+""",
        RegexOption.IGNORE_CASE
    )
    private val multiSpace = Regex("""\s+""")
    private val edgeJunk = Regex("""^[\s¡!¿?:;\-–—.,]+|[\s¡!¿?:;\-–—.,]+$""")
    private val namedGroupRegex = Regex("""\(\?<([a-zA-Z][a-zA-Z0-9]*)>""")

    fun validatePattern(pattern: String): RegexValidationResult {
        if (pattern.isBlank()) {
            return RegexValidationResult(false, "El patrón Regex no puede estar vacío.")
        }
        val compiled = try {
            Pattern.compile(pattern)
        } catch (e: Exception) {
            return RegexValidationResult(
                false,
                "Error de sintaxis Regex: ${e.message?.lines()?.firstOrNull() ?: "patrón inválido"}"
            )
        }

        val namedGroups = namedGroupRegex.findAll(pattern).map { it.groupValues[1].lowercase(Locale.ROOT) }.toSet()
        val hasNameGroup = "nombre" in namedGroups || "name" in namedGroups
        val hasAmountGroup = "monto" in namedGroups || "amount" in namedGroups
        val groupCount = compiled.matcher("").groupCount()

        if (!hasNameGroup && !hasAmountGroup && groupCount < 2) {
            return RegexValidationResult(
                isValid = true,
                warningMessage = "Se recomiendan los grupos (?<nombre>...) y (?<monto>...), o al menos 2 grupos de captura."
            )
        }
        if ((hasNameGroup && !hasAmountGroup) || (!hasNameGroup && hasAmountGroup)) {
            return RegexValidationResult(
                isValid = true,
                warningMessage = "Usa ambos grupos nombrados (?<nombre>...) y (?<monto>...) para extracción exacta."
            )
        }
        return RegexValidationResult(isValid = true)
    }

    fun evaluate(
        packageName: String,
        title: String,
        text: String,
        rules: List<RegexRule>
    ): RegexMatchResult? {
        val cleanTitle = title.trim()
        val cleanText = text.trim()
        if (cleanTitle.isEmpty() && cleanText.isEmpty()) return null

        val ordered = rules
            .asSequence()
            .filter { it.enabled && it.pattern.isNotBlank() }
            .sortedBy { it.priority }

        for (rule in ordered) {
            val pkgFilter = rule.packageFilter.trim()
            if (pkgFilter.isNotEmpty() && !pkgFilter.equals(packageName, ignoreCase = true)) {
                continue
            }

            val pattern = try {
                Pattern.compile(rule.pattern)
            } catch (_: Exception) {
                continue
            }

            val candidates = buildCandidates(rule.targetField, cleanTitle, cleanText)
            for (candidate in candidates) {
                if (candidate.isBlank()) continue
                val matcher = pattern.matcher(candidate)
                if (matcher.find()) {
                    val extracted = extractFields(matcher, rule.pattern) ?: continue
                    val cleanedName = cleanSenderName(extracted.first)
                    val parsedAmount = parseAmount(extracted.second)
                    if (cleanedName.isNotBlank() && parsedAmount != null && parsedAmount > 0.0) {
                        return RegexMatchResult(
                            rule = rule,
                            senderName = cleanedName,
                            amount = parsedAmount,
                            amountRaw = extracted.second.trim(),
                            matchedInput = candidate
                        )
                    }
                }
            }
        }
        return null
    }

    private fun buildCandidates(target: MatchTarget, title: String, text: String): List<String> {
        val combined = listOf(title, text).filter { it.isNotBlank() }.joinToString("\n")
        return when (target) {
            MatchTarget.BODY_THEN_COMBINED -> listOfNotNull(
                text.takeIf { it.isNotBlank() },
                combined.takeIf { it.isNotBlank() && it != text }
            )
            MatchTarget.TEXT_ONLY -> listOf(text)
            MatchTarget.TITLE_ONLY -> listOf(title)
            MatchTarget.COMBINED -> listOf(combined)
        }
    }

    private fun extractFields(matcher: Matcher, patternText: String): Pair<String, String>? {
        val namedGroups = namedGroupRegex.findAll(patternText)
            .map { it.groupValues[1] }
            .toSet()

        val nameGroupValue = findNamedGroup(matcher, namedGroups, listOf("nombre", "name", "remitente"))
        val amountGroupValue = findNamedGroup(matcher, namedGroups, listOf("monto", "amount", "valor"))

        if (!nameGroupValue.isNullOrBlank() && !amountGroupValue.isNullOrBlank()) {
            return nameGroupValue to amountGroupValue
        }

        // Positional fallback: group 1 = nombre, group 2 = monto (or swap if group 1 looks numeric and group 2 does not)
        if (matcher.groupCount() >= 2) {
            val g1 = runCatching { matcher.group(1) }.getOrNull()?.trim().orEmpty()
            val g2 = runCatching { matcher.group(2) }.getOrNull()?.trim().orEmpty()
            if (g1.isNotEmpty() && g2.isNotEmpty()) {
                val g1Num = parseAmount(g1)
                val g2Num = parseAmount(g2)
                return if (g1Num != null && g2Num == null) {
                    g2 to g1
                } else {
                    g1 to g2
                }
            }
        }
        return null
    }

    private fun findNamedGroup(matcher: Matcher, available: Set<String>, candidates: List<String>): String? {
        for (wanted in candidates) {
            val exact = available.firstOrNull { it.equals(wanted, ignoreCase = true) } ?: continue
            val value = runCatching { matcher.group(exact) }.getOrNull()
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    fun cleanSenderName(raw: String): String {
        var s = raw.replace('\n', ' ').replace('\r', ' ').trim()
        s = leadingPrefixes.replace(s, "")
        s = edgeJunk.replace(s, "")
        s = multiSpace.replace(s, " ").trim()
        return s
    }

    fun parseAmount(raw: String): Double? {
        val cleaned = raw.trim()
            .replace("S/", "", ignoreCase = true)
            .replace("S/.", "", ignoreCase = true)
            .replace("PEN", "", ignoreCase = true)
            .replace(" ", "")
        if (cleaned.isEmpty()) return null

        val lastComma = cleaned.lastIndexOf(',')
        val lastDot = cleaned.lastIndexOf('.')

        val normalized = when {
            lastComma >= 0 && lastDot >= 0 -> {
                if (lastDot > lastComma) {
                    // 1,250.50 -> thousands comma, decimal dot
                    cleaned.replace(",", "")
                } else {
                    // 1.250,50 -> thousands dot, decimal comma
                    cleaned.replace(".", "").replace(',', '.')
                }
            }
            lastComma >= 0 -> {
                val digitsAfter = cleaned.length - lastComma - 1
                if (digitsAfter in 1..2) {
                    // 25,50 -> decimal comma
                    cleaned.replace(',', '.')
                } else {
                    // 1,250 -> thousands comma
                    cleaned.replace(",", "")
                }
            }
            else -> cleaned
        }

        val value = normalized.toDoubleOrNull() ?: return null
        if (!value.isFinite() || value <= 0.0) return null
        return (value * 100.0).roundToInt() / 100.0
    }

    fun formatAmountDisplay(amount: Double): String {
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = DecimalFormat("#,##0.00", symbols)
        return "S/ ${df.format(amount)}"
    }

    fun formatAmountNumber(amount: Double): String {
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = DecimalFormat("0.00", symbols)
        return df.format(amount)
    }

    fun formatAmountForTts(amount: Double): String {
        val totalCents = (amount * 100.0).roundToInt()
        val soles = totalCents / 100
        val cents = totalCents % 100

        return when {
            soles == 0 && cents == 1 -> "1 céntimo"
            soles == 0 -> "$cents céntimos"
            cents == 0 && soles == 1 -> "1 sol"
            cents == 0 -> "$soles soles"
            soles == 1 && cents == 1 -> "1 sol con 1 céntimo"
            soles == 1 -> "1 sol con $cents céntimos"
            cents == 1 -> "$soles soles con 1 céntimo"
            else -> "$soles soles con $cents céntimos"
        }
    }

    fun renderTtsMessage(
        template: String,
        senderName: String,
        amount: Double,
        appLabel: String
    ): String {
        val effectiveTemplate = template.ifBlank { "Yape de {nombre} por {monto}" }
        return effectiveTemplate
            .replace("{nombre}", senderName, ignoreCase = true)
            .replace("{monto}", formatAmountForTts(amount), ignoreCase = true)
            .replace("{monto_numero}", formatAmountNumber(amount), ignoreCase = true)
            .replace("{app}", appLabel, ignoreCase = true)
            .trim()
    }
}
