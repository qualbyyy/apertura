package dev.qualbyy.drdlauncher.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.CountDownTimer
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.TextViewCompat
import dev.qualbyy.drdlauncher.R
import dev.qualbyy.drdlauncher.data.AiClient
import dev.qualbyy.drdlauncher.data.AperturaNotificationService
import dev.qualbyy.drdlauncher.data.AppEntry
import dev.qualbyy.drdlauncher.data.AppRepository
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.BatteryFillSide
import dev.qualbyy.drdlauncher.data.ChatMessage
import dev.qualbyy.drdlauncher.data.FolderPreviewMode
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.SurfaceStyle
import dev.qualbyy.drdlauncher.data.TimerState
import dev.qualbyy.drdlauncher.data.WeatherRepository
import dev.qualbyy.drdlauncher.data.WeatherSnapshot
import dev.qualbyy.drdlauncher.data.WidgetAlign
import dev.qualbyy.drdlauncher.data.WidgetItem
import dev.qualbyy.drdlauncher.data.WidgetKind
import dev.qualbyy.drdlauncher.data.WidgetPlacement
import dev.qualbyy.drdlauncher.ui.AiProviderIconDrawable
import dev.qualbyy.drdlauncher.ui.AppIconManager
import dev.qualbyy.drdlauncher.ui.Ds
import dev.qualbyy.drdlauncher.ui.Haptics
import dev.qualbyy.drdlauncher.ui.L10n
import dev.qualbyy.drdlauncher.ui.ResolvedPalette
import dev.qualbyy.drdlauncher.ui.WallpaperThemeEngine
import dev.qualbyy.drdlauncher.ui.attachSpringPress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WidgetRenderer(
    private val context: Context,
    private val store: LauncherStore,
    private val appRepo: AppRepository,
    private val aiClient: AiClient,
    private val scope: CoroutineScope,
    private val onEditWidget: (WidgetItem) -> Unit,
    private val onQuickEditNote: (WidgetItem) -> Unit,
    private val onWidgetGenerated: (WidgetItem) -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onOpenAi: () -> Unit = {},
    private val onOpenAppGrid: (WidgetItem) -> Unit = {},
    private val appWidgetHost: AppWidgetHost? = null,
    private val appWidgetManager: AppWidgetManager? = null,
    private val onJsPromptRequest: ((title: String, defaultValue: String, onResult: (String?) -> Unit) -> Unit)? = null,
    private val iconManager: AppIconManager? = null,
    private val weatherRepo: WeatherRepository? = null,
    private val onLongPressCompactWidget: ((WidgetItem) -> Unit)? = null
) {
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    var safeTopPx: Int = dp(40)
    var safeBottomPx: Int = dp(24)

    /** In-memory AI session history so rebuildPages() never wipes the active chat. */
    private val aiChatHistory = mutableListOf<ChatMessage>()
    private var pendingAiPrompt: String? = null

    fun clearAiChatHistory() {
        aiChatHistory.clear()
    }

    fun queueAiPrompt(prompt: String) {
        pendingAiPrompt = prompt.trim().takeIf { it.isNotEmpty() }
    }

    private fun currentConfig(): Pair<AppearanceConfig, ResolvedPalette> {
        val appearance = store.getAppearance()
        val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
        return appearance to palette
    }

    fun buildView(item: WidgetItem, isPreview: Boolean = false): View {
        val (appearance, palette) = currentConfig()
        val isCompact = item.placement == WidgetPlacement.MINI || item.placement == WidgetPlacement.BOARD
        return when (item.kind) {
            WidgetKind.CLOCK -> buildClock(item, isCompact, isPreview, appearance, palette)
            WidgetKind.BATTERY -> buildBattery(item, isCompact, isPreview, appearance, palette)
            WidgetKind.NOTE -> buildNote(item, isCompact, isPreview, appearance, palette)
            WidgetKind.TIMER -> buildTimer(item, isCompact, isPreview, appearance, palette)
            WidgetKind.PHOTO -> buildPhoto(item, isCompact, isPreview, appearance, palette)
            WidgetKind.MEDIA -> buildMedia(item, isCompact, isPreview, appearance, palette)
            WidgetKind.AI_CHAT -> buildAiScreen(item, isCompact, isPreview, appearance, palette)
            WidgetKind.HTML_CUSTOM -> buildHtmlWidget(item, isCompact, isPreview, appearance, palette)
            WidgetKind.SYSTEM_WIDGET -> buildSystemWidget(item, isCompact, isPreview, appearance, palette)
            WidgetKind.APP_GRID -> buildAppGrid(item, isCompact, isPreview, appearance, palette)
            WidgetKind.GOOGLE_SEARCH -> buildGoogleSearch(item, isCompact, isPreview, appearance, palette)
            WidgetKind.WEATHER -> buildWeather(item, isCompact, isPreview, appearance, palette)
        }.also { view ->
            if (!isPreview) {
                if (isCompact) {
                    view.attachSpringPress(0.97f)
                }
                view.setOnLongClickListener {
                    Haptics.longPress(it)
                    if (isCompact && onLongPressCompactWidget != null) {
                        onLongPressCompactWidget.invoke(item)
                    } else {
                        onEditWidget(item)
                    }
                    true
                }
            }
        }
    }

    /** Explicitly destroys nested WebViews to prevent renderer leaks on page/preview rebuilds. */
    fun destroyWebViews(view: View) {
        if (view is WebView) {
            view.stopLoading()
            view.onPause()
            view.removeJavascriptInterface("DRD")
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
            return
        }
        if (view is ViewGroup) {
            for (i in view.childCount - 1 downTo 0) {
                destroyWebViews(view.getChildAt(i))
            }
        }
    }

    private fun TextView.applyAdaptiveShadow(appearance: AppearanceConfig, palette: ResolvedPalette) {
        if (appearance.surfaceStyle == SurfaceStyle.BORDERLESS && !palette.isLightBackdrop) {
            setShadowLayer(8f, 0f, 1.5f, 0x66000000)
        } else {
            setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        }
    }

    private fun alignGravity(align: WidgetAlign): Int = when (align) {
        WidgetAlign.TOP_LEFT -> Gravity.TOP or Gravity.START
        WidgetAlign.TOP_RIGHT -> Gravity.TOP or Gravity.END
        WidgetAlign.CENTER_LEFT -> Gravity.CENTER_VERTICAL or Gravity.START
        WidgetAlign.CENTER -> Gravity.CENTER
        WidgetAlign.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.START
        WidgetAlign.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.END
    }

    private fun horizontalGravity(align: WidgetAlign): Int = when (align) {
        WidgetAlign.TOP_RIGHT, WidgetAlign.BOTTOM_RIGHT -> Gravity.END
        WidgetAlign.CENTER -> Gravity.CENTER_HORIZONTAL
        else -> Gravity.START
    }

    private fun withAlpha(color: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).toInt()
        return (a shl 24) or (color and 0x00FFFFFF)
    }

    private fun launchCustomTapApp(item: WidgetItem): Boolean {
        val pkg = item.tapAppPackage.trim()
        if (pkg.isEmpty()) return false
        return appRepo.launch(pkg)
    }

    private fun cardContainer(
        item: WidgetItem,
        isMini: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): Pair<FrameLayout, LinearLayout> {
        val outer = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
            if (isMini) {
                Ds.applySurface(this, appearance.surfaceStyle, palette, Ds.RADIUS_CARD_DP)
            } else {
                setBackgroundColor(Color.TRANSPARENT)
            }
        }
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = true
            clipToPadding = true
            gravity = horizontalGravity(item.align)
            if (isMini) {
                if (appearance.surfaceStyle == SurfaceStyle.BORDERLESS) {
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                } else {
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                }
            } else {
                if (isPreview) {
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                } else {
                    setPadding(dp(24), safeTopPx + dp(20), dp(24), safeBottomPx + dp(28))
                }
            }
        }
        outer.addView(
            inner,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                alignGravity(item.align)
            )
        )
        return outer to inner
    }

    private fun TextView.fitSingleLineMetric(maxSp: Float) {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        val upper = maxSp.toInt().coerceAtLeast(16)
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
            this,
            12,
            upper,
            1,
            TypedValue.COMPLEX_UNIT_SP
        )
    }

    private fun microLabel(
        text: String,
        align: WidgetAlign,
        appearance: AppearanceConfig,
        palette: ResolvedPalette,
        scale: Float = 1f
    ): TextView = TextView(context).apply {
        this.text = text.uppercase(Locale.getDefault())
        Ds.applyMicro(this, appearance, palette.inkMuted)
        textSize = 10f * scale.coerceIn(0.75f, 1.45f)
        gravity = horizontalGravity(align)
        applyAdaptiveShadow(appearance, palette)
    }

    private fun buildClock(
        item: WidgetItem,
        isMini: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val (root, content) = cardContainer(item, isMini, isPreview, appearance, palette)
        val scale = item.scale.coerceIn(0.50f, 2.20f)
        val hGrav = horizontalGravity(item.align)
        val timeView = TextView(context).apply {
            val baseSp = if (isMini) 30f else if (isPreview) 40f else 62f
            if (isMini) Ds.applyMetric(this, appearance, palette.inkPrimary, baseSp * scale)
            else Ds.applyDisplay(this, appearance, palette.inkPrimary, baseSp * scale)
            gravity = hGrav
            fitSingleLineMetric(baseSp * scale)
            applyAdaptiveShadow(appearance, palette)
        }
        val dateView = TextView(context).apply {
            val baseSp = if (isMini) 12f else 15f
            Ds.applyBody(this, appearance, palette.inkSecondary, baseSp * scale.coerceIn(0.65f, 1.55f))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = hGrav
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            applyAdaptiveShadow(appearance, palette)
        }
        val loc = L10n.locale()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat(if (isMini) "EEE, d MMM" else "EEEE, d MMMM", loc)

        fun updateNow() {
            val now = Date()
            timeView.text = timeFmt.format(now)
            dateView.text = dateFmt.format(now).lowercase(loc)
        }
        updateNow()

        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) = updateNow()
        }
        var registered = false
        val timeFilter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }

        content.addView(timeView)
        content.addView(dateView)
        if (!isPreview) {
            root.setOnClickListener {
                Haptics.tick(it)
                if (!launchCustomTapApp(item)) {
                    runCatching {
                        context.startActivity(
                            Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                updateNow()
                if (!registered) {
                    runCatching {
                        context.registerReceiver(timeReceiver, timeFilter)
                        registered = true
                    }
                }
            }
            override fun onViewDetachedFromWindow(v: View) {
                if (registered) {
                    runCatching { context.unregisterReceiver(timeReceiver) }
                    registered = false
                }
            }
        })
        return root
    }

    private fun buildBattery(
        item: WidgetItem,
        isMini: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val (root, content) = cardContainer(item, isMini, isPreview, appearance, palette)
        val scale = item.scale.coerceIn(0.50f, 2.20f)
        val hGrav = horizontalGravity(item.align)

        // Full-bleed translucent 0dp charge rectangle anchored to chosen side (LEFT / RIGHT / TOP / BOTTOM)
        val isVerticalFill = item.batteryFillSide == BatteryFillSide.TOP || item.batteryFillSide == BatteryFillSide.BOTTOM
        val fillFirst = item.batteryFillSide == BatteryFillSide.LEFT || item.batteryFillSide == BatteryFillSide.TOP
        val bgTrack = LinearLayout(context).apply {
            orientation = if (isVerticalFill) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val bgEmpty = View(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = if (isVerticalFill) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 100f)
            } else {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100f)
            }
        }
        val bgFill = View(context).apply {
            layoutParams = if (isVerticalFill) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0f)
            } else {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f)
            }
        }
        if (fillFirst) {
            bgTrack.addView(bgFill)
            bgTrack.addView(bgEmpty)
        } else {
            bgTrack.addView(bgEmpty)
            bgTrack.addView(bgFill)
        }
        root.addView(bgTrack, 0)

        val pctView = TextView(context).apply {
            val baseSp = if (isMini) 30f else if (isPreview) 40f else 62f
            if (isMini) Ds.applyMetric(this, appearance, palette.inkPrimary, baseSp * scale)
            else Ds.applyDisplay(this, appearance, palette.inkPrimary, baseSp * scale)
            gravity = hGrav
            fitSingleLineMetric(baseSp * scale)
            applyAdaptiveShadow(appearance, palette)
        }
        val stateView = TextView(context).apply {
            val baseSp = if (isMini) 12f else 15f
            Ds.applyBody(this, appearance, palette.inkSecondary, baseSp * scale.coerceIn(0.65f, 1.55f))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = hGrav
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            applyAdaptiveShadow(appearance, palette)
        }

        fun updateFromIntent(intent: Intent?) {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scaleVal = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val pct = (if (level >= 0 && scaleVal > 0) (level * 100) / scaleVal else 0).coerceIn(0, 100)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            pctView.text = "$pct%"
            stateView.text = if (charging) L10n.charging else L10n.battery
            bgFill.setBackgroundColor(
                if (charging) withAlpha(palette.accent, 0.22f) else withAlpha(palette.inkPrimary, 0.14f)
            )
            (bgEmpty.layoutParams as LinearLayout.LayoutParams).weight = (100 - pct).toFloat()
            (bgFill.layoutParams as LinearLayout.LayoutParams).weight = pct.toFloat()
            bgTrack.requestLayout()
        }
        updateFromIntent(context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) = updateFromIntent(intent)
        }
        var registered = false
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                if (!registered) {
                    runCatching {
                        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                        registered = true
                    }
                }
            }
            override fun onViewDetachedFromWindow(v: View) {
                if (registered) {
                    runCatching { context.unregisterReceiver(receiver) }
                    registered = false
                }
            }
        })

        content.addView(pctView)
        content.addView(stateView)
        if (!isPreview && item.tapAppPackage.isNotBlank()) {
            root.setOnClickListener {
                Haptics.tick(it)
                launchCustomTapApp(item)
            }
        }
        return root
    }

    private fun buildNote(
        item: WidgetItem,
        isMini: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val (root, content) = cardContainer(item, isMini, isPreview, appearance, palette)
        val scale = item.scale.coerceIn(0.50f, 2.20f)
        val hGrav = horizontalGravity(item.align)
        content.addView(microLabel(item.title, item.align, appearance, palette, scale))
        content.addView(TextView(context).apply {
            text = item.body.ifBlank { "тапни, чтобы записать мысль" }
            if (isMini) Ds.applyBody(this, appearance, palette.inkPrimary, 13f * scale)
            else Ds.applyTitle(this, appearance, palette.inkPrimary, (if (isPreview) 19f else 24f) * scale)
            maxLines = if (isMini) 4 else if (isPreview) 4 else 12
            ellipsize = TextUtils.TruncateAt.END
            gravity = hGrav
            setPadding(0, dp(6), 0, 0)
            applyAdaptiveShadow(appearance, palette)
        })
        if (!isPreview) {
            root.setOnClickListener {
                Haptics.tick(it)
                if (!launchCustomTapApp(item)) {
                    onQuickEditNote(item)
                }
            }
        }
        return root
    }

    private fun buildTimer(
        item: WidgetItem,
        isMini: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val (root, content) = cardContainer(item, isMini, isPreview, appearance, palette)
        val scale = item.scale.coerceIn(0.50f, 2.20f)
        val hGrav = horizontalGravity(item.align)
        val minutes = item.subtitle.toIntOrNull()?.coerceIn(1, 180) ?: 25
        val totalMs = minutes * 60_000L

        val saved = if (isPreview) TimerState() else store.getTimerState(item.id)
        val nowMs = System.currentTimeMillis()
        var running = saved.isRunning && saved.endTimeMs > nowMs
        var remainingMs = when {
            running -> (saved.endTimeMs - nowMs).coerceAtLeast(1000L)
            saved.pausedRemainingMs in 1000L until totalMs -> saved.pausedRemainingMs
            else -> totalMs
        }
        val finishedWhileAway = saved.isRunning && saved.endTimeMs in 1..nowMs
        if (finishedWhileAway && !isPreview) {
            store.clearTimerState(item.id)
        }
        var timer: CountDownTimer? = null

        fun formatMs(ms: Long): String {
            val sec = ((ms + 999L) / 1000L).toInt().coerceAtLeast(0)
            return "%02d:%02d".format(sec / 60, sec % 60)
        }

        val valueView = TextView(context).apply {
            text = formatMs(remainingMs)
            val baseSp = if (isMini) 30f else if (isPreview) 40f else 62f
            if (isMini) Ds.applyMetric(this, appearance, palette.inkPrimary, baseSp * scale)
            else Ds.applyDisplay(this, appearance, palette.inkPrimary, baseSp * scale)
            gravity = hGrav
            fitSingleLineMetric(baseSp * scale)
            applyAdaptiveShadow(appearance, palette)
        }
        val stateRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or hGrav
        }
        val stateView = TextView(context).apply {
            text = when {
                running -> "фокус"
                finishedWhileAway -> "готово"
                remainingMs < totalMs -> "пауза"
                else -> "старт"
            }
            Ds.applyBody(
                this,
                appearance,
                if (running) palette.accent else palette.inkSecondary,
                (if (isMini) 12f else 15f) * scale.coerceIn(0.65f, 1.55f)
            )
            applyAdaptiveShadow(appearance, palette)
        }
        val resetView = TextView(context).apply {
            text = "· сброс"
            Ds.applyBody(this, appearance, palette.inkMuted, (if (isMini) 12f else 15f) * scale.coerceIn(0.65f, 1.55f))
            setPadding(dp(8), 0, dp(4), 0)
            visibility = if (!running && remainingMs < totalMs) View.VISIBLE else View.GONE
            applyAdaptiveShadow(appearance, palette)
        }
        stateRow.addView(stateView)
        stateRow.addView(resetView)

        fun startCountdown(durationMs: Long) {
            timer?.cancel()
            timer = object : CountDownTimer(durationMs, 1000L) {
                override fun onTick(ms: Long) {
                    remainingMs = ms
                    valueView.text = formatMs(ms)
                }
                override fun onFinish() {
                    running = false
                    remainingMs = totalMs
                    if (!isPreview) store.clearTimerState(item.id)
                    valueView.text = "%02d:00".format(minutes)
                    stateView.text = "готово"
                    stateView.setTextColor(palette.inkSecondary)
                    resetView.visibility = View.GONE
                    Haptics.confirm(root)
                }
            }.start()
        }

        resetView.setOnClickListener {
            Haptics.tick(it)
            timer?.cancel()
            running = false
            remainingMs = totalMs
            if (!isPreview) store.clearTimerState(item.id)
            valueView.text = "%02d:00".format(minutes)
            stateView.text = "старт"
            stateView.setTextColor(palette.inkSecondary)
            resetView.visibility = View.GONE
        }

        if (!isPreview) {
            root.setOnClickListener {
                Haptics.tick(it)
                if (launchCustomTapApp(item)) return@setOnClickListener
                if (running) {
                    timer?.cancel()
                    running = false
                    store.saveTimerState(item.id, TimerState(0L, remainingMs, false))
                    stateView.text = "пауза"
                    stateView.setTextColor(palette.inkSecondary)
                    resetView.visibility = if (remainingMs < totalMs) View.VISIBLE else View.GONE
                } else {
                    running = true
                    val endAt = System.currentTimeMillis() + remainingMs
                    store.saveTimerState(item.id, TimerState(endAt, remainingMs, true))
                    stateView.text = "фокус"
                    stateView.setTextColor(palette.accent)
                    resetView.visibility = View.GONE
                    startCountdown(remainingMs)
                }
            }
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                if (running && !isPreview) {
                    val left = store.getTimerState(item.id).endTimeMs - System.currentTimeMillis()
                    if (left > 500L) {
                        remainingMs = left
                        startCountdown(left)
                    } else {
                        running = false
                        remainingMs = totalMs
                        store.clearTimerState(item.id)
                        valueView.text = "%02d:00".format(minutes)
                        stateView.text = "готово"
                        stateView.setTextColor(palette.inkSecondary)
                    }
                }
            }
            override fun onViewDetachedFromWindow(v: View) { timer?.cancel() }
        })

        content.addView(valueView)
        content.addView(stateRow)
        return root
    }

    private fun decodeDownsampled(path: String, maxDim: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(path, opts)
    }.getOrNull()

    private fun buildPhoto(
        item: WidgetItem,
        isMini: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val frame = FrameLayout(context).apply {
            if (isMini) {
                setBackgroundColor(palette.surfaceBg)
            } else {
                setBackgroundColor(Color.BLACK)
            }
        }

        val file = item.imagePath.takeIf { it.isNotBlank() }?.let(::File)
        if (file != null && file.exists()) {
            val iv = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            frame.addView(
                iv,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            val targetPath = file.absolutePath
            val maxDim = if (isMini) 480 else 1440
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeDownsampled(targetPath, maxDim) }
                if (bmp != null) {
                    iv.setImageBitmap(bmp)
                }
            }
        } else {
            frame.addView(TextView(context).apply {
                text = "тапни — выбери фото"
                Ds.applyLabel(this, appearance, palette.inkMuted, if (isMini) 12f else 15f)
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            if (!isPreview) {
                frame.setOnClickListener {
                    Haptics.tick(it)
                    onEditWidget(item)
                }
            }
        }

        val caption = item.body.ifBlank { if (!isMini) item.title else "" }
        if (caption.isNotBlank()) {
            val scrim = View(context).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.TRANSPARENT, 0x88000000.toInt())
                )
            }
            frame.addView(
                scrim,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(if (isMini) 48 else 120), Gravity.BOTTOM)
            )
            frame.addView(TextView(context).apply {
                text = caption
                Ds.applyLabel(this, appearance, 0xFFF6F6F3.toInt(), if (isMini) 11f else 16f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(
                    dp(if (isMini) 12 else 28),
                    0,
                    dp(if (isMini) 12 else 28),
                    if (isMini) dp(10) else safeBottomPx + dp(24)
                )
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        }
        if (!isPreview && item.tapAppPackage.isNotBlank()) {
            frame.setOnClickListener {
                Haptics.tick(it)
                launchCustomTapApp(item)
            }
        }
        return frame
    }

    private fun buildMedia(
        item: WidgetItem,
        isMini: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val scale = item.scale.coerceIn(0.50f, 2.20f)
        val hGrav = horizontalGravity(item.align)

        val (outer, content) = cardContainer(item, isMini, isPreview, appearance, palette)
        if (isMini) {
            outer.clipChildren = true
        }
        val bgCoverView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        val bgScrimView = View(context).apply {
            setBackgroundColor(0x88000000.toInt())
            visibility = View.GONE
        }
        if (isMini) {
            outer.addView(
                bgCoverView,
                0,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            outer.addView(
                bgScrimView,
                1,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
        }

        // Fullscreen square editorial album art (0dp)
        val fullCoverSize = dp(if (isPreview) (54 * scale).toInt().coerceIn(32, 92) else (152 * scale).toInt().coerceIn(84, 280))
        val fullCoverView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(fullCoverSize, fullCoverSize).apply {
                bottomMargin = dp(if (isPreview) 6 else 18)
                gravity = hGrav
            }
        }
        if (!isMini) {
            content.addView(fullCoverView)
        }

        val titleView = TextView(context).apply {
            val baseSp = if (isMini) 15f else if (isPreview) 20f else 28f
            Ds.applyTitle(this, appearance, palette.inkPrimary, baseSp * scale)
            maxLines = if (isMini) 1 else 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = hGrav
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(0, if (isMini) 0 else dp(if (isPreview) 4 else 10), 0, 0)
            applyAdaptiveShadow(appearance, palette)
        }
        val artistView = TextView(context).apply {
            val baseSp = if (isMini) 11.5f else if (isPreview) 13f else 16f
            Ds.applyBody(this, appearance, palette.inkSecondary, baseSp * scale.coerceIn(0.65f, 1.55f))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = hGrav
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(0, dp(2), 0, dp(if (isMini) 4 else if (isPreview) 8 else 22))
            applyAdaptiveShadow(appearance, palette)
        }
        content.addView(titleView)
        content.addView(artistView)

        val controlsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or hGrav
        }
        fun ctrlBtn(label: String, isLast: Boolean = false, action: () -> Unit): TextView = TextView(context).apply {
            text = label
            Ds.applyLabel(
                this,
                appearance,
                palette.inkPrimary,
                (if (isMini) 15f else if (isPreview) 17f else 22f) * scale.coerceIn(0.70f, 1.60f)
            )
            minimumWidth = dp(if (isMini) 44 else 48)
            minimumHeight = dp(if (isMini) 44 else 48)
            gravity = Gravity.CENTER_VERTICAL or hGrav
            setPadding(0, 0, if (isLast) 0 else dp(if (isMini) 10 else 20), 0)
            applyAdaptiveShadow(appearance, palette)
            if (!isPreview) {
                setOnClickListener {
                    Haptics.tick(it)
                    action()
                }
            }
        }

        val prevBtn = ctrlBtn("←") { AperturaNotificationService.skipPrevious() }
        val playBtn = ctrlBtn("▶") { AperturaNotificationService.playPause() }
        val nextBtn = ctrlBtn("→", isLast = true) { AperturaNotificationService.skipNext() }
        controlsRow.addView(prevBtn)
        controlsRow.addView(playBtn)
        controlsRow.addView(nextBtn)
        content.addView(controlsRow)

        fun applyInkOverCover(hasMiniCover: Boolean) {
            val primaryInk = if (hasMiniCover) 0xFFF6F6F3.toInt() else palette.inkPrimary
            val secondaryInk = if (hasMiniCover) 0xCCF6F6F3.toInt() else palette.inkSecondary
            titleView.setTextColor(primaryInk)
            artistView.setTextColor(secondaryInk)
            prevBtn.setTextColor(primaryInk)
            nextBtn.setTextColor(primaryInk)
        }

        fun openMediaTarget(v: View) {
            Haptics.tick(v)
            if (item.tapAppPackage.isNotBlank() && launchCustomTapApp(item)) return
            val activePkg = AperturaNotificationService.mediaState.packageName
            if (activePkg.isNotBlank() && appRepo.launch(activePkg)) return
            AperturaNotificationService.openActiveMediaApp(context)
        }

        fun bindDefaultTap() {
            if (isPreview) return
            outer.setOnClickListener { openMediaTarget(it) }
            titleView.setOnClickListener { openMediaTarget(it) }
            artistView.setOnClickListener { openMediaTarget(it) }
        }

        fun renderMedia() {
            val enabled = AperturaNotificationService.isEnabled(context)
            val m = AperturaNotificationService.mediaState
            val coverBmp = if (item.showCover) m.albumArt else null

            if (isMini) {
                val showBg = coverBmp != null && !isPreview
                bgCoverView.visibility = if (showBg) View.VISIBLE else View.GONE
                bgScrimView.visibility = if (showBg) View.VISIBLE else View.GONE
                if (showBg) {
                    bgCoverView.setImageBitmap(coverBmp)
                    outer.setBackgroundColor(Color.TRANSPARENT)
                } else {
                    Ds.applySurface(outer, appearance.surfaceStyle, palette, Ds.RADIUS_CARD_DP)
                }
                applyInkOverCover(showBg)
            } else {
                if (coverBmp != null && !isPreview) {
                    fullCoverView.setImageBitmap(coverBmp)
                    fullCoverView.visibility = View.VISIBLE
                } else if (isPreview && item.showCover) {
                    fullCoverView.setImageDrawable(null)
                    fullCoverView.setBackgroundColor(palette.surfaceBg)
                    fullCoverView.visibility = View.VISIBLE
                } else {
                    fullCoverView.visibility = View.GONE
                }
            }

            when {
                isPreview -> {
                    titleView.text = "Midnight City"
                    artistView.text = "M83"
                    playBtn.text = "❚❚"
                    playBtn.setTextColor(palette.accent)
                    controlsRow.visibility = View.VISIBLE
                }
                !enabled -> {
                    titleView.text = L10n.mediaAccessTitle
                    artistView.text = L10n.mediaAccessHint
                    controlsRow.visibility = View.GONE
                    outer.setOnClickListener {
                        Haptics.tick(it)
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
                !m.hasSession -> {
                    titleView.text = L10n.mediaSilence
                    artistView.text = L10n.mediaHint
                    playBtn.text = "▶"
                    playBtn.setTextColor(palette.inkPrimary)
                    controlsRow.visibility = View.VISIBLE
                    bindDefaultTap()
                }
                else -> {
                    titleView.text = m.title.ifBlank { "без названия" }
                    artistView.text = m.artist.ifBlank { m.packageName.substringAfterLast('.') }
                    playBtn.text = if (m.isPlaying) "❚❚" else "▶"
                    val basePlayInk = if (isMini && coverBmp != null) 0xFFF6F6F3.toInt() else palette.inkPrimary
                    playBtn.setTextColor(if (m.isPlaying) palette.accent else basePlayInk)
                    controlsRow.visibility = View.VISIBLE
                    bindDefaultTap()
                }
            }
        }

        renderMedia()
        if (!isPreview) {
            val listener = { renderMedia() }
            outer.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    AperturaNotificationService.addListener(listener)
                    renderMedia()
                }
                override fun onViewDetachedFromWindow(v: View) {
                    AperturaNotificationService.removeListener(listener)
                }
            })
        }
        return outer
    }

    private fun buildAiScreen(
        item: WidgetItem,
        isMini: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val aiCfg = store.getAiConfig()
        if (isMini) {
            val scale = item.scale.coerceIn(0.50f, 2.20f)
            val hGrav = horizontalGravity(item.align)
            val (root, content) = cardContainer(item, true, isPreview, appearance, palette)
            val titleRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or hGrav
                setPadding(0, dp(2), 0, dp(2))
            }
            val iconSize = dp((24 * scale).toInt().coerceIn(16, 48))
            val iconView = AiProviderIconDrawable.createView(context, aiCfg, palette.accent, iconSize).apply {
                layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply { marginEnd = dp(8) }
            }
            titleRow.addView(iconView)
            titleRow.addView(TextView(context).apply {
                text = "ai"
                Ds.applyMetric(this, appearance, palette.inkPrimary, 26f * scale)
                applyAdaptiveShadow(appearance, palette)
            })
            content.addView(titleRow)
            content.addView(TextView(context).apply {
                text = aiCfg.model.substringAfterLast('/').lowercase(Locale.getDefault())
                Ds.applyBody(this, appearance, palette.inkSecondary, 11f * scale.coerceIn(0.75f, 1.4f))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = hGrav
                applyAdaptiveShadow(appearance, palette)
            })
            if (!isPreview) {
                root.setOnClickListener {
                    Haptics.tick(it)
                    if (!launchCustomTapApp(item)) {
                        onOpenAi()
                    }
                }
            }
            return root
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            defaultFocusHighlightEnabled = false
            setBackgroundColor(if (palette.isLightBackdrop) 0xCCFAF9F6.toInt() else 0xB309090C.toInt())
            if (isPreview) {
                setPadding(dp(16), dp(12), dp(16), dp(12))
            } else {
                setPadding(dp(24), safeTopPx + dp(18), dp(24), safeBottomPx + dp(20))
            }
        }
        if (!isPreview) {
            ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
                val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
                v.setPadding(
                    dp(24),
                    safeTopPx + dp(18),
                    dp(24),
                    maxOf(safeBottomPx, ime.bottom) + dp(16)
                )
                insets
            }
        }

        val initialGreeting = if (aiCfg.apiKey.isBlank()) {
            "укажи свой api-ключ (openrouter, openai, gemini, ollama) через «настройки» сверху.\n\nздесь можно общаться с моделью с сохранением контекста или сгенерировать новый виджет в стиле Apertura."
        } else {
            "спроси что угодно — или опиши виджет, который хочешь добавить на экран. тап по ответу копирует текст."
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val headerIcon = AiProviderIconDrawable.createView(context, aiCfg, palette.accent, dp(20)).apply {
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) }
        }
        header.addView(headerIcon)
        header.addView(TextView(context).apply {
            text = "ai · ${aiCfg.model.substringAfterLast('/').lowercase(Locale.getDefault())}"
            Ds.applyMicro(this, appearance, palette.inkSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val clearBtn = TextView(context).apply {
            text = "очистить"
            Ds.applyLabel(this, appearance, palette.inkMuted)
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
        }
        header.addView(clearBtn)
        header.addView(TextView(context).apply {
            text = "настройки"
            Ds.applyLabel(this, appearance, palette.inkPrimary)
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
            setOnClickListener {
                Haptics.tick(this)
                onOpenSettings()
            }
        })
        root.addView(header)

        val chatTouchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        val scroll = object : ScrollView(context) {
            private var downX = 0f
            private var downY = 0f

            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                val canScroll = canScrollVertically(1) || canScrollVertically(-1)
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = ev.x
                        downY = ev.y
                        if (canScroll) {
                            parent?.requestDisallowInterceptTouchEvent(true)
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = kotlin.math.abs(ev.x - downX)
                        val dy = ev.y - downY
                        val absDy = kotlin.math.abs(dy)
                        if (dx > chatTouchSlop && dx > absDy * 1.2f) {
                            parent?.requestDisallowInterceptTouchEvent(false)
                        } else if (absDy > chatTouchSlop && canScroll) {
                            val dir = if (dy < 0f) 1 else -1
                            parent?.requestDisallowInterceptTouchEvent(canScrollVertically(dir))
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                .apply { topMargin = dp(12); bottomMargin = dp(12) }
        }
        val messagesBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(messagesBox)
        root.addView(scroll)

        var animateLastReply = false
        var typingJob: kotlinx.coroutines.Job? = null
        fun renderMessages(thinking: Boolean = false) {
            typingJob?.cancel()
            messagesBox.removeAllViews()
            if (aiChatHistory.isEmpty() && !thinking) {
                messagesBox.addView(TextView(context).apply {
                    text = initialGreeting
                    Ds.applyBody(this, appearance, palette.inkSecondary, 15f)
                })
                return
            }
            val lastIdx = aiChatHistory.lastIndex
            aiChatHistory.forEachIndexed { idx, msg ->
                val isUser = msg.role == "user"
                val shouldAnimate = animateLastReply && !isUser && idx == lastIdx
                val tv = TextView(context).apply {
                    text = if (isUser) "→ ${msg.content}" else if (shouldAnimate) "" else msg.content
                    Ds.applyBody(
                        this,
                        appearance,
                        if (isUser) palette.inkSecondary else palette.inkPrimary,
                        if (isUser) 14f else 15.5f
                    )
                    setPadding(0, dp(if (isUser) 14 else 4), 0, dp(if (isUser) 2 else 8))
                    if (!isUser) {
                        setOnClickListener {
                            Haptics.tick(it)
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("Apertura AI", msg.content))
                            Toast.makeText(context, L10n.copied, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                messagesBox.addView(tv)
                if (shouldAnimate) {
                    animateLastReply = false
                    val full = msg.content
                    typingJob = scope.launch(Dispatchers.Main) {
                        val step = when {
                            full.length > 400 -> 6
                            full.length > 160 -> 3
                            else -> 2
                        }
                        var pos = 0
                        while (pos < full.length) {
                            pos = (pos + step).coerceAtMost(full.length)
                            tv.text = full.substring(0, pos)
                            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                            delay(14L)
                        }
                    }
                }
            }
            if (thinking) {
                messagesBox.addView(TextView(context).apply {
                    text = "..."
                    Ds.applyBody(this, appearance, palette.accent, 15f)
                    setPadding(0, dp(4), 0, dp(8))
                })
            }
            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        }
        renderMessages()

        clearBtn.setOnClickListener {
            Haptics.tick(it)
            aiChatHistory.clear()
            renderMessages()
        }

        val input = EditText(context).apply {
            hint = "запрос к ai или идея виджета..."
            Ds.applyBody(this, appearance, palette.inkPrimary, 15f)
            setHintTextColor(palette.inkMuted)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            defaultFocusHighlightEnabled = false
            imeOptions = imeOptions or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(if (palette.isLightBackdrop) 0x18000000 else 0x1AFFFFFF)
                setStroke(dp(1) + 1, palette.hairlineStrong)
            }
            setPadding(dp(14), dp(12), dp(14), dp(12))
            maxLines = 4
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        root.addView(input)

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        val genBtn = TextView(context).apply {
            text = "создать виджет"
            Ds.applyLabel(this, appearance, palette.inkSecondary, 13f)
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(16), 0)
        }

        val sendBtn = TextView(context).apply {
            text = "отправить"
            Ds.applyLabel(this, appearance, palette.inkPrimary, 13f)
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }

        var busy = false
        fun setBusy(state: Boolean) {
            busy = state
            sendBtn.isEnabled = !state
            genBtn.isEnabled = !state
            sendBtn.alpha = if (state) 0.4f else 1f
            genBtn.alpha = if (state) 0.4f else 1f
        }

        fun submitChatPrompt(prompt: String) {
            if (busy || prompt.isEmpty()) return
            setBusy(true)
            aiChatHistory.add(ChatMessage("user", prompt))
            renderMessages(thinking = true)
            scope.launch(Dispatchers.Main) {
                val cfg = withContext(Dispatchers.IO) { store.getAiConfig() }
                val res = aiClient.chat(cfg, aiChatHistory.takeLast(12))
                val reply = res.getOrElse { it.message ?: L10n.aiNoNetwork }
                aiChatHistory.add(ChatMessage("assistant", reply))
                if (aiChatHistory.size > 40) {
                    aiChatHistory.subList(0, aiChatHistory.size - 40).clear()
                }
                setBusy(false)
                animateLastReply = true
                renderMessages()
            }
        }

        sendBtn.setOnClickListener {
            val prompt = input.text.toString().trim()
            if (prompt.isEmpty() || busy) return@setOnClickListener
            Haptics.confirm(it)
            input.setText("")
            submitChatPrompt(prompt)
        }

        genBtn.setOnClickListener {
            if (busy) return@setOnClickListener
            val prompt = input.text.toString().trim()
            if (prompt.isEmpty()) {
                Toast.makeText(context, "опиши виджет в поле выше", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Haptics.confirm(it)
            input.setText("")
            setBusy(true)
            aiChatHistory.add(ChatMessage("user", "виджет: $prompt"))
            renderMessages(thinking = true)
            scope.launch(Dispatchers.Main) {
                val (cfg, apps) = withContext(Dispatchers.IO) {
                    store.getAiConfig() to appRepo.loadApps()
                }
                val res = aiClient.generateWidgetHtml(
                    cfg,
                    prompt,
                    WidgetPlacement.FULLSCREEN,
                    appearance,
                    installedApps = apps
                )
                setBusy(false)
                res.onSuccess { html ->
                    val created = WidgetItem(
                        title = prompt.take(24),
                        placement = WidgetPlacement.FULLSCREEN,
                        kind = WidgetKind.HTML_CUSTOM,
                        htmlCode = html
                    )
                    store.upsertWidget(created)
                    Haptics.confirm(root)
                    aiChatHistory.add(ChatMessage("assistant", "✓ «${created.title}»"))
                    renderMessages()
                    Toast.makeText(context, L10n.aiWidgetReady, Toast.LENGTH_LONG).show()
                    onWidgetGenerated(created)
                }.onFailure { err ->
                    aiChatHistory.add(ChatMessage("assistant", err.message ?: L10n.aiNoNetwork))
                    renderMessages()
                }
            }
        }

        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                val queued = pendingAiPrompt
                if (queued != null) {
                    pendingAiPrompt = null
                    submitChatPrompt(queued)
                }
            }
            override fun onViewDetachedFromWindow(v: View) {}
        })

        actions.addView(genBtn)
        actions.addView(sendBtn)
        root.addView(actions)
        return root
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildHtmlWidget(
        item: WidgetItem,
        isMini: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val wrapper = FrameLayout(context).apply {
            if (isMini) {
                Ds.applySurface(this, appearance.surfaceStyle, palette, 0)
            } else {
                setBackgroundColor(Color.TRANSPARENT)
            }
        }

        // Convert physical px insets into CSS px (dp) for initial-scale=1 WebView viewport
        val cssSafeTop = if (isMini || isPreview) 0 else (safeTopPx / density).toInt()
        val cssSafeBottom = if (isMini || isPreview) 0 else (safeBottomPx / density).toInt()

        val injectedHtml = WidgetDesignBridge.injectDesignTokens(
            rawHtml = item.htmlCode.ifBlank { WidgetTemplates.SWISS_CLOCK },
            palette = palette,
            appearance = appearance,
            safeTopPx = cssSafeTop,
            safeBottomPx = cssSafeBottom
        )

        var webViewRef: WebView? = null
        val webView = WebView(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                cacheMode = WebSettings.LOAD_NO_CACHE
                allowFileAccess = false
                allowContentAccess = false
                setSupportZoom(false)
            }
            webChromeClient = object : WebChromeClient() {
                override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    result?.confirm()
                    return true
                }

                override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    result?.confirm()
                    return true
                }

                override fun onJsPrompt(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    defaultValue: String?,
                    result: JsPromptResult?
                ): Boolean {
                    val handler = onJsPromptRequest
                    if (handler != null && result != null) {
                        handler(message ?: "ввод", defaultValue ?: "") { value ->
                            if (value != null) result.confirm(value) else result.cancel()
                        }
                        return true
                    }
                    result?.cancel()
                    return true
                }
            }
            webViewClient = WidgetDesignBridge.createAssetInterceptor(context, appearance)
            val bridge = DrdJsBridge(context, item.id, store, appRepo, aiClient, scope) { webViewRef }
            addJavascriptInterface(bridge, "DRD")
            if (!isPreview) {
                setOnLongClickListener {
                    Haptics.longPress(it)
                    onEditWidget(item)
                    true
                }
                if (item.tapAppPackage.isNotBlank()) {
                    val tapDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
                        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                            Haptics.tick(this@apply)
                            launchCustomTapApp(item)
                            return true
                        }
                    })
                    setOnTouchListener { _, ev ->
                        tapDetector.onTouchEvent(ev)
                        false
                    }
                }
            }
            loadDataWithBaseURL(
                "https://drd.local/",
                injectedHtml,
                "text/html",
                "UTF-8",
                null
            )
        }
        webViewRef = webView

        wrapper.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { webView.onResume() }
            override fun onViewDetachedFromWindow(v: View) { webView.onPause() }
        })

        wrapper.addView(
            webView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        return wrapper
    }

    @Suppress("DEPRECATION")
    private fun buildSystemWidget(
        item: WidgetItem,
        isCompact: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val frame = FrameLayout(context).apply {
            if (isCompact) {
                Ds.applySurface(this, appearance.surfaceStyle, palette, Ds.RADIUS_CARD_DP)
            } else {
                setBackgroundColor(Color.TRANSPARENT)
                if (!isPreview) {
                    setPadding(dp(16), safeTopPx + dp(12), dp(16), safeBottomPx + dp(20))
                }
            }
        }

        val host = appWidgetHost
        val mgr = appWidgetManager
        val info = if (!isPreview && host != null && mgr != null && item.appWidgetId >= 0) {
            runCatching { mgr.getAppWidgetInfo(item.appWidgetId) }.getOrNull()
        } else null

        if (info != null && host != null) {
            val hostView = runCatching {
                host.createView(context.applicationContext, item.appWidgetId, info).apply {
                    setAppWidget(item.appWidgetId, info)
                }
            }.getOrNull()
            if (hostView != null) {
                frame.addView(
                    hostView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                frame.post {
                    val wDp = ((frame.width - frame.paddingLeft - frame.paddingRight) / density).toInt().coerceAtLeast(60)
                    val hDp = ((frame.height - frame.paddingTop - frame.paddingBottom) / density).toInt().coerceAtLeast(60)
                    runCatching { hostView.updateAppWidgetSize(null, wDp, hDp, wDp, hDp) }
                }
                return frame
            }
        }

        frame.addView(TextView(context).apply {
            text = if (item.appWidgetId >= 0) item.title.ifBlank { "системный виджет" } else "тапни — выбери системный виджет"
            Ds.applyLabel(this, appearance, palette.inkMuted, if (isCompact) 12f else 15f)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (!isPreview) {
            frame.setOnClickListener {
                Haptics.tick(it)
                onEditWidget(item)
            }
        }
        return frame
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildAppGrid(
        item: WidgetItem,
        isCompact: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val scale = item.scale.coerceIn(0.50f, 2.20f)
        val hGrav = horizontalGravity(item.align)
        val keys = item.body.split(",").map { it.trim() }.filter { it.isNotBlank() }
            .ifEmpty { store.getPinnedPackages() }
        val aliases = store.getAppAliases()
        val cached = store.getPinnedLabelCache()
        val shortcuts = store.getPinnedShortcuts()
        val iconTint = if (appearance.appIconUseAccent) palette.accent else palette.inkPrimary

        val resolvedEntries: List<AppEntry> = keys.map { rawKey ->
            if (rawKey.startsWith("shortcut:")) {
                val sc = shortcuts.firstOrNull { it.key == rawKey }
                AppEntry(
                    label = sc?.label ?: rawKey.substringAfterLast(':'),
                    packageName = sc?.packageName ?: "",
                    activityName = "",
                    userSerial = sc?.userSerial ?: 0L,
                    isWorkProfile = (sc?.userSerial ?: 0L) != 0L,
                    shortcutId = sc?.id ?: ""
                )
            } else {
                val (pkg, serial) = AppEntry.parseKey(rawKey)
                val label = aliases[rawKey]
                    ?: aliases[pkg]
                    ?: cached[rawKey]
                    ?: cached[pkg]
                    ?: appRepo.resolveLabel(pkg, serial)
                    ?: pkg.substringAfterLast('.')
                AppEntry(
                    label = label,
                    packageName = pkg,
                    activityName = "",
                    userSerial = serial,
                    isWorkProfile = serial != 0L
                )
            }
        }

        val root = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
            if (isCompact) {
                Ds.applySurface(this, appearance.surfaceStyle, palette, Ds.RADIUS_CARD_DP)
            } else {
                setBackgroundColor(Color.TRANSPARENT)
            }
        }

        fun openFolderOrEdit(v: View) {
            Haptics.tick(v)
            if (resolvedEntries.isEmpty()) onEditWidget(item) else onOpenAppGrid(item)
        }

        // Compact header-only expandable folder mode (ideal for 1x1..2x2 tiles)
        if (isCompact && item.folderExpandable && item.folderPreviewMode == FolderPreviewMode.COMPACT_HEADER) {
            val inner = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = hGrav
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            inner.addView(TextView(context).apply {
                text = item.title.trim().ifBlank { "папка" }
                Ds.applyTitle(this, appearance, palette.inkPrimary, 17f * scale.coerceIn(0.75f, 1.5f))
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                gravity = hGrav
                applyAdaptiveShadow(appearance, palette)
            })
            inner.addView(TextView(context).apply {
                text = "/${resolvedEntries.size}  ↗"
                Ds.applyMicro(this, appearance, palette.inkMuted)
                textSize = 11f * scale.coerceIn(0.75f, 1.4f)
                gravity = hGrav
                setPadding(0, dp(4), 0, 0)
                applyAdaptiveShadow(appearance, palette)
            })
            root.addView(
                inner,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    alignGravity(item.align)
                )
            )
            if (!isPreview) {
                root.setOnClickListener { openFolderOrEdit(it) }
            }
            return root
        }

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = hGrav
            if (isCompact) {
                setPadding(dp(12), dp(10), dp(12), dp(10))
            } else if (isPreview) {
                setPadding(dp(16), dp(12), dp(16), dp(12))
            } else {
                setPadding(dp(24), safeTopPx + dp(20), dp(24), safeBottomPx + dp(28))
            }
            if (!isPreview) {
                setOnClickListener { openFolderOrEdit(it) }
                setOnLongClickListener {
                    Haptics.longPress(it)
                    onEditWidget(item)
                    true
                }
            }
        }

        val folderTitle = item.title.trim().ifBlank { "папка" }
        col.addView(TextView(context).apply {
            text = if (isCompact && item.folderExpandable) "$folderTitle  /${resolvedEntries.size}  ↗" else "$folderTitle  /${resolvedEntries.size}"
            Ds.applyMicro(this, appearance, palette.inkMuted)
            textSize = (if (isCompact) 10.5f else 12f) * scale.coerceIn(0.75f, 1.4f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL or hGrav
            setPadding(0, 0, 0, dp(if (isCompact) 6 else 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            applyAdaptiveShadow(appearance, palette)
            if (!isPreview) {
                setOnClickListener { openFolderOrEdit(it) }
                setOnLongClickListener {
                    Haptics.longPress(it)
                    onEditWidget(item)
                    true
                }
            }
        })

        if (resolvedEntries.isEmpty()) {
            col.addView(TextView(context).apply {
                text = "тапни — выбери приложения"
                Ds.applyBody(this, appearance, palette.inkMuted, 14f)
                gravity = hGrav
            })
        } else {
            val cols = if (isCompact) {
                if (item.effectiveCols >= 3) item.folderColumns.coerceIn(1, 3)
                else if (item.effectiveCols == 2) item.folderColumns.coerceIn(1, 2)
                else 1
            } else {
                item.folderColumns.coerceIn(1, 3)
            }
            // In compact expandable mode, show a clean preview count proportional to tile height + "+N" expand row
            val compactMaxVisible = when {
                !isCompact -> resolvedEntries.size
                isPreview -> (cols * 3).coerceAtMost(resolvedEntries.size)
                item.folderExpandable -> (item.effectiveRows * 2 * cols).coerceAtLeast(2)
                else -> resolvedEntries.size
            }
            val shown = resolvedEntries.take(compactMaxVisible)
            val remaining = (resolvedEntries.size - shown.size).coerceAtLeast(0)

            fun makeAppRow(app: AppEntry): TextView = TextView(context).apply {
                text = if (app.isWorkProfile) Ds.withWorkBadge(context, app.label, palette.inkPrimary) else app.label
                Ds.applyAppRow(this, appearance, palette.inkPrimary, isHome = !isCompact)
                textSize = (if (isCompact) 13.5f else appearance.appTextScale.homeSp) * scale.coerceIn(0.75f, 1.45f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL or hGrav
                minHeight = dp(if (isCompact) 30 else Ds.TOUCH_MIN_DP)
                applyAdaptiveShadow(appearance, palette)
                iconManager?.attachIcon(this, app, appearance, iconTint, scope, sizeDp = if (isCompact) 18 else 22)
                if (!isPreview) {
                    setOnClickListener {
                        Haptics.tick(it)
                        if (isCompact && item.folderExpandable && item.effectiveRows <= 1) {
                            onOpenAppGrid(item)
                        } else if (app.shortcutId.isNotBlank()) {
                            appRepo.launchAppKey(app.key, shortcuts)
                        } else {
                            appRepo.launch(app.packageName, app.activityName, app.userSerial)
                        }
                    }
                    setOnLongClickListener {
                        Haptics.longPress(it)
                        onEditWidget(item)
                        true
                    }
                }
            }

            if (cols > 1) {
                val appGrid = GridLayout(context).apply {
                    columnCount = cols
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                shown.forEachIndexed { idx, app ->
                    val tv = makeAppRow(app)
                    val lp = GridLayout.LayoutParams(
                        GridLayout.spec(idx / cols),
                        GridLayout.spec(idx % cols, 1f)
                    ).apply {
                        width = 0
                        height = ViewGroup.LayoutParams.WRAP_CONTENT
                        marginEnd = if (idx % cols < cols - 1) dp(6) else 0
                    }
                    appGrid.addView(tv, lp)
                }
                col.addView(appGrid)
            } else {
                shown.forEach { app ->
                    col.addView(
                        makeAppRow(app).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            )
                        }
                    )
                }
            }

            if (remaining > 0 && !isPreview) {
                col.addView(TextView(context).apply {
                    text = "+$remaining ещё →"
                    Ds.applyMicro(this, appearance, palette.accent)
                    textSize = 11f
                    gravity = Gravity.CENTER_VERTICAL or hGrav
                    setPadding(0, dp(4), 0, dp(2))
                    setOnClickListener { openFolderOrEdit(it) }
                })
            }
        }

        if (!isCompact) {
            val scroll = ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                isFillViewport = true
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            scroll.addView(col)
            root.addView(scroll)
        } else {
            root.addView(
                col,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        return root
    }

    private fun buildGoogleSearch(
        item: WidgetItem,
        isCompact: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val root = FrameLayout(context).apply {
            if (isCompact) {
                Ds.applySurface(this, appearance.surfaceStyle, palette, Ds.RADIUS_CARD_DP)
            } else {
                setBackgroundColor(Color.TRANSPARENT)
                if (!isPreview) {
                    setPadding(dp(24), safeTopPx + dp(20), dp(24), safeBottomPx + dp(28))
                }
            }
        }

        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(if (isCompact) 8 else 12), dp(6), dp(if (isCompact) 4 else 8), dp(6))
            val bottomLine = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.hairlineStrong)
            }
            background = LayerDrawable(arrayOf(bottomLine)).apply {
                setLayerGravity(0, Gravity.BOTTOM)
                setLayerHeight(0, dp(1) + 1)
            }
        }

        fun tintedIcon(resId: Int, tint: Int, sizeDp: Int = 20): ImageView = ImageView(context).apply {
            val d = ContextCompat.getDrawable(context, resId)?.mutate()
            if (d != null) {
                DrawableCompat.setTint(d, tint)
                setImageDrawable(d)
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }

        fun actionIconBtn(resId: Int, contentDesc: String, onTap: () -> Unit): FrameLayout = FrameLayout(context).apply {
            contentDescription = contentDesc
            isClickable = true
            isFocusable = true
            val touchW = dp(if (isCompact) 42 else 48)
            val touchH = dp(if (isCompact) 44 else 48)
            layoutParams = LinearLayout.LayoutParams(touchW, touchH)
            addView(
                tintedIcon(resId, palette.inkPrimary, if (isCompact) 20 else 22),
                FrameLayout.LayoutParams(dp(if (isCompact) 20 else 22), dp(if (isCompact) 20 else 22), Gravity.CENTER)
            )
            if (!isPreview) {
                setOnClickListener {
                    Haptics.tick(it)
                    onTap()
                }
            }
        }

        fun tryStartAny(intents: List<Intent>): Boolean {
            val pm = context.packageManager
            for (intent in intents) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val resolved = runCatching { pm.resolveActivity(intent, 0) }.getOrNull()
                if (resolved != null) {
                    val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                    if (ok) return true
                }
            }
            // Fallback: try direct launch without resolveActivity (in case of deep link / alias)
            for (intent in intents) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                if (ok) return true
            }
            return false
        }

        fun launchGoogleSearch() {
            if (launchCustomTapApp(item)) return
            val pm = context.packageManager
            val candidates = listOfNotNull(
                Intent("android.search.action.GLOBAL_SEARCH").setPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_WEB_SEARCH).setPackage("com.google.android.googlequicksearchbox"),
                pm.getLaunchIntentForPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            )
            tryStartAny(candidates)
        }

        fun launchGoogleAiMode() {
            val pm = context.packageManager
            val candidates = listOfNotNull(
                // Dedicated Gemini app if installed
                pm.getLaunchIntentForPackage("com.google.android.apps.bard"),
                // Google App Gemini / AI Mode activity
                Intent(Intent.ACTION_MAIN).setClassName(
                    "com.google.android.googlequicksearchbox",
                    "com.google.android.apps.search.assistant.surfaces.voice.robin.main.MainActivity"
                ),
                Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://search?udm=50"))
                    .setPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?udm=50"))
                    .setPackage("com.google.android.googlequicksearchbox"),
                pm.getLaunchIntentForPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?udm=50"))
            )
            tryStartAny(candidates)
        }

        fun launchGoogleLens() {
            val pm = context.packageManager
            val candidates = listOfNotNull(
                pm.getLaunchIntentForPackage("com.google.ar.lens"),
                Intent(Intent.ACTION_VIEW, Uri.parse("google://lens"))
                    .setPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_VIEW, Uri.parse("google://lens")),
                Intent("com.google.android.googlequicksearchbox.LENS")
                    .setPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_MAIN).setClassName(
                    "com.google.android.googlequicksearchbox",
                    "com.google.android.apps.search.lens.LensActivity"
                ),
                Intent(Intent.ACTION_MAIN).setClassName(
                    "com.google.android.googlequicksearchbox",
                    "com.google.android.apps.search.lens.LensExportedActivity"
                ),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://lens.google.com/"))
                    .setPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://lens.google.com/"))
            )
            tryStartAny(candidates)
        }

        fun launchGoogleVoice() {
            val voiceSearch = Intent(RecognizerIntent.ACTION_WEB_SEARCH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            }
            val voiceSearchGoogle = Intent(voiceSearch).setPackage("com.google.android.googlequicksearchbox")
            val candidates = listOf(
                Intent(Intent.ACTION_MAIN).setClassName(
                    "com.google.android.googlequicksearchbox",
                    "com.google.android.googlequicksearchbox.VoiceSearchActivity"
                ),
                Intent("android.intent.action.VOICE_ASSIST").setPackage("com.google.android.googlequicksearchbox"),
                Intent(Intent.ACTION_VOICE_COMMAND).setPackage("com.google.android.googlequicksearchbox"),
                voiceSearchGoogle,
                Intent("android.intent.action.VOICE_ASSIST"),
                Intent(Intent.ACTION_VOICE_COMMAND),
                voiceSearch
            )
            tryStartAny(candidates)
        }

        // Left: monochrome Google G logo
        val logoWrap = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(40))
            addView(
                tintedIcon(R.drawable.ic_google_g, palette.inkPrimary, if (isCompact) 19 else 22),
                FrameLayout.LayoutParams(dp(if (isCompact) 19 else 22), dp(if (isCompact) 19 else 22), Gravity.CENTER)
            )
        }
        bar.addView(logoWrap)

        // Center clickable area
        bar.addView(TextView(context).apply {
            text = if (item.effectiveCols >= 3 || !isCompact) item.subtitle.ifBlank { "" } else ""
            Ds.applyBody(this, appearance, palette.inkMuted, 14f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        })

        // Right: AI Mode, Lens, Voice
        bar.addView(actionIconBtn(R.drawable.ic_google_ai_mode, "AI Mode") { launchGoogleAiMode() })
        bar.addView(actionIconBtn(R.drawable.ic_google_lens, "Google Lens") { launchGoogleLens() })
        bar.addView(actionIconBtn(R.drawable.ic_google_mic, "Voice Search") { launchGoogleVoice() })

        if (!isPreview) {
            bar.setOnClickListener {
                Haptics.tick(it)
                launchGoogleSearch()
            }
        }

        root.addView(
            bar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                alignGravity(item.align)
            )
        )
        return root
    }

    private fun buildWeather(
        item: WidgetItem,
        isCompact: Boolean,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val (root, content) = cardContainer(item, isCompact, isPreview, appearance, palette)
        val scale = item.scale.coerceIn(0.50f, 2.20f)
        val hGrav = horizontalGravity(item.align)
        val isTiny = isCompact && item.effectiveCols <= 2 && item.effectiveRows <= 1
        val showForecast = !isCompact || (item.effectiveCols >= 3 && item.effectiveRows >= 2) || item.effectiveRows >= 3

        val tempView = TextView(context).apply {
            val baseSp = if (isTiny) 24f else if (isCompact) 32f else if (isPreview) 40f else 62f
            if (isCompact) Ds.applyMetric(this, appearance, palette.inkPrimary, baseSp * scale)
            else Ds.applyDisplay(this, appearance, palette.inkPrimary, baseSp * scale)
            gravity = hGrav
            fitSingleLineMetric(baseSp * scale)
            applyAdaptiveShadow(appearance, palette)
        }
        val condView = TextView(context).apply {
            val baseSp = if (isCompact) 12f else 16f
            Ds.applyBody(this, appearance, palette.inkSecondary, baseSp * scale.coerceIn(0.65f, 1.5f))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = hGrav
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            applyAdaptiveShadow(appearance, palette)
        }
        val metaView = TextView(context).apply {
            Ds.applyMicro(this, appearance, palette.inkMuted)
            textSize = (if (isCompact) 10f else 12f) * scale.coerceIn(0.75f, 1.4f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = hGrav
            setPadding(0, dp(3), 0, 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            applyAdaptiveShadow(appearance, palette)
        }
        val forecastBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or hGrav
            setPadding(0, dp(if (isCompact) 6 else 14), 0, 0)
            visibility = View.GONE
        }

        content.addView(tempView)
        if (!isTiny) {
            content.addView(condView)
            content.addView(metaView)
        }
        if (showForecast) {
            content.addView(forecastBox)
        }

        fun bindSnapshot(snap: WeatherSnapshot) {
            val glyph = WeatherRepository.glyphWmo(snap.weatherCode)
            tempView.text = if (isTiny) "$glyph ${snap.tempC}°" else "${snap.tempC}°"
            condView.text = "$glyph ${WeatherRepository.describeWmo(snap.weatherCode)}"
            val today = snap.daily.firstOrNull()
            val range = if (today != null) " · ${today.minC}°/${today.maxC}°" else ""
            metaView.text = if (!isCompact) {
                "${snap.city} · ${L10n.weatherFeels} ${snap.feelsLikeC}° · ${L10n.weatherWind} ${snap.windKmh}"
            } else {
                "${snap.city}$range"
            }
            if (showForecast && snap.daily.size > 1) {
                forecastBox.removeAllViews()
                snap.daily.drop(1).take(3).forEachIndexed { idx, d ->
                    val dayCol = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = hGrav
                        setPadding(0, 0, if (idx < 2) dp(14) else 0, 0)
                    }
                    dayCol.addView(TextView(context).apply {
                        text = d.dateIso.takeLast(5)
                        Ds.applyMicro(this, appearance, palette.inkMuted)
                        textSize = 9.5f
                    })
                    dayCol.addView(TextView(context).apply {
                        text = "${WeatherRepository.glyphWmo(d.code)} ${d.maxC}°/${d.minC}°"
                        Ds.applyBody(this, appearance, palette.inkSecondary, if (isCompact) 11f else 13f)
                        applyAdaptiveShadow(appearance, palette)
                    })
                    forecastBox.addView(dayCol)
                }
                forecastBox.visibility = View.VISIBLE
            }
        }

        if (isPreview) {
            bindSnapshot(
                WeatherSnapshot(
                    city = item.weatherCity.ifBlank { "Москва" },
                    tempC = 14,
                    feelsLikeC = 12,
                    windKmh = 11,
                    weatherCode = 1,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            return root
        }

        val repo = weatherRepo
        val hasCoords = !item.weatherLat.isNaN() && !item.weatherLon.isNaN()
        fun refreshWeather(force: Boolean = false) {
            if (repo == null) return
            val coords = when {
                item.weatherUseLocation -> repo.getLastKnownCoordinates() ?: if (hasCoords) item.weatherLat to item.weatherLon else null
                hasCoords -> item.weatherLat to item.weatherLon
                else -> null
            }
            if (coords == null) {
                tempView.text = "--°"
                condView.text = L10n.weatherTapCity
                metaView.text = ""
                return
            }
            val cacheKey = item.id
            val cached = repo.getCached(cacheKey)
            if (cached != null) {
                bindSnapshot(cached)
            } else {
                tempView.text = "…"
                condView.text = L10n.weatherLoading
                metaView.text = item.weatherCity
            }
            if (!force && repo.isFresh(cached)) return
            scope.launch {
                val cityLabel = item.weatherCity.ifBlank { if (item.weatherUseLocation) "рядом" else "погода" }
                repo.fetchWeather(cacheKey, coords.first, coords.second, cityLabel)
                    .onSuccess { bindSnapshot(it) }
                    .onFailure {
                        if (cached == null) {
                            tempView.text = "--°"
                            condView.text = L10n.aiNoNetwork
                        }
                    }
            }
        }

        refreshWeather(force = false)
        root.setOnClickListener {
            Haptics.tick(it)
            if (launchCustomTapApp(item)) return@setOnClickListener
            if (!hasCoords && !item.weatherUseLocation) {
                onEditWidget(item)
            } else {
                refreshWeather(force = true)
            }
        }
        return root
    }
}
