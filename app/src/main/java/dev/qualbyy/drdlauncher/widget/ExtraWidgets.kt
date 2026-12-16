package dev.qualbyy.drdlauncher.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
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
import dev.qualbyy.drdlauncher.data.ChecklistItem
import dev.qualbyy.drdlauncher.data.ChecklistLogic
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.ScreenTimeSnapshot
import dev.qualbyy.drdlauncher.data.SurfaceStyle
import dev.qualbyy.drdlauncher.data.UsageStatsRepository
import dev.qualbyy.drdlauncher.data.WidgetItem
import dev.qualbyy.drdlauncher.ui.Ds
import dev.qualbyy.drdlauncher.ui.FontManager
import dev.qualbyy.drdlauncher.ui.Haptics
import dev.qualbyy.drdlauncher.ui.L10n
import dev.qualbyy.drdlauncher.ui.ResolvedPalette
import dev.qualbyy.drdlauncher.ui.attachSpringPress
import dev.qualbyy.drdlauncher.ui.attachTextPress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

/**
 * Modular native widget builders for v5.0:
 * - CALENDAR_GRID (strict pure grid: weekday row + month day digits only)
 * - SCREEN_TIME (UsageStatsManager compact + fullscreen 7-day dashboard)
 * - CHECKLIST (tap-to-strikethrough tasks stored in WidgetItem.body)
 */
object ExtraWidgets {

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    private fun TextView.applyAdaptiveShadow(appearance: AppearanceConfig, palette: ResolvedPalette) {
        if (appearance.surfaceStyle == SurfaceStyle.BORDERLESS && !palette.isLightBackdrop) {
            setShadowLayer(8f, 0f, 1.5f, 0x66000000)
        } else {
            setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        }
    }

    /**
     * Pure calendar grid: Row 0 = 7 weekday short labels, Rows 1..6 = ONLY day numbers of current month.
     * Zero month header, zero event list, zero extra text.
     */
    fun buildCalendarGrid(
        context: Context,
        item: WidgetItem,
        isCompact: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette,
        safeTopPx: Int,
        safeBottomPx: Int,
        onTap: () -> Unit,
        onLongPress: (View) -> Boolean
    ): View {
        val outer = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
            if (isCompact) {
                Ds.applySurface(this, appearance.surfaceStyle, palette, Ds.RADIUS_CARD_DP)
                val pad = if (appearance.surfaceStyle == SurfaceStyle.BORDERLESS || item.effectiveCols == 1) dp(context, 4) else dp(context, 10)
                setPadding(pad, pad, pad, pad)
            } else {
                setBackgroundColor(Color.TRANSPARENT)
                if (isPreview) setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
                else setPadding(dp(context, 24), safeTopPx + dp(context, 24), dp(context, 24), safeBottomPx + dp(context, 28))
            }
        }

        val scale = item.scale.coerceIn(0.65f, 1.85f)
        val cal = Calendar.getInstance()
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstCal = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        // Monday-first offset: MON=0 .. SUN=6
        val firstOffset = (firstCal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val totalCells = firstOffset + daysInMonth
        val weekRows = (totalCells + 6) / 7

        val weekdayLabels = if (L10n.currentCode() == "ru") {
            listOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ", "ВС")
        } else {
            val loc = L10n.locale()
            val c = Calendar.getInstance()
            listOf(
                Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
                Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY
            ).map { dow ->
                c.set(Calendar.DAY_OF_WEEK, dow)
                c.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, loc)?.take(2)?.uppercase(loc) ?: ""
            }
        }

        val table = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = false
            isFocusable = false
        }

        val monoTf = FontManager.mono(context, 400)
        val monoBoldTf = FontManager.mono(context, 600)
        val isTiny = isCompact && item.effectiveCols <= 2 && item.effectiveRows <= 2
        val dowSp = (if (isTiny) 7.5f else if (isCompact) 9f else 12f) * scale.coerceIn(0.75f, 1.30f)
        val daySp = (if (isTiny) 9.5f else if (isCompact) 11.5f else 16f) * scale.coerceIn(0.75f, 1.40f)

        // Row 0: Weekdays (7 equal-weight columns via LinearLayout — immune to nested GridLayout bug!)
        val dowRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (isCompact) 0 else dp(context, 24),
                if (isCompact) 0.85f else 0f
            )
        }
        weekdayLabels.forEach { lbl ->
            dowRow.addView(
                TextView(context).apply {
                    text = lbl
                    typeface = monoTf
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, dowSp)
                    setTextColor(palette.inkMuted)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    includeFontPadding = false
                    applyAdaptiveShadow(appearance, palette)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            )
        }
        table.addView(dowRow)

        // Rows 1..weekRows: Pure day digits ONLY
        for (r in 0 until weekRows) {
            val rowView = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    if (isCompact) 0 else dp(context, 40),
                    if (isCompact) 1f else 0f
                )
            }
            for (c in 0 until 7) {
                val idx = r * 7 + c
                val dayNum = idx - firstOffset + 1
                val isToday = dayNum == today
                val tv = TextView(context).apply {
                    text = if (dayNum in 1..daysInMonth) dayNum.toString() else ""
                    typeface = if (isToday) monoBoldTf else monoTf
                    fontFeatureSettings = "tnum"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, daySp)
                    setTextColor(if (isToday) Ds.contrastInkFor(palette.accent) else palette.inkSecondary)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    includeFontPadding = false
                    if (isToday) {
                        setBackgroundColor(palette.accent)
                    } else {
                        applyAdaptiveShadow(appearance, palette)
                    }
                }
                rowView.addView(
                    tv,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        setMargins(dp(context, 1), dp(context, 1), dp(context, 1), dp(context, 1))
                    }
                )
            }
            table.addView(rowView)
        }

        outer.addView(
            table,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (isCompact) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL
            )
        )

        if (!isPreview) {
            outer.isClickable = true
            outer.isLongClickable = true
            outer.setOnClickListener {
                Haptics.tick(it)
                onTap()
            }
            outer.setOnLongClickListener(onLongPress)
        }
        return outer
    }

    /**
     * Screen Time widget backed by Android UsageStatsManager.
     * - Compact (MINI/BOARD): today's total + 3-segment bar + top apps.
     * - Fullscreen: 7-day sharp 0dp vertical bar chart + top 8 apps breakdown (no Pomodoro).
     */
    fun buildScreenTime(
        context: Context,
        item: WidgetItem,
        isCompact: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette,
        usageRepo: UsageStatsRepository?,
        scope: CoroutineScope,
        safeTopPx: Int,
        safeBottomPx: Int,
        onTapCompact: () -> Unit,
        onLaunchApp: (String) -> Unit,
        onLongPress: (View) -> Boolean
    ): View {
        val scale = item.scale.coerceIn(0.65f, 1.85f)
        val previewSnap = ScreenTimeSnapshot(
            totalTodayMs = (3 * 60 + 42) * 60_000L,
            topApps = listOf(
                dev.qualbyy.drdlauncher.data.AppUsageItem("org.telegram.messenger", "Telegram", 78 * 60_000L),
                dev.qualbyy.drdlauncher.data.AppUsageItem("com.android.chrome", "Chrome", 54 * 60_000L),
                dev.qualbyy.drdlauncher.data.AppUsageItem("com.google.android.youtube", "YouTube", 38 * 60_000L),
                dev.qualbyy.drdlauncher.data.AppUsageItem("com.spotify.music", "Spotify", 26 * 60_000L)
            ),
            last7Days = listOf(
                dev.qualbyy.drdlauncher.data.DayUsageSummary("ПН", 190 * 60_000L, false),
                dev.qualbyy.drdlauncher.data.DayUsageSummary("ВТ", 260 * 60_000L, false),
                dev.qualbyy.drdlauncher.data.DayUsageSummary("СР", 222 * 60_000L, false),
                dev.qualbyy.drdlauncher.data.DayUsageSummary("ЧТ", 145 * 60_000L, false),
                dev.qualbyy.drdlauncher.data.DayUsageSummary("ПТ", 285 * 60_000L, false),
                dev.qualbyy.drdlauncher.data.DayUsageSummary("СБ", 175 * 60_000L, false),
                dev.qualbyy.drdlauncher.data.DayUsageSummary("ВС", 222 * 60_000L, true)
            ),
            computedAtMs = System.currentTimeMillis()
        )

        if (!isCompact) {
            return buildScreenTimeFullscreen(
                context = context,
                isPreview = isPreview,
                appearance = appearance,
                palette = palette,
                usageRepo = usageRepo,
                previewSnap = previewSnap,
                scope = scope,
                safeTopPx = safeTopPx,
                safeBottomPx = safeBottomPx,
                onLaunchApp = onLaunchApp,
                onLongPress = onLongPress
            )
        }

        val outer = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
            Ds.applySurface(this, appearance.surfaceStyle, palette, Ds.RADIUS_CARD_DP)
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = if (appearance.surfaceStyle == SurfaceStyle.BORDERLESS || item.effectiveCols == 1) dp(context, 6) else dp(context, 12)
            setPadding(pad, pad, pad, pad)
        }
        outer.addView(
            content,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL)
        )

        val kickerTv = TextView(context).apply {
            text = L10n.screenTimeKicker.uppercase(L10n.locale())
            Ds.applyMicro(this, appearance, palette.inkMuted)
            textSize = 9.5f * scale.coerceIn(0.8f, 1.3f)
            applyAdaptiveShadow(appearance, palette)
        }
        val metricTv = TextView(context).apply {
            Ds.applyMetric(this, appearance, palette.inkPrimary, 22f * scale)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(context, 2), 0, 0)
            applyAdaptiveShadow(appearance, palette)
        }
        val barRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(palette.hairline)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 3)).apply {
                topMargin = dp(context, 6)
                bottomMargin = dp(context, 6)
            }
        }
        val appsBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        content.addView(kickerTv)
        content.addView(metricTv)
        content.addView(barRow)
        content.addView(appsBox)

        fun bindCompact(snap: ScreenTimeSnapshot?) {
            appsBox.removeAllViews()
            barRow.removeAllViews()
            if (snap == null) {
                metricTv.text = L10n.usageAccessTitle
                metricTv.textSize = 14f * scale.coerceIn(0.8f, 1.2f)
                barRow.visibility = View.GONE
                appsBox.addView(TextView(context).apply {
                    text = L10n.usageAccessHint
                    Ds.applyBody(this, appearance, palette.inkSecondary, 11f)
                    maxLines = 2
                    applyAdaptiveShadow(appearance, palette)
                })
                return
            }
            barRow.visibility = View.VISIBLE
            metricTv.text = UsageStatsRepository.formatDuration(snap.totalTodayMs)
            val total = snap.totalTodayMs.coerceAtLeast(1L).toFloat()
            val segColors = intArrayOf(palette.accent, palette.inkSecondary, palette.inkMuted)
            snap.topApps.take(3).forEachIndexed { idx, app ->
                val weight = (app.durationMs / total).coerceIn(0.05f, 1f)
                barRow.addView(View(context).apply {
                    setBackgroundColor(segColors[idx % segColors.size])
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
                        if (idx > 0) marginStart = dp(context, 1)
                    }
                })
            }
            val maxRows = if (item.effectiveRows >= 3) 4 else if (item.effectiveRows >= 2) 2 else 1
            snap.topApps.take(maxRows).forEach { app ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(context, 1), 0, dp(context, 1))
                }
                row.addView(TextView(context).apply {
                    text = app.label
                    Ds.applyBody(this, appearance, palette.inkSecondary, 11f * scale.coerceIn(0.8f, 1.25f))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    applyAdaptiveShadow(appearance, palette)
                })
                row.addView(TextView(context).apply {
                    text = UsageStatsRepository.formatDuration(app.durationMs)
                    typeface = FontManager.mono(context, 400)
                    fontFeatureSettings = "tnum"
                    textSize = 10f * scale.coerceIn(0.8f, 1.25f)
                    setTextColor(palette.inkMuted)
                    setPadding(dp(context, 6), 0, 0, 0)
                    applyAdaptiveShadow(appearance, palette)
                })
                appsBox.addView(row)
            }
            if (snap.topApps.isEmpty()) {
                appsBox.addView(TextView(context).apply {
                    text = L10n.screenTimeEmpty
                    Ds.applyBody(this, appearance, palette.inkMuted, 11f)
                })
            }
        }

        if (isPreview) {
            bindCompact(previewSnap)
            return outer
        }

        fun reload(force: Boolean = false) {
            if (usageRepo == null || !usageRepo.hasUsageAccess()) {
                bindCompact(null)
                return
            }
            scope.launch {
                val snap = withContext(Dispatchers.IO) { usageRepo.loadSnapshot(force) }
                bindCompact(snap)
            }
        }
        reload(false)

        outer.setOnClickListener {
            Haptics.tick(it)
            if (usageRepo != null && !usageRepo.hasUsageAccess()) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            } else {
                onTapCompact()
            }
        }
        outer.setOnLongClickListener(onLongPress)
        return outer
    }

    private fun buildScreenTimeFullscreen(
        context: Context,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette,
        usageRepo: UsageStatsRepository?,
        previewSnap: ScreenTimeSnapshot,
        scope: CoroutineScope,
        safeTopPx: Int,
        safeBottomPx: Int,
        onLaunchApp: (String) -> Unit,
        onLongPress: (View) -> Boolean
    ): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (palette.isLightBackdrop) 0xCCFAF9F6.toInt() else 0xBD09090C.toInt())
            if (isPreview) setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
            else setPadding(dp(context, 24), safeTopPx + dp(context, 18), dp(context, 24), safeBottomPx + dp(context, 20))
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(context).apply {
            text = L10n.screenTime7d.uppercase(L10n.locale())
            Ds.applyKicker(this, appearance, palette.inkMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val refreshBtn = TextView(context).apply {
            text = L10n.calSync
            Ds.applyLabel(this, appearance, palette.inkSecondary)
            minimumHeight = dp(context, Ds.TOUCH_MIN_DP)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 12), 0, 0, 0)
            if (!isPreview) attachSpringPress(0.92f)
        }
        topRow.addView(refreshBtn)
        root.addView(topRow)

        val titleTv = TextView(context).apply {
            text = L10n.kindLabel(dev.qualbyy.drdlauncher.data.WidgetKind.SCREEN_TIME)
            Ds.applyPageTitle(this, appearance, palette.inkPrimary)
        }
        root.addView(titleTv)

        val heroTv = TextView(context).apply {
            Ds.applyDisplay(this, appearance, palette.inkPrimary, if (isPreview) 36f else 54f)
            setPadding(0, dp(context, 6), 0, dp(context, 8))
        }
        root.addView(heroTv)

        val chartRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, if (isPreview) 64 else 110)).apply {
                topMargin = dp(context, 4)
                bottomMargin = dp(context, 14)
            }
        }
        root.addView(chartRow)

        root.addView(View(context).apply {
            setBackgroundColor(palette.hairline)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                bottomMargin = dp(context, 10)
            }
        })

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listBox)
        root.addView(scroll)

        fun bind(snap: ScreenTimeSnapshot?) {
            chartRow.removeAllViews()
            listBox.removeAllViews()
            if (snap == null) {
                heroTv.text = "—"
                val permBtn = TextView(context).apply {
                    text = "${L10n.usageAccessTitle} · ${L10n.usageAccessHint}"
                    Ds.applyBody(this, appearance, palette.accent, 15f)
                    minimumHeight = dp(context, Ds.TOUCH_MIN_DP)
                    gravity = Gravity.CENTER_VERTICAL
                    setOnClickListener {
                        Haptics.tick(it)
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
                listBox.addView(permBtn)
                return
            }

            heroTv.text = UsageStatsRepository.formatDuration(snap.totalTodayMs)
            val maxDayMs = snap.last7Days.maxOfOrNull { it.totalMs }?.coerceAtLeast(60_000L) ?: 60_000L
            val maxBarPx = dp(context, if (isPreview) 40 else 82)
            snap.last7Days.forEachIndexed { idx, d ->
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (idx > 0) marginStart = dp(context, 6)
                    }
                }
                val barH = ((d.totalMs.toFloat() / maxDayMs.toFloat()) * maxBarPx).toInt().coerceAtLeast(dp(context, 3))
                col.addView(View(context).apply {
                    setBackgroundColor(if (d.isToday) palette.accent else palette.hairlineStrong)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barH)
                })
                col.addView(TextView(context).apply {
                    text = d.dayOfWeekShort
                    typeface = FontManager.mono(context, 500)
                    textSize = 9.5f
                    setTextColor(if (d.isToday) palette.inkPrimary else palette.inkMuted)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(context, 5), 0, 0)
                })
                chartRow.addView(col)
            }

            val maxAppMs = snap.topApps.firstOrNull()?.durationMs?.coerceAtLeast(1L) ?: 1L
            snap.topApps.forEachIndexed { idx, app ->
                val itemBox = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dp(context, 8), 0, dp(context, 8))
                    if (!isPreview) {
                        attachTextPress()
                        setOnClickListener {
                            Haptics.tick(it)
                            onLaunchApp(app.packageName)
                        }
                    }
                }
                val rowTop = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                rowTop.addView(TextView(context).apply {
                    text = app.label
                    Ds.applyBody(this, appearance, palette.inkPrimary, 15f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                rowTop.addView(TextView(context).apply {
                    text = UsageStatsRepository.formatDuration(app.durationMs)
                    typeface = FontManager.mono(context, 400)
                    fontFeatureSettings = "tnum"
                    textSize = 13f
                    setTextColor(palette.inkSecondary)
                    setPadding(dp(context, 8), 0, 0, 0)
                })
                itemBox.addView(rowTop)

                val frac = (app.durationMs.toFloat() / maxAppMs.toFloat()).coerceIn(0.03f, 1f)
                val barWrap = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setBackgroundColor(palette.hairline)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 2)).apply {
                        topMargin = dp(context, 6)
                    }
                }
                barWrap.addView(View(context).apply {
                    setBackgroundColor(if (idx == 0) palette.accent else palette.inkSecondary)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, frac)
                })
                if (frac < 0.99f) {
                    barWrap.addView(View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - frac)
                    })
                }
                itemBox.addView(barWrap)
                listBox.addView(itemBox)
            }
            if (snap.topApps.isEmpty()) {
                listBox.addView(TextView(context).apply {
                    text = L10n.screenTimeEmpty
                    Ds.applyBody(this, appearance, palette.inkMuted, 14f)
                    setPadding(0, dp(context, 12), 0, 0)
                })
            }
        }

        if (isPreview) {
            bind(previewSnap)
            return root
        }

        fun load(force: Boolean) {
            if (usageRepo == null || !usageRepo.hasUsageAccess()) {
                bind(null)
                return
            }
            scope.launch {
                val snap = withContext(Dispatchers.IO) { usageRepo.loadSnapshot(force) }
                bind(snap)
            }
        }
        load(false)
        refreshBtn.setOnClickListener {
            Haptics.tick(it)
            load(true)
        }
        root.setOnLongClickListener(onLongPress)
        return root
    }

    /**
     * Interactive tap-to-strikethrough Checklist widget (MINI / BOARD / FULLSCREEN).
     */
    fun buildChecklist(
        context: Context,
        item: WidgetItem,
        isCompact: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette,
        store: LauncherStore,
        safeTopPx: Int,
        safeBottomPx: Int,
        onEditChecklist: (WidgetItem) -> Unit,
        onLongPress: (View) -> Boolean
    ): View {
        val outer = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
            if (isCompact) {
                Ds.applySurface(this, appearance.surfaceStyle, palette, Ds.RADIUS_CARD_DP)
            } else {
                setBackgroundColor(Color.TRANSPARENT)
            }
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (isCompact) {
                val pad = if (appearance.surfaceStyle == SurfaceStyle.BORDERLESS || item.effectiveCols == 1) dp(context, 6) else dp(context, 12)
                setPadding(pad, pad, pad, pad)
            } else {
                if (isPreview) setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
                else setPadding(dp(context, 24), safeTopPx + dp(context, 22), dp(context, 24), safeBottomPx + dp(context, 28))
            }
        }
        outer.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (isCompact) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
                if (isCompact) Gravity.CENTER_VERTICAL else Gravity.TOP
            )
        )

        var currentItem = item
        val defaultPreviewBody = "[x] сдать макет\n[ ] купить плёнку\n[ ] созвон в 19:00"
        val scale = item.scale.coerceIn(0.70f, 1.70f)

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, if (isCompact) 5 else 10))
        }
        val titleTv = TextView(context).apply {
            val lbl = item.title.ifBlank { L10n.checklistKicker }
            text = lbl.uppercase(L10n.locale())
            Ds.applyMicro(this, appearance, palette.inkMuted)
            textSize = (if (isCompact) 9.5f else 11f) * scale.coerceIn(0.8f, 1.3f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            applyAdaptiveShadow(appearance, palette)
        }
        val counterTv = TextView(context).apply {
            typeface = FontManager.mono(context, 500)
            fontFeatureSettings = "tnum"
            textSize = (if (isCompact) 9.5f else 11f) * scale.coerceIn(0.8f, 1.3f)
            setTextColor(palette.inkMuted)
            applyAdaptiveShadow(appearance, palette)
        }
        headerRow.addView(titleTv)
        headerRow.addView(counterTv)
        content.addView(headerRow)

        val rowsBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        content.addView(rowsBox)

        fun renderItems() {
            rowsBox.removeAllViews()
            val rawBody = if (isPreview && currentItem.body.isBlank()) defaultPreviewBody else currentItem.body
            val tasks: List<ChecklistItem> = ChecklistLogic.parse(rawBody)
            val doneCount = tasks.count { it.done }
            counterTv.text = if (tasks.isNotEmpty()) "$doneCount/${tasks.size}" else ""

            if (tasks.isEmpty()) {
                rowsBox.addView(TextView(context).apply {
                    text = L10n.checklistPlaceholder
                    Ds.applyBody(this, appearance, palette.inkMuted, if (isCompact) 12f else 15f)
                    applyAdaptiveShadow(appearance, palette)
                })
                return
            }

            val maxVisible = if (!isCompact) 18 else when {
                item.effectiveRows >= 4 -> 9
                item.effectiveRows >= 3 -> 6
                item.effectiveRows >= 2 -> 4
                else -> 2
            }

            tasks.take(maxVisible).forEachIndexed { idx, task ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(context, if (isCompact) 24 else 42)
                    setPadding(0, dp(context, if (isCompact) 2 else 6), 0, dp(context, if (isCompact) 2 else 6))
                }
                val boxSize = dp(context, if (isCompact) 10 else 14)
                val checkBox = View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(boxSize, boxSize).apply {
                        marginEnd = dp(context, if (isCompact) 8 else 12)
                    }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        if (task.done) {
                            setColor(palette.accent)
                            setStroke(dp(context, 1), palette.accent)
                        } else {
                            setColor(Color.TRANSPARENT)
                            setStroke(dp(context, 1), palette.inkSecondary)
                        }
                    }
                }
                val textTv = TextView(context).apply {
                    text = task.text
                    Ds.applyBody(
                        this,
                        appearance,
                        if (task.done) palette.inkMuted else palette.inkPrimary,
                        (if (isCompact) 12f else 16f) * scale.coerceIn(0.75f, 1.4f)
                    )
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    paintFlags = if (task.done) {
                        paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                    } else {
                        paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                    }
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    applyAdaptiveShadow(appearance, palette)
                }
                row.addView(checkBox)
                row.addView(textTv)

                if (!isPreview) {
                    row.attachSpringPress(0.96f)
                    row.setOnClickListener {
                        Haptics.tick(it)
                        checkBox.animate().scaleX(1.25f).scaleY(1.25f).setDuration(80).withEndAction {
                            checkBox.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                        }.start()
                        val latest = store.getWidgets().firstOrNull { w -> w.id == currentItem.id } ?: currentItem
                        val nextBody = ChecklistLogic.toggleAt(latest.body, idx)
                        currentItem = latest.copy(body = nextBody)
                        store.upsertWidget(currentItem)
                        renderItems()
                    }
                    row.setOnLongClickListener(onLongPress)
                }
                rowsBox.addView(row)
            }
        }

        renderItems()

        if (!isPreview) {
            headerRow.setOnClickListener {
                Haptics.tick(it)
                val latest = store.getWidgets().firstOrNull { w -> w.id == currentItem.id } ?: currentItem
                onEditChecklist(latest)
            }
            outer.setOnClickListener {
                Haptics.tick(it)
                val latest = store.getWidgets().firstOrNull { w -> w.id == currentItem.id } ?: currentItem
                onEditChecklist(latest)
            }
            outer.setOnLongClickListener(onLongPress)
        }
        return outer
    }
}
