package dev.qualbyy.drdlauncher.module

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.qualbyy.drdlauncher.data.AperturaNotificationService
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.LocalAudioRepository
import dev.qualbyy.drdlauncher.data.LocalAudioTrack
import dev.qualbyy.drdlauncher.data.WidgetKind
import dev.qualbyy.drdlauncher.ui.Ds
import dev.qualbyy.drdlauncher.ui.FontManager
import dev.qualbyy.drdlauncher.ui.Haptics
import dev.qualbyy.drdlauncher.ui.L10n
import dev.qualbyy.drdlauncher.ui.MetroNotice
import dev.qualbyy.drdlauncher.ui.ResolvedPalette
import dev.qualbyy.drdlauncher.ui.SheetSurface
import dev.qualbyy.drdlauncher.ui.attachSpringPress
import dev.qualbyy.drdlauncher.ui.attachTextPress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Fullscreen Music module in Apertura's sharp 0dp borderless Metro language:
 * - Horizontal single-line Pivot strip (сейчас / треки / альбомы) — never wraps words
 * - Large sharp 0dp square album cover
 * - Meta row + frameless vector actions
 * - Thick 0dp seekbar with tabular timecodes
 * - 5-button main transport row with crisp geometric Canvas icons & spring press feedback
 * - Frameless 4-button bottom utility bar (no grey rectangle box) with distinct active-state icons
 *   (Repeat-1 displays "1" inside the loop; Sleep Timer displays remaining minutes badge)
 */
object MusicModuleView {

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(Locale.US, totalSec / 60L, totalSec % 60L)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun build(
        context: Context,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette,
        localAudio: LocalAudioRepository,
        sheet: SheetSurface?,
        scope: CoroutineScope,
        safeTopPx: Int,
        safeBottomPx: Int,
        onRequestAudioPermission: ((Boolean) -> Unit) -> Unit,
        onLongPress: (View) -> Boolean
    ): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (palette.isLightBackdrop) 0xCCFAF9F6.toInt() else 0xBD09090C.toInt())
            if (isPreview) setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
            else setPadding(dp(context, 24), safeTopPx + dp(context, 14), dp(context, 24), safeBottomPx + dp(context, 14))
        }

        var useLocalSource = localAudio.state.isPlaying
        var activeTab = 0 // 0 = now, 1 = tracks, 2 = albums
        var localTracks: List<LocalAudioTrack> = emptyList()
        var showVolumeBar = false
        var lastTrackSignature = ""

        // Top bar: kicker + source switcher
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val sourceKicker = TextView(context).apply {
            Ds.applyKicker(this, appearance, palette.inkMuted)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val sourceToggleBtn = TextView(context).apply {
            Ds.applyLabel(this, appearance, palette.inkSecondary)
            minimumHeight = dp(context, 40)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 10), 0, 0, 0)
            if (!isPreview) attachSpringPress(0.94f)
        }
        topBar.addView(sourceKicker)
        topBar.addView(sourceToggleBtn)
        root.addView(topBar)

        // Single-line scrollable Metro Pivot (never wraps "альбомы" onto multiple lines!)
        val pivotScroll = ModulePivotScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 10) }
        }
        val pivotRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tabLabels = listOf(L10n.musicTabNow, L10n.musicTabTracks, L10n.musicTabAlbums)
        val tabViews = tabLabels.mapIndexed { idx, lbl ->
            TextView(context).apply {
                text = lbl
                maxLines = 1
                isSingleLine = true
                setPadding(0, dp(context, 2), dp(context, 22), dp(context, 2))
                Ds.applyPivotHeader(this, appearance, palette.inkPrimary, idx == activeTab)
                textSize = if (isPreview) 18f else 26f
                if (!isPreview) attachSpringPress(0.95f)
            }
        }
        tabViews.forEach { pivotRow.addView(it) }
        pivotRow.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 48), 1)
        })
        pivotScroll.addView(pivotRow)
        root.addView(pivotScroll)

        val contentHost = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(contentHost)

        // ================= NOW PLAYING PANEL =================
        val nowPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // Sharp 0dp Square Cover Container
        val coverWrap = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.surfaceBg)
                setStroke(1, palette.hairline)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                bottomMargin = dp(context, if (isPreview) 8 else 16)
            }
        }
        val coverImage = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val coverPlaceholder = object : View(context) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.hairlineStrong
                style = Paint.Style.STROKE
                strokeWidth = dp(context, 1).coerceAtLeast(1).toFloat()
            }
            override fun onDraw(canvas: Canvas) {
                val cx = width / 2f
                val cy = height / 2f
                val r = minOf(width, height) * 0.34f
                canvas.drawCircle(cx, cy, r, p)
                canvas.drawCircle(cx, cy, r * 0.62f, p)
                val sq = r * 0.36f
                canvas.drawRect(cx - sq, cy - sq, cx + sq, cy + sq, p)
            }
        }.apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        coverWrap.addView(coverPlaceholder)
        coverWrap.addView(coverImage)
        nowPanel.addView(coverWrap)

        // Meta + 2 clean frameless vector actions on the right
        val metaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, if (isPreview) 6 else 12))
        }
        val metaTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginEnd = dp(context, 8) }
        }
        val titleTv = TextView(context).apply {
            Ds.applyTitle(this, appearance, palette.inkPrimary, if (isPreview) 16f else 20f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val artistTv = TextView(context).apply {
            Ds.applyBody(this, appearance, palette.inkSecondary, if (isPreview) 11.5f else 13.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(context, 2), 0, 0)
        }
        metaTextCol.addView(titleTv)
        metaTextCol.addView(artistTv)
        metaRow.addView(metaTextCol)

        fun iconBtn(
            kind: MusicVectorIconView.IconKind,
            sizeDp: Int = 44,
            ink: Int = palette.inkPrimary,
            activeInk: Int = palette.accent,
            onClick: () -> Unit
        ): MusicVectorIconView = MusicVectorIconView(context, kind, ink, activeInk).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, sizeDp), dp(context, sizeDp))
            if (!isPreview) {
                attachSpringPress(0.88f)
                setOnClickListener {
                    Haptics.tick(it)
                    onClick()
                }
            }
        }

        lateinit var openSourcePicker: () -> Unit

        val shareBtn = iconBtn(MusicVectorIconView.IconKind.SHARE, 42, palette.inkSecondary, palette.accent) {
            val txt = "${titleTv.text} — ${artistTv.text}".trim()
            if (txt.isNotBlank()) {
                runCatching {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, txt)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(intent, L10n.galleryShare).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        val moreBtn = iconBtn(MusicVectorIconView.IconKind.MORE, 42, palette.inkSecondary, palette.accent) {
            openSourcePicker()
        }
        metaRow.addView(shareBtn)
        metaRow.addView(moreBtn)
        nowPanel.addView(metaRow)

        // Thick crisp 0dp Seekbar + elapsed/duration row
        var seekProgress = 0.35f
        var seekDurationMs = 240_000L
        var isScrubbing = false

        val seekView = object : View(context) {
            private val trackPaint = Paint().apply { color = palette.hairlineStrong; style = Paint.Style.FILL }
            private val fillPaint = Paint().apply { color = palette.accent; style = Paint.Style.FILL }
            private val thumbPaint = Paint().apply { color = palette.inkPrimary; style = Paint.Style.FILL }
            override fun onDraw(canvas: Canvas) {
                val cy = height / 2f
                val barH = dp(context, if (isScrubbing) 8 else 5).toFloat()
                val top = cy - barH / 2f
                canvas.drawRect(0f, top, width.toFloat(), top + barH, trackPaint)
                val fillX = (width * seekProgress.coerceIn(0f, 1f))
                canvas.drawRect(0f, top, fillX, top + barH, fillPaint)
                val tw = dp(context, if (isScrubbing) 5 else 3).toFloat()
                val th = dp(context, if (isScrubbing) 20 else 15).toFloat()
                val tx = fillX.coerceIn(tw / 2f, width - tw / 2f)
                canvas.drawRect(tx - tw / 2f, cy - th / 2f, tx + tw / 2f, cy + th / 2f, thumbPaint)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 28))
        }
        nowPanel.addView(seekView)

        val timeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(context, if (isPreview) 6 else 14))
        }
        val elapsedTv = TextView(context).apply {
            typeface = FontManager.mono(context, 400)
            fontFeatureSettings = "tnum"
            textSize = 10.5f
            setTextColor(palette.inkMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val durTv = TextView(context).apply {
            typeface = FontManager.mono(context, 400)
            fontFeatureSettings = "tnum"
            textSize = 10.5f
            setTextColor(palette.inkMuted)
        }
        timeRow.addView(elapsedTv)
        timeRow.addView(durTv)
        nowPanel.addView(timeRow)

        if (!isPreview) {
            seekView.setOnTouchListener { v, ev ->
                if (seekDurationMs <= 0L) return@setOnTouchListener false
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        isScrubbing = true
                        seekProgress = (ev.x / v.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        elapsedTv.text = formatTime((seekDurationMs * seekProgress).toLong())
                        v.invalidate()
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        isScrubbing = false
                        val targetMs = (seekDurationMs * seekProgress).toLong()
                        if (useLocalSource) localAudio.seekTo(targetMs)
                        else AperturaNotificationService.seekTo(targetMs)
                        Haptics.tick(v)
                        v.invalidate()
                        true
                    }
                    else -> false
                }
            }
        }

        // Main 5-button transport row with crisp geometric icons + spring press
        val transportRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(context, 4), 0, dp(context, if (isPreview) 8 else 16))
        }

        val shfIcon = MusicVectorIconView(context, MusicVectorIconView.IconKind.SHUFFLE, palette.inkMuted, palette.accent).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 48), 1f)
            if (!isPreview) {
                attachSpringPress(0.86f)
                setOnClickListener {
                    Haptics.tick(it)
                    if (!useLocalSource) {
                        useLocalSource = true
                        MetroNotice.show(L10n.musicLocal)
                    }
                    localAudio.toggleShuffle()
                }
            }
        }
        val prevIcon = MusicVectorIconView(context, MusicVectorIconView.IconKind.PREV, palette.inkPrimary, palette.accent).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 48), 1f)
            if (!isPreview) {
                attachSpringPress(0.86f)
                setOnClickListener {
                    Haptics.tick(it)
                    if (useLocalSource) localAudio.skipPrevious() else AperturaNotificationService.skipPrevious()
                }
            }
        }
        val playIcon = MusicVectorIconView(
            context,
            MusicVectorIconView.IconKind.PLAY_PAUSE,
            Ds.contrastInkFor(palette.accent),
            Ds.contrastInkFor(palette.accent)
        ).apply {
            setBackgroundColor(palette.accent)
            layoutParams = LinearLayout.LayoutParams(dp(context, 56), dp(context, 56)).apply {
                marginStart = dp(context, 10)
                marginEnd = dp(context, 10)
            }
            if (!isPreview) {
                attachSpringPress(0.90f)
                setOnClickListener {
                    Haptics.confirm(it)
                    if (useLocalSource) localAudio.playPause() else AperturaNotificationService.playPause()
                }
            }
        }
        val nextIcon = MusicVectorIconView(context, MusicVectorIconView.IconKind.NEXT, palette.inkPrimary, palette.accent).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 48), 1f)
            if (!isPreview) {
                attachSpringPress(0.86f)
                setOnClickListener {
                    Haptics.tick(it)
                    if (useLocalSource) localAudio.skipNext() else AperturaNotificationService.skipNext()
                }
            }
        }
        val openAppIcon = MusicVectorIconView(context, MusicVectorIconView.IconKind.OPEN_APP, palette.inkSecondary, palette.accent).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 48), 1f)
            if (!isPreview) {
                attachSpringPress(0.86f)
                setOnClickListener {
                    Haptics.tick(it)
                    AperturaNotificationService.openActiveMediaApp(context)
                }
            }
        }
        transportRow.addView(shfIcon)
        transportRow.addView(prevIcon)
        transportRow.addView(playIcon)
        transportRow.addView(nextIcon)
        transportRow.addView(openAppIcon)
        nowPanel.addView(transportRow)

        // Inline volume hairline slider (animated reveal/hide)
        val audioMgr = context.getSystemService(AudioManager::class.java)
        val volRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            alpha = 0f
            setPadding(0, 0, 0, dp(context, 8))
        }
        val volLabel = TextView(context).apply {
            text = "VOL"
            Ds.applyMicro(this, appearance, palette.inkMuted)
            setPadding(0, 0, dp(context, 10), 0)
        }
        val volPctTv = TextView(context).apply {
            typeface = FontManager.mono(context, 400)
            textSize = 10f
            setTextColor(palette.inkMuted)
            setPadding(dp(context, 10), 0, 0, 0)
        }
        val volSlider = object : View(context) {
            var frac = 0.65f
            private val bgP = Paint().apply { color = palette.hairline }
            private val fgP = Paint().apply { color = palette.accent }
            override fun onDraw(canvas: Canvas) {
                val cy = height / 2f
                val h = dp(context, 3).toFloat()
                canvas.drawRect(0f, cy - h / 2f, width.toFloat(), cy + h / 2f, bgP)
                canvas.drawRect(0f, cy - h / 2f, width * frac.coerceIn(0f, 1f), cy + h / 2f, fgP)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 28), 1f)
            setOnTouchListener { v, ev ->
                if (audioMgr == null) return@setOnTouchListener false
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        val f = (ev.x / v.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val maxVol = audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        audioMgr.setStreamVolume(AudioManager.STREAM_MUSIC, (f * maxVol).toInt(), 0)
                        frac = f
                        volPctTv.text = "${(f * 100).toInt()}%"
                        v.invalidate()
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        true
                    }
                    else -> false
                }
            }
        }
        volRow.addView(volLabel)
        volRow.addView(volSlider)
        volRow.addView(volPctTv)
        nowPanel.addView(volRow)

        // Subtle 1px hairline above frameless bottom utility strip (ZERO grey/white box!)
        nowPanel.addView(View(context).apply {
            setBackgroundColor(palette.hairline)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        })

        // Frameless 4-button utility strip with distinct active-state vector icons
        val bottomStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 48))
        }
        lateinit var switchTab: (Int) -> Unit

        val rptIcon = MusicVectorIconView(context, MusicVectorIconView.IconKind.REPEAT, palette.inkMuted, palette.accent).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            if (!isPreview) {
                attachSpringPress(0.86f)
                setOnClickListener {
                    Haptics.tick(it)
                    if (!useLocalSource) {
                        useLocalSource = true
                        MetroNotice.show(L10n.musicLocal)
                    }
                    localAudio.toggleRepeat()
                }
            }
        }
        val volIcon = MusicVectorIconView(context, MusicVectorIconView.IconKind.VOLUME, palette.inkMuted, palette.accent).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            if (!isPreview) {
                attachSpringPress(0.86f)
                setOnClickListener {
                    Haptics.tick(it)
                    showVolumeBar = !showVolumeBar
                    isActiveState = showVolumeBar
                    if (showVolumeBar) {
                        if (audioMgr != null) {
                            val maxV = audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curV = audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC)
                            volSlider.frac = curV.toFloat() / maxV.toFloat()
                            volPctTv.text = "${(volSlider.frac * 100).toInt()}%"
                            volSlider.invalidate()
                        }
                        volRow.visibility = View.VISIBLE
                        volRow.alpha = 0f
                        volRow.animate().alpha(1f).setDuration(150).start()
                    } else {
                        volRow.animate().alpha(0f).setDuration(120).withEndAction {
                            if (!showVolumeBar) volRow.visibility = View.GONE
                        }.start()
                    }
                }
            }
        }
        val queueIcon = MusicVectorIconView(context, MusicVectorIconView.IconKind.QUEUE, palette.inkMuted, palette.accent).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            if (!isPreview) {
                attachSpringPress(0.86f)
                setOnClickListener {
                    Haptics.tick(it)
                    switchTab(1)
                }
            }
        }
        val sleepIcon = MusicVectorIconView(context, MusicVectorIconView.IconKind.SLEEP_TIMER, palette.inkMuted, palette.accent).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            if (!isPreview) {
                attachSpringPress(0.86f)
                setOnClickListener {
                    Haptics.tick(it)
                    val mins = localAudio.cycleSleepTimerMinutes()
                    MetroNotice.show(if (mins > 0) "Таймер сна: ${mins}м" else "Таймер сна выкл")
                }
            }
        }
        bottomStrip.addView(rptIcon)
        bottomStrip.addView(volIcon)
        bottomStrip.addView(queueIcon)
        bottomStrip.addView(sleepIcon)
        nowPanel.addView(bottomStrip)

        // ================= LOCAL TRACKS / ALBUMS PANEL =================
        val listScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(listBox)

        contentHost.addView(nowPanel)
        contentHost.addView(listScroll)

        fun renderLibraryList() {
            listBox.removeAllViews()
            if (!localAudio.hasAudioPermission()) {
                listBox.addView(TextView(context).apply {
                    text = L10n.musicGrantAudio
                    Ds.applyBody(this, appearance, palette.accent, 15f)
                    minimumHeight = dp(context, Ds.TOUCH_MIN_DP)
                    gravity = Gravity.CENTER_VERTICAL
                    attachTextPress()
                    setOnClickListener {
                        Haptics.tick(it)
                        onRequestAudioPermission { granted ->
                            if (granted) {
                                scope.launch {
                                    localTracks = localAudio.loadTracks()
                                    renderLibraryList()
                                }
                            }
                        }
                    }
                })
                return
            }
            if (localTracks.isEmpty()) {
                listBox.addView(TextView(context).apply {
                    text = L10n.musicNoTracks
                    Ds.applyBody(this, appearance, palette.inkMuted, 14f)
                    setPadding(0, dp(context, 12), 0, 0)
                })
                return
            }
            if (activeTab == 1) {
                val activeId = localAudio.state.currentTrack?.id
                localTracks.forEachIndexed { idx, track ->
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, dp(context, 10), 0, dp(context, 10))
                        attachTextPress()
                        setOnClickListener {
                            Haptics.tick(it)
                            useLocalSource = true
                            localAudio.playTrack(track, localTracks)
                            switchTab(0)
                        }
                    }
                    val col = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    col.addView(TextView(context).apply {
                        text = "${"%02d".format(idx + 1)} · ${track.title}"
                        Ds.applyBody(this, appearance, if (track.id == activeId) palette.accent else palette.inkPrimary, 14.5f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    col.addView(TextView(context).apply {
                        text = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · ")
                        Ds.applyMicro(this, appearance, palette.inkMuted)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    row.addView(col)
                    row.addView(TextView(context).apply {
                        text = formatTime(track.durationMs)
                        typeface = FontManager.mono(context, 400)
                        textSize = 11f
                        setTextColor(palette.inkMuted)
                        setPadding(dp(context, 8), 0, 0, 0)
                    })
                    listBox.addView(row)
                    listBox.addView(View(context).apply {
                        setBackgroundColor(palette.hairline)
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                    })
                }
            } else {
                val albums = localTracks.groupBy { it.album.ifBlank { L10n.untitled } }
                albums.forEach { (albumName, tracks) ->
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(0, dp(context, 12), 0, dp(context, 12))
                        attachTextPress()
                        setOnClickListener {
                            Haptics.tick(it)
                            useLocalSource = true
                            localAudio.playTrack(tracks.first(), tracks)
                            switchTab(0)
                        }
                    }
                    row.addView(TextView(context).apply {
                        text = albumName
                        Ds.applySettingTitle(this, appearance, palette.inkPrimary)
                        textSize = 17f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    row.addView(TextView(context).apply {
                        val artist = tracks.firstOrNull()?.artist.orEmpty()
                        text = listOf(artist, "${tracks.size}").filter { it.isNotBlank() }.joinToString(" · ")
                        Ds.applyMicro(this, appearance, palette.inkMuted)
                    })
                    listBox.addView(row)
                    listBox.addView(View(context).apply {
                        setBackgroundColor(palette.hairline)
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                    })
                }
            }
        }

        fun updateSleepTimerVisual() {
            val stopAt = localAudio.state.sleepStopAtMs
            val now = System.currentTimeMillis()
            if (stopAt > now) {
                val minsLeft = (((stopAt - now) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                sleepIcon.badgeText = "${minsLeft}m"
                sleepIcon.isActiveState = true
            } else {
                sleepIcon.badgeText = ""
                sleepIcon.isActiveState = false
            }
        }

        fun animateTrackTransition(sig: String) {
            if (sig.isNotBlank() && lastTrackSignature.isNotBlank() && sig != lastTrackSignature) {
                coverWrap.alpha = 0.65f
                coverWrap.animate().alpha(1f).setDuration(200).start()
                metaTextCol.alpha = 0.4f
                metaTextCol.translationX = dp(context, 10).toFloat()
                metaTextCol.animate().alpha(1f).translationX(0f).setDuration(200).start()
            }
            lastTrackSignature = sig
        }

        fun renderNowState() {
            updateSleepTimerVisual()
            if (isPreview) {
                sourceKicker.text = "МУЗЫКА · SPOTIFY"
                sourceToggleBtn.text = "${L10n.musicSource} ▾"
                titleTv.text = "Midnight City"
                artistTv.text = "M83 · Hurry Up, We're Dreaming"
                elapsedTv.text = "1:48"
                durTv.text = "4:03"
                seekProgress = 0.44f
                playIcon.isActiveState = true
                rptIcon.isActiveState = true
                seekView.invalidate()
                return
            }

            if (useLocalSource) {
                val ls = localAudio.state
                sourceKicker.text = "${L10n.kindLabel(WidgetKind.MUSIC_HUB).uppercase()} · ${L10n.musicLocal.uppercase()}"
                sourceToggleBtn.text = "${L10n.musicLocal} ▾"
                val tTitle = ls.currentTrack?.title ?: L10n.mediaSilence
                titleTv.text = tTitle
                artistTv.text = ls.currentTrack?.let {
                    listOf(it.artist, it.album).filter { s -> s.isNotBlank() }.joinToString(" · ")
                } ?: L10n.musicTabTracks
                animateTrackTransition("local|${ls.currentTrack?.id}|$tTitle")
                playIcon.isActiveState = ls.isPlaying
                shfIcon.isActiveState = ls.shuffle
                rptIcon.isActiveState = ls.repeatOne
                if (ls.albumArt != null) {
                    coverImage.setImageBitmap(ls.albumArt)
                    coverImage.visibility = View.VISIBLE
                    coverPlaceholder.visibility = View.GONE
                } else {
                    coverImage.visibility = View.GONE
                    coverPlaceholder.visibility = View.VISIBLE
                }
                seekDurationMs = ls.durationMs
                if (!isScrubbing) {
                    val pos = localAudio.currentPositionMs()
                    elapsedTv.text = formatTime(pos)
                    durTv.text = formatTime(ls.durationMs)
                    seekProgress = if (ls.durationMs > 0L) (pos.toFloat() / ls.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    seekView.invalidate()
                }
                return
            }

            val enabled = AperturaNotificationService.isEnabled(context)
            val ms = AperturaNotificationService.mediaState
            val appName = ms.packageName.substringAfterLast('.').ifBlank { L10n.musicSource }
            sourceKicker.text = "${L10n.kindLabel(WidgetKind.MUSIC_HUB).uppercase()} · ${appName.uppercase()}"
            sourceToggleBtn.text = "${L10n.musicSource} ▾"
            shfIcon.isActiveState = false
            rptIcon.isActiveState = false

            if (!enabled) {
                titleTv.text = L10n.mediaAccessTitle
                artistTv.text = L10n.mediaAccessHint
                playIcon.isActiveState = false
                coverImage.visibility = View.GONE
                coverPlaceholder.visibility = View.VISIBLE
                elapsedTv.text = "0:00"
                durTv.text = "0:00"
                seekDurationMs = 0L
                seekProgress = 0f
                seekView.invalidate()
                metaTextCol.setOnClickListener {
                    Haptics.tick(it)
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                return
            }

            metaTextCol.setOnClickListener {
                Haptics.tick(it)
                AperturaNotificationService.openActiveMediaApp(context)
            }
            if (!ms.hasSession) {
                titleTv.text = L10n.mediaSilence
                artistTv.text = L10n.mediaHint
                playIcon.isActiveState = false
                coverImage.visibility = View.GONE
                coverPlaceholder.visibility = View.VISIBLE
                elapsedTv.text = "0:00"
                durTv.text = "0:00"
                seekDurationMs = 0L
                seekProgress = 0f
                seekView.invalidate()
            } else {
                val tTitle = ms.title.ifBlank { L10n.untitled }
                titleTv.text = tTitle
                artistTv.text = listOf(ms.artist, ms.album).filter { it.isNotBlank() }.joinToString(" · ")
                    .ifBlank { appName }
                animateTrackTransition("sys|${ms.packageName}|$tTitle")
                playIcon.isActiveState = ms.isPlaying
                if (ms.albumArt != null) {
                    coverImage.setImageBitmap(ms.albumArt)
                    coverImage.visibility = View.VISIBLE
                    coverPlaceholder.visibility = View.GONE
                } else {
                    coverImage.visibility = View.GONE
                    coverPlaceholder.visibility = View.VISIBLE
                }
                seekDurationMs = ms.durationMs
                if (!isScrubbing) {
                    val est = ms.estimatedPositionMs(SystemClock.elapsedRealtime())
                    elapsedTv.text = formatTime(est)
                    durTv.text = formatTime(ms.durationMs)
                    seekProgress = if (ms.durationMs > 0L) (est.toFloat() / ms.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    seekView.invalidate()
                }
            }
        }

        openSourcePicker = {
            val s = sheet
            if (s == null) {
                useLocalSource = !useLocalSource
                renderNowState()
            } else {
                val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                val sessions = AperturaNotificationService.mediaState.sessions
                val activePkg = AperturaNotificationService.mediaState.packageName
                sessions.forEach { sess ->
                    val isCur = !useLocalSource && sess.packageName == activePkg
                    val name = sess.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                    val sub = listOfNotNull(
                        sess.title.takeIf { it.isNotBlank() },
                        if (isCur) "активно" else if (sess.isPlaying) "играет" else null
                    ).joinToString(" · ")
                    body.addView(
                        s.metroRow(palette, appearance, if (isCur) "■  $name" else name, sub.ifBlank { null }) {
                            useLocalSource = false
                            AperturaNotificationService.selectSession(sess.packageName)
                            s.dismiss()
                            renderNowState()
                        }
                    )
                }
                body.addView(
                    s.metroRow(
                        palette,
                        appearance,
                        if (useLocalSource) "■  ${L10n.musicLocal}" else L10n.musicLocal,
                        L10n.musicTabTracks
                    ) {
                        useLocalSource = true
                        s.dismiss()
                        renderNowState()
                    }
                )
                s.presentPanel(
                    kicker = L10n.kindLabel(WidgetKind.MUSIC_HUB).uppercase(L10n.locale()),
                    title = L10n.musicSource,
                    palette = palette,
                    appearance = appearance,
                    content = body
                )
            }
        }

        switchTab = { idx ->
            val prevTab = activeTab
            activeTab = idx
            tabViews.forEachIndexed { i, tv ->
                Ds.applyPivotHeader(tv, appearance, palette.inkPrimary, i == activeTab)
                tv.textSize = if (isPreview) 18f else 26f
                if (i == activeTab) {
                    pivotScroll.post { pivotScroll.smoothScrollTo(tv.left.coerceAtLeast(0), 0) }
                }
            }
            val showNow = activeTab == 0
            nowPanel.visibility = if (showNow) View.VISIBLE else View.GONE
            listScroll.visibility = if (showNow) View.GONE else View.VISIBLE
            val targetView = if (showNow) nowPanel else listScroll
            if (prevTab != activeTab) {
                val dir = if (activeTab > prevTab) 1 else -1
                targetView.alpha = 0f
                targetView.translationX = dir * dp(context, 18).toFloat()
                targetView.animate().alpha(1f).translationX(0f).setDuration(180).start()
            }
            if (!showNow && !isPreview) {
                if (localAudio.hasAudioPermission() && localTracks.isEmpty()) {
                    scope.launch {
                        localTracks = localAudio.loadTracks()
                        renderLibraryList()
                    }
                } else {
                    renderLibraryList()
                }
            }
        }

        tabViews.forEachIndexed { idx, tv ->
            if (!isPreview) {
                tv.setOnClickListener {
                    Haptics.tick(it)
                    switchTab(idx)
                }
            }
        }

        if (!isPreview) {
            sourceToggleBtn.setOnClickListener {
                Haptics.tick(it)
                openSourcePicker()
            }
            val tickerHandler = Handler(Looper.getMainLooper())
            val ticker = object : Runnable {
                override fun run() {
                    if (!isScrubbing && activeTab == 0) {
                        val playing = if (useLocalSource) localAudio.state.isPlaying else AperturaNotificationService.mediaState.isPlaying
                        if (playing || localAudio.state.sleepStopAtMs > 0L) renderNowState()
                    }
                    tickerHandler.postDelayed(this, 1000L)
                }
            }
            val mediaListener = { renderNowState() }
            root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    AperturaNotificationService.addListener(mediaListener)
                    localAudio.addListener(mediaListener)
                    renderNowState()
                    tickerHandler.postDelayed(ticker, 1000L)
                }
                override fun onViewDetachedFromWindow(v: View) {
                    AperturaNotificationService.removeListener(mediaListener)
                    localAudio.removeListener(mediaListener)
                    tickerHandler.removeCallbacks(ticker)
                }
            })
            root.setOnLongClickListener(onLongPress)
        }

        renderNowState()
        return root
    }
}
