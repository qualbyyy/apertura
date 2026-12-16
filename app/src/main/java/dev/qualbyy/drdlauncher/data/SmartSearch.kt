package dev.qualbyy.drdlauncher.data

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

data class ConversionResult(
    val formatted: String,
    val copyValue: String,
    val meta: String
)

/**
 * Pure-Kotlin smart search helpers for App Drawer:
 * - Russian/English keyboard layout flip (ntktuhfv -> telegram)
 * - Cyrillic <-> Latin transliteration (телеграм -> telegram)
 * - Inline safe arithmetic expression evaluator (1250*14 -> 17500)
 * - Offline unit converter & cached currency converter (100 usd в rub, 15 км в мили, 72f to c)
 */
object SmartSearch {

    private const val EN_KEYS = "`qwertyuiop[]asdfghjkl;'zxcvbnm,."
    private const val RU_KEYS = "ёйцукенгшщзхъфывапролджэячсмитьбю"

    private val enToRu = EN_KEYS.indices.associate { EN_KEYS[it] to RU_KEYS[it] }
    private val ruToEn = RU_KEYS.indices.associate { RU_KEYS[it] to EN_KEYS[it] }

    private val ruToLat = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "sh", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya"
    )

    fun flipLayout(input: String): String = buildString(input.length) {
        for (ch in input.lowercase(Locale.getDefault())) {
            append(enToRu[ch] ?: ruToEn[ch] ?: ch)
        }
    }

    fun transliterate(input: String): String = buildString(input.length + 4) {
        for (ch in input.lowercase(Locale.getDefault())) {
            append(ruToLat[ch] ?: ch)
        }
    }

    fun matchesApp(label: String, query: String): Boolean {
        val q = query.trim().lowercase(Locale.getDefault())
        if (q.isEmpty()) return true
        val normLabel = label.lowercase(Locale.getDefault())
        if (normLabel.contains(q)) return true

        val flipped = flipLayout(q)
        if (flipped != q && normLabel.contains(flipped)) return true

        val labelLat = transliterate(normLabel)
        val queryLat = transliterate(q)
        if (queryLat.isNotEmpty() && labelLat.contains(queryLat)) return true

        val flippedLat = transliterate(flipped)
        if (flippedLat.isNotEmpty() && labelLat.contains(flippedLat)) return true

        return false
    }

    /** Evaluates arithmetic expressions like "245*18" or "(120+30)/3". Returns null if not an expression. */
    fun evaluateCalculator(raw: String): String? {
        val cleaned = raw.trim()
            .replace('×', '*')
            .replace('÷', '/')
            .replace(',', '.')
            .replace(" ", "")
        if (cleaned.length < 3 || cleaned.length > 128) return null
        if (!cleaned.any { it in "+-*/%" }) return null
        if (!cleaned.all { it.isDigit() || it in "+-*/%.()" }) return null
        // Avoid triggering on leading-only minus like "-12"
        val withoutLeadingSign = cleaned.removePrefix("-").removePrefix("+")
        if (!withoutLeadingSign.any { it in "+-*/%" }) return null

        val parser = ExprParser(cleaned)
        val value = runCatching { parser.parse() }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null

        if (abs(value) < 1e-9) return "0"
        return if (abs(value - floor(value)) < 1e-9 && abs(value) < 1e15) {
            value.toLong().toString()
        } else {
            val formatted = String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
            if (formatted.isEmpty() || formatted == "-" || formatted == "-0") "0" else formatted
        }
    }

    private class ExprParser(private val s: String) {
        private var pos = 0
        private var depth = 0

        fun parse(): Double {
            val result = parseAddSub()
            require(pos == s.length) { "Unexpected trailing chars" }
            return result
        }

        private fun parseAddSub(): Double {
            var left = parseMulDiv()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; left += parseMulDiv() }
                    '-' -> { pos++; left -= parseMulDiv() }
                    else -> break
                }
            }
            return left
        }

        private fun parseMulDiv(): Double {
            var left = parseUnary()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; left *= parseUnary() }
                    '/' -> {
                        pos++
                        val right = parseUnary()
                        require(right != 0.0) { "Div by zero" }
                        left /= right
                    }
                    '%' -> {
                        pos++
                        val right = parseUnary()
                        require(right != 0.0) { "Mod by zero" }
                        left %= right
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseUnary(): Double {
            if (pos < s.length && s[pos] == '+') {
                pos++
                return parseUnary()
            }
            if (pos < s.length && s[pos] == '-') {
                pos++
                return -parseUnary()
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            if (pos < s.length && s[pos] == '(') {
                require(++depth <= 16) { "Expression too deep" }
                pos++
                val v = parseAddSub()
                require(pos < s.length && s[pos] == ')') { "Missing )" }
                pos++
                depth--
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            require(pos > start) { "Expected number" }
            return s.substring(start, pos).toDouble()
        }
    }

    // ================= UNIT & CURRENCY CONVERTER =================

    private enum class UnitCategory { LENGTH, MASS, TEMP, VOLUME, SPEED, DATA, TIME, AREA }

    private data class UnitDef(
        val id: String,
        val category: UnitCategory,
        val display: String,
        val toBase: Double // ignored for TEMP
    )

    private val unitDefs: List<Pair<List<String>, UnitDef>> = listOf(
        // Length (base: meter)
        listOf("mm", "мм", "миллиметр", "миллиметров", "миллиметра") to UnitDef("mm", UnitCategory.LENGTH, "мм", 0.001),
        listOf("cm", "см", "сантиметр", "сантиметров", "сантиметра") to UnitDef("cm", UnitCategory.LENGTH, "см", 0.01),
        listOf("m", "м", "метр", "метров", "метра", "meter", "meters") to UnitDef("m", UnitCategory.LENGTH, "м", 1.0),
        listOf("km", "км", "километр", "километров", "километра", "kilometer", "kilometers") to UnitDef("km", UnitCategory.LENGTH, "км", 1000.0),
        listOf("in", "inch", "inches", "дюйм", "дюйма", "дюймов") to UnitDef("in", UnitCategory.LENGTH, "in", 0.0254),
        listOf("ft", "foot", "feet", "фут", "фута", "футов", "футы") to UnitDef("ft", UnitCategory.LENGTH, "ft", 0.3048),
        listOf("yd", "yard", "yards", "ярд", "ярда", "ярдов") to UnitDef("yd", UnitCategory.LENGTH, "yd", 0.9144),
        listOf("mi", "mile", "miles", "миля", "мили", "миль") to UnitDef("mi", UnitCategory.LENGTH, "mi", 1609.344),

        // Mass (base: gram)
        listOf("mg", "мг", "миллиграмм", "миллиграммов") to UnitDef("mg", UnitCategory.MASS, "мг", 0.001),
        listOf("g", "г", "гр", "грамм", "грамма", "граммов", "gram", "grams") to UnitDef("g", UnitCategory.MASS, "г", 1.0),
        listOf("kg", "кг", "килограмм", "килограмма", "килограммов", "кило") to UnitDef("kg", UnitCategory.MASS, "кг", 1000.0),
        listOf("t", "ton", "tons", "т", "тонна", "тонн", "тонны") to UnitDef("t", UnitCategory.MASS, "т", 1_000_000.0),
        listOf("oz", "ounce", "ounces", "унция", "унции", "унций", "унц") to UnitDef("oz", UnitCategory.MASS, "oz", 28.349523125),
        listOf("lb", "lbs", "pound", "pounds", "фунт", "фунта", "фунтов", "фунты") to UnitDef("lb", UnitCategory.MASS, "lb", 453.59237),

        // Temperature (special formula)
        listOf("c", "°c", "ц", "цельсий", "цельсия", "celsius") to UnitDef("c", UnitCategory.TEMP, "°C", 1.0),
        listOf("f", "°f", "ф", "фаренгейт", "фаренгейта", "fahrenheit") to UnitDef("f", UnitCategory.TEMP, "°F", 1.0),
        listOf("k", "к", "кельвин", "кельвина", "kelvin") to UnitDef("k", UnitCategory.TEMP, "K", 1.0),

        // Volume (base: ml)
        listOf("ml", "мл", "миллилитр", "миллилитров") to UnitDef("ml", UnitCategory.VOLUME, "мл", 1.0),
        listOf("l", "л", "литр", "литра", "литров", "liter", "liters", "litre") to UnitDef("l", UnitCategory.VOLUME, "л", 1000.0),
        listOf("gal", "gallon", "gallons", "гал", "галлон", "галлона", "галлонов") to UnitDef("gal", UnitCategory.VOLUME, "gal", 3785.411784),
        listOf("pt", "pint", "pints", "пинта", "пинты", "пинт") to UnitDef("pt", UnitCategory.VOLUME, "pt", 473.176473),

        // Speed (base: m/s)
        listOf("ms", "m/s", "мс", "м/с") to UnitDef("ms", UnitCategory.SPEED, "м/с", 1.0),
        listOf("kmh", "km/h", "кмч", "км/ч") to UnitDef("kmh", UnitCategory.SPEED, "км/ч", 1.0 / 3.6),
        listOf("mph", "mi/h", "миль/ч") to UnitDef("mph", UnitCategory.SPEED, "mph", 0.44704),
        listOf("kn", "kt", "knot", "knots", "уз", "узел", "узлов", "узла") to UnitDef("kn", UnitCategory.SPEED, "kn", 0.514444),

        // Data (base: byte, IEC 1024)
        listOf("b", "byte", "bytes", "б", "байт", "байтов") to UnitDef("b", UnitCategory.DATA, "B", 1.0),
        listOf("kb", "кб", "килобайт") to UnitDef("kb", UnitCategory.DATA, "KB", 1024.0),
        listOf("mb", "мб", "мегабайт") to UnitDef("mb", UnitCategory.DATA, "MB", 1024.0 * 1024.0),
        listOf("gb", "гб", "гигабайт") to UnitDef("gb", UnitCategory.DATA, "GB", 1024.0 * 1024.0 * 1024.0),
        listOf("tb", "тб", "терабайт") to UnitDef("tb", UnitCategory.DATA, "TB", 1024.0 * 1024.0 * 1024.0 * 1024.0),

        // Time (base: second)
        listOf("s", "sec", "secs", "с", "сек", "секунд", "секунды") to UnitDef("s", UnitCategory.TIME, "с", 1.0),
        listOf("min", "mins", "мин", "минут", "минуты") to UnitDef("min", UnitCategory.TIME, "мин", 60.0),
        listOf("h", "hr", "hrs", "hour", "hours", "ч", "час", "часа", "часов") to UnitDef("h", UnitCategory.TIME, "ч", 3600.0),
        listOf("d", "day", "days", "д", "дн", "день", "дня", "дней") to UnitDef("d", UnitCategory.TIME, "дн", 86400.0),

        // Area (base: m2)
        listOf("m2", "sqm", "м2", "кв.м") to UnitDef("m2", UnitCategory.AREA, "м²", 1.0),
        listOf("km2", "км2", "кв.км") to UnitDef("km2", UnitCategory.AREA, "км²", 1_000_000.0),
        listOf("ha", "га", "гектар", "гектаров") to UnitDef("ha", UnitCategory.AREA, "га", 10_000.0),
        listOf("ft2", "sqft", "фут2") to UnitDef("ft2", UnitCategory.AREA, "ft²", 0.09290304),
        listOf("acre", "acres", "акр", "акра", "акров") to UnitDef("acre", UnitCategory.AREA, "acre", 4046.8564224)
    )

    private val unitMap: Map<String, UnitDef> = buildMap {
        unitDefs.forEach { (aliases, def) -> aliases.forEach { put(it, def) } }
    }

    private val currencyAliases: Map<String, String> = mapOf(
        "usd" to "USD", "$" to "USD", "долл" to "USD", "доллар" to "USD", "долларов" to "USD", "доллара" to "USD", "доллары" to "USD", "бакс" to "USD", "баксов" to "USD", "бакса" to "USD", "баксы" to "USD",
        "eur" to "EUR", "€" to "EUR", "евро" to "EUR",
        "rub" to "RUB", "rur" to "RUB", "₽" to "RUB", "руб" to "RUB", "рубль" to "RUB", "рубля" to "RUB", "рублей" to "RUB", "рубли" to "RUB", "р" to "RUB",
        "gbp" to "GBP", "£" to "GBP", "фунт" to "GBP", "фунтов" to "GBP", "фунты" to "GBP", "стерлинг" to "GBP",
        "cny" to "CNY", "rmb" to "CNY", "¥" to "CNY", "юань" to "CNY", "юаня" to "CNY", "юаней" to "CNY", "юани" to "CNY", "юан" to "CNY",
        "jpy" to "JPY", "иена" to "JPY", "иен" to "JPY", "иены" to "JPY", "йен" to "JPY", "йены" to "JPY",
        "try" to "TRY", "₺" to "TRY", "лира" to "TRY", "лир" to "TRY", "лиры" to "TRY",
        "kzt" to "KZT", "₸" to "KZT", "тенге" to "KZT",
        "byn" to "BYN", "белруб" to "BYN",
        "uah" to "UAH", "₴" to "UAH", "грн" to "UAH", "гривен" to "UAH", "гривна" to "UAH", "гривны" to "UAH",
        "aed" to "AED", "дирхам" to "AED", "дирхамов" to "AED", "дирхамы" to "AED",
        "chf" to "CHF", "франк" to "CHF", "франков" to "CHF", "франки" to "CHF",
        "pln" to "PLN", "злотый" to "PLN", "злотых" to "PLN", "злотые" to "PLN",
        "krw" to "KRW", "₩" to "KRW", "вон" to "KRW", "воны" to "KRW",
        "cad" to "CAD",
        "aud" to "AUD",
        "gel" to "GEL", "₾" to "GEL", "лари" to "GEL",
        "amd" to "AMD", "драм" to "AMD", "драмы" to "AMD",
        "uzs" to "UZS", "сум" to "UZS", "сумы" to "UZS",
        "thb" to "THB", "฿" to "THB", "бат" to "THB", "батов" to "THB", "баты" to "THB",
        "inr" to "INR", "₹" to "INR", "рупий" to "INR", "рупии" to "INR"
    )

    private val currencySymbols: Map<String, String> = mapOf(
        "RUB" to "₽", "USD" to "$", "EUR" to "€", "GBP" to "£",
        "CNY" to "¥", "JPY" to "¥", "TRY" to "₺", "KZT" to "₸",
        "UAH" to "₴", "GEL" to "₾", "KRW" to "₩", "THB" to "฿", "INR" to "₹"
    )

    private val prefixCurrencyRegex = Regex("""^([$€₽£¥₺₸₴₾₩฿₹])\s*(-?\d+(?:[.,]\d+)?)(?:\s*(?:в|to|in|->|=>|=)\s*([^\s]+))?$""")
    private val fullConvertRegex = Regex("""^(-?\d+(?:[.,]\d+)?)\s*([^\d\s]+)\s+(?:в|to|in|->|=>|=)\s+([^\s]+)$""")
    private val shortCurrencyRegex = Regex("""^(-?\d+(?:[.,]\d+)?)\s*([^\d\s]+)$""")

    /**
     * Evaluates currency or unit conversion queries like:
     * - "100 usd в rub", "$50 to eur", "100 usd" (auto-converts to defaultCurrency)
     * - "15 км в мили", "72f to c", "2.5 gb in mb"
     */
    fun evaluateConversion(
        raw: String,
        ratesToUsd: Map<String, Double> = CurrencyRepository.FALLBACK_RATES_PER_USD,
        defaultCurrency: String = "RUB"
    ): ConversionResult? {
        val norm = raw.trim().lowercase(Locale.getDefault()).replace(Regex("\\s+"), " ")
        if (norm.length < 2 || norm.length > 96) return null

        var amountStr: String? = null
        var fromRaw: String? = null
        var toRaw: String? = null

        prefixCurrencyRegex.matchEntire(norm)?.let { m ->
            fromRaw = m.groupValues[1]
            amountStr = m.groupValues[2]
            toRaw = m.groupValues[3].takeIf { it.isNotBlank() }
        }
        if (amountStr == null) {
            fullConvertRegex.matchEntire(norm)?.let { m ->
                amountStr = m.groupValues[1]
                fromRaw = m.groupValues[2]
                toRaw = m.groupValues[3]
            }
        }
        if (amountStr == null) {
            shortCurrencyRegex.matchEntire(norm)?.let { m ->
                amountStr = m.groupValues[1]
                fromRaw = m.groupValues[2]
                toRaw = null
            }
        }

        val amount = amountStr?.replace(',', '.')?.toDoubleOrNull() ?: return null
        if (amount.isNaN() || amount.isInfinite()) return null
        val fromTok = fromRaw?.trim()?.lowercase(Locale.getDefault()) ?: return null
        val toTok = toRaw?.trim()?.lowercase(Locale.getDefault())

        // 1. Try currency conversion first if both tokens (or single token) resolve to currencies
        val fromCur = resolveCurrency(fromTok, ratesToUsd)
        if (fromCur != null) {
            val targetCur = if (toTok != null) {
                resolveCurrency(toTok, ratesToUsd)
            } else {
                // Single-currency shorthand ("100 usd" -> defaultCurrency, or USD if already defaultCurrency)
                val def = defaultCurrency.uppercase(Locale.US)
                if (fromCur == def) (if (def == "USD") "EUR" else "USD") else def
            }
            if (targetCur != null && targetCur != fromCur) {
                val fromRate = ratesToUsd[fromCur] ?: return null
                val toRate = ratesToUsd[targetCur] ?: return null
                val converted = amount * (toRate / fromRate)
                val unitRate = toRate / fromRate
                val sym = currencySymbols[targetCur]
                val numFmt = formatSmartNumber(converted, isCurrency = true)
                val copyVal = formatRawCopy(converted, maxDecimals = 2)
                val displayVal = if (sym != null && targetCur != "USD" && targetCur != "EUR" && targetCur != "GBP") {
                    "$numFmt $sym"
                } else if (sym != null) {
                    "$numFmt $sym"
                } else {
                    "$numFmt $targetCur"
                }
                val rateFmt = formatRawCopy(unitRate, maxDecimals = if (unitRate < 1.0) 4 else 2)
                return ConversionResult(
                    formatted = displayVal,
                    copyValue = copyVal,
                    meta = "${formatRawCopy(amount, 4)} $fromCur → $targetCur · 1 $fromCur = $rateFmt $targetCur"
                )
            }
        }

        // 2. Unit conversion requires explicit target unit
        if (toTok == null) return null
        val fromUnit = unitMap[fromTok] ?: return null
        val toUnit = unitMap[toTok] ?: return null
        if (fromUnit.category != toUnit.category || fromUnit.id == toUnit.id) return null

        val resultVal = if (fromUnit.category == UnitCategory.TEMP) {
            convertTemperature(amount, fromUnit.id, toUnit.id)
        } else {
            amount * fromUnit.toBase / toUnit.toBase
        }
        if (resultVal.isNaN() || resultVal.isInfinite()) return null

        val numFmt = formatSmartNumber(resultVal, isCurrency = false)
        val copyVal = formatRawCopy(resultVal, maxDecimals = 4)
        return ConversionResult(
            formatted = "$numFmt ${toUnit.display}",
            copyValue = copyVal,
            meta = "${formatRawCopy(amount, 4)} ${fromUnit.display} → ${toUnit.display}"
        )
    }

    private fun resolveCurrency(token: String, rates: Map<String, Double>): String? {
        currencyAliases[token]?.let { code ->
            if (code in rates) return code
        }
        val upper = token.uppercase(Locale.US)
        if (upper.length == 3 && upper in rates) return upper
        return null
    }

    private fun convertTemperature(value: Double, from: String, to: String): Double {
        val c = when (from) {
            "c" -> value
            "f" -> (value - 32.0) * 5.0 / 9.0
            "k" -> value - 273.15
            else -> value
        }
        return when (to) {
            "c" -> c
            "f" -> c * 9.0 / 5.0 + 32.0
            "k" -> c + 273.15
            else -> c
        }
    }

    private fun formatSmartNumber(value: Double, isCurrency: Boolean): String {
        if (abs(value) < 1e-9) return "0"
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ' '
            decimalSeparator = '.'
        }
        val absV = abs(value)
        val pattern = when {
            isCurrency && absV >= 100.0 -> "#,##0"
            isCurrency -> "#,##0.##"
            absV >= 10_000.0 -> "#,##0.#"
            absV >= 100.0 -> "#,##0.##"
            absV >= 1.0 -> "#,##0.###"
            else -> "0.####"
        }
        val fmt = DecimalFormat(pattern, symbols)
        return fmt.format(value)
    }

    private fun formatRawCopy(value: Double, maxDecimals: Int): String {
        if (abs(value) < 1e-9) return "0"
        if (abs(value - floor(value)) < 1e-7 && abs(value) < 1e15) {
            return value.toLong().toString()
        }
        val formatted = String.format(Locale.US, "%.${maxDecimals}f", value).trimEnd('0').trimEnd('.')
        return if (formatted.isEmpty() || formatted == "-" || formatted == "-0") "0" else formatted
    }
}
