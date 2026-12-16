package dev.qualbyy.drdlauncher.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Zero-dependency currency rates repository (open.er-api.com + CBR fallback, 6h cache, offline defaults).
 * All rates are normalized to 1 USD = rate[CODE] units of CODE.
 */
class CurrencyRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("drd_currency_cache", Context.MODE_PRIVATE)

    @Volatile
    private var memRates: Map<String, Double>? = null

    @Volatile
    private var memUpdatedAt: Long = 0L

    fun getRates(): Map<String, Double> {
        memRates?.let { return it }
        val raw = prefs.getString("rates_json", null)
        val ts = prefs.getLong("updated_at", 0L)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching { parseStoredRates(raw) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                memRates = parsed
                memUpdatedAt = ts
                return parsed
            }
        }
        return FALLBACK_RATES_PER_USD
    }

    fun isFresh(ttlMs: Long = 6L * 60L * 60L * 1000L): Boolean {
        if (memUpdatedAt <= 0L) {
            memUpdatedAt = prefs.getLong("updated_at", 0L)
        }
        return memUpdatedAt > 0L && (System.currentTimeMillis() - memUpdatedAt) < ttlMs
    }

    suspend fun refreshIfStale(): Map<String, Double> {
        if (isFresh()) return getRates()
        return refresh().getOrElse { getRates() }
    }

    suspend fun refresh(): Result<Map<String, Double>> = withContext(Dispatchers.IO) {
        runCatching {
            val fetched = runCatching {
                val body = httpGet("https://open.er-api.com/v6/latest/USD")
                parseErApiJson(body)
            }.getOrNull()?.takeIf { it.size >= 10 }
                ?: runCatching {
                    val body = httpGet("https://www.cbr-xml-daily.ru/daily_json.js")
                    parseCbrJson(body)
                }.getOrNull()?.takeIf { it.size >= 5 }
                ?: error("Failed to fetch currency rates")

            val merged = FALLBACK_RATES_PER_USD.toMutableMap().apply { putAll(fetched) }
            val now = System.currentTimeMillis()
            val json = JSONObject().apply {
                merged.forEach { (k, v) -> put(k, v) }
            }.toString()
            prefs.edit()
                .putString("rates_json", json)
                .putLong("updated_at", now)
                .apply()
            memRates = merged
            memUpdatedAt = now
            merged
        }
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "AperturaLauncher/5.0")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) error("HTTP $code")
            return text
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** Approximate offline baseline rates (units per 1 USD) so converter always works offline. */
        val FALLBACK_RATES_PER_USD: Map<String, Double> = mapOf(
            "USD" to 1.0,
            "EUR" to 0.92,
            "RUB" to 92.5,
            "GBP" to 0.79,
            "CNY" to 7.25,
            "JPY" to 154.0,
            "TRY" to 35.2,
            "KZT" to 512.0,
            "BYN" to 3.27,
            "UAH" to 41.5,
            "AED" to 3.67,
            "CHF" to 0.88,
            "PLN" to 4.05,
            "KRW" to 1420.0,
            "CAD" to 1.40,
            "AUD" to 1.54,
            "GEL" to 2.74,
            "AMD" to 392.0,
            "UZS" to 12850.0,
            "THB" to 34.4,
            "INR" to 84.5
        )

        fun parseStoredRates(raw: String): Map<String, Double> {
            val obj = JSONObject(raw)
            return buildMap {
                obj.keys().forEach { k ->
                    val v = obj.optDouble(k, Double.NaN)
                    if (!v.isNaN() && v > 0.0) put(k.uppercase(), v)
                }
            }
        }

        fun parseErApiJson(raw: String): Map<String, Double> {
            val root = JSONObject(raw)
            val rates = root.optJSONObject("rates") ?: return emptyMap()
            return buildMap {
                put("USD", 1.0)
                rates.keys().forEach { code ->
                    val v = rates.optDouble(code, Double.NaN)
                    if (!v.isNaN() && v > 0.0) put(code.uppercase(), v)
                }
            }
        }

        /** Parses cbr-xml-daily.ru daily_json.js (RUB per Nominal units) and normalizes to USD base. */
        fun parseCbrJson(raw: String): Map<String, Double> {
            val root = JSONObject(raw)
            val valute = root.optJSONObject("Valute") ?: return emptyMap()
            val usdObj = valute.optJSONObject("USD") ?: return emptyMap()
            val usdNominal = usdObj.optDouble("Nominal", 1.0).takeIf { it > 0.0 } ?: 1.0
            val rubPerUsd = usdObj.optDouble("Value", Double.NaN) / usdNominal
            if (rubPerUsd.isNaN() || rubPerUsd <= 0.0) return emptyMap()

            return buildMap {
                put("USD", 1.0)
                put("RUB", rubPerUsd)
                valute.keys().forEach { code ->
                    val o = valute.optJSONObject(code) ?: return@forEach
                    val nominal = o.optDouble("Nominal", 1.0).takeIf { it > 0.0 } ?: 1.0
                    val rubPerUnit = o.optDouble("Value", Double.NaN) / nominal
                    if (!rubPerUnit.isNaN() && rubPerUnit > 0.0) {
                        put(code.uppercase(), rubPerUsd / rubPerUnit)
                    }
                }
            }
        }
    }
}
