package dev.qualbyy.drdlauncher.module

import android.content.Context
import android.graphics.Color
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.CalendarEvent
import dev.qualbyy.drdlauncher.data.CalendarRepository
import dev.qualbyy.drdlauncher.data.IcsCalendarSource
import dev.qualbyy.drdlauncher.ui.Ds
import dev.qualbyy.drdlauncher.ui.FontManager
import dev.qualbyy.drdlauncher.ui.Haptics
import dev.qualbyy.drdlauncher.ui.L10n
import dev.qualbyy.drdlauncher.ui.MetroNotice
import dev.qualbyy.drdlauncher.ui.ResolvedPalette
import dev.qualbyy.drdlauncher.ui.SheetSurface
import dev.qualbyy.drdlauncher.ui.attachSpringPress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Fullscreen Calendar module with:
 * - Interactive 7-column 0dp month grid + event indicator ticks
 * - Chronological day agenda
 * - All 3 integrations: Read-only ICS URLs + System CalendarContract + Direct Google Calendar OAuth 2.0 PKCE
 * - Quick event creation via Metro SheetSurface panel
 */
object CalendarModuleView {

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun build(
        context: Context,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette,
        calendarRepo: CalendarRepository,
        sheet: SheetSurface?,
        scope: CoroutineScope,
        safeTopPx: Int,
        safeBottomPx: Int,
        onRequestCalendarPermission: ((Boolean) -> Unit) -> Unit,
        onLongPress: (View) -> Boolean
    ): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (palette.isLightBackdrop) 0xCCFAF9F6.toInt() else 0xBD09090C.toInt())
            if (isPreview) setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
            else setPadding(dp(context, 24), safeTopPx + dp(context, 14), dp(context, 24), safeBottomPx + dp(context, 16))
        }

        val todayCal = Calendar.getInstance()
        var displayedYear = todayCal.get(Calendar.YEAR)
        var displayedMonth = todayCal.get(Calendar.MONTH)
        var selectedYear = displayedYear
        var selectedMonth = displayedMonth
        var selectedDay = todayCal.get(Calendar.DAY_OF_MONTH)
        var monthEvents: List<CalendarEvent> = emptyList()

        // Top bar: kicker + sources + add event
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val kickerTv = TextView(context).apply {
            Ds.applyKicker(this, appearance, palette.inkMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val sourcesBtn = TextView(context).apply {
            text = L10n.calSources
            Ds.applyLabel(this, appearance, palette.inkSecondary)
            minimumHeight = dp(context, 42)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 10), 0, dp(context, 8), 0)
            if (!isPreview) attachSpringPress(0.92f)
        }
        val addBtn = TextView(context).apply {
            text = L10n.calAddEvent
            Ds.applyLabel(this, appearance, palette.inkPrimary)
            minimumHeight = dp(context, 42)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 8), 0, 0, 0)
            if (!isPreview) attachSpringPress(0.92f)
        }
        topBar.addView(kickerTv)
        topBar.addView(sourcesBtn)
        topBar.addView(addBtn)
        root.addView(topBar)

        // Month header + navigation arrows
        val monthRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 2), 0, dp(context, 8))
        }
        val monthTitleTv = TextView(context).apply {
            Ds.applyPageTitle(this, appearance, palette.inkPrimary)
            textSize = if (isPreview) 22f else 30f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val prevMonthBtn = TextView(context).apply {
            text = "←"
            Ds.applyLabel(this, appearance, palette.inkSecondary, 16f)
            minimumWidth = dp(context, 40)
            minimumHeight = dp(context, 40)
            gravity = Gravity.CENTER
            if (!isPreview) attachSpringPress(0.88f)
        }
        val todayBtn = TextView(context).apply {
            text = L10n.calToday
            Ds.applyMicro(this, appearance, palette.inkMuted)
            minimumHeight = dp(context, 40)
            gravity = Gravity.CENTER
            setPadding(dp(context, 6), 0, dp(context, 6), 0)
            if (!isPreview) attachSpringPress(0.92f)
        }
        val nextMonthBtn = TextView(context).apply {
            text = "→"
            Ds.applyLabel(this, appearance, palette.inkSecondary, 16f)
            minimumWidth = dp(context, 40)
            minimumHeight = dp(context, 40)
            gravity = Gravity.CENTER
            if (!isPreview) attachSpringPress(0.88f)
        }
        monthRow.addView(monthTitleTv)
        monthRow.addView(prevMonthBtn)
        monthRow.addView(todayBtn)
        monthRow.addView(nextMonthBtn)
        root.addView(monthRow)

        val gridHost = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        root.addView(gridHost)

        root.addView(View(context).apply {
            setBackgroundColor(palette.hairline)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                topMargin = dp(context, 10)
                bottomMargin = dp(context, 10)
            }
        })

        val agendaHeaderTv = TextView(context).apply {
            Ds.applyKicker(this, appearance, palette.inkMuted)
            setPadding(0, 0, 0, dp(context, 6))
        }
        root.addView(agendaHeaderTv)

        val agendaScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val agendaList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        agendaScroll.addView(agendaList)
        root.addView(agendaScroll)

        fun updateKicker() {
            val active = buildList {
                if (calendarRepo.googleOAuth.isConnected()) add("GOOGLE")
                if (calendarRepo.getIcsSources().isNotEmpty()) add("ICS")
                if (calendarRepo.isSystemCalendarEnabled() && calendarRepo.hasReadCalendarPermission()) add("SYS")
            }
            val base = L10n.kindLabel(dev.qualbyy.drdlauncher.data.WidgetKind.CALENDAR).uppercase(L10n.locale())
            kickerTv.text = if (active.isEmpty()) base else "$base · ${active.joinToString(" + ")}"
        }

        fun eventsOnDay(y: Int, m: Int, d: Int): List<CalendarEvent> {
            val start = Calendar.getInstance().apply {
                set(y, m, d, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val end = start + 86_400_000L - 1L
            return monthEvents.filter { it.endMs >= start && it.startMs <= end }
        }

        fun renderAgenda() {
            val loc = L10n.locale()
            val c = Calendar.getInstance().apply { set(selectedYear, selectedMonth, selectedDay) }
            agendaHeaderTv.text = SimpleDateFormat("EEEE, d MMMM", loc).format(c.time).uppercase(loc)
            agendaList.removeAllViews()

            val dayEvents = if (isPreview) {
                listOf(
                    CalendarEvent("p1", "Защита дизайн-макета", c.timeInMillis, c.timeInMillis + 3600_000L, false, "", "ICS · КОЛЛЕДЖ"),
                    CalendarEvent("p2", "Созвон по редизайну", c.timeInMillis + 14400_000L, c.timeInMillis + 18000_000L, false, "", "GOOGLE")
                )
            } else {
                eventsOnDay(selectedYear, selectedMonth, selectedDay)
            }

            if (dayEvents.isEmpty()) {
                agendaList.addView(TextView(context).apply {
                    text = L10n.calNoEvents
                    Ds.applyBody(this, appearance, palette.inkMuted, 14f)
                    setPadding(0, dp(context, 10), 0, 0)
                })
                return
            }

            val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            dayEvents.forEach { ev ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                    setPadding(0, dp(context, 9), 0, dp(context, 9))
                }
                row.addView(TextView(context).apply {
                    text = if (ev.allDay) L10n.calAllDay else timeFmt.format(Date(ev.startMs))
                    typeface = FontManager.mono(context, 400)
                    fontFeatureSettings = "tnum"
                    textSize = 11.5f
                    setTextColor(palette.inkSecondary)
                    layoutParams = LinearLayout.LayoutParams(dp(context, 54), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(TextView(context).apply {
                    text = ev.title
                    Ds.applyBody(this, appearance, palette.inkPrimary, 14.5f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                })
                val meta = listOf(ev.sourceLabel, ev.location).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    col.addView(TextView(context).apply {
                        text = meta
                        Ds.applyMicro(this, appearance, palette.inkMuted)
                        textSize = 9.5f
                        setPadding(0, dp(context, 2), 0, 0)
                    })
                }
                row.addView(col)
                agendaList.addView(row)
                agendaList.addView(View(context).apply {
                    setBackgroundColor(palette.hairline)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                })
            }
        }

        fun renderMonthGrid() {
            val loc = L10n.locale()
            val first = Calendar.getInstance().apply {
                set(displayedYear, displayedMonth, 1, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val monthName = SimpleDateFormat("LLLL", loc).format(first.time).lowercase(loc)
            monthTitleTv.text = "$monthName $displayedYear"

            val daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH)
            val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
            val rows = (offset + daysInMonth + 6) / 7

            val dows = if (L10n.currentCode() == "ru") {
                listOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ", "ВС")
            } else {
                listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
            }

            val table = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
            }
            val mono = FontManager.mono(context, 400)
            val monoBold = FontManager.mono(context, 600)

            val dowRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 20)).apply {
                    bottomMargin = dp(context, 4)
                }
            }
            dows.forEach { lbl ->
                dowRow.addView(
                    TextView(context).apply {
                        text = lbl
                        typeface = mono
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                        setTextColor(palette.inkMuted)
                        gravity = Gravity.CENTER
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                )
            }
            table.addView(dowRow)

            val cellH = dp(context, if (isPreview) 24 else 36)
            for (r in 0 until rows) {
                val weekRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cellH)
                }
                for (c in 0 until 7) {
                    val i = r * 7 + c
                    val dayNum = i - offset + 1
                    val inMonth = dayNum in 1..daysInMonth
                    val isSelected = inMonth && displayedYear == selectedYear && displayedMonth == selectedMonth && dayNum == selectedDay
                    val isToday = inMonth && displayedYear == todayCal.get(Calendar.YEAR) &&
                        displayedMonth == todayCal.get(Calendar.MONTH) && dayNum == todayCal.get(Calendar.DAY_OF_MONTH)
                    val hasEvents = inMonth && (if (isPreview) dayNum in setOf(selectedDay, (selectedDay + 2).coerceAtMost(daysInMonth)) else eventsOnDay(displayedYear, displayedMonth, dayNum).isNotEmpty())

                    val cell = FrameLayout(context).apply {
                        if (isSelected) setBackgroundColor(palette.accent)
                    }
                    if (inMonth) {
                        cell.addView(
                            TextView(context).apply {
                                text = dayNum.toString()
                                typeface = if (isSelected || isToday) monoBold else mono
                                fontFeatureSettings = "tnum"
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isPreview) 11f else 13f)
                                setTextColor(
                                    when {
                                        isSelected -> Ds.contrastInkFor(palette.accent)
                                        isToday -> palette.accent
                                        else -> palette.inkSecondary
                                    }
                                )
                                gravity = Gravity.CENTER
                            },
                            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        )
                        if (hasEvents) {
                            cell.addView(
                                View(context).apply {
                                    setBackgroundColor(if (isSelected) Ds.contrastInkFor(palette.accent) else palette.accent)
                                },
                                FrameLayout.LayoutParams(dp(context, 10), dp(context, 2), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                                    bottomMargin = dp(context, 3)
                                }
                            )
                        }
                        if (!isPreview) {
                            cell.attachSpringPress(0.90f)
                            cell.setOnClickListener {
                                Haptics.tick(it)
                                selectedYear = displayedYear
                                selectedMonth = displayedMonth
                                selectedDay = dayNum
                                renderMonthGrid()
                                renderAgenda()
                                agendaList.alpha = 0.5f
                                agendaList.animate().alpha(1f).setDuration(150).start()
                            }
                        }
                    }
                    weekRow.addView(
                        cell,
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                            setMargins(dp(context, 1), dp(context, 1), dp(context, 1), dp(context, 1))
                        }
                    )
                }
                table.addView(weekRow)
            }
            gridHost.removeAllViews()
            gridHost.addView(table, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        fun loadMonth(forceRefresh: Boolean = false) {
            updateKicker()
            renderMonthGrid()
            renderAgenda()
            if (isPreview) return
            val rangeStart = Calendar.getInstance().apply {
                set(displayedYear, displayedMonth, 1, 0, 0, 0)
                add(Calendar.DAY_OF_MONTH, -7)
            }.timeInMillis
            val rangeEnd = Calendar.getInstance().apply {
                set(displayedYear, displayedMonth, 1, 23, 59, 59)
                add(Calendar.MONTH, 1)
                add(Calendar.DAY_OF_MONTH, 7)
            }.timeInMillis
            scope.launch {
                monthEvents = calendarRepo.loadEvents(rangeStart, rangeEnd, forceRefresh)
                updateKicker()
                renderMonthGrid()
                renderAgenda()
            }
        }

        fun openSourcesSheet() {
            val s = sheet ?: return
            val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

            // 1. System CalendarContract toggle
            body.addView(s.metroSectionLabel("СИСТЕМНЫЙ КАЛЕНДАРЬ (ANDROID)", palette, appearance))
            body.addView(
                s.metroToggleRow(
                    palette,
                    appearance,
                    "синхронизация с Google на телефоне",
                    calendarRepo.isSystemCalendarEnabled() && calendarRepo.hasReadCalendarPermission()
                ) { enabled ->
                    calendarRepo.setSystemCalendarEnabled(enabled)
                    if (enabled && !calendarRepo.hasReadCalendarPermission()) {
                        onRequestCalendarPermission { granted ->
                            if (granted) loadMonth(true)
                        }
                    } else {
                        loadMonth(true)
                    }
                }
            )

            // 2. ICS URLs section
            body.addView(s.metroSectionLabel("ICS / ICAL ССЫЛКИ (READ-ONLY)", palette, appearance))
            val icsListBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            fun renderIcsList() {
                icsListBox.removeAllViews()
                val list = calendarRepo.getIcsSources()
                list.forEachIndexed { idx, src ->
                    icsListBox.addView(
                        s.metroRow(palette, appearance, src.name, "${src.url.take(44)} · тап — удалить") {
                            val next = calendarRepo.getIcsSources().toMutableList().apply {
                                if (idx in indices) removeAt(idx)
                            }
                            calendarRepo.saveIcsSources(next)
                            renderIcsList()
                            loadMonth(true)
                        }
                    )
                }
            }
            renderIcsList()
            body.addView(icsListBox)

            val icsNameInput = s.metroInput("название (напр. Колледж)", "", palette, appearance)
            val icsUrlInput = s.metroInput("https://...basic.ics", "", palette, appearance).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            }
            body.addView(icsNameInput)
            body.addView(icsUrlInput)
            body.addView(
                s.metroButton("+ добавить ICS", palette, appearance, primary = false) {
                    val u = icsUrlInput.text.toString().trim()
                    if (u.startsWith("http://", true) || u.startsWith("https://", true) || u.startsWith("webcal://", true)) {
                        val n = icsNameInput.text.toString().trim().ifBlank { "ICS" }
                        val next = calendarRepo.getIcsSources() + IcsCalendarSource(n, u)
                        calendarRepo.saveIcsSources(next)
                        icsNameInput.setText("")
                        icsUrlInput.setText("")
                        renderIcsList()
                        loadMonth(true)
                        MetroNotice.show("ICS добавлен")
                    } else {
                        MetroNotice.show("Укажите https:// или webcal:// ссылку")
                    }
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, 44)).apply {
                        topMargin = dp(context, 8)
                    }
                }
            )

            // 3. Direct Google Calendar OAuth 2.0 PKCE
            body.addView(s.metroSectionLabel("GOOGLE CALENDAR OAUTH 2.0 (PKCE)", palette, appearance))
            val gcalClientInput = s.metroInput(
                "OAuth Client ID (Android/Installed)",
                calendarRepo.googleOAuth.getClientId(),
                palette,
                appearance
            )
            body.addView(gcalClientInput)
            val connected = calendarRepo.googleOAuth.isConnected()
            body.addView(
                s.metroButton(
                    if (connected) "отключить Google OAuth" else "подключить Google OAuth",
                    palette,
                    appearance,
                    primary = !connected,
                    isDanger = connected
                ) {
                    if (connected) {
                        calendarRepo.googleOAuth.disconnect()
                        s.dismiss()
                        loadMonth(true)
                        MetroNotice.show("Google OAuth отключён")
                    } else {
                        calendarRepo.googleOAuth.setClientId(gcalClientInput.text.toString())
                        val intent = calendarRepo.googleOAuth.buildAuthIntent()
                        if (intent == null) {
                            MetroNotice.show("Сначала введите OAuth Client ID")
                        } else {
                            runCatching { context.startActivity(intent) }
                            s.dismiss()
                        }
                    }
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, 44)).apply {
                        topMargin = dp(context, 8)
                    }
                }
            )

            s.presentPanel(
                kicker = "КАЛЕНДАРЬ",
                title = L10n.calSources,
                palette = palette,
                appearance = appearance,
                content = body,
                footerActions = listOf(
                    L10n.calSync to {
                        calendarRepo.googleOAuth.setClientId(gcalClientInput.text.toString())
                        s.dismiss()
                        loadMonth(true)
                    }
                )
            )
        }

        fun openAddEventSheet() {
            val s = sheet ?: return
            val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val titleInput = s.metroInput("название события", "", palette, appearance)
            val timeInput = s.metroInput("время (HH:mm, пусто — весь день)", "10:00", palette, appearance)
            val locInput = s.metroInput("место (необязательно)", "", palette, appearance)
            body.addView(titleInput)
            body.addView(timeInput)
            body.addView(locInput)

            s.presentPanel(
                kicker = "$selectedDay.${"%02d".format(selectedMonth + 1)}.$selectedYear",
                title = L10n.calAddEvent,
                palette = palette,
                appearance = appearance,
                content = body,
                footerActions = listOf(
                    L10n.save to {
                        val t = titleInput.text.toString().trim()
                        if (t.isEmpty()) {
                            MetroNotice.show("Введите название")
                        } else {
                            val rawTime = timeInput.text.toString().trim()
                            val parts = rawTime.split(':')
                            val hh = parts.getOrNull(0)?.toIntOrNull()
                            val mm = parts.getOrNull(1)?.toIntOrNull()
                            val allDay = hh == null || mm == null
                            val cal = Calendar.getInstance().apply {
                                set(selectedYear, selectedMonth, selectedDay, hh ?: 0, mm ?: 0, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            val startMs = cal.timeInMillis
                            val endMs = startMs + if (allDay) 86_400_000L else 3_600_000L
                            scope.launch {
                                val res = calendarRepo.createEvent(t, startMs, endMs, allDay, locInput.text.toString())
                                res.onSuccess {
                                    s.dismiss()
                                    MetroNotice.show("Событие добавлено")
                                    loadMonth(true)
                                }.onFailure { err ->
                                    if (!calendarRepo.hasWriteCalendarPermission() && !calendarRepo.googleOAuth.isConnected()) {
                                        onRequestCalendarPermission { granted ->
                                            if (granted) {
                                                scope.launch {
                                                    calendarRepo.createEvent(t, startMs, endMs, allDay, locInput.text.toString())
                                                        .onSuccess {
                                                            s.dismiss()
                                                            MetroNotice.show("Событие добавлено")
                                                            loadMonth(true)
                                                        }
                                                }
                                            }
                                        }
                                    } else {
                                        MetroNotice.show(err.message ?: "Ошибка создания события")
                                    }
                                }
                            }
                        }
                    }
                )
            )
        }

        if (!isPreview) {
            prevMonthBtn.setOnClickListener {
                Haptics.tick(it)
                if (displayedMonth == 0) { displayedMonth = 11; displayedYear-- } else displayedMonth--
                loadMonth(false)
            }
            nextMonthBtn.setOnClickListener {
                Haptics.tick(it)
                if (displayedMonth == 11) { displayedMonth = 0; displayedYear++ } else displayedMonth++
                loadMonth(false)
            }
            todayBtn.setOnClickListener {
                Haptics.tick(it)
                val now = Calendar.getInstance()
                displayedYear = now.get(Calendar.YEAR)
                displayedMonth = now.get(Calendar.MONTH)
                selectedYear = displayedYear
                selectedMonth = displayedMonth
                selectedDay = now.get(Calendar.DAY_OF_MONTH)
                loadMonth(true)
            }
            sourcesBtn.setOnClickListener {
                Haptics.tick(it)
                openSourcesSheet()
            }
            addBtn.setOnClickListener {
                Haptics.tick(it)
                openAddEventSheet()
            }
            root.setOnLongClickListener(onLongPress)
        }

        loadMonth(false)
        return root
    }
}
