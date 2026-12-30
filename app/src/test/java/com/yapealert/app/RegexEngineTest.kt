package com.yapealert.app

import com.yapealert.app.engine.DefaultConfig
import com.yapealert.app.engine.RegexEngine
import com.yapealert.app.model.MatchTarget
import com.yapealert.app.model.RegexRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegexEngineTest {

    private val defaultRules = DefaultConfig.defaultRegexRules()

    @Test
    fun matchesStandardYapeWithSecurityCode() {
        val result = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "Confirmación de Pago",
            text = "Yape! Juan Carlos Perez te envió un pago por S/ 25.50. El cód. de seguridad es: 482",
            rules = defaultRules
        )
        assertNotNull(result)
        assertEquals("Juan Carlos Perez", result!!.senderName)
        assertEquals(25.50, result.amount, 0.001)
    }

    @Test
    fun matchesYapeUppercaseIntegerAmount() {
        val result = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "Confirmación de Pago",
            text = "MARIA ELENA LOPEZ GARCIA te envió un pago por S/ 120",
            rules = defaultRules
        )
        assertNotNull(result)
        assertEquals("MARIA ELENA LOPEZ GARCIA", result!!.senderName)
        assertEquals(120.0, result.amount, 0.001)
    }

    @Test
    fun matchesYapeWithThousandsSeparatorAndPrefix() {
        val result = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "¡Te yapearon!",
            text = "¡Te yapearon! Carlos Mendoza te envió S/ 1,250.80",
            rules = defaultRules
        )
        assertNotNull(result)
        assertEquals("Carlos Mendoza", result!!.senderName)
        assertEquals(1250.80, result.amount, 0.001)
    }

    @Test
    fun matchesYapeTeYapeoVariantWithAccents() {
        val result = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "Yape",
            text = "Ana Lucía Núñez te yapeó S/ 15.00",
            rules = defaultRules
        )
        assertNotNull(result)
        assertEquals("Ana Lucía Núñez", result!!.senderName)
        assertEquals(15.0, result.amount, 0.001)
    }

    @Test
    fun matchesRecibisteYapeoDeVariant() {
        val result = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "Yape!",
            text = "Recibiste un yapeo de Luis Quispe por S/. 50.25",
            rules = defaultRules
        )
        assertNotNull(result)
        assertEquals("Luis Quispe", result!!.senderName)
        assertEquals(50.25, result.amount, 0.001)
    }

    @Test
    fun matchesAmountBeforeNameVariant() {
        val result = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "Yape",
            text = "Has recibido S/ 45.00 de Sofia Ramirez. El cód. de seguridad es: 991",
            rules = defaultRules
        )
        assertNotNull(result)
        assertEquals("Sofia Ramirez", result!!.senderName)
        assertEquals(45.0, result.amount, 0.001)
    }

    @Test
    fun matchesPlinPayment() {
        val result = RegexEngine.evaluate(
            packageName = DefaultConfig.INTERBANK_PACKAGE,
            title = "Plin",
            text = "Pedro Castillo te plineó S/ 32.50",
            rules = defaultRules
        )
        assertNotNull(result)
        assertEquals("Pedro Castillo", result!!.senderName)
        assertEquals(32.50, result.amount, 0.001)
    }

    @Test
    fun ignoresOutgoingPaymentAndPromos() {
        val outgoing = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "Confirmación de Pago",
            text = "Enviaste S/ 20.00 a Juan Perez",
            rules = defaultRules
        )
        assertNull(outgoing)

        val promo = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "¡Promo Yape!",
            text = "Recarga tu celular desde S/ 5 y gana premios",
            rules = defaultRules
        )
        assertNull(promo)
    }

    @Test
    fun supportsCustomPositionalGroupsAndPackageFilter() {
        val customRule = RegexRule(
            id = "custom_1",
            name = "Custom Posicional",
            pattern = """Pago de ([A-Za-z ]+) = (\d+\.\d{2})""",
            targetField = MatchTarget.TEXT_ONLY,
            packageFilter = "com.custom.app",
            enabled = true,
            priority = 1
        )
        val wrongPkg = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "",
            text = "Pago de Elena Diaz = 18.40",
            rules = listOf(customRule)
        )
        assertNull(wrongPkg)

        val rightPkg = RegexEngine.evaluate(
            packageName = "com.custom.app",
            title = "",
            text = "Pago de Elena Diaz = 18.40",
            rules = listOf(customRule)
        )
        assertNotNull(rightPkg)
        assertEquals("Elena Diaz", rightPkg!!.senderName)
        assertEquals(18.40, rightPkg.amount, 0.001)
    }

    @Test
    fun handlesInvalidRegexSafelyWithoutCrashing() {
        val badValidation = RegexEngine.validatePattern("(?<nombre>[unclosed")
        assertFalse(badValidation.isValid)
        assertNotNull(badValidation.errorMessage)

        val goodValidation = RegexEngine.validatePattern(defaultRules.first().pattern)
        assertTrue(goodValidation.isValid)

        val brokenRule = RegexRule(
            id = "broken",
            name = "Broken",
            pattern = "(?<nombre>[unclosed",
            enabled = true,
            priority = 0
        )
        val match = RegexEngine.evaluate(
            packageName = DefaultConfig.YAPE_PACKAGE,
            title = "Confirmación de Pago",
            text = "Juan Perez te envió un pago por S/ 10.00",
            rules = listOf(brokenRule) + defaultRules
        )
        assertNotNull(match)
        assertEquals("Juan Perez", match!!.senderName)
        assertEquals(10.0, match.amount, 0.001)
    }

    @Test
    fun formatsSpanishTtsAmountsNaturally() {
        assertEquals("1 sol", RegexEngine.formatAmountForTts(1.00))
        assertEquals("25 soles", RegexEngine.formatAmountForTts(25.00))
        assertEquals("25 soles con 50 céntimos", RegexEngine.formatAmountForTts(25.50))
        assertEquals("1 sol con 1 céntimo", RegexEngine.formatAmountForTts(1.01))
        assertEquals("50 céntimos", RegexEngine.formatAmountForTts(0.50))

        val rendered = RegexEngine.renderTtsMessage(
            template = "Yape de {nombre} por {monto}",
            senderName = "Juan Perez",
            amount = 25.50,
            appLabel = "Yape"
        )
        assertEquals("Yape de Juan Perez por 25 soles con 50 céntimos", rendered)
    }
}
