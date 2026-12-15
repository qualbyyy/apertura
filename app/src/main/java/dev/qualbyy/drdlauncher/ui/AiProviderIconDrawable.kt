package dev.qualbyy.drdlauncher.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.widget.ImageView
import dev.qualbyy.drdlauncher.data.AiConfig
import dev.qualbyy.drdlauncher.data.AiIconPreset
import java.io.File
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Minimalist geometric monochrome/accent vector drawables for AI providers,
 * drawn directly on Canvas with crisp Apertura stroke/fill geometry.
 */
class AiProviderIconDrawable(
    private val preset: AiIconPreset,
    color: Int
) : Drawable() {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.SQUARE
        strokeJoin = Paint.Join.MITER
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val size = min(w, h)
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        val r = size * 0.42f
        strokePaint.strokeWidth = (size * 0.085f).coerceAtLeast(1.5f)

        when (preset) {
            AiIconPreset.GEMINI -> drawGemini(canvas, cx, cy, r)
            AiIconPreset.CLAUDE -> drawClaude(canvas, cx, cy, r)
            AiIconPreset.OPENAI -> drawOpenAi(canvas, cx, cy, r)
            AiIconPreset.OPENROUTER -> drawOpenRouter(canvas, cx, cy, r)
            AiIconPreset.OLLAMA -> drawOllama(canvas, cx, cy, r)
            AiIconPreset.APERTURA, AiIconPreset.AUTO, AiIconPreset.CUSTOM -> drawApertura(canvas, cx, cy, r)
        }
    }

    /** Four-pointed curved astroid star. */
    private fun drawGemini(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val path = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx, cy, cx + r, cy)
            quadTo(cx, cy, cx, cy + r)
            quadTo(cx, cy, cx - r, cy)
            quadTo(cx, cy, cx, cy - r)
            close()
        }
        canvas.drawPath(path, fillPaint)
    }

    /** Crisp 8-ray editorial spark / asterisk. */
    private fun drawClaude(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        strokePaint.strokeCap = Paint.Cap.ROUND
        val inner = r * 0.22f
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val len = if (i % 2 == 0) r else r * 0.82f
            canvas.drawLine(
                cx + cosA * inner,
                cy + sinA * inner,
                cx + cosA * len,
                cy + sinA * len,
                strokePaint
            )
        }
        canvas.drawCircle(cx, cy, r * 0.14f, fillPaint)
    }

    /** Interlocking 6-segment hexagonal rosette. */
    private fun drawOpenAi(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeJoin = Paint.Join.ROUND
        val innerR = r * 0.42f
        val petalR = r * 0.46f
        for (i in 0 until 6) {
            val a1 = Math.toRadians(i * 60.0 - 90.0)
            val a2 = Math.toRadians((i + 1) * 60.0 - 90.0)
            val px = cx + cos(a1).toFloat() * (r * 0.48f)
            val py = cy + sin(a1).toFloat() * (r * 0.48f)
            canvas.drawCircle(px, py, petalR * 0.72f, strokePaint)
            val x1 = cx + cos(a1).toFloat() * innerR
            val y1 = cy + sin(a1).toFloat() * innerR
            val x2 = cx + cos(a2).toFloat() * innerR
            val y2 = cy + sin(a2).toFloat() * innerR
            canvas.drawLine(x1, y1, x2, y2, strokePaint)
        }
    }

    /** Split-route branching arrows. */
    private fun drawOpenRouter(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        strokePaint.strokeCap = Paint.Cap.SQUARE
        strokePaint.strokeJoin = Paint.Join.MITER
        val path = Path().apply {
            moveTo(cx - r * 0.85f, cy)
            lineTo(cx - r * 0.15f, cy)
            lineTo(cx + r * 0.35f, cy - r * 0.58f)
            lineTo(cx + r * 0.82f, cy - r * 0.58f)
            moveTo(cx - r * 0.15f, cy)
            lineTo(cx + r * 0.35f, cy + r * 0.58f)
            lineTo(cx + r * 0.82f, cy + r * 0.58f)
            // Top arrowhead
            moveTo(cx + r * 0.52f, cy - r * 0.86f)
            lineTo(cx + r * 0.84f, cy - r * 0.58f)
            lineTo(cx + r * 0.52f, cy - r * 0.30f)
            // Bottom arrowhead
            moveTo(cx + r * 0.52f, cy + r * 0.30f)
            lineTo(cx + r * 0.84f, cy + r * 0.58f)
            lineTo(cx + r * 0.52f, cy + r * 0.86f)
        }
        canvas.drawPath(path, strokePaint)
    }

    /** Minimalist geometric llama head silhouette (ears + snout). */
    private fun drawOllama(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeJoin = Paint.Join.ROUND
        val path = Path().apply {
            // Left ear
            moveTo(cx - r * 0.42f, cy - r * 0.15f)
            lineTo(cx - r * 0.46f, cy - r * 0.88f)
            lineTo(cx - r * 0.10f, cy - r * 0.38f)
            // Top bridge to right ear
            lineTo(cx + r * 0.10f, cy - r * 0.38f)
            lineTo(cx + r * 0.46f, cy - r * 0.88f)
            lineTo(cx + r * 0.42f, cy - r * 0.15f)
            // Cheeks & jaw
            lineTo(cx + r * 0.56f, cy + r * 0.25f)
            lineTo(cx + r * 0.34f, cy + r * 0.78f)
            lineTo(cx - r * 0.34f, cy + r * 0.78f)
            lineTo(cx - r * 0.56f, cy + r * 0.25f)
            close()
        }
        canvas.drawPath(path, strokePaint)
        canvas.drawCircle(cx - r * 0.18f, cy + r * 0.12f, r * 0.08f, fillPaint)
        canvas.drawCircle(cx + r * 0.18f, cy + r * 0.12f, r * 0.08f, fillPaint)
    }

    /** 4-blade architectural Apertura aperture mark. */
    private fun drawApertura(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        strokePaint.strokeCap = Paint.Cap.SQUARE
        val s = r * 0.85f
        val inner = r * 0.30f
        canvas.drawRect(cx - s, cy - s, cx + s, cy + s, strokePaint)
        canvas.drawLine(cx - s, cy - inner, cx + inner, cy - inner, strokePaint)
        canvas.drawLine(cx + inner, cy - s, cx + inner, cy + inner, strokePaint)
        canvas.drawLine(cx + s, cy + inner, cx - inner, cy + inner, strokePaint)
        canvas.drawLine(cx - inner, cy + s, cx - inner, cy - inner, strokePaint)
    }

    override fun setAlpha(alpha: Int) {
        strokePaint.alpha = alpha
        fillPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        strokePaint.colorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        fun createView(
            context: Context,
            aiConfig: AiConfig,
            tintColor: Int,
            sizePx: Int
        ): ImageView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            val resolved = aiConfig.resolvedIconPreset()
            val customFile = if (resolved == AiIconPreset.CUSTOM && aiConfig.customIconPath.isNotBlank()) {
                File(aiConfig.customIconPath).takeIf { it.exists() }
            } else null
            if (customFile != null) {
                val bmp = runCatching { BitmapFactory.decodeFile(customFile.absolutePath) }.getOrNull()
                if (bmp != null) {
                    setImageBitmap(bmp)
                } else {
                    setImageDrawable(AiProviderIconDrawable(AiIconPreset.APERTURA, tintColor))
                }
            } else {
                setImageDrawable(AiProviderIconDrawable(resolved, tintColor))
            }
            layoutParams = android.widget.LinearLayout.LayoutParams(sizePx, sizePx)
        }
    }
}
