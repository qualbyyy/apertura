package dev.qualbyy.drdlauncher

import dev.qualbyy.drdlauncher.data.CurrencyRepository
import dev.qualbyy.drdlauncher.data.SmartSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartSearchConversionTest {

    private val testRates = mapOf(
        "USD" to 1.0,
        "EUR" to 0.90,
        "RUB" to 95.0,
        "GBP" to 0.80,
        "CNY" to 7.20
    )

    @Test
    fun convertsExplicitCurrencyPairsAndRussianAliases() {
        val r1 = SmartSearch.evaluateConversion("100 usd в rub", testRates, "RUB")
        assertNotNull(r1)
        assertEquals("9500", r1!!.copyValue)
        assertTrue(r1.formatted.contains("₽"))

        val r2 = SmartSearch.evaluateConversion("$50 to eur", testRates, "RUB")
        assertNotNull(r2)
        assertEquals("45", r2!!.copyValue)
        assertTrue(r2.formatted.contains("€"))

        val r3 = SmartSearch.evaluateConversion("100 баксов в рубли", testRates, "RUB")
        assertNotNull(r3)
        assertEquals("9500", r3!!.copyValue)
    }

    @Test
    fun convertsShorthandSingleCurrencyToDefault() {
        val usdToRub = SmartSearch.evaluateConversion("100 usd", testRates, "RUB")
        assertNotNull(usdToRub)
        assertEquals("9500", usdToRub!!.copyValue)

        // When source matches default currency (RUB), flips to USD automatically
        val rubToUsd = SmartSearch.evaluateConversion("9500 руб", testRates, "RUB")
        assertNotNull(rubToUsd)
        assertEquals("100", rubToUsd!!.copyValue)
        assertTrue(rubToUsd.formatted.contains("$"))
    }

    @Test
    fun convertsPhysicalUnitsOffline() {
        val kmToMi = SmartSearch.evaluateConversion("15 км в мили")
        assertNotNull(kmToMi)
        assertEquals(9.32, kmToMi!!.copyValue.toDouble(), 0.02)

        val tempFtoC = SmartSearch.evaluateConversion("72f в c")
        assertNotNull(tempFtoC)
        assertEquals(22.22, tempFtoC!!.copyValue.toDouble(), 0.05)

        val tempMinus40 = SmartSearch.evaluateConversion("-40 c to f")
        assertNotNull(tempMinus40)
        assertEquals("-40", tempMinus40!!.copyValue)

        val dataGb = SmartSearch.evaluateConversion("1.5 gb in mb")
        assertNotNull(dataGb)
        assertEquals("1536", dataGb!!.copyValue)

        val massLb = SmartSearch.evaluateConversion("10 фунтов в кг", testRates, "RUB")
        assertNotNull(massLb)
        assertEquals(4.536, massLb!!.copyValue.toDouble(), 0.01)

        val speed = SmartSearch.evaluateConversion("108 км/ч в м/с")
        assertNotNull(speed)
        assertEquals("30", speed!!.copyValue)
    }

    @Test
    fun ignoresNonConversionQueriesAndIncompatibleUnits() {
        assertNull(SmartSearch.evaluateConversion("telegram"))
        assertNull(SmartSearch.evaluateConversion("100 кг в км"))
        assertNull(SmartSearch.evaluateConversion("100 usd в usd", testRates, "RUB"))
        assertNull(SmartSearch.evaluateConversion("15 км"))
    }

    @Test
    fun parsesErApiAndCbrRateJson() {
        val erRaw = """{"result":"success","rates":{"USD":1,"EUR":0.92,"RUB":98.4}}"""
        val er = CurrencyRepository.parseErApiJson(erRaw)
        assertEquals(98.4, er["RUB"]!!, 0.001)
        assertEquals(0.92, er["EUR"]!!, 0.001)

        val cbrRaw = """{"Valute":{"USD":{"Nominal":1,"Value":95.0},"EUR":{"Nominal":1,"Value":104.5},"JPY":{"Nominal":100,"Value":62.0}}}"""
        val cbr = CurrencyRepository.parseCbrJson(cbrRaw)
        assertEquals(1.0, cbr["USD"]!!, 0.001)
        assertEquals(95.0, cbr["RUB"]!!, 0.001)
        assertEquals(95.0 / 104.5, cbr["EUR"]!!, 0.001)
        assertEquals(95.0 / 0.62, cbr["JPY"]!!, 0.1)
    }
}
