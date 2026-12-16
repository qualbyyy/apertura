package dev.qualbyy.drdlauncher.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class CalendarEvent(
    val id: String,
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val allDay: Boolean,
    val location: String = "",
    val sourceLabel: String = ""
)

/**
 * Pure-Kotlin RFC 5545 ICS/iCalendar parser with line unfolding, TZID/UTC support,
 * all-day VALUE=DATE parsing, and basic DAILY/WEEKLY/MONTHLY RRULE expansion.
 */
object IcsParser {

    fun parseEvents(
        rawIcs: String,
        sourceLabel: String,
        rangeStartMs: Long,
        rangeEndMs: Long,
        defaultTimeZone: TimeZone = TimeZone.getDefault()
    ): List<CalendarEvent> {
        if (rawIcs.isBlank()) return emptyList()
        val unfolded = unfoldLines(rawIcs)
        val result = mutableListOf<CalendarEvent>()

        var inEvent = false
        var uid = ""
        var summary = ""
        var location = ""
        var dtStartRaw = ""
        var dtStartParams = ""
        var dtEndRaw = ""
        var dtEndParams = ""
        var rrule = ""

        fun reset() {
            uid = ""
            summary = ""
            location = ""
            dtStartRaw = ""
            dtStartParams = ""
            dtEndRaw = ""
            dtEndParams = ""
            rrule = ""
        }

        for (line in unfolded) {
            val trimmed = line.trim()
            if (trimmed.equals("BEGIN:VEVENT", ignoreCase = true)) {
                inEvent = true
                reset()
                continue
            }
            if (trimmed.equals("END:VEVENT", ignoreCase = true)) {
                if (inEvent && dtStartRaw.isNotEmpty()) {
                    val parsedStart = parseIcsDateTime(dtStartRaw, dtStartParams, defaultTimeZone)
                    if (parsedStart != null) {
                        val (startMs, allDay) = parsedStart
                        val parsedEnd = if (dtEndRaw.isNotEmpty()) {
                            parseIcsDateTime(dtEndRaw, dtEndParams, defaultTimeZone)?.first
                        } else null
                        val durationMs = if (parsedEnd != null && parsedEnd > startMs) {
                            parsedEnd - startMs
                        } else if (allDay) {
                            24L * 60L * 60L * 1000L
                        } else {
                            60L * 60L * 1000L
                        }
                        val cleanTitle = unescapeText(summary).ifBlank { "(без названия)" }
                        val cleanLoc = unescapeText(location)
                        val baseId = uid.ifBlank { "${cleanTitle.hashCode()}_$startMs" }

                        if (rrule.isNotBlank()) {
                            expandRecurrence(
                                baseId = baseId,
                                title = cleanTitle,
                                location = cleanLoc,
                                sourceLabel = sourceLabel,
                                startMs = startMs,
                                durationMs = durationMs,
                                allDay = allDay,
                                rrule = rrule,
                                rangeStartMs = rangeStartMs,
                                rangeEndMs = rangeEndMs,
                                tz = defaultTimeZone,
                                out = result
                            )
                        } else if (startMs + durationMs >= rangeStartMs && startMs <= rangeEndMs) {
                            result.add(
                                CalendarEvent(
                                    id = baseId,
                                    title = cleanTitle,
                                    startMs = startMs,
                                    endMs = startMs + durationMs,
                                    allDay = allDay,
                                    location = cleanLoc,
                                    sourceLabel = sourceLabel
                                )
                            )
                        }
                    }
                }
                inEvent = false
                reset()
                continue
            }
            if (!inEvent) continue

            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) continue
            val left = line.substring(0, colonIdx)
            val value = line.substring(colonIdx + 1)
            val semiIdx = left.indexOf(';')
            val propName = (if (semiIdx >= 0) left.substring(0, semiIdx) else left).uppercase(Locale.US)
            val params = if (semiIdx >= 0) left.substring(semiIdx + 1) else ""

            when (propName) {
                "UID" -> uid = value.trim()
                "SUMMARY" -> summary = value
                "LOCATION" -> location = value
                "DTSTART" -> {
                    dtStartRaw = value.trim()
                    dtStartParams = params
                }
                "DTEND" -> {
                    dtEndRaw = value.trim()
                    dtEndParams = params
                }
                "RRULE" -> rrule = value.trim()
            }
        }
        return result.sortedBy { it.startMs }
    }

    internal fun unfoldLines(raw: String): List<String> {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val out = mutableListOf<String>()
        for (line in normalized.split('\n')) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + line.substring(1)
            } else if (line.isNotEmpty()) {
                out.add(line)
            }
        }
        return out
    }

    internal fun parseIcsDateTime(
        value: String,
        params: String,
        defaultTz: TimeZone
    ): Pair<Long, Boolean>? {
        val v = value.trim()
        val isDateOnly = v.length == 8 && v.all { it.isDigit() } ||
            params.contains("VALUE=DATE", ignoreCase = true) && !v.contains('T')
        if (isDateOnly && v.length >= 8) {
            val sdf = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = defaultTz }
            val ms = runCatching { sdf.parse(v.take(8))?.time }.getOrNull() ?: return null
            return ms to true
        }
        val tz = when {
            v.endsWith("Z", ignoreCase = true) -> TimeZone.getTimeZone("UTC")
            else -> extractTzId(params)?.let { TimeZone.getTimeZone(it) } ?: defaultTz
        }
        val clean = v.removeSuffix("Z").removeSuffix("z")
        val pattern = if (clean.length >= 15) "yyyyMMdd'T'HHmmss" else "yyyyMMdd'T'HHmm"
        val sdf = SimpleDateFormat(pattern, Locale.US).apply { timeZone = tz }
        val ms = runCatching { sdf.parse(clean)?.time }.getOrNull() ?: return null
        return ms to false
    }

    private fun extractTzId(params: String): String? {
        params.split(';').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0 && part.substring(0, idx).equals("TZID", ignoreCase = true)) {
                return part.substring(idx + 1).trim().trim('"')
            }
        }
        return null
    }

    private fun expandRecurrence(
        baseId: String,
        title: String,
        location: String,
        sourceLabel: String,
        startMs: Long,
        durationMs: Long,
        allDay: Boolean,
        rrule: String,
        rangeStartMs: Long,
        rangeEndMs: Long,
        tz: TimeZone,
        out: MutableList<CalendarEvent>
    ) {
        val map = buildMap {
            rrule.split(';').forEach { kv ->
                val i = kv.indexOf('=')
                if (i > 0) put(kv.substring(0, i).uppercase(Locale.US), kv.substring(i + 1).uppercase(Locale.US))
            }
        }
        val freq = map["FREQ"] ?: return
        val interval = map["INTERVAL"]?.toIntOrNull()?.coerceIn(1, 30) ?: 1
        val maxCount = map["COUNT"]?.toIntOrNull()?.coerceIn(1, 400) ?: 400
        val untilMs = map["UNTIL"]?.let { parseIcsDateTime(it, "", tz)?.first } ?: rangeEndMs
        val hardEnd = minOf(untilMs, rangeEndMs)

        val cal = Calendar.getInstance(tz).apply { timeInMillis = startMs }
        var emitted = 0
        var iterations = 0
        while (iterations < 500 && emitted < maxCount) {
            iterations++
            val cur = cal.timeInMillis
            if (cur > hardEnd) break
            if (cur + durationMs >= rangeStartMs && cur <= rangeEndMs) {
                out.add(
                    CalendarEvent(
                        id = "${baseId}_$cur",
                        title = title,
                        startMs = cur,
                        endMs = cur + durationMs,
                        allDay = allDay,
                        location = location,
                        sourceLabel = sourceLabel
                    )
                )
            }
            emitted++
            when (freq) {
                "DAILY" -> cal.add(Calendar.DAY_OF_YEAR, interval)
                "WEEKLY" -> cal.add(Calendar.WEEK_OF_YEAR, interval)
                "MONTHLY" -> cal.add(Calendar.MONTH, interval)
                "YEARLY" -> cal.add(Calendar.YEAR, interval)
                else -> break
            }
        }
    }

    internal fun unescapeText(raw: String): String = raw
        .replace("\\n", "\n")
        .replace("\\N", "\n")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")
        .trim()
}
