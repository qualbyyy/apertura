package dev.qualbyy.drdlauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ImageSpan
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.TextView
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.FontProfile
import dev.qualbyy.drdlauncher.data.HapticStrength
import dev.qualbyy.drdlauncher.data.SurfaceStyle
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class ResolvedPalette(
    val isLightBackdrop: Boolean,
    val inkPrimary: Int,
    val inkSecondary: Int,
    val inkMuted: Int,
    val hairline: Int,
    val hairlineStrong: Int,
    val surfaceBg: Int,
    val surfaceBorder: Int,
    val paperBg: Int,
    val sheetBg: Int,
    val sheetSurface: Int,
    val sheetInk: Int,
    val sheetInkSecondary: Int,
    val sheetInkMuted: Int,
    val sheetHairline: Int,
    val accent: Int,
    val wallpaperAccent: Int? = null,
    val danger: Int = 0xFFE57373.toInt()
)

object FontManager {
    private val cache = ConcurrentHashMap<String, Typeface>()

    private fun loadAsset(ctx: Context, assetPath: String, weight: Int): Typeface {
        val clamped = weight.coerceIn(100, 900)
        val key = "asset:$assetPath:$clamped"
        cache[key]?.let { return it }
        val tf = runCatching {
            Typeface.Builder(ctx.assets, assetPath)
                .setFontVariationSettings("'wght' $clamped")
                .build()
        }.getOrElse {
            runCatching { Typeface.createFromAsset(ctx.assets, assetPath) }
                .getOrDefault(Typeface.SANS_SERIF)
        }
        cache[key] = tf
        return tf
    }

    private fun loadCustom(filePath: String): Typeface? {
        if (filePath.isBlank()) return null
        val key = "file:$filePath"
        cache[key]?.let { return it }
        val file = File(filePath)
        if (!file.exists()) return null
        return runCatching {
            Typeface.createFromFile(file).also { cache[key] = it }
        }.getOrNull()
    }

    fun display(ctx: Context, cfg: AppearanceConfig, weight: Int = 400): Typeface =
        when (cfg.fontProfile) {
            FontProfile.UNBOUNDED -> loadAsset(ctx, "fonts/unbounded.ttf", weight)
            FontProfile.EDITORIAL -> loadAsset(ctx, "fonts/cormorant.ttf", (weight + 100).coerceAtMost(700))
            FontProfile.SWISS -> loadAsset(ctx, "fonts/onest.ttf", weight)
            FontProfile.TECHNICAL -> loadAsset(ctx, "fonts/jetbrains_mono.ttf", weight)
            FontProfile.CUSTOM -> loadCustom(cfg.customFontPath) ?: loadAsset(ctx, "fonts/unbounded.ttf", weight)
        }

    /** Cohesive UI pairing: Editorial uses Cormorant (optical weight +100), Mono uses JetBrains Mono, etc. */
    fun ui(ctx: Context, cfg: AppearanceConfig, weight: Int = 400): Typeface =
        when (cfg.fontProfile) {
            FontProfile.EDITORIAL -> loadAsset(ctx, "fonts/cormorant.ttf", (weight + 150).coerceIn(500, 700))
            FontProfile.TECHNICAL -> loadAsset(ctx, "fonts/jetbrains_mono.ttf", weight)
            FontProfile.CUSTOM -> loadCustom(cfg.customFontPath) ?: loadAsset(ctx, "fonts/onest.ttf", weight)
            FontProfile.UNBOUNDED, FontProfile.SWISS -> loadAsset(ctx, "fonts/onest.ttf", weight)
        }

    /** Metadata / kicker pairing: Unbounded & Onest use clean sans; Editorial & Mono use JetBrains Mono. */
    fun meta(ctx: Context, cfg: AppearanceConfig, weight: Int = 500): Typeface =
        when (cfg.fontProfile) {
            FontProfile.EDITORIAL, FontProfile.TECHNICAL ->
                loadAsset(ctx, "fonts/jetbrains_mono.ttf", weight)
            FontProfile.UNBOUNDED, FontProfile.SWISS ->
                loadAsset(ctx, "fonts/onest.ttf", weight)
            FontProfile.CUSTOM -> loadCustom(cfg.customFontPath) ?: loadAsset(ctx, "fonts/jetbrains_mono.ttf", weight)
        }

    fun mono(ctx: Context, weight: Int = 400): Typeface =
        loadAsset(ctx, "fonts/jetbrains_mono.ttf", weight)

    /** Returns asset filenames (or custom path) for WebView @font-face serving. */
    fun activeDisplaySource(cfg: AppearanceConfig): Pair<Boolean, String> = when (cfg.fontProfile) {
        FontProfile.UNBOUNDED -> false to "fonts/unbounded.ttf"
        FontProfile.EDITORIAL -> false to "fonts/cormorant.ttf"
        FontProfile.SWISS -> false to "fonts/onest.ttf"
        FontProfile.TECHNICAL -> false to "fonts/jetbrains_mono.ttf"
        FontProfile.CUSTOM -> {
            val f = File(cfg.customFontPath)
            if (cfg.customFontPath.isNotBlank() && f.exists()) true to f.absolutePath
            else false to "fonts/unbounded.ttf"
        }
    }

    fun activeUiSource(cfg: AppearanceConfig): Pair<Boolean, String> = when (cfg.fontProfile) {
        FontProfile.EDITORIAL -> false to "fonts/cormorant.ttf"
        FontProfile.TECHNICAL -> false to "fonts/jetbrains_mono.ttf"
        FontProfile.CUSTOM -> {
            val f = File(cfg.customFontPath)
            if (cfg.customFontPath.isNotBlank() && f.exists()) true to f.absolutePath
            else false to "fonts/onest.ttf"
        }
        else -> false to "fonts/onest.ttf"
    }
}

object Haptics {
    @Volatile
    var strength: HapticStrength = HapticStrength.MEDIUM

    private fun vibrate(view: View, durationMs: Long, amplitude: Int, fallbackCode: Int) {
        if (strength == HapticStrength.OFF || durationMs <= 0L || amplitude <= 0) return
        val ctx = view.context
        val vibrator: Vibrator? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()

        if (vibrator != null && vibrator.hasVibrator()) {
            val ok = runCatching {
                val amp = if (vibrator.hasAmplitudeControl()) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amp))
                true
            }.getOrDefault(false)
            if (ok) return
        }
        view.performHapticFeedback(fallbackCode)
    }

    fun tick(view: View) {
        val s = strength
        vibrate(view, s.tickMs, s.amplitude, HapticFeedbackConstants.CLOCK_TICK)
    }

    fun confirm(view: View) {
        val s = strength
        val fallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        vibrate(view, s.confirmMs, (s.amplitude * 1.15f).toInt().coerceAtMost(255), fallback)
    }

    fun longPress(view: View) {
        val s = strength
        vibrate(view, (s.confirmMs + 8L), (s.amplitude * 1.2f).toInt().coerceAtMost(255), HapticFeedbackConstants.LONG_PRESS)
    }
}

object Ds {
    const val SPACE_XS = 4
    const val SPACE_SM = 8
    const val SPACE_MD = 16
    const val SPACE_LG = 24
    const val SPACE_XL = 32
    const val TOUCH_MIN_DP = 48
    const val RADIUS_CARD_DP = 0
    const val RADIUS_CONTROL_DP = 0
    const val RADIUS_SHEET_DP = 0

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    private fun opticalBump(cfg: AppearanceConfig, editorialExtra: Float = 2.5f): Float =
        if (cfg.fontProfile == FontProfile.EDITORIAL) editorialExtra else 0f

    private fun applySafeMetrics(tv: TextView) {
        tv.includeFontPadding = true
        tv.isFallbackLineSpacing = true
    }

    fun applyDisplay(tv: TextView, cfg: AppearanceConfig, color: Int, sizeSp: Float = 52f) {
        tv.typeface = FontManager.display(tv.context, cfg, 300)
        tv.textSize = sizeSp + opticalBump(cfg, 4f)
        tv.letterSpacing = if (cfg.fontProfile == FontProfile.EDITORIAL) -0.02f else -0.04f
        tv.fontFeatureSettings = "tnum"
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applyMetric(tv: TextView, cfg: AppearanceConfig, color: Int, sizeSp: Float = 30f) {
        tv.typeface = FontManager.display(tv.context, cfg, 400)
        tv.textSize = sizeSp + opticalBump(cfg, 3f)
        tv.letterSpacing = if (cfg.fontProfile == FontProfile.EDITORIAL) -0.01f else -0.03f
        tv.fontFeatureSettings = "tnum"
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applyTitle(tv: TextView, cfg: AppearanceConfig, color: Int, sizeSp: Float = 21f) {
        tv.typeface = FontManager.display(tv.context, cfg, 500)
        tv.textSize = sizeSp + opticalBump(cfg, 3f)
        tv.letterSpacing = -0.015f
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applyKicker(tv: TextView, cfg: AppearanceConfig, color: Int) {
        tv.typeface = FontManager.meta(tv.context, cfg, 500)
        tv.textSize = 10.5f
        tv.letterSpacing = 0.14f
        tv.isAllCaps = true
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applyPivotHeader(tv: TextView, cfg: AppearanceConfig, color: Int, active: Boolean) {
        tv.typeface = FontManager.display(tv.context, cfg, if (active) 400 else 300)
        tv.textSize = 30f + opticalBump(cfg, 4f)
        tv.letterSpacing = -0.025f
        tv.setTextColor(color)
        tv.alpha = if (active) 1f else 0.36f
        applySafeMetrics(tv)
    }

    fun applyPageTitle(tv: TextView, cfg: AppearanceConfig, color: Int) {
        tv.typeface = FontManager.display(tv.context, cfg, 300)
        tv.textSize = 34f + opticalBump(cfg, 4f)
        tv.letterSpacing = -0.025f
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applySettingTitle(tv: TextView, cfg: AppearanceConfig, color: Int) {
        tv.typeface = FontManager.ui(tv.context, cfg, 300)
        tv.textSize = 20f + opticalBump(cfg, 3f)
        tv.letterSpacing = -0.01f
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applySettingSub(tv: TextView, cfg: AppearanceConfig, color: Int) {
        tv.typeface = FontManager.ui(tv.context, cfg, 400)
        tv.textSize = 13f + opticalBump(cfg, 2f)
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applyAppRow(tv: TextView, cfg: AppearanceConfig, color: Int, isHome: Boolean = false) {
        tv.typeface = FontManager.ui(tv.context, cfg, 400)
        tv.textSize = (if (isHome) cfg.appTextScale.homeSp else cfg.appTextScale.drawerSp) + opticalBump(cfg, 3.5f)
        tv.letterSpacing = -0.01f
        tv.minHeight = dp(tv.context, TOUCH_MIN_DP)
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applyBody(tv: TextView, cfg: AppearanceConfig, color: Int, sizeSp: Float = 15f) {
        tv.typeface = FontManager.ui(tv.context, cfg, 400)
        tv.textSize = sizeSp + opticalBump(cfg, 2.5f)
        tv.setLineSpacing(0f, 1.32f)
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applyLabel(tv: TextView, cfg: AppearanceConfig, color: Int, sizeSp: Float = 13f) {
        tv.typeface = FontManager.ui(tv.context, cfg, 500)
        tv.textSize = sizeSp + opticalBump(cfg, 2f)
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applyMicro(tv: TextView, cfg: AppearanceConfig, color: Int) {
        tv.typeface = FontManager.meta(tv.context, cfg, 500)
        tv.textSize = 10f
        tv.letterSpacing = 0.14f
        tv.setTextColor(color)
        applySafeMetrics(tv)
    }

    fun applySurface(view: View, style: SurfaceStyle, palette: ResolvedPalette, cornerDp: Int = RADIUS_CARD_DP) {
        val ctx = view.context
        when (style) {
            SurfaceStyle.BORDERLESS -> view.setBackgroundColor(Color.TRANSPARENT)
            SurfaceStyle.GLASS -> {
                view.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(ctx, cornerDp).toFloat()
                    setColor(palette.surfaceBg)
                    setStroke(1, palette.surfaceBorder)
                }
            }
            SurfaceStyle.PAPER -> {
                view.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(ctx, cornerDp).toFloat()
                    setColor(palette.paperBg)
                    setStroke(1, palette.surfaceBorder)
                }
            }
        }
    }

    fun Int.toCssRgba(): String {
        val a = ((this ushr 24) and 0xFF) / 255f
        val r = (this ushr 16) and 0xFF
        val g = (this ushr 8) and 0xFF
        val b = this and 0xFF
        return "rgba($r,$g,$b,${"%.3f".format(java.util.Locale.US, a)})"
    }

    fun Int.toCssHex(): String = String.format("#%06X", 0xFFFFFF and this)

    /** Picks dark or light ink with readable contrast over any solid background color. */
    fun contrastInkFor(bgColor: Int): Int {
        val r = (bgColor ushr 16) and 0xFF
        val g = (bgColor ushr 8) and 0xFF
        val b = bgColor and 0xFF
        val lum = WallpaperThemeEngine.computeLuminance(r, g, b)
        return if (lum > 0.56f) 0xFF121215.toInt() else 0xFFF6F6F3.toInt()
    }

    /** Appends a sharp minimalist 0dp monochrome briefcase icon for Android Work Profile apps. */
    fun withWorkBadge(ctx: Context, label: String, inkColor: Int): CharSequence {
        val size = dp(ctx, 13).coerceAtLeast(12)
        val badge = object : Drawable() {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                alpha = 185
                style = Paint.Style.STROKE
                strokeWidth = (size * 0.12f).coerceAtLeast(1.4f)
                strokeCap = Paint.Cap.SQUARE
                strokeJoin = Paint.Join.MITER
            }
            override fun draw(canvas: Canvas) {
                val b = bounds
                val w = b.width().toFloat()
                val h = b.height().toFloat()
                // Briefcase body
                canvas.drawRect(w * 0.10f, h * 0.30f, w * 0.90f, h * 0.88f, p)
                // Briefcase top handle
                canvas.drawRect(w * 0.34f, h * 0.12f, w * 0.66f, h * 0.30f, p)
            }
            override fun setAlpha(alpha: Int) { p.alpha = alpha }
            override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }.apply {
            setBounds(0, 0, size, size)
        }
        return SpannableStringBuilder(label).apply {
            append("  ")
            val start = length
            append(" ")
            setSpan(ImageSpan(badge, ImageSpan.ALIGN_CENTER), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
