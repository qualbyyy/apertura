package dev.qualbyy.drdlauncher.module

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import dev.qualbyy.drdlauncher.ui.FontManager
import kotlin.math.abs

/**
 * HorizontalScrollView that prevents parent ViewPager2 from stealing horizontal drags
 * while scrolling Pivot tab strips inside fullscreen modules.
 */
class ModulePivotScrollView(context: Context) : HorizontalScrollView(context) {
    private var downX = 0f
    private var downY = 0f

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        clipToPadding = false
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                if (canScrollHorizontally(1) || canScrollHorizontally(-1)) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (abs(dx) > abs(dy)) {
                    val dir = if (dx < 0f) 1 else -1
                    parent?.requestDisallowInterceptTouchEvent(canScrollHorizontally(dir))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}

/**
 * Crisp 0dp geometric vector icons for Music & module controls with distinct active-state glyphs
 * (e.g. Repeat-1 renders a bold "1" inside the loop; Sleep Timer renders active minutes badge).
 */
class MusicVectorIconView(
    context: Context,
    var kind: IconKind,
    var inkColor: Int,
    var activeColor: Int
) : View(context) {

    enum class IconKind {
        SHUFFLE, PREV, PLAY_PAUSE, NEXT, OPEN_APP, SHARE, MORE,
        REPEAT, VOLUME, QUEUE, SLEEP_TIMER
    }

    var isActiveState: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var badgeText: String = ""
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.SQUARE
        strokeJoin = Paint.Join.MITER
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = FontManager.mono(context, 700)
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val col = if (isActiveState) activeColor else inkColor
        val sw = dp(if (isActiveState) 1.9f else 1.5f)
        strokePaint.color = col
        strokePaint.strokeWidth = sw
        fillPaint.color = col
        textPaint.color = col

        when (kind) {
            IconKind.PLAY_PAUSE -> {
                val s = dp(9.5f)
                if (isActiveState) {
                    // Pause: two crisp sharp vertical bars
                    val barW = dp(4.5f)
                    val gap = dp(3.5f)
                    canvas.drawRect(cx - gap / 2f - barW, cy - s, cx - gap / 2f, cy + s, fillPaint)
                    canvas.drawRect(cx + gap / 2f, cy - s, cx + gap / 2f + barW, cy + s, fillPaint)
                } else {
                    // Play: crisp right-pointing triangle
                    path.reset()
                    path.moveTo(cx - s * 0.72f, cy - s)
                    path.lineTo(cx + s * 0.95f, cy)
                    path.lineTo(cx - s * 0.72f, cy + s)
                    path.close()
                    canvas.drawPath(path, fillPaint)
                }
            }
            IconKind.PREV -> {
                val s = dp(7.5f)
                // Left bar + left-pointing triangle
                canvas.drawRect(cx - s - dp(1f), cy - s, cx - s + dp(1.6f), cy + s, fillPaint)
                path.reset()
                path.moveTo(cx + s, cy - s)
                path.lineTo(cx - s + dp(2.2f), cy)
                path.lineTo(cx + s, cy + s)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            IconKind.NEXT -> {
                val s = dp(7.5f)
                // Right-pointing triangle + right bar
                path.reset()
                path.moveTo(cx - s, cy - s)
                path.lineTo(cx + s - dp(2.2f), cy)
                path.lineTo(cx - s, cy + s)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawRect(cx + s - dp(1.6f), cy - s, cx + s + dp(1f), cy + s, fillPaint)
            }
            IconKind.SHUFFLE -> {
                val w = dp(9f)
                val h = dp(5.5f)
                // Crossing geometric arrows
                canvas.drawLine(cx - w, cy - h, cx - w * 0.25f, cy - h, strokePaint)
                canvas.drawLine(cx - w * 0.25f, cy - h, cx + w * 0.35f, cy + h, strokePaint)
                canvas.drawLine(cx + w * 0.35f, cy + h, cx + w, cy + h, strokePaint)

                canvas.drawLine(cx - w, cy + h, cx - w * 0.25f, cy + h, strokePaint)
                canvas.drawLine(cx - w * 0.25f, cy + h, cx + w * 0.35f, cy - h, strokePaint)
                canvas.drawLine(cx + w * 0.35f, cy - h, cx + w, cy - h, strokePaint)

                // Arrowheads
                val ah = dp(2.6f)
                canvas.drawLine(cx + w - ah, cy - h - ah, cx + w, cy - h, strokePaint)
                canvas.drawLine(cx + w - ah, cy - h + ah, cx + w, cy - h, strokePaint)
                canvas.drawLine(cx + w - ah, cy + h - ah, cx + w, cy + h, strokePaint)
                canvas.drawLine(cx + w - ah, cy + h + ah, cx + w, cy + h, strokePaint)

                if (isActiveState) {
                    // Distinct active indicator: crisp 0dp underline bar + accent dot
                    canvas.drawRect(cx - dp(6f), cy + h + dp(4.5f), cx + dp(6f), cy + h + dp(6.3f), fillPaint)
                }
            }
            IconKind.REPEAT -> {
                val w = dp(9f)
                val h = dp(5.5f)
                // Rectangular 0dp loop
                canvas.drawLine(cx - w, cy - h, cx + w, cy - h, strokePaint)
                canvas.drawLine(cx + w, cy - h, cx + w, cy - dp(1f), strokePaint)
                canvas.drawLine(cx + w, cy + h, cx - w, cy + h, strokePaint)
                canvas.drawLine(cx - w, cy + h, cx - w, cy + dp(1f), strokePaint)
                // Arrowheads
                val ah = dp(2.5f)
                canvas.drawLine(cx + w - ah, cy - h - ah, cx + w, cy - h, strokePaint)
                canvas.drawLine(cx + w - ah, cy - h + ah, cx + w, cy - h, strokePaint)
                canvas.drawLine(cx - w + ah, cy + h - ah, cx - w, cy + h, strokePaint)
                canvas.drawLine(cx - w + ah, cy + h + ah, cx - w, cy + h, strokePaint)

                if (isActiveState) {
                    // Distinct Repeat-1 icon: crisp "1" inside the loop + bottom accent tick
                    textPaint.textSize = dp(9.5f)
                    val fm = textPaint.fontMetrics
                    val textY = cy - (fm.ascent + fm.descent) / 2f
                    canvas.drawText("1", cx, textY, textPaint)
                    canvas.drawRect(cx - dp(5f), cy + h + dp(4.5f), cx + dp(5f), cy + h + dp(6.3f), fillPaint)
                }
            }
            IconKind.VOLUME -> {
                val w = dp(8.5f)
                val y1 = cy - dp(5f)
                val y2 = cy
                val y3 = cy + dp(5f)
                canvas.drawLine(cx - w, y1, cx + w, y1, strokePaint)
                canvas.drawLine(cx - w, y2, cx + w, y2, strokePaint)
                canvas.drawLine(cx - w, y3, cx + w, y3, strokePaint)
                val r = dp(if (isActiveState) 2.5f else 1.8f)
                canvas.drawRect(cx - w * 0.45f - r, y1 - r, cx - w * 0.45f + r, y1 + r, fillPaint)
                canvas.drawRect(cx + w * 0.40f - r, y2 - r, cx + w * 0.40f + r, y2 + r, fillPaint)
                canvas.drawRect(cx - w * 0.10f - r, y3 - r, cx - w * 0.10f + r, y3 + r, fillPaint)
                if (isActiveState) {
                    canvas.drawRect(cx - dp(5f), cy + dp(9.5f), cx + dp(5f), cy + dp(11.3f), fillPaint)
                }
            }
            IconKind.QUEUE -> {
                val w = dp(8.5f)
                val gap = dp(4.5f)
                canvas.drawLine(cx - w, cy - gap, cx + w, cy - gap, strokePaint)
                canvas.drawLine(cx - w, cy, cx + w, cy, strokePaint)
                canvas.drawLine(cx - w, cy + gap, cx + w * 0.45f, cy + gap, strokePaint)
                if (isActiveState) {
                    canvas.drawRect(cx + w * 0.65f, cy + gap - dp(1.5f), cx + w, cy + gap + dp(1.5f), fillPaint)
                }
            }
            IconKind.SLEEP_TIMER -> {
                if (isActiveState && badgeText.isNotBlank()) {
                    // Distinct active timer badge with remaining minutes ("15m" / "30m" / "60m")
                    val bw = dp(17f)
                    val bh = dp(9f)
                    canvas.drawRect(cx - bw, cy - bh, cx + bw, cy + bh, strokePaint)
                    textPaint.textSize = dp(9.5f)
                    val fm = textPaint.fontMetrics
                    canvas.drawText(badgeText, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
                } else {
                    // Minimal geometric timer dial
                    val r = dp(7.5f)
                    canvas.drawCircle(cx, cy + dp(1f), r, strokePaint)
                    canvas.drawLine(cx - dp(2.5f), cy - r - dp(1.5f), cx + dp(2.5f), cy - r - dp(1.5f), strokePaint)
                    canvas.drawLine(cx, cy + dp(1f), cx, cy - dp(3f), strokePaint)
                    canvas.drawLine(cx, cy + dp(1f), cx + dp(3.2f), cy + dp(2.5f), strokePaint)
                }
            }
            IconKind.OPEN_APP, IconKind.SHARE -> {
                val s = dp(6.5f)
                // Clean diagonal external arrow ↗
                canvas.drawLine(cx - s, cy + s, cx + s, cy - s, strokePaint)
                canvas.drawLine(cx, cy - s, cx + s, cy - s, strokePaint)
                canvas.drawLine(cx + s, cy - s, cx + s, cy, strokePaint)
            }
            IconKind.MORE -> {
                // Three crisp sharp squares vertically
                val r = dp(1.5f)
                val gap = dp(5f)
                canvas.drawRect(cx - r, cy - gap - r, cx + r, cy - gap + r, fillPaint)
                canvas.drawRect(cx - r, cy - r, cx + r, cy + r, fillPaint)
                canvas.drawRect(cx - r, cy + gap - r, cx + r, cy + gap + r, fillPaint)
            }
        }
    }
}
