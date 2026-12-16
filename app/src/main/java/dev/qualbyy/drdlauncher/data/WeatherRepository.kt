package dev.qualbyy.drdlauncher.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import dev.qualbyy.drdlauncher.ui.L10n
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

data class GeoCity(
    val name: String,
    val admin: String,
    val country: String,
    val lat: Double,
    val lon: Double
) {
    val displayName: String
        get() = listOf(name, admin, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

data class DailyForecast(
    val dateIso: String,
    val minC: Int,
    val maxC: Int,
    val code: Int
)

data class WeatherSnapshot(
    val city: String,
    val tempC: Int,
    val feelsLikeC: Int,
    val windKmh: Int,
    val weatherCode: Int,
    val updatedAtMs: Long,
    val daily: List<DailyForecast> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("city", city)
        put("tempC", tempC)
        put("feelsLikeC", feelsLikeC)
        put("windKmh", windKmh)
        put("weatherCode", weatherCode)
        put("updatedAtMs", updatedAtMs)
        put("daily", JSONArray().apply {
            daily.forEach { d ->
                put(JSONObject().apply {
                    put("dateIso", d.dateIso)
                    put("minC", d.minC)
                    put("maxC", d.maxC)
                    put("code", d.code)
                })
            }
        })
    }

    companion object {
        fun fromJson(obj: JSONObject): WeatherSnapshot {
            val dArr = obj.optJSONArray("daily")
            val daily = buildList {
                if (dArr != null) {
                    for (i in 0 until dArr.length()) {
                        val d = dArr.optJSONObject(i) ?: continue
                        add(
                            DailyForecast(
                                dateIso = d.optString("dateIso", ""),
                                minC = d.optInt("minC", 0),
                                maxC = d.optInt("maxC", 0),
                                code = d.optInt("code", 0)
                            )
                        )
                    }
                }
            }
            return WeatherSnapshot(
                city = obj.optString("city", ""),
                tempC = obj.optInt("tempC", 0),
                feelsLikeC = obj.optInt("feelsLikeC", 0),
                windKmh = obj.optInt("windKmh", 0),
                weatherCode = obj.optInt("weatherCode", 0),
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
                daily = daily
            )
        }
    }
}

/**
 * Zero-dependency Open-Meteo weather & geocoding client (free, no API key, works in RU).
 */
class WeatherRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("drd_weather_cache", Context.MODE_PRIVATE)

    fun getCached(cacheKey: String): WeatherSnapshot? {
        val raw = prefs.getString("w_$cacheKey", null) ?: return null
        return runCatching { WeatherSnapshot.fromJson(JSONObject(raw)) }.getOrNull()
    }

    fun isFresh(snapshot: WeatherSnapshot?, ttlMs: Long = 20L * 60L * 1000L): Boolean {
        if (snapshot == null) return false
        return System.currentTimeMillis() - snapshot.updatedAtMs < ttlMs
    }

    private fun saveCache(cacheKey: String, snap: WeatherSnapshot) {
        prefs.edit().putString("w_$cacheKey", snap.toJson().toString()).apply()
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun getLastKnownCoordinates(): Pair<Double, Double>? {
        if (!hasLocationPermission()) return null
        val lm = appContext.getSystemService(LocationManager::class.java) ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) best = loc
        }
        return best?.let { it.latitude to it.longitude }
    }

    suspend fun searchCities(query: String): Result<List<GeoCity>> = withContext(Dispatchers.IO) {
        runCatching {
            val q = query.trim()
            if (q.length < 2) return@runCatching emptyList()
            val lang = L10n.currentCode()
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=${Uri.encode(q)}&count=6&language=$lang&format=json"
            val body = httpGet(url)
            parseGeocodingJson(body)
        }
    }

    suspend fun fetchWeather(
        cacheKey: String,
        lat: Double,
        lon: Double,
        cityName: String
    ): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val latStr = String.format(Locale.US, "%.4f", lat)
            val lonStr = String.format(Locale.US, "%.4f", lon)
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latStr&longitude=$lonStr" +
                "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min,weather_code" +
                "&timezone=auto&forecast_days=4"
            val body = httpGet(url)
            val snap = parseForecastJson(body, cityName.ifBlank { "погода" })
            saveCache(cacheKey, snap)
            snap
        }
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("User-Agent", "AperturaLauncher/2.0")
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
        fun parseGeocodingJson(raw: String): List<GeoCity> {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("results") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    add(
                        GeoCity(
                            name = name,
                            admin = o.optString("admin1", "").trim(),
                            country = o.optString("country", "").trim(),
                            lat = o.optDouble("latitude", Double.NaN),
                            lon = o.optDouble("longitude", Double.NaN)
                        )
                    )
                }
            }.filter { !it.lat.isNaN() && !it.lon.isNaN() }
        }

        fun parseForecastJson(raw: String, city: String, nowMs: Long = System.currentTimeMillis()): WeatherSnapshot {
            val root = JSONObject(raw)
            val cur = root.getJSONObject("current")
            val dailyObj = root.optJSONObject("daily")
            val daily = buildList {
                if (dailyObj != null) {
                    val times = dailyObj.optJSONArray("time")
                    val mins = dailyObj.optJSONArray("temperature_2m_min")
                    val maxs = dailyObj.optJSONArray("temperature_2m_max")
                    val codes = dailyObj.optJSONArray("weather_code")
                    val n = times?.length() ?: 0
                    for (i in 0 until n) {
                        add(
                            DailyForecast(
                                dateIso = times?.optString(i, "").orEmpty(),
                                minC = mins?.optDouble(i, 0.0)?.roundToInt() ?: 0,
                                maxC = maxs?.optDouble(i, 0.0)?.roundToInt() ?: 0,
                                code = codes?.optInt(i, 0) ?: 0
                            )
                        )
                    }
                }
            }
            return WeatherSnapshot(
                city = city,
                tempC = cur.optDouble("temperature_2m", 0.0).roundToInt(),
                feelsLikeC = cur.optDouble("apparent_temperature", 0.0).roundToInt(),
                windKmh = cur.optDouble("wind_speed_10m", 0.0).roundToInt(),
                weatherCode = cur.optInt("weather_code", 0),
                updatedAtMs = nowMs,
                daily = daily
            )
        }

        fun describeWmo(code: Int): String = when (code) {
            0 -> L10n.t("ясно", "clear", "despejado", "klar", "dégagé", "晴")
            1 -> L10n.t("малооблачно", "mostly clear", "poco nuboso", "heiter", "peu nuageux", "少云")
            2 -> L10n.t("переменная облачность", "partly cloudy", "parcialmente nublado", "teilweise bewölkt", "partiellement nuageux", "多云")
            3 -> L10n.t("пасмурно", "overcast", "nublado", "bedeckt", "couvert", "阴")
            45, 48 -> L10n.t("туман", "fog", "niebla", "nebel", "brouillard", "雾")
            51, 53, 55, 56, 57 -> L10n.t("морось", "drizzle", "llovizna", "nieselregen", "bruine", "毛毛雨")
            61, 63, 65, 66, 67, 80, 81, 82 -> L10n.t("дождь", "rain", "lluvia", "regen", "pluie", "雨")
            71, 73, 75, 77, 85, 86 -> L10n.t("снег", "snow", "nieve", "schnee", "neige", "雪")
            95, 96, 99 -> L10n.t("гроза", "thunderstorm", "tormenta", "gewitter", "orage", "雷雨")
            else -> L10n.t("облачно", "cloudy", "nuboso", "bewölkt", "nuageux", "多云")
        }

        /** Minimal typographic glyph for WMO weather code (monochrome, no emoji). */
        fun glyphWmo(code: Int): String = when (code) {
            0 -> "○"
            1, 2 -> "◐"
            3 -> "●"
            45, 48 -> "≡"
            51, 53, 55, 56, 57 -> "∶"
            61, 63, 65, 66, 67, 80, 81, 82 -> "∥"
            71, 73, 75, 77, 85, 86 -> "∗"
            95, 96, 99 -> "⚡"
            else -> "◐"
        }
    }
}
