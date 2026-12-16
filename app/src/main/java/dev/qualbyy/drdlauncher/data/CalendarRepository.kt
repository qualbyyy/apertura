package dev.qualbyy.drdlauncher.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.TimeZone

data class IcsCalendarSource(
    val name: String,
    val url: String
) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("url", url)

    companion object {
        fun fromJson(obj: JSONObject): IcsCalendarSource = IcsCalendarSource(
            name = obj.optString("name", "ICS").trim().ifBlank { "ICS" },
            url = obj.optString("url", "").trim()
        )
    }
}

/**
 * Unified calendar repository merging all 3 sources:
 * 1. Read-only ICS URLs (Google secret iCal, Yandex, college timetables) cached for 30 min.
 * 2. Android CalendarContract (system-synced Google/Samsung calendars, read + write).
 * 3. Direct Google Calendar OAuth 2.0 PKCE REST v3 (read + write).
 */
class CalendarRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("drd_calendar", Context.MODE_PRIVATE)
    private val icsCacheFile = File(appContext.filesDir, "calendar_ics_cache.json")
    val googleOAuth = GoogleCalendarOAuth(appContext)

    @Volatile
    private var cachedMergedEvents: List<CalendarEvent> = emptyList()

    fun getIcsSources(): List<IcsCalendarSource> {
        val raw = prefs.getString("ics_sources", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> IcsCalendarSource.fromJson(arr.getJSONObject(i)) }
                .filter { it.url.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun saveIcsSources(sources: List<IcsCalendarSource>) {
        val arr = JSONArray().apply { sources.filter { it.url.isNotBlank() }.forEach { put(it.toJson()) } }
        prefs.edit().putString("ics_sources", arr.toString()).apply()
    }

    fun isSystemCalendarEnabled(): Boolean = prefs.getBoolean("system_calendar_enabled", true)

    fun setSystemCalendarEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("system_calendar_enabled", enabled).apply()
    }

    fun hasReadCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasWriteCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun getLastCachedEvents(): List<CalendarEvent> = cachedMergedEvents

    suspend fun loadEvents(rangeStartMs: Long, rangeEndMs: Long, forceRefresh: Boolean = false): List<CalendarEvent> =
        withContext(Dispatchers.IO) {
            val all = mutableListOf<CalendarEvent>()

            // 1. System CalendarContract (instant local sync of Google Calendar on device)
            if (isSystemCalendarEnabled() && hasReadCalendarPermission()) {
                all.addAll(querySystemCalendar(rangeStartMs, rangeEndMs))
            }

            // 2. ICS URLs (with 30 min local cache)
            val icsSources = getIcsSources()
            if (icsSources.isNotEmpty()) {
                all.addAll(loadIcsEvents(icsSources, rangeStartMs, rangeEndMs, forceRefresh))
            }

            // 3. Direct Google Calendar OAuth 2.0 REST API
            if (googleOAuth.isConnected()) {
                googleOAuth.fetchEvents(rangeStartMs, rangeEndMs).onSuccess { all.addAll(it) }
            }

            // Deduplicate overlapping events from CalendarContract + Google OAuth (same title + start minute)
            val deduped = all
                .sortedBy { it.startMs }
                .distinctBy { "${it.title.trim().lowercase()}|${it.startMs / 60_000L}" }
            cachedMergedEvents = deduped
            deduped
        }

    suspend fun createEvent(
        title: String,
        startMs: Long,
        endMs: Long,
        allDay: Boolean,
        location: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        // Prefer Google OAuth if connected, else write to Android CalendarContract primary writable calendar
        if (googleOAuth.isConnected()) {
            val res = googleOAuth.createEvent(title, startMs, endMs, allDay, location)
            if (res.isSuccess) return@withContext Result.success("Google Calendar")
        }
        if (hasWriteCalendarPermission()) {
            val calId = findPrimaryWritableCalendarId()
            if (calId != null) {
                val ok = runCatching {
                    val values = ContentValues().apply {
                        put(CalendarContract.Events.CALENDAR_ID, calId)
                        put(CalendarContract.Events.TITLE, title.trim())
                        put(CalendarContract.Events.DTSTART, startMs)
                        put(CalendarContract.Events.DTEND, maxOf(endMs, startMs + if (allDay) 86_400_000L else 3_600_000L))
                        put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
                        put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                        if (location.isNotBlank()) put(CalendarContract.Events.EVENT_LOCATION, location.trim())
                    }
                    appContext.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) != null
                }.getOrDefault(false)
                if (ok) return@withContext Result.success("Calendar")
            }
        }
        Result.failure(IllegalStateException("Подключите Google Calendar или разрешите запись в системный календарь"))
    }

    private fun querySystemCalendar(rangeStartMs: Long, rangeEndMs: Long): List<CalendarEvent> = runCatching {
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, rangeStartMs)
        ContentUris.appendId(builder, rangeEndMs)
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME
        )
        val out = mutableListOf<CalendarEvent>()
        appContext.contentResolver.query(
            builder.build(),
            projection,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val title = c.getString(1)?.trim().orEmpty().ifBlank { "(без названия)" }
                val begin = c.getLong(2)
                val end = c.getLong(3)
                val allDay = c.getInt(4) != 0
                val loc = c.getString(5)?.trim().orEmpty()
                val calName = c.getString(6)?.trim().orEmpty().ifBlank { "СИСТЕМА" }
                out.add(
                    CalendarEvent(
                        id = "sys_${id}_$begin",
                        title = title,
                        startMs = begin,
                        endMs = maxOf(end, begin),
                        allDay = allDay,
                        location = loc,
                        sourceLabel = calName.uppercase()
                    )
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun findPrimaryWritableCalendarId(): Long? = runCatching {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        )
        var fallback: Long? = null
        appContext.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            null
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val isPrimary = c.getInt(1) == 1
                val access = c.getInt(2)
                if (access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) {
                    if (isPrimary) return@runCatching id
                    if (fallback == null) fallback = id
                }
            }
        }
        fallback
    }.getOrNull()

    private fun loadIcsEvents(
        sources: List<IcsCalendarSource>,
        rangeStartMs: Long,
        rangeEndMs: Long,
        forceRefresh: Boolean
    ): List<CalendarEvent> {
        val cacheRoot = if (icsCacheFile.exists()) {
            runCatching { JSONObject(icsCacheFile.readText()) }.getOrDefault(JSONObject())
        } else JSONObject()

        val now = System.currentTimeMillis()
        var dirty = false
        val out = mutableListOf<CalendarEvent>()

        for (src in sources) {
            val key = src.url
            val entry = cacheRoot.optJSONObject(key)
            val cachedAt = entry?.optLong("ts", 0L) ?: 0L
            val cachedRaw = entry?.optString("raw", "") ?: ""
            val rawIcs = if (!forceRefresh && cachedRaw.isNotBlank() && now - cachedAt < ICS_TTL_MS) {
                cachedRaw
            } else {
                val fetched = runCatching { httpGetIcs(src.url) }.getOrNull()
                if (!fetched.isNullOrBlank()) {
                    cacheRoot.put(key, JSONObject().put("ts", now).put("raw", fetched))
                    dirty = true
                    fetched
                } else {
                    cachedRaw
                }
            }
            if (rawIcs.isNotBlank()) {
                out.addAll(
                    IcsParser.parseEvents(
                        rawIcs = rawIcs,
                        sourceLabel = "ICS · ${src.name.uppercase()}",
                        rangeStartMs = rangeStartMs,
                        rangeEndMs = rangeEndMs
                    )
                )
            }
        }
        if (dirty) {
            runCatching { icsCacheFile.writeText(cacheRoot.toString()) }
        }
        return out
    }

    private fun httpGetIcs(urlStr: String): String {
        val cleanUrl = if (urlStr.startsWith("webcal://", ignoreCase = true)) {
            "https://" + urlStr.substring(9)
        } else urlStr
        val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "AperturaLauncher/5.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val ICS_TTL_MS = 30L * 60L * 1000L
    }
}
