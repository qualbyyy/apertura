package dev.qualbyy.drdlauncher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import kotlin.math.exp

/**
 * Niagara + macOS Dock magnification vertical alphabetical index rail for App Drawer.
 * Letters smoothly scale up and wave outward toward the left around the active touch point.
 */
class AlphabetScrubberView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var letters: List<Char> = emptyList()
    val hasEnoughLetters: Boolean get() = letters.size >= 4
    private var activeIndex: Int = -1
    private var touchRelIndex: Float = -1f
    private var onLetterSelected: ((Char, Float) -> Unit)? = null
    private var onRelease: (() -> Unit)? = null

    private val baseSizePx = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        10.5f,
        resources.displayMetrics
    )
    private val maxExtraSizePx = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        9f,
        resources.displayMetrics
    )
    private val maxWaveShiftPx = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        24f,
        resources.displayMetrics
    )
    private val maxVerticalSpreadPx = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        12f,
        resources.displayMetrics
    )
    private val restRightOffsetPx = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        12f,
        resources.displayMetrics
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = baseSizePx
    }

    private var normalColor: Int = 0x72F6F6F3
    private var activeColor: Int = 0xFFF6F6F3.toInt()
    private var baseTypeface: Typeface = Typeface.DEFAULT

    fun configure(
        newLetters: List<Char>,
        palette: ResolvedPalette,
        typeface: Typeface? = null,
        onSelect: (Char, Float) -> Unit,
        onUp: () -> Unit
    ) {
        letters = newLetters
        normalColor = palette.sheetInkMuted
        activeColor = palette.accent
        if (typeface != null) {
            baseTypeface = typeface
            paint.typeface = typeface
        }
        onLetterSelected = onSelect
        onRelease = onUp
        visibility = if (letters.size >= 4) VISIBLE else GONE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (letters.isEmpty()) return
        val usableH = (height - paddingTop - paddingBottom).toFloat().coerceAtLeast(1f)
        val step = usableH / letters.size
        val baseX = width - restRightOffsetPx

        val minY = paddingTop + baseSizePx * 0.5f
        val maxY = (height - paddingBottom - baseSizePx * 0.5f).coerceAtLeast(minY)

        letters.forEachIndexed { idx, ch ->
            val dist = if (touchRelIndex >= 0f) idx - touchRelIndex else 0f
            val wave = if (touchRelIndex >= 0f) {
                exp(-(dist * dist) / (2.0 * 1.15 * 1.15)).toFloat()
            } else {
                0f
            }
            val spreadY = if (touchRelIndex >= 0f) {
                val push = (dist / 1.15f) * exp(-(dist * dist) / (2.0 * 1.6 * 1.6)).toFloat()
                push * maxVerticalSpreadPx
            } else {
                0f
            }

            paint.textSize = baseSizePx + maxExtraSizePx * wave
            paint.color = if (idx == activeIndex || wave > 0.72f) activeColor else normalColor
            paint.alpha = if (touchRelIndex >= 0f) {
                (140 + (115 * wave)).toInt().coerceIn(140, 255)
            } else {
                (normalColor ushr 24) and 0xFF
            }

            val cx = baseX - maxWaveShiftPx * wave
            val centerY = (paddingTop + step * (idx + 0.5f) + spreadY).coerceIn(minY, maxY)
            val cy = centerY - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(ch.toString(), cx, cy, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (letters.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val usableH = (height - paddingTop - paddingBottom).toFloat().coerceAtLeast(1f)
                val relY = ((event.y - paddingTop) / usableH).coerceIn(0f, 0.999f)
                touchRelIndex = relY * letters.size - 0.5f
                val idx = (relY * letters.size).toInt().coerceIn(0, letters.lastIndex)
                if (idx != activeIndex) {
                    activeIndex = idx
                    Haptics.tick(this)
                }
                invalidate()
                onLetterSelected?.invoke(letters[idx], relY)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                activeIndex = -1
                touchRelIndex = -1f
                invalidate()
                onRelease?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
