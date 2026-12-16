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
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import dev.qualbyy.drdlauncher.R
import dev.qualbyy.drdlauncher.data.AiConfig
import dev.qualbyy.drdlauncher.data.AiIconPreset
import java.io.File
import kotlin.math.min

/**
 * Monochrome/accent provider icons for AI widgets & settings.
 * - Apertura matches ic_launcher_foreground.xml 1:1 (4-blade architectural aperture mark).
 * - Gemini uses the crisp 4-point astroid star.
 * - OpenAI, Claude, OpenRouter, Ollama use official monochrome vector assets.
 */
class AiProviderIconDrawable(
    private val preset: AiIconPreset,
    color: Int
) : Drawable() {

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
        val r = size * 0.44f

        when (preset) {
            AiIconPreset.GEMINI -> drawGemini(canvas, cx, cy, r)
            else -> drawApertura(canvas, cx, cy, size)
        }
    }

    /** Four-pointed curved astroid star (Gemini). */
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

    /** Exact 4-blade architectural aperture mark matching res/drawable/ic_launcher_foreground.xml (34..74 in 108vp). */
    private fun drawApertura(canvas: Canvas, cx: Float, cy: Float, size: Float) {
        // Original blades span [34..74] -> 40 units wide/tall, centered at (54, 54).
        val scale = (size * 0.84f) / 40f
        fun sx(v: Float): Float = cx + (v - 54f) * scale
        fun sy(v: Float): Float = cy + (v - 54f) * scale

        val blades = arrayOf(
            floatArrayOf(34f, 34f, 62f, 34f, 54f, 46f, 34f, 46f),
            floatArrayOf(74f, 34f, 74f, 62f, 62f, 54f, 62f, 34f),
            floatArrayOf(74f, 74f, 46f, 74f, 54f, 62f, 74f, 62f),
            floatArrayOf(34f, 74f, 34f, 46f, 46f, 54f, 46f, 74f)
        )
        val path = Path()
        for (pts in blades) {
            path.reset()
            path.moveTo(sx(pts[0]), sy(pts[1]))
            path.lineTo(sx(pts[2]), sy(pts[3]))
            path.lineTo(sx(pts[4]), sy(pts[5]))
            path.lineTo(sx(pts[6]), sy(pts[7]))
            path.close()
            canvas.drawPath(path, fillPaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private fun vectorResFor(preset: AiIconPreset): Int? = when (preset) {
            AiIconPreset.OPENAI -> R.drawable.ic_ai_openai
            AiIconPreset.CLAUDE -> R.drawable.ic_ai_claude
            AiIconPreset.OPENROUTER -> R.drawable.ic_ai_openrouter
            AiIconPreset.OLLAMA -> R.drawable.ic_ai_ollama
            else -> null
        }

        fun resolveDrawable(context: Context, preset: AiIconPreset, tintColor: Int): Drawable {
            val resId = vectorResFor(preset)
            if (resId != null) {
                val base = ContextCompat.getDrawable(context, resId)?.mutate()
                if (base != null) {
                    DrawableCompat.setTint(base, tintColor)
                    return base
                }
            }
            return AiProviderIconDrawable(preset, tintColor)
        }

        fun createView(
            context: Context,
            aiConfig: AiConfig,
            tintColor: Int,
            sizePx: Int
        ): ImageView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val resolved = aiConfig.resolvedIconPreset()
            val customFile = if (resolved == AiIconPreset.CUSTOM && aiConfig.customIconPath.isNotBlank()) {
                File(aiConfig.customIconPath).takeIf { it.exists() }
            } else null
            if (customFile != null) {
                val bmp = runCatching { BitmapFactory.decodeFile(customFile.absolutePath) }.getOrNull()
                if (bmp != null) {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(bmp)
                } else {
                    setImageDrawable(resolveDrawable(context, AiIconPreset.APERTURA, tintColor))
                }
            } else {
                setImageDrawable(resolveDrawable(context, resolved, tintColor))
            }
            layoutParams = android.widget.LinearLayout.LayoutParams(sizePx, sizePx)
        }
    }
}
