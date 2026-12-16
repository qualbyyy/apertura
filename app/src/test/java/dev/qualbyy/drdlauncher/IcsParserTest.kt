package dev.qualbyy.drdlauncher

import dev.qualbyy.drdlauncher.data.GoogleCalendarOAuth
import dev.qualbyy.drdlauncher.data.IcsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class IcsParserTest {

    @Test
    fun unfoldsFoldedLinesAndUnescapesText() {
        val raw = "SUMMARY:Long line\r\n  continued\r\nLOCATION:Room 101\\, Floor 2\\nBuilding A\r\n"
        val unfolded = IcsParser.unfoldLines(raw)
        assertEquals(2, unfolded.size)
        assertEquals("SUMMARY:Long line continued", unfolded[0])
        assertEquals("Room 101, Floor 2\nBuilding A", IcsParser.unescapeText("Room 101\\, Floor 2\\nBuilding A"))
    }

    @Test
    fun parsesStandardAllDayAndRecurringEvents() {
        val tz = TimeZone.getTimeZone("UTC")
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:ev-1
            DTSTART:20261216T100000Z
            DTEND:20261216T113000Z
            SUMMARY:Защита проекта
            LOCATION:Аудитория 204
            END:VEVENT
            BEGIN:VEVENT
            UID:ev-allday
            DTSTART;VALUE=DATE:20261218
            SUMMARY:Дедлайн
            END:VEVENT
            BEGIN:VEVENT
            UID:ev-weekly
            DTSTART:20261201T090000Z
            DTEND:20261201T100000Z
            RRULE:FREQ=WEEKLY;COUNT=3
            SUMMARY:Пара
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val startRange = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 1, 0, 0, 0) }.timeInMillis
        val endRange = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 31, 23, 59, 59) }.timeInMillis

        val events = IcsParser.parseEvents(ics, "ICS · КОЛЛЕДЖ", startRange, endRange, tz)
        // 1 standard + 1 all-day + 3 weekly occurrences = 5
        assertEquals(5, events.size)

        val mainEv = events.first { it.title == "Защита проекта" }
        assertFalse(mainEv.allDay)
        assertEquals("Аудитория 204", mainEv.location)
        assertEquals(90L * 60_000L, mainEv.endMs - mainEv.startMs)

        val allDay = events.first { it.title == "Дедлайн" }
        assertTrue(allDay.allDay)

        val weekly = events.filter { it.title == "Пара" }
        assertEquals(3, weekly.size)
        assertEquals(7L * 86_400_000L, weekly[1].startMs - weekly[0].startMs)
    }

    @Test
    fun parsesGoogleCalendarRestJson() {
        val json = """
            {
              "items": [
                {
                  "id": "g1",
                  "status": "confirmed",
                  "summary": "Созвон",
                  "location": "Meet",
                  "start": { "dateTime": "2026-12-16T14:30:00Z" },
                  "end": { "dateTime": "2026-12-16T15:30:00Z" }
                },
                {
                  "id": "g2",
                  "status": "cancelled",
                  "summary": "Отменено",
                  "start": { "date": "2026-12-17" }
                },
                {
                  "id": "g3",
                  "status": "confirmed",
                  "summary": "Выходной",
                  "start": { "date": "2026-12-20" },
                  "end": { "date": "2026-12-21" }
                }
              ]
            }
        """.trimIndent()

        val parsed = GoogleCalendarOAuth.parseGoogleEventsJson(json)
        assertEquals(2, parsed.size)
        assertEquals("Созвон", parsed[0].title)
        assertFalse(parsed[0].allDay)
        assertEquals("Выходной", parsed[1].title)
        assertTrue(parsed[1].allDay)
    }
}
