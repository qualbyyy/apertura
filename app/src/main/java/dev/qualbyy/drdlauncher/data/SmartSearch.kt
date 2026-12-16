package dev.qualbyy.drdlauncher.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/**
 * Pure-Kotlin smart search helpers for App Drawer:
 * - Russian/English keyboard layout flip (ntktuhfv -> telegram)
 * - Cyrillic <-> Latin transliteration (телеграм -> telegram)
 * - Inline safe arithmetic expression evaluator (1250*14 -> 17500)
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
}
