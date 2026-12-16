package dev.qualbyy.drdlauncher.ui

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import dev.qualbyy.drdlauncher.data.AccentPreset
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.ContrastMode
import dev.qualbyy.drdlauncher.data.WallpaperConfig
import java.io.File

object WallpaperThemeEngine {

    private data class CachedSample(val path: String, val mtime: Long, val result: Pair<Boolean, Int?>)

    @Volatile
    private var cachedSample: CachedSample? = null
    @Volatile
    private var cachedSystemBackdrop: Pair<Boolean, Int?>? = null

    fun invalidateCache() {
        cachedSample = null
        cachedSystemBackdrop = null
    }

    /** WCAG relative-luminance approximation in [0f..1f]. */
    fun computeLuminance(r: Int, g: Int, b: Int): Float =
        ((0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f).coerceIn(0f, 1f)

    /** Computes sheet/overlay background color for the given light/dark theme and opacity [0.30..0.98]. */
    fun sheetBgColor(isLightBackdrop: Boolean, opacity: Float): Int {
        val alpha = (opacity.coerceIn(0.30f, 0.98f) * 255f).toInt().coerceIn(76, 250)
        val rgb = if (isLightBackdrop) 0x00F5F4F0 else 0x0008080B
        return (alpha shl 24) or rgb
    }

    fun resolvePalette(
        context: Context,
        wallpaper: WallpaperConfig,
        appearance: AppearanceConfig
    ): ResolvedPalette {
        val (rawLight, sampledAccent) = inspectBackdrop(context, wallpaper)
        // If user applied a strong dark scrim (>= 0.45) over a bright image, dark-mode ink reads better
        val effectiveLight = when (appearance.contrastMode) {
            ContrastMode.LIGHT -> true
            ContrastMode.DARK -> false
            ContrastMode.AUTO -> rawLight && wallpaper.scrimAlpha < 0.45f
        }

        val resolveAccent = { defaultMono: Int ->
            when (appearance.accentPreset) {
                AccentPreset.MONO -> defaultMono
                AccentPreset.WALLPAPER -> sampledAccent ?: defaultMono
                else -> appearance.accentPreset.colorInt ?: defaultMono
            }
        }

        return if (effectiveLight) {
            ResolvedPalette(
                isLightBackdrop = true,
                inkPrimary = 0xFF121215.toInt(),
                inkSecondary = 0xAD121215.toInt(),
                inkMuted = 0x70121215,
                hairline = 0x22000000,
                hairlineStrong = 0x44000000,
                surfaceBg = 0x33FFFFFF,
                surfaceBorder = 0x33000000,
                paperBg = 0xD9F5F5F2.toInt(),
                sheetBg = sheetBgColor(true, appearance.overlayOpacity),
                sheetSurface = 0x10000000,
                sheetInk = 0xFF121215.toInt(),
                sheetInkSecondary = 0xA8121215.toInt(),
                sheetInkMuted = 0x6B121215,
                sheetHairline = 0x1E000000,
                accent = resolveAccent(0xFF121215.toInt()),
                wallpaperAccent = sampledAccent
            )
        } else {
            ResolvedPalette(
                isLightBackdrop = false,
                inkPrimary = 0xFFF6F6F3.toInt(),
                inkSecondary = 0xB8F6F6F3.toInt(),
                inkMuted = 0x72F6F6F3,
                hairline = 0x26FFFFFF,
                hairlineStrong = 0x4DFFFFFF,
                surfaceBg = 0x24FFFFFF,
                surfaceBorder = 0x2EFFFFFF,
                paperBg = 0xD9141418.toInt(),
                sheetBg = sheetBgColor(false, appearance.overlayOpacity),
                sheetSurface = 0x12FFFFFF,
                sheetInk = 0xFFF6F6F3.toInt(),
                sheetInkSecondary = 0xB8F6F6F3.toInt(),
                sheetInkMuted = 0x72F6F6F3,
                sheetHairline = 0x22FFFFFF,
                accent = resolveAccent(0xFFF6F6F3.toInt()),
                wallpaperAccent = sampledAccent
            )
        }
    }

    private fun inspectBackdrop(context: Context, wallpaper: WallpaperConfig): Pair<Boolean, Int?> {
        val customFile = wallpaper.customImagePath.takeIf { it.isNotBlank() }?.let(::File)
        if (customFile != null && customFile.exists()) {
            return sampleImageFile(customFile)
        }
        cachedSystemBackdrop?.let { return it }
        val resolved = runCatching {
            val colors = WallpaperManager.getInstance(context)
                .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?: return false to null
            val supportsDarkText = (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
            val p = colors.primaryColor
            val lum = computeLuminance(
                (p.red() * 255).toInt(),
                (p.green() * 255).toInt(),
                (p.blue() * 255).toInt()
            )
            val accent = colors.secondaryColor?.toArgb()?.let(::toneDownAccent)
            (supportsDarkText || lum > 0.62f) to accent
        }.getOrDefault(false to null)
        cachedSystemBackdrop = resolved
        return resolved
    }

    private fun sampleImageFile(file: File): Pair<Boolean, Int?> {
        val mtime = file.lastModified()
        val cached = cachedSample
        if (cached != null && cached.path == file.absolutePath && cached.mtime == mtime) {
            return cached.result
        }
        val computed = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val sample = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 32)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return false to null

            var lumSum = 0f
            var count = 0
            var bestSat = 0f
            var bestColor: Int? = null
            val hsv = FloatArray(3)

            for (y in 0 until bmp.height) {
                for (x in 0 until bmp.width) {
                    val px = bmp.getPixel(x, y)
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val b = Color.blue(px)
                    lumSum += computeLuminance(r, g, b)
                    count++
                    Color.RGBToHSV(r, g, b, hsv)
                    if (hsv[1] > bestSat && hsv[2] in 0.25f..0.9f) {
                        bestSat = hsv[1]
                        bestColor = px
                    }
                }
            }
            bmp.recycle()
            val avgLum = if (count > 0) lumSum / count else 0f
            (avgLum > 0.58f) to bestColor?.let(::toneDownAccent)
        }.getOrDefault(false to null)
        cachedSample = CachedSample(file.absolutePath, mtime, computed)
        return computed
    }

    /** Caps saturation so extracted wallpaper accents stay tasteful and never turn neon. */
    private fun toneDownAccent(color: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] = hsv[1].coerceAtMost(0.38f)
        hsv[2] = hsv[2].coerceIn(0.45f, 0.90f)
        return Color.HSVToColor(hsv)
    }
}
